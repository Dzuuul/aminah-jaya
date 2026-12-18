//! Orders as the storefront customer sees them: place, list, cancel, confirm receipt.

use axum::{
    extract::{Path, State},
    http::{HeaderMap, StatusCode},
    response::{IntoResponse, Response},
    Json,
};
use chrono::{DateTime, Utc};
use serde_json::json;
use sqlx::PgConnection;
use uuid::Uuid;

use crate::{
    auth::{token_subject, unauthorized},
    integrasi::IntegrasiClient,
    models::{ApiResponse, CartItem, Coupon, StorefrontCustomer},
    routes::{cart::cart_query, customer_coupons::compute_discount},
    state::AppState,
    stock::{self, ReserveError},
};

#[derive(Debug, serde::Serialize, sqlx::FromRow)]
pub struct CustomerOrder {
    pub id: Uuid,
    pub order_number: String,
    pub status: String,
    pub payment_status: String,
    pub payment_method: Option<String>,
    pub total_amount: f64,
    pub shipping_cost: f64,
    pub discount_amount: f64,
    pub coupon_code: Option<String>,
    pub grand_total: f64,
    pub shipping_address: Option<String>,
    pub shipping_city: Option<String>,
    pub shipping_province: Option<String>,
    pub shipping_postal_code: Option<String>,
    pub notes: Option<String>,
    pub courier: Option<String>,
    pub courier_service: Option<String>,
    pub tracking_number: Option<String>,
    pub ordered_at: DateTime<Utc>,
    pub shipped_at: Option<DateTime<Utc>>,
    pub delivered_at: Option<DateTime<Utc>>,
    pub cancelled_at: Option<DateTime<Utc>>,
    #[sqlx(skip)]
    pub can_cancel: bool,
    #[sqlx(skip)]
    pub items: Vec<CustomerOrderItem>,
}

#[derive(Debug, serde::Serialize, sqlx::FromRow)]
pub struct CustomerOrderItem {
    #[serde(skip)]
    pub order_id: Uuid,
    pub id: Uuid,
    pub product_id: Uuid,
    pub product_name: String,
    /// `None` once the product has been deleted: there is no page to link to.
    pub product_slug: Option<String>,
    pub product_thumbnail: Option<String>,
    pub variant_label: Option<String>,
    pub quantity: i32,
    pub unit_price: f64,
    pub subtotal: f64,
}

/// A customer may cancel until the order is paid or being packed. After that it takes an admin,
/// because money or goods have to come back.
fn can_cancel(status: &str, payment_status: &str) -> bool {
    matches!(status, "pending" | "confirmed")
        && matches!(payment_status, "unpaid" | "pending" | "failed")
}

fn bad_request(message: &str) -> Response {
    (StatusCode::BAD_REQUEST, Json(ApiResponse::error(message, None))).into_response()
}

fn conflict(message: &str) -> Response {
    (StatusCode::CONFLICT, Json(ApiResponse::error(message, None))).into_response()
}

fn not_found() -> Response {
    (StatusCode::NOT_FOUND, Json(ApiResponse::error("Pesanan tidak ditemukan", None))).into_response()
}

fn server_error(e: sqlx::Error) -> Response {
    tracing::error!("Customer order query failed: {e}");
    (
        StatusCode::INTERNAL_SERVER_ERROR,
        Json(ApiResponse::error("Terjadi gangguan di server. Coba lagi sebentar lagi.", None)),
    )
        .into_response()
}

/// Rp 1.250.000
fn rupiah(amount: f64) -> String {
    let digits = (amount.round() as i64).to_string();
    let mut out = String::new();
    for (i, c) in digits.chars().enumerate() {
        if i > 0 && (digits.len() - i) % 3 == 0 {
            out.push('.');
        }
        out.push(c);
    }
    format!("Rp {out}")
}

/// A row in the admin notification list; the Android app opens the order from the link.
pub async fn notify_admin(
    conn: &mut PgConnection,
    order_id: Uuid,
    title: &str,
    message: &str,
) -> Result<(), sqlx::Error> {
    sqlx::query("INSERT INTO notifications (title, message, type, link) VALUES ($1, $2, 'order', $3)")
        .bind(title)
        .bind(message)
        .bind(format!("/orders/{order_id}"))
        .execute(conn)
        .await?;
    Ok(())
}

/// The customer's orders, newest first, or just the one with `order_number`.
async fn load_orders(
    pool: &sqlx::PgPool,
    customer_id: Uuid,
    order_number: Option<&str>,
) -> Result<Vec<CustomerOrder>, sqlx::Error> {
    let mut orders: Vec<CustomerOrder> = sqlx::query_as(
        r#"SELECT
            id, order_number, status::TEXT AS status, payment_status::TEXT AS payment_status,
            payment_method::TEXT AS payment_method,
            total_amount::FLOAT8 AS total_amount, shipping_cost::FLOAT8 AS shipping_cost,
            discount_amount::FLOAT8 AS discount_amount, coupon_code, grand_total::FLOAT8 AS grand_total,
            shipping_address, shipping_city, shipping_province, shipping_postal_code, notes,
            courier, courier_service, tracking_number,
            ordered_at, shipped_at, delivered_at, cancelled_at
           FROM orders
           WHERE customer_id = $1 AND ($2::TEXT IS NULL OR order_number = $2)
           ORDER BY ordered_at DESC"#,
    )
    .bind(customer_id)
    .bind(order_number)
    .fetch_all(pool)
    .await?;

    let ids: Vec<Uuid> = orders.iter().map(|o| o.id).collect();
    let items: Vec<CustomerOrderItem> = sqlx::query_as(
        r#"SELECT
            oi.order_id, oi.id, oi.product_id, oi.product_name, oi.variant_label, oi.quantity,
            oi.unit_price::FLOAT8 AS unit_price, oi.subtotal::FLOAT8 AS subtotal,
            CASE WHEN p.status != 'inactive' THEN p.slug END AS product_slug,
            (SELECT url FROM product_images WHERE product_id = p.id ORDER BY sort_order ASC LIMIT 1) AS product_thumbnail
           FROM order_items oi
           JOIN products p ON p.id = oi.product_id
           WHERE oi.order_id = ANY($1)
           ORDER BY oi.created_at ASC, oi.id ASC"#,
    )
    .bind(&ids)
    .fetch_all(pool)
    .await?;

    for order in &mut orders {
        order.can_cancel = can_cancel(&order.status, &order.payment_status);
    }
    for item in items {
        if let Some(order) = orders.iter_mut().find(|o| o.id == item.order_id) {
            order.items.push(item);
        }
    }
    Ok(orders)
}

/// GET /api/customer/orders
pub async fn get_orders(State(state): State<AppState>, headers: HeaderMap) -> Response {
    let Some(customer_id) = token_subject(&headers) else {
        return unauthorized();
    };
    match load_orders(&state.pool, customer_id, None).await {
        Ok(orders) => Json(ApiResponse::success(orders)).into_response(),
        Err(e) => server_error(e),
    }
}

/// GET /api/customer/orders/number/:order_number
pub async fn get_order_by_number(
    State(state): State<AppState>,
    headers: HeaderMap,
    Path(order_number): Path<String>,
) -> Response {
    let Some(customer_id) = token_subject(&headers) else {
        return unauthorized();
    };
    match load_orders(&state.pool, customer_id, Some(&order_number)).await {
        Ok(mut orders) => match orders.pop() {
            Some(order) => Json(ApiResponse::success(order)).into_response(),
            None => not_found(),
        },
        Err(e) => server_error(e),
    }
}

/// PATCH /api/customer/orders/:id/cancel
pub async fn cancel_order(
    State(state): State<AppState>,
    headers: HeaderMap,
    Path(order_id): Path<Uuid>,
) -> Response {
    let Some(customer_id) = token_subject(&headers) else {
        return unauthorized();
    };
    match try_cancel(&state.pool, customer_id, order_id).await {
        Ok(response) => response,
        Err(e) => server_error(e),
    }
}

async fn try_cancel(
    pool: &sqlx::PgPool,
    customer_id: Uuid,
    order_id: Uuid,
) -> Result<Response, sqlx::Error> {
    let mut tx = pool.begin().await?;

    // The row lock makes a payment webhook or an admin acting at the same time wait its turn.
    let order: Option<(String, String, String, Option<String>)> = sqlx::query_as(
        r#"SELECT order_number, status::TEXT, payment_status::TEXT, biteship_order_id
           FROM orders WHERE id = $1 AND customer_id = $2
           FOR UPDATE"#,
    )
    .bind(order_id)
    .bind(customer_id)
    .fetch_optional(&mut *tx)
    .await?;
    let Some((order_number, status, payment_status, biteship_order_id)) = order else {
        return Ok(not_found());
    };
    if status == "cancelled" {
        return Ok(Json(ApiResponse::success(json!({}))).into_response());
    }
    if !can_cancel(&status, &payment_status) {
        return Ok(conflict(
            "Pesanan ini sudah dibayar atau diproses, jadi tidak bisa dibatalkan sendiri. Hubungi admin lewat WhatsApp.",
        ));
    }

    sqlx::query(
        "UPDATE orders SET status = 'cancelled', cancelled_at = NOW(), updated_at = NOW() WHERE id = $1",
    )
    .bind(order_id)
    .execute(&mut *tx)
    .await?;
    stock::release(&mut tx, order_id).await?;

    let mut message = format!("{order_number} dibatalkan oleh pelanggan. Stok sudah dikembalikan.");
    if let Some(shipment) = biteship_order_id {
        message.push_str(&format!(" Batalkan juga pengiriman Biteship {shipment}."));
    }
    notify_admin(&mut tx, order_id, "Pesanan dibatalkan pelanggan", &message).await?;

    tx.commit().await?;
    Ok(Json(ApiResponse::success(json!({}))).into_response())
}

/// PATCH /api/customer/orders/:id/received
pub async fn confirm_received(
    State(state): State<AppState>,
    headers: HeaderMap,
    Path(order_id): Path<Uuid>,
) -> Response {
    let Some(customer_id) = token_subject(&headers) else {
        return unauthorized();
    };
    let result = sqlx::query(
        r#"UPDATE orders
           SET status = 'delivered', delivered_at = COALESCE(delivered_at, NOW()), updated_at = NOW()
           WHERE id = $1 AND customer_id = $2 AND status = 'shipped'"#,
    )
    .bind(order_id)
    .bind(customer_id)
    .execute(&state.pool)
    .await;
    match result {
        Ok(r) if r.rows_affected() > 0 => Json(ApiResponse::success(json!({}))).into_response(),
        Ok(_) => conflict("Hanya pesanan yang sedang dikirim yang bisa dikonfirmasi diterima."),
        Err(e) => server_error(e),
    }
}

#[derive(Debug, serde::Deserialize)]
pub struct CreateOrderPayload {
    pub shipping_address: String,
    pub shipping_city: String,
    pub shipping_province: String,
    pub shipping_cost: f64,
    pub payment_method: String, // "cod", "transfer", "qris", "other"
    pub notes: Option<String>,
    pub coupon_code: Option<String>,
    pub courier_company: Option<String>,
    pub courier_type: Option<String>,
    pub destination_lat: Option<f64>,
    pub destination_lng: Option<f64>,
    pub destination_postal_code: Option<String>,
    pub destination_area_id: Option<String>,
    pub destination_contact_name: Option<String>,
    pub destination_contact_phone: Option<String>,
    pub biteship_draft_order_id: Option<String>,
}

/// What stops the cart from being ordered as it is, if anything.
fn cart_problem(items: &[CartItem]) -> Option<String> {
    if items.is_empty() {
        return Some("Keranjang belanja kosong".into());
    }
    for item in items {
        if !item.product_available {
            return Some(format!(
                "{} sudah tidak dijual. Hapus dari keranjang untuk melanjutkan.",
                item.product_name
            ));
        }
        let wanted: i64 = items
            .iter()
            .filter(|other| other.product_id == item.product_id)
            .map(|other| i64::from(other.quantity))
            .sum();
        if wanted > i64::from(item.product_stock) {
            return Some(if item.product_stock <= 0 {
                format!("Stok {} habis. Hapus dari keranjang untuk melanjutkan.", item.product_name)
            } else {
                format!("Stok {} tersisa {}. Kurangi jumlahnya di keranjang.", item.product_name, item.product_stock)
            });
        }
    }
    None
}

/// POST /api/customer/orders: turns the customer's cart into an order.
pub async fn create_order(
    State(state): State<AppState>,
    headers: HeaderMap,
    Json(payload): Json<CreateOrderPayload>,
) -> Response {
    let Some(customer_id) = token_subject(&headers) else {
        return unauthorized();
    };
    match try_create_order(&state.pool, customer_id, payload).await {
        Ok(response) => response,
        Err(e) => server_error(e),
    }
}

async fn try_create_order(
    pool: &sqlx::PgPool,
    customer_id: Uuid,
    payload: CreateOrderPayload,
) -> Result<Response, sqlx::Error> {
    if [&payload.shipping_address, &payload.shipping_city, &payload.shipping_province]
        .iter()
        .any(|field| field.trim().is_empty())
    {
        return Ok(bad_request("Lengkapi alamat pengiriman terlebih dahulu"));
    }
    let courier_company = payload.courier_company.clone().filter(|s| !s.trim().is_empty());
    let courier_type = payload.courier_type.clone().filter(|s| !s.trim().is_empty());
    let shipping_cost = payload.shipping_cost.round();
    // The browser picks a Biteship rate and sends its price; no courier ships for zero or less.
    if courier_company.is_none() || courier_type.is_none() || shipping_cost <= 0.0 {
        return Ok(bad_request("Pilih metode pengiriman terlebih dahulu"));
    }

    let mut tx = pool.begin().await?;

    let customer: Option<StorefrontCustomer> = sqlx::query_as(
        "SELECT id, email, name, phone, created_at FROM storefront_customers WHERE id = $1",
    )
    .bind(customer_id)
    .fetch_optional(&mut *tx)
    .await?;
    let Some(customer) = customer else {
        return Ok(unauthorized());
    };

    // Lock the products before reading the cart, in id order like `stock::reserve`. A second
    // checkout of the same cart (double click) waits here and then finds the cart empty; a
    // checkout of the same product by someone else then sees the stock that is really left.
    sqlx::query(
        r#"SELECT id FROM products
           WHERE id IN (SELECT product_id FROM cart_items WHERE customer_id = $1)
           ORDER BY id
           FOR UPDATE"#,
    )
    .bind(customer_id)
    .execute(&mut *tx)
    .await?;

    let cart_items: Vec<CartItem> = sqlx::query_as(&cart_query())
        .bind(customer_id)
        .fetch_all(&mut *tx)
        .await?;
    if let Some(problem) = cart_problem(&cart_items) {
        return Ok(bad_request(&problem));
    }

    let total_amount: f64 = cart_items
        .iter()
        .map(|item| item.product_price * f64::from(item.quantity))
        .sum();

    let mut coupon: Option<Coupon> = None;
    if let Some(code) = payload.coupon_code.as_deref().map(str::trim).filter(|c| !c.is_empty()) {
        // Locked, so the "once per customer" check below also holds for simultaneous orders.
        coupon = sqlx::query_as(
            r#"SELECT * FROM coupons
               WHERE UPPER(code) = UPPER($1) AND is_active = true AND start_at <= NOW() AND end_at >= NOW()
               FOR UPDATE"#,
        )
        .bind(code)
        .fetch_optional(&mut *tx)
        .await?;
        let Some(coupon) = &coupon else {
            return Ok(bad_request("Voucher tidak valid atau sudah tidak aktif"));
        };
        if coupon.usage_limit.is_some_and(|limit| coupon.used_count >= limit) {
            return Ok(bad_request("Voucher sudah tidak bisa digunakan"));
        }
        if total_amount < coupon.min_purchase {
            return Ok(bad_request("Total pembelanjaan belum memenuhi syarat voucher"));
        }
        let already_used: bool = sqlx::query_scalar(
            "SELECT EXISTS(SELECT 1 FROM orders WHERE customer_id = $1 AND coupon_id = $2 AND status != 'cancelled')",
        )
        .bind(customer_id)
        .bind(coupon.id)
        .fetch_one(&mut *tx)
        .await?;
        if already_used {
            return Ok(bad_request("Anda sudah pernah menggunakan voucher ini"));
        }
    }
    let discount_amount = coupon
        .as_ref()
        .map_or(0.0, |c| compute_discount(c, total_amount, shipping_cost));
    let grand_total = total_amount + shipping_cost - discount_amount;

    // The admin's customer list is keyed by phone; customers without one get a placeholder.
    let phone = customer
        .phone
        .as_deref()
        .map(|p| p.trim().replace('+', ""))
        .filter(|p| !p.is_empty())
        .unwrap_or_else(|| format!("cust-{}", customer.id.to_string()[..12].replace('-', "")));
    let contact_id: Uuid = sqlx::query_scalar(
        r#"INSERT INTO contacts (wa_phone, wa_name, display_name, email, city)
           VALUES ($1, $2, $2, $3, $4)
           ON CONFLICT (wa_phone) DO UPDATE SET last_seen_at = NOW()
           RETURNING id"#,
    )
    .bind(&phone)
    .bind(&customer.name)
    .bind(&customer.email)
    .bind(&payload.shipping_city)
    .fetch_one(&mut *tx)
    .await?;

    let method = payload.payment_method.to_lowercase();
    let payment_method = match method.as_str() {
        "cod" | "transfer" | "qris" | "other" => method,
        _ => "transfer".to_string(),
    };

    let (order_id, order_number): (Uuid, String) = sqlx::query_as(
        r#"INSERT INTO orders (
            contact_id, customer_id, total_amount, shipping_cost, discount_amount, coupon_id, coupon_code, grand_total,
            payment_method, payment_status, shipping_address, shipping_city, shipping_province, notes, status,
            shipping_lat, shipping_lng, shipping_postal_code, shipping_area_id,
            courier_company, courier_service, courier
           )
           VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9::payment_method, 'unpaid', $10, $11, $12, $13, 'pending'::order_status,
            $14, $15, $16, $17, $18, $19, $18)
           RETURNING id, order_number"#,
    )
    .bind(contact_id)
    .bind(customer_id)
    .bind(total_amount)
    .bind(shipping_cost)
    .bind(discount_amount)
    .bind(coupon.as_ref().map(|c| c.id))
    .bind(coupon.as_ref().map(|c| &c.code))
    .bind(grand_total)
    .bind(&payment_method)
    .bind(&payload.shipping_address)
    .bind(&payload.shipping_city)
    .bind(&payload.shipping_province)
    .bind(&payload.notes)
    .bind(payload.destination_lat)
    .bind(payload.destination_lng)
    .bind(&payload.destination_postal_code)
    .bind(&payload.destination_area_id)
    .bind(&courier_company)
    .bind(&courier_type)
    .fetch_one(&mut *tx)
    .await?;

    for item in &cart_items {
        sqlx::query(
            r#"INSERT INTO order_items (
                order_id, product_id, product_name, variant_label, quantity, unit_price, subtotal, flash_sale_item_id
               )
               VALUES ($1, $2, $3, $4, $5, $6, $7, $8)"#,
        )
        .bind(order_id)
        .bind(item.product_id)
        .bind(&item.product_name)
        .bind(&item.variant_label)
        .bind(item.quantity)
        .bind(item.product_price)
        .bind(item.product_price * f64::from(item.quantity))
        .bind(item.flash_sale_item_id)
        .execute(&mut *tx)
        .await?;
    }

    match stock::reserve(&mut tx, order_id).await {
        Ok(()) => {}
        Err(ReserveError::Db(e)) => return Err(e),
        Err(e) => return Ok(conflict(&e.message())),
    }

    sqlx::query("DELETE FROM cart_items WHERE customer_id = $1")
        .bind(customer_id)
        .execute(&mut *tx)
        .await?;

    notify_admin(
        &mut tx,
        order_id,
        "Pesanan baru",
        &format!("{order_number} dari {} senilai {}", customer.name, rupiah(grand_total)),
    )
    .await?;

    match IntegrasiClient::from_env() {
        Ok(integrasi) => {
            let shipment = create_shipment(&integrasi, &payload, &customer, &cart_items, order_id, &payment_method).await;
            match shipment {
                Ok(data) => save_shipment(&mut tx, order_id, &payload, &data).await?,
                Err(message) => {
                    tracing::error!("Biteship order failed: {message}");
                    return Ok((
                        StatusCode::BAD_GATEWAY,
                        Json(ApiResponse::error(&format!("Gagal membuat pengiriman Biteship: {message}"), None)),
                    )
                        .into_response());
                }
            }
        }
        Err(e) => tracing::warn!("{e}; order saved without Biteship shipment"),
    }

    tx.commit().await?;

    Ok((
        StatusCode::CREATED,
        Json(ApiResponse::success(json!({
            "order_id": order_id,
            "order_number": order_number,
            "grand_total": grand_total
        }))),
    )
        .into_response())
}

async fn create_shipment(
    integrasi: &IntegrasiClient,
    payload: &CreateOrderPayload,
    customer: &StorefrontCustomer,
    cart_items: &[CartItem],
    order_id: Uuid,
    payment_method: &str,
) -> Result<serde_json::Value, String> {
    if let Some(draft_id) = payload.biteship_draft_order_id.as_deref().filter(|d| !d.is_empty()) {
        return integrasi.confirm_draft_order(draft_id).await.map_err(|e| e.message);
    }

    let items: Vec<serde_json::Value> = cart_items
        .iter()
        .map(|item| {
            json!({
                "name": item.product_name,
                "description": "Produk Aminah Jaya",
                "value": (item.product_price.round() as i64).max(1000),
                "weight": if item.product_weight_gram > 0 { item.product_weight_gram } else { 500 },
                "quantity": item.quantity,
                "length": 10,
                "width": 10,
                "height": 10
            })
        })
        .collect();

    let contact_name = payload.destination_contact_name.as_ref().unwrap_or(&customer.name);
    let contact_phone = payload
        .destination_contact_phone
        .as_deref()
        .or(customer.phone.as_deref())
        .unwrap_or("081234567890");
    let mut body = json!({
        "destination_contact_name": contact_name,
        "destination_contact_phone": contact_phone,
        "destination_address": payload.shipping_address,
        "destination_note": payload.notes,
        "courier_company": payload.courier_company,
        "courier_type": payload.courier_type,
        "delivery_type": "now",
        "reference_id": order_id.to_string(),
        "order_note": payload.notes,
        "items": items,
    });
    if let (Some(lat), Some(lng)) = (payload.destination_lat, payload.destination_lng) {
        body["destination_coordinate"] = json!({ "latitude": lat, "longitude": lng });
    }
    if let Some(area_id) = &payload.destination_area_id {
        body["destination_area_id"] = json!(area_id);
    }
    if let Some(code) = payload.destination_postal_code.as_deref().and_then(|p| p.parse::<i64>().ok()) {
        body["destination_postal_code"] = json!(code);
    }
    if payment_method == "cod" {
        body["is_cod"] = json!(true);
    }

    integrasi.create_biteship_order(body).await.map_err(|e| e.message)
}

async fn save_shipment(
    conn: &mut PgConnection,
    order_id: Uuid,
    payload: &CreateOrderPayload,
    data: &serde_json::Value,
) -> Result<(), sqlx::Error> {
    let text = |pointer: &str| data.pointer(pointer).and_then(|v| v.as_str()).map(str::to_string);
    sqlx::query(
        r#"UPDATE orders SET
            biteship_order_id = $1,
            biteship_tracking_id = $2,
            biteship_draft_order_id = $3,
            tracking_number = COALESCE($4, tracking_number)
           WHERE id = $5"#,
    )
    .bind(text("/id"))
    .bind(text("/courier/tracking_id"))
    .bind(&payload.biteship_draft_order_id)
    .bind(text("/courier/waybill_id"))
    .bind(order_id)
    .execute(conn)
    .await?;
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn item(product: u128, quantity: i32, stock: i32) -> CartItem {
        CartItem {
            id: Uuid::from_u128(1000 + product + quantity as u128),
            customer_id: Uuid::nil(),
            product_id: Uuid::from_u128(product),
            quantity,
            variant_label: None,
            created_at: Utc::now(),
            product_name: "Gamis".into(),
            product_price: 10_000.0,
            product_regular_price: 10_000.0,
            product_thumbnail: None,
            product_slug: "gamis".into(),
            product_weight_gram: 500,
            product_stock: stock,
            product_available: true,
            flash_sale_item_id: None,
        }
    }

    #[test]
    fn cart_within_stock_has_no_problem() {
        assert_eq!(cart_problem(&[item(1, 2, 2), item(2, 1, 5)]), None);
    }

    #[test]
    fn cart_problem_counts_variants_together() {
        // 2 + 2 varian dari produk yang sama, stok cuma 3
        let problem = cart_problem(&[item(1, 2, 3), item(1, 2, 3)]).unwrap();
        assert!(problem.contains("tersisa 3"), "{problem}");
    }

    #[test]
    fn cart_problem_for_empty_sold_out_and_deleted() {
        assert!(cart_problem(&[]).unwrap().contains("kosong"));
        assert!(cart_problem(&[item(1, 1, 0)]).unwrap().contains("habis"));
        let mut gone = item(1, 1, 9);
        gone.product_available = false;
        assert!(cart_problem(&[gone]).unwrap().contains("tidak dijual"));
    }

    #[test]
    fn customer_can_cancel_only_before_payment_and_processing() {
        assert!(can_cancel("pending", "unpaid"));
        assert!(can_cancel("confirmed", "failed"));
        assert!(!can_cancel("pending", "paid"));
        assert!(!can_cancel("processing", "unpaid"));
        assert!(!can_cancel("shipped", "unpaid"));
        assert!(!can_cancel("cancelled", "unpaid"));
    }

    #[test]
    fn rupiah_groups_thousands() {
        assert_eq!(rupiah(0.0), "Rp 0");
        assert_eq!(rupiah(950.0), "Rp 950");
        assert_eq!(rupiah(1_250_000.4), "Rp 1.250.000");
    }
}
