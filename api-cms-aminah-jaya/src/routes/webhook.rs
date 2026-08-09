use axum::{
    extract::State,
    http::{HeaderMap, StatusCode},
    response::IntoResponse,
    Json,
};
use rust_decimal::Decimal;
use serde::Deserialize;
use std::env;
use std::str::FromStr;

use crate::{models::ApiResponse, state::AppState};

#[derive(Debug, Deserialize)]
pub struct DuitkuWebhookPayload {
    pub order_number: String,
    pub amount: String,
}

/// Bandingkan dua byte slice dalam waktu konstan — dipakai untuk membandingkan secret webhook
/// supaya tidak bocor lewat timing attack.
fn constant_time_eq(a: &[u8], b: &[u8]) -> bool {
    if a.len() != b.len() {
        return false;
    }
    let mut diff: u8 = 0;
    for (x, y) in a.iter().zip(b.iter()) {
        diff |= x ^ y;
    }
    diff == 0
}

pub async fn handle_duitku_webhook(
    State(state): State<AppState>,
    headers: HeaderMap,
    Json(payload): Json<DuitkuWebhookPayload>,
) -> impl IntoResponse {
    let expected_secret = env::var("WEBHOOK_SECRET").unwrap_or_default();

    // Fail closed: kalau secret belum dikonfigurasi, tolak semua request alih-alih
    // diam-diam membuka webhook ini tanpa otentikasi sama sekali.
    if expected_secret.is_empty() {
        tracing::error!("WEBHOOK_SECRET belum dikonfigurasi — menolak semua webhook Duitku");
        return (
            StatusCode::INTERNAL_SERVER_ERROR,
            Json(ApiResponse::error("Webhook belum dikonfigurasi", None)),
        )
            .into_response();
    }

    let auth_header = match headers.get("Authorization").and_then(|h| h.to_str().ok()) {
        Some(h) if h.starts_with("Bearer ") => &h[7..],
        _ => {
            tracing::warn!("Webhook request rejected: Missing or invalid Authorization header");
            return (StatusCode::UNAUTHORIZED, Json(ApiResponse::error("Unauthorized", None)))
                .into_response();
        }
    };

    if !constant_time_eq(auth_header.as_bytes(), expected_secret.as_bytes()) {
        tracing::warn!("Webhook request rejected: Invalid secret");
        return (StatusCode::UNAUTHORIZED, Json(ApiResponse::error("Unauthorized", None)))
            .into_response();
    }

    let pool = &state.pool;

    // Ambil dulu order asli — jangan percaya nominal dari payload begitu saja sebelum
    // dicocokkan dengan grand_total yang tersimpan di database. Ini mencegah order
    // ditandai lunas dengan nominal yang tidak sesuai (mis. dibayar jauh di bawah harga).
    let order: Option<(Decimal, String)> = sqlx::query_as(
        "SELECT grand_total, payment_status::TEXT FROM orders WHERE order_number = $1",
    )
    .bind(&payload.order_number)
    .fetch_optional(pool)
    .await
    .unwrap_or(None);

    let (grand_total, payment_status) = match order {
        Some(o) => o,
        None => {
            tracing::warn!(order_number = %payload.order_number, "Webhook Duitku: order tidak ditemukan");
            return (StatusCode::NOT_FOUND, Json(ApiResponse::error("Order not found", None)))
                .into_response();
        }
    };

    if payment_status != "unpaid" {
        // Bukan error — bisa jadi callback duplikat dari Duitku (retry) untuk order yang
        // sudah diproses sebelumnya. Idempotent: jangan diproses ulang, cukup ack sukses.
        tracing::info!(
            order_number = %payload.order_number,
            payment_status = %payment_status,
            "Webhook Duitku: order sudah bukan 'unpaid', diabaikan (idempotent)"
        );
        return (
            StatusCode::OK,
            Json(ApiResponse::success(serde_json::json!({ "message": "Already processed" }))),
        )
            .into_response();
    }

    let paid_amount = match Decimal::from_str(payload.amount.trim()) {
        Ok(v) => v,
        Err(_) => {
            tracing::error!(order_number = %payload.order_number, amount = %payload.amount, "Webhook Duitku: nominal tidak bisa di-parse");
            return (StatusCode::BAD_REQUEST, Json(ApiResponse::error("Invalid amount", None)))
                .into_response();
        }
    };

    if paid_amount != grand_total {
        tracing::error!(
            order_number = %payload.order_number,
            paid_amount = %paid_amount,
            expected = %grand_total,
            "Webhook Duitku: nominal TIDAK COCOK dengan order — order TIDAK ditandai lunas, perlu ditinjau manual"
        );
        return (StatusCode::BAD_REQUEST, Json(ApiResponse::error("Amount mismatch", None)))
            .into_response();
    }

    // Guard payment_status = 'unpaid' di WHERE clause juga sebagai proteksi race condition
    // kalau dua callback datang nyaris bersamaan.
    let result = sqlx::query(
        "UPDATE orders SET payment_status = 'paid', status = 'processing'::order_status WHERE order_number = $1 AND payment_status = 'unpaid'"
    )
    .bind(&payload.order_number)
    .execute(pool)
    .await;

    match result {
        Ok(res) => {
            if res.rows_affected() > 0 {
                tracing::info!(order_number = %payload.order_number, "Order status updated via webhook");
                (StatusCode::OK, Json(ApiResponse::success(serde_json::json!({ "message": "OK" }))))
                    .into_response()
            } else {
                // Race: order sudah diproses oleh request lain di antara SELECT dan UPDATE
                // di atas — idempotent no-op, bukan error.
                tracing::info!(order_number = %payload.order_number, "Webhook Duitku: order sudah diproses request lain, diabaikan");
                (
                    StatusCode::OK,
                    Json(ApiResponse::success(serde_json::json!({ "message": "Already processed" }))),
                )
                    .into_response()
            }
        }
        Err(e) => {
            tracing::error!(error = %e, order_number = %payload.order_number, "Failed to update order status via webhook");
            (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error("Internal Server Error", None)))
                .into_response()
        }
    }
}
