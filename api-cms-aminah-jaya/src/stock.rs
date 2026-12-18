//! What an order holds while it is active: product stock, flash-sale quota and one use of its
//! coupon. `reserve` takes them, `release` gives them back. `orders.stock_deducted_at` records
//! which of the two happened last, so calling either one twice changes nothing.
//!
//! Both must run inside the transaction that creates the order or changes its status.

use sqlx::PgConnection;
use uuid::Uuid;

#[derive(Debug)]
pub enum ReserveError {
    OutOfStock,
    FlashSaleEnded,
    CouponExhausted,
    Db(sqlx::Error),
}

impl From<sqlx::Error> for ReserveError {
    fn from(e: sqlx::Error) -> Self {
        Self::Db(e)
    }
}

impl ReserveError {
    pub fn message(&self) -> String {
        match self {
            Self::OutOfStock => "Stok produk tidak mencukupi untuk pesanan ini.".into(),
            Self::FlashSaleEnded => "Kuota flash sale untuk pesanan ini sudah habis.".into(),
            Self::CouponExhausted => "Kuota voucher untuk pesanan ini sudah habis.".into(),
            Self::Db(e) => e.to_string(),
        }
    }
}

/// Locks the order's products, always in id order so two orders cannot deadlock. The product row
/// also guards the product's flash-sale quota.
async fn lock_products(conn: &mut PgConnection, order_id: Uuid) -> Result<(), sqlx::Error> {
    sqlx::query(
        r#"SELECT id FROM products
           WHERE id IN (SELECT product_id FROM order_items WHERE order_id = $1)
           ORDER BY id
           FOR UPDATE"#,
    )
    .bind(order_id)
    .execute(conn)
    .await?;
    Ok(())
}

pub async fn reserve(conn: &mut PgConnection, order_id: Uuid) -> Result<(), ReserveError> {
    let claimed = sqlx::query(
        "UPDATE orders SET stock_deducted_at = NOW() WHERE id = $1 AND stock_deducted_at IS NULL",
    )
    .bind(order_id)
    .execute(&mut *conn)
    .await?
    .rows_affected();
    if claimed == 0 {
        return Ok(());
    }

    lock_products(conn, order_id).await?;

    let out_of_stock: bool = sqlx::query_scalar(
        r#"SELECT EXISTS (
               SELECT 1
               FROM (SELECT product_id, SUM(quantity) AS qty
                     FROM order_items WHERE order_id = $1 GROUP BY product_id) x
               JOIN products p ON p.id = x.product_id
               WHERE p.stock < x.qty
           )"#,
    )
    .bind(order_id)
    .fetch_one(&mut *conn)
    .await?;
    if out_of_stock {
        return Err(ReserveError::OutOfStock);
    }

    sqlx::query(
        r#"UPDATE products p
           SET stock = p.stock - x.qty
           FROM (SELECT product_id, SUM(quantity)::INT AS qty
                 FROM order_items WHERE order_id = $1 GROUP BY product_id) x
           WHERE p.id = x.product_id"#,
    )
    .bind(order_id)
    .execute(&mut *conn)
    .await?;

    let flash_items: i64 = sqlx::query_scalar(
        "SELECT COUNT(DISTINCT flash_sale_item_id) FROM order_items WHERE order_id = $1",
    )
    .bind(order_id)
    .fetch_one(&mut *conn)
    .await?;
    if flash_items > 0 {
        let taken = sqlx::query(
            r#"UPDATE flash_sale_items f
               SET sold_count = f.sold_count + x.qty
               FROM (SELECT flash_sale_item_id, SUM(quantity)::INT AS qty
                     FROM order_items
                     WHERE order_id = $1 AND flash_sale_item_id IS NOT NULL
                     GROUP BY flash_sale_item_id) x
               WHERE f.id = x.flash_sale_item_id AND f.sold_count + x.qty <= f.stock_limit"#,
        )
        .bind(order_id)
        .execute(&mut *conn)
        .await?
        .rows_affected();
        if taken as i64 != flash_items {
            return Err(ReserveError::FlashSaleEnded);
        }
    }

    let has_coupon: bool =
        sqlx::query_scalar("SELECT coupon_id IS NOT NULL FROM orders WHERE id = $1")
            .bind(order_id)
            .fetch_one(&mut *conn)
            .await?;
    if has_coupon {
        let used = sqlx::query(
            r#"UPDATE coupons c
               SET used_count = COALESCE(c.used_count, 0) + 1
               FROM orders o
               WHERE o.id = $1 AND c.id = o.coupon_id
                 AND (c.usage_limit IS NULL OR COALESCE(c.used_count, 0) < c.usage_limit)"#,
        )
        .bind(order_id)
        .execute(&mut *conn)
        .await?
        .rows_affected();
        if used == 0 {
            return Err(ReserveError::CouponExhausted);
        }
    }

    Ok(())
}

pub async fn release(conn: &mut PgConnection, order_id: Uuid) -> Result<(), sqlx::Error> {
    let held = sqlx::query(
        "UPDATE orders SET stock_deducted_at = NULL WHERE id = $1 AND stock_deducted_at IS NOT NULL",
    )
    .bind(order_id)
    .execute(&mut *conn)
    .await?
    .rows_affected();
    if held == 0 {
        return Ok(());
    }

    lock_products(conn, order_id).await?;

    sqlx::query(
        r#"UPDATE products p
           SET stock = p.stock + x.qty
           FROM (SELECT product_id, SUM(quantity)::INT AS qty
                 FROM order_items WHERE order_id = $1 GROUP BY product_id) x
           WHERE p.id = x.product_id"#,
    )
    .bind(order_id)
    .execute(&mut *conn)
    .await?;

    sqlx::query(
        r#"UPDATE flash_sale_items f
           SET sold_count = GREATEST(f.sold_count - x.qty, 0)
           FROM (SELECT flash_sale_item_id, SUM(quantity)::INT AS qty
                 FROM order_items
                 WHERE order_id = $1 AND flash_sale_item_id IS NOT NULL
                 GROUP BY flash_sale_item_id) x
           WHERE f.id = x.flash_sale_item_id"#,
    )
    .bind(order_id)
    .execute(&mut *conn)
    .await?;

    sqlx::query(
        r#"UPDATE coupons c
           SET used_count = GREATEST(COALESCE(c.used_count, 0) - 1, 0)
           FROM orders o
           WHERE o.id = $1 AND c.id = o.coupon_id"#,
    )
    .bind(order_id)
    .execute(&mut *conn)
    .await?;

    Ok(())
}
