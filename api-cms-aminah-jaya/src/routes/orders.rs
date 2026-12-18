use axum::{
    extract::{Path, State, Query},
    http::StatusCode,
    response::{IntoResponse, Response},
    Json,
};
use uuid::Uuid;
use crate::models::{Order, AdminOrderItem, UpdateOrderStatusPayload, ApiResponse, PaginationQuery, PaginationMeta};
use crate::state::AppState;
use crate::stock::{self, ReserveError};

/// GET /api/orders
pub async fn list_orders(
    State(state): State<AppState>,
    Query(pagination): Query<PaginationQuery>,
) -> impl IntoResponse {
    let pool = &state.pool;
    let limit = pagination.limit();
    let offset = pagination.offset();

    let total_items: i64 = sqlx::query_scalar("SELECT COUNT(*) FROM orders")
        .fetch_one(pool)
        .await
        .unwrap_or(0);

    let orders: Vec<Order> = sqlx::query_as(
        r#"
        SELECT
            o.id,
            o.order_number,
            COALESCE(c.display_name, c.wa_name, c.wa_phone) AS customer_name,
            COALESCE(
                (SELECT oi.product_name FROM order_items oi WHERE oi.order_id = o.id LIMIT 1),
                'Multiple Items'
            ) AS product_name,
            o.grand_total,
            o.status::TEXT,
            o.payment_status::TEXT,
            o.ordered_at
        FROM orders o
        JOIN contacts c ON c.id = o.contact_id
        ORDER BY o.ordered_at DESC
        LIMIT $1 OFFSET $2
        "#
    )
    .bind(limit)
    .bind(offset)
    .fetch_all(pool)
    .await
    .unwrap_or_default();

    let meta = PaginationMeta {
        current_page: pagination.page.unwrap_or(1),
        total_pages: (total_items as f64 / limit as f64).ceil() as i64,
        total_items,
        items_per_page: limit,
    };

    Json(ApiResponse::paginated(orders, meta))
}

/// GET /api/orders/:id
pub async fn get_order(
    State(state): State<AppState>,
    Path(id): Path<Uuid>,
) -> impl IntoResponse {
    let pool = &state.pool;
    let order: Option<Order> = sqlx::query_as(
        r#"
        SELECT
            o.id,
            o.order_number,
            COALESCE(c.display_name, c.wa_name, c.wa_phone) AS customer_name,
            COALESCE(
                (SELECT oi.product_name FROM order_items oi WHERE oi.order_id = o.id LIMIT 1),
                'Multiple Items'
            ) AS product_name,
            o.grand_total,
            o.status::TEXT,
            o.payment_status::TEXT,
            o.ordered_at
        FROM orders o
        JOIN contacts c ON c.id = o.contact_id
        WHERE o.id = $1
        "#
    )
    .bind(id)
    .fetch_optional(pool)
    .await
    .unwrap_or(None);

    match order {
        Some(mut o) => {
            let items: Vec<AdminOrderItem> = sqlx::query_as(
                r#"SELECT
                    id, product_id, product_name, variant_label, quantity,
                    unit_price::FLOAT8 AS unit_price, subtotal::FLOAT8 AS subtotal
                   FROM order_items
                   WHERE order_id = $1
                   ORDER BY created_at ASC"#
            )
            .bind(id)
            .fetch_all(pool)
            .await
            .unwrap_or_default();

            o.items = items;
            o.shipping = sqlx::query_as(
                r#"SELECT shipping_address AS address, shipping_city AS city, shipping_province AS province,
                          shipping_postal_code AS postal_code, courier, courier_service, tracking_number,
                          shipping_cost::FLOAT8 AS cost, notes, payment_method::TEXT AS payment_method
                   FROM orders WHERE id = $1"#,
            )
            .bind(id)
            .fetch_optional(pool)
            .await
            .unwrap_or_else(|e| {
                tracing::error!("Failed to load order shipping: {e}");
                None
            });
            (StatusCode::OK, Json(ApiResponse::success(serde_json::to_value(o).unwrap()))).into_response()
        },
        None => (StatusCode::NOT_FOUND, Json(ApiResponse::error("Order not found", None))).into_response(),
    }
}

/// PATCH /api/orders/:id/status
///
/// Also keeps what follows from the status in step: the time each step was reached (shown to the
/// customer), and the stock, which goes back when an order is cancelled and is taken again when a
/// cancelled order is reopened.
pub async fn update_order_status(
    State(state): State<AppState>,
    Path(id): Path<Uuid>,
    Json(payload): Json<UpdateOrderStatusPayload>,
) -> Response {
    let status = payload.status.to_lowercase();
    let valid_statuses = ["pending", "confirmed", "processing", "shipped", "delivered", "cancelled", "refunded"];
    if !valid_statuses.contains(&status.as_str()) {
        // "paid" is a payment status, set through PATCH /api/orders/:id/mark-paid.
        return (
            StatusCode::BAD_REQUEST,
            Json(ApiResponse::error("Status pesanan tidak valid. Untuk pembayaran, gunakan Tandai Dibayar.", None)),
        )
            .into_response();
    }

    let clean = |v: Option<String>| v.map(|s| s.trim().to_string()).filter(|s| !s.is_empty());
    let tracking_number = clean(payload.tracking_number);
    let courier = clean(payload.courier);
    if [&tracking_number, &courier].iter().any(|v| v.as_ref().is_some_and(|s| s.chars().count() > 100)) {
        return (
            StatusCode::BAD_REQUEST,
            Json(ApiResponse::error("Nomor resi dan nama kurir maksimal 100 karakter.", None)),
        )
            .into_response();
    }

    match apply_status(&state.pool, id, &status, tracking_number, courier).await {
        Ok(response) => response,
        Err(e) => (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error(&e.to_string(), None))).into_response(),
    }
}

async fn apply_status(
    pool: &sqlx::PgPool,
    id: Uuid,
    status: &str,
    tracking_number: Option<String>,
    courier: Option<String>,
) -> Result<Response, sqlx::Error> {
    let mut tx = pool.begin().await?;

    let was_cancelled: Option<bool> = sqlx::query_scalar(
        "SELECT status = 'cancelled' OR cancelled_at IS NOT NULL FROM orders WHERE id = $1 FOR UPDATE",
    )
    .bind(id)
    .fetch_optional(&mut *tx)
    .await?;
    let Some(was_cancelled) = was_cancelled else {
        return Ok((StatusCode::NOT_FOUND, Json(ApiResponse::error("Order not found", None))).into_response());
    };

    sqlx::query(
        r#"UPDATE orders SET
            status = $2::order_status,
            confirmed_at = CASE WHEN $2 = 'confirmed' THEN COALESCE(confirmed_at, NOW()) ELSE confirmed_at END,
            shipped_at   = CASE WHEN $2 = 'shipped'   THEN COALESCE(shipped_at, NOW())   ELSE shipped_at END,
            delivered_at = CASE WHEN $2 = 'delivered' THEN COALESCE(delivered_at, NOW()) ELSE delivered_at END,
            cancelled_at = CASE WHEN $2 = 'cancelled' THEN COALESCE(cancelled_at, NOW())
                                WHEN $2 = 'refunded'  THEN cancelled_at
                                ELSE NULL END,
            tracking_number = COALESCE($3, tracking_number),
            courier = COALESCE($4, courier),
            updated_at = NOW()
           WHERE id = $1"#,
    )
    .bind(id)
    .bind(status)
    .bind(tracking_number)
    .bind(courier)
    .execute(&mut *tx)
    .await?;

    if status == "cancelled" {
        stock::release(&mut tx, id).await?;
    } else if was_cancelled && status != "refunded" {
        match stock::reserve(&mut tx, id).await {
            Ok(()) => {}
            Err(ReserveError::Db(e)) => return Err(e),
            Err(e) => {
                let message = format!("Pesanan tidak bisa diaktifkan lagi. {}", e.message());
                return Ok((StatusCode::CONFLICT, Json(ApiResponse::error(&message, None))).into_response());
            }
        }
    }

    tx.commit().await?;
    Ok((StatusCode::OK, Json(ApiResponse::success(serde_json::json!({})))).into_response())
}

/// PATCH /api/orders/:id/mark-paid
///
/// Manual payment confirmation (bank transfer, COD, or a Duitku callback that never arrived). Does
/// what the Duitku webhook does on a successful payment: `payment_status` becomes `paid` and an
/// order still waiting (`pending`/`confirmed`) moves on to `processing`. A later Duitku callback for
/// the same order is then ignored, because the webhook only acts on `unpaid` orders.
pub async fn mark_order_paid(
    State(state): State<AppState>,
    Path(id): Path<Uuid>,
) -> impl IntoResponse {
    let pool = &state.pool;
    let current: Option<(String, String)> =
        match sqlx::query_as("SELECT status::TEXT, payment_status::TEXT FROM orders WHERE id = $1")
            .bind(id)
            .fetch_optional(pool)
            .await
        {
            Ok(row) => row,
            Err(e) => {
                return (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error(&e.to_string(), None))).into_response()
            }
        };

    let Some((status, payment_status)) = current else {
        return (StatusCode::NOT_FOUND, Json(ApiResponse::error("Order not found", None))).into_response();
    };
    if payment_status == "paid" {
        return (StatusCode::BAD_REQUEST, Json(ApiResponse::error("Pesanan ini sudah lunas.", None))).into_response();
    }
    if payment_status == "refunded" || status == "cancelled" || status == "refunded" {
        return (
            StatusCode::BAD_REQUEST,
            Json(ApiResponse::error("Pesanan yang dibatalkan atau dikembalikan tidak bisa ditandai lunas.", None)),
        )
            .into_response();
    }

    // The WHERE repeats the checks above, so a webhook or another admin acting in between wins.
    let result = sqlx::query(
        r#"
        UPDATE orders
        SET payment_status = 'paid',
            status = CASE WHEN status IN ('pending', 'confirmed') THEN 'processing'::order_status ELSE status END,
            updated_at = NOW()
        WHERE id = $1
          AND payment_status NOT IN ('paid', 'refunded')
          AND status NOT IN ('cancelled', 'refunded')
        "#,
    )
    .bind(id)
    .execute(pool)
    .await;

    match result {
        Ok(r) if r.rows_affected() > 0 => {
            tracing::info!(order_id = %id, "Order marked as paid by admin");
            (StatusCode::OK, Json(ApiResponse::success(serde_json::json!({})))).into_response()
        }
        Ok(_) => (
            StatusCode::CONFLICT,
            Json(ApiResponse::error("Status pesanan baru saja berubah. Muat ulang lalu coba lagi.", None)),
        )
            .into_response(),
        Err(e) => (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error(&e.to_string(), None))).into_response(),
    }
}
