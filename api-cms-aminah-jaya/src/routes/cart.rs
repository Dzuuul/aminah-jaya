use axum::{Json, response::{IntoResponse, Response}, http::{StatusCode, HeaderMap}, extract::{State, Path}};
use crate::models::{ApiResponse, CartItem, AddToCartPayload, UpdateCartItemPayload};
use crate::auth::verify_jwt;
use crate::routes::flash_sales::FLASH_SALE_JOIN;
use crate::state::AppState;
use uuid::Uuid;

async fn get_customer_id(headers: &HeaderMap) -> Result<Uuid, (StatusCode, Json<ApiResponse<()>>)> {
    let auth_header = match headers.get("Authorization").and_then(|h| h.to_str().ok()) {
        Some(h) if h.starts_with("Bearer ") => &h[7..],
        _ => return Err((StatusCode::UNAUTHORIZED, Json(ApiResponse::error("Missing or invalid token", None)))),
    };

    let claims = match verify_jwt(auth_header) {
        Ok(c) => c,
        Err(_) => return Err((StatusCode::UNAUTHORIZED, Json(ApiResponse::error("Invalid token", None)))),
    };

    match Uuid::parse_str(&claims.sub) {
        Ok(id) => Ok(id),
        Err(_) => Err((StatusCode::BAD_REQUEST, Json(ApiResponse::error("Invalid user ID in token", None)))),
    }
}

/// A customer's cart as it would be charged now; `$1` is the customer id. Checkout uses the same
/// query. The flash-sale price applies only when the remaining quota covers everything the cart
/// holds of that product, across variants.
pub fn cart_query() -> String {
    format!(
        r#"
        SELECT x.*,
               CASE WHEN x.flash_sale_item_id IS NULL THEN x.product_regular_price
                    ELSE x.flash_price END AS product_price
        FROM (
            SELECT
                ci.id, ci.customer_id, ci.product_id, ci.quantity, ci.variant_label, ci.created_at,
                p.name AS product_name, p.slug AS product_slug,
                p.weight_gram AS product_weight_gram,
                p.stock AS product_stock,
                p.status != 'inactive' AS product_available,
                p.price::FLOAT8 AS product_regular_price,
                flash.sale_price AS flash_price,
                CASE WHEN SUM(ci.quantity) OVER (PARTITION BY ci.product_id) <= flash.remaining
                     THEN flash.id END AS flash_sale_item_id,
                (SELECT url FROM product_images WHERE product_id = p.id ORDER BY sort_order ASC LIMIT 1) AS product_thumbnail
            FROM cart_items ci
            JOIN products p ON p.id = ci.product_id
            {FLASH_SALE_JOIN}
            WHERE ci.customer_id = $1
        ) x
        ORDER BY x.created_at DESC
        "#
    )
}

pub async fn get_cart(
    State(state): State<AppState>,
    headers: HeaderMap
) -> impl IntoResponse {
    let customer_id = match get_customer_id(&headers).await {
        Ok(id) => id,
        Err(e) => return e.into_response(),
    };

    let sql = cart_query();
    match sqlx::query_as::<_, CartItem>(&sql).bind(customer_id).fetch_all(&state.pool).await {
        Ok(items) => Json(ApiResponse::success(items)).into_response(),
        Err(e) => {
            tracing::error!("Failed to load cart: {e}");
            (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error("Gagal memuat keranjang", None))).into_response()
        }
    }
}

/// Why a cart line cannot hold `quantity` of a product, or `None` if it can. `item_id` is the line
/// being changed; the customer's other lines of the same product (other variants) share its stock.
/// Checkout checks again under a lock, this only tells the customer earlier.
async fn stock_problem(
    pool: &sqlx::PgPool,
    customer_id: Uuid,
    product_id: Uuid,
    item_id: Option<Uuid>,
    quantity: i32,
) -> Result<Option<String>, sqlx::Error> {
    let row: Option<(i32, i64)> = sqlx::query_as(
        r#"SELECT p.stock,
                  COALESCE((SELECT SUM(ci.quantity) FROM cart_items ci
                            WHERE ci.customer_id = $2 AND ci.product_id = p.id
                              AND ($3::UUID IS NULL OR ci.id != $3)), 0)::BIGINT
           FROM products p
           WHERE p.id = $1 AND p.status != 'inactive'"#,
    )
    .bind(product_id)
    .bind(customer_id)
    .bind(item_id)
    .fetch_optional(pool)
    .await?;

    Ok(match row {
        None => Some("Produk ini sudah tidak dijual.".into()),
        Some((stock, _)) if stock <= 0 => Some("Stok produk ini habis.".into()),
        Some((stock, others)) if others + i64::from(quantity) > i64::from(stock) => {
            Some(if others > 0 {
                format!("Stok tersisa {stock}, dan {others} sudah ada di baris lain keranjang Anda.")
            } else {
                format!("Stok tersisa {stock}.")
            })
        }
        _ => None,
    })
}

fn bad_request(message: &str) -> Response {
    (StatusCode::BAD_REQUEST, Json(ApiResponse::error(message, None))).into_response()
}

fn server_error(e: sqlx::Error) -> Response {
    tracing::error!("Cart query failed: {e}");
    (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error("Gagal memperbarui keranjang", None))).into_response()
}

pub async fn add_to_cart(
    State(state): State<AppState>,
    headers: HeaderMap,
    Json(payload): Json<AddToCartPayload>
) -> impl IntoResponse {
    let customer_id = match get_customer_id(&headers).await {
        Ok(id) => id,
        Err(e) => return e.into_response(),
    };
    if payload.quantity < 1 {
        return bad_request("Jumlah minimal 1.");
    }

    let pool = &state.pool;
    let variant_label = payload.variant_label.clone().filter(|v| !v.trim().is_empty());

    // Check if item already exists (same product AND same variant selection)
    let existing: Option<(Uuid, i32)> = match sqlx::query_as(
        "SELECT id, quantity FROM cart_items WHERE customer_id = $1 AND product_id = $2 AND variant_label IS NOT DISTINCT FROM $3"
    )
    .bind(customer_id)
    .bind(payload.product_id)
    .bind(&variant_label)
    .fetch_optional(pool)
    .await {
        Ok(row) => row,
        Err(e) => return server_error(e),
    };

    let new_qty = existing.map_or(0, |(_, qty)| qty).saturating_add(payload.quantity);
    match stock_problem(pool, customer_id, payload.product_id, existing.map(|(id, _)| id), new_qty).await {
        Ok(None) => {}
        Ok(Some(problem)) => return bad_request(&problem),
        Err(e) => return server_error(e),
    }

    if let Some((id, _)) = existing {
        return match sqlx::query("UPDATE cart_items SET quantity = $1 WHERE id = $2")
            .bind(new_qty)
            .bind(id)
            .execute(pool)
            .await
        {
            Ok(_) => (StatusCode::OK, Json(ApiResponse::success(serde_json::json!({ "id": id, "quantity": new_qty })))).into_response(),
            Err(e) => server_error(e),
        };
    }

    // Insert new item
    let result = sqlx::query_scalar::<_, Uuid>(
        "INSERT INTO cart_items (customer_id, product_id, quantity, variant_label) VALUES ($1, $2, $3, $4) RETURNING id"
    )
    .bind(customer_id)
    .bind(payload.product_id)
    .bind(payload.quantity)
    .bind(&variant_label)
    .fetch_one(pool)
    .await;

    match result {
        Ok(id) => (StatusCode::CREATED, Json(ApiResponse::success(serde_json::json!({ "id": id })))).into_response(),
        Err(e) => server_error(e),
    }
}

pub async fn update_cart_item(
    State(state): State<AppState>,
    headers: HeaderMap,
    Path(id): Path<Uuid>,
    Json(payload): Json<UpdateCartItemPayload>
) -> impl IntoResponse {
    let customer_id = match get_customer_id(&headers).await {
        Ok(id) => id,
        Err(e) => return e.into_response(),
    };
    if payload.quantity < 1 {
        return bad_request("Jumlah minimal 1.");
    }

    let pool = &state.pool;
    let item: Option<(Uuid, i32)> = match sqlx::query_as(
        "SELECT product_id, quantity FROM cart_items WHERE id = $1 AND customer_id = $2"
    )
    .bind(id)
    .bind(customer_id)
    .fetch_optional(pool)
    .await {
        Ok(row) => row,
        Err(e) => return server_error(e),
    };
    let Some((product_id, current)) = item else {
        return (StatusCode::NOT_FOUND, Json(ApiResponse::error("Cart item not found", None))).into_response();
    };

    // Lowering the quantity is always fine, also when the stock has dropped below it.
    if payload.quantity > current {
        match stock_problem(pool, customer_id, product_id, Some(id), payload.quantity).await {
            Ok(None) => {}
            Ok(Some(problem)) => return bad_request(&problem),
            Err(e) => return server_error(e),
        }
    }

    match sqlx::query("UPDATE cart_items SET quantity = $1 WHERE id = $2 AND customer_id = $3")
        .bind(payload.quantity)
        .bind(id)
        .bind(customer_id)
        .execute(pool)
        .await
    {
        Ok(_) => (StatusCode::OK, Json(ApiResponse::success(serde_json::json!({})))).into_response(),
        Err(e) => server_error(e),
    }
}

pub async fn remove_from_cart(
    State(state): State<AppState>,
    headers: HeaderMap,
    Path(id): Path<Uuid>
) -> impl IntoResponse {
    let customer_id = match get_customer_id(&headers).await {
        Ok(id) => id,
        Err(e) => return e.into_response(),
    };

    let pool = &state.pool;
    let result = sqlx::query("DELETE FROM cart_items WHERE id = $1 AND customer_id = $2")
        .bind(id)
        .bind(customer_id)
        .execute(pool)
        .await;

    match result {
        Ok(r) if r.rows_affected() > 0 => (StatusCode::OK, Json(ApiResponse::success(serde_json::json!({})))).into_response(),
        _ => (StatusCode::NOT_FOUND, Json(ApiResponse::error("Cart item not found", None))).into_response(),
    }
}

pub async fn clear_cart(
    State(state): State<AppState>,
    headers: HeaderMap
) -> impl IntoResponse {
    let customer_id = match get_customer_id(&headers).await {
        Ok(id) => id,
        Err(e) => return e.into_response(),
    };

    let pool = &state.pool;
    let _ = sqlx::query("DELETE FROM cart_items WHERE customer_id = $1")
        .bind(customer_id)
        .execute(pool)
        .await;

    (StatusCode::OK, Json(ApiResponse::success(serde_json::json!({})))).into_response()
}
