use axum::{
    http::{HeaderMap, StatusCode},
    Json,
};

use crate::{config::env::Config, models::response::ApiResponse};

/// Endpoint internal hanya boleh dipanggil server-ke-server oleh api-cms, bukan dari browser:
/// order Biteship sungguhan (berbayar) dan email ke customer. Header
/// `Authorization: Bearer {WEBHOOK_SECRET}` memakai secret yang sama dengan arah webhook Duitku.
pub fn require_internal_caller(
    headers: &HeaderMap,
    config: &Config,
) -> Result<(), (StatusCode, Json<ApiResponse<()>>)> {
    let authorized = headers
        .get("Authorization")
        .and_then(|h| h.to_str().ok())
        .and_then(|h| h.strip_prefix("Bearer "))
        .is_some_and(|provided| {
            !config.webhook_secret.is_empty()
                && constant_time_eq(provided.as_bytes(), config.webhook_secret.as_bytes())
        });
    if authorized {
        Ok(())
    } else {
        Err((
            StatusCode::UNAUTHORIZED,
            Json(ApiResponse::error("Unauthorized", None)),
        ))
    }
}

/// Bandingkan dua byte slice dalam waktu konstan (tidak short-circuit di ketidakcocokan byte
/// pertama) — dipakai untuk membandingkan signature/secret supaya tidak bocor lewat timing attack.
pub fn constant_time_eq(a: &[u8], b: &[u8]) -> bool {
    if a.len() != b.len() {
        return false;
    }
    let mut diff: u8 = 0;
    for (x, y) in a.iter().zip(b.iter()) {
        diff |= x ^ y;
    }
    diff == 0
}
