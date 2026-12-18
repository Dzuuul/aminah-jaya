use std::sync::Arc;

use axum::{
    extract::State,
    http::{HeaderMap, StatusCode},
    response::{IntoResponse, Response},
    Json,
};
use serde::Deserialize;
use tracing::error;

use crate::{
    config::env::Config, models::response::ApiResponse, security::require_internal_caller,
    services::email_service,
};

#[derive(Debug, Deserialize)]
pub struct PasswordResetPayload {
    pub to: String,
    pub name: String,
    pub reset_url: String,
}

/// POST /api/emails/password-reset (internal, dipanggil api-cms)
pub async fn send_password_reset(
    State(config): State<Arc<Config>>,
    headers: HeaderMap,
    Json(payload): Json<PasswordResetPayload>,
) -> Response {
    if let Err(e) = require_internal_caller(&headers, &config) {
        return e.into_response();
    }
    match email_service::send_password_reset(
        &config.resend_api_key,
        &payload.to,
        &payload.name,
        &payload.reset_url,
    )
    .await
    {
        Ok(()) => Json(ApiResponse::success(serde_json::json!({}))).into_response(),
        Err(e) => {
            error!("Gagal mengirim email reset kata sandi: {}", e);
            (
                StatusCode::BAD_GATEWAY,
                Json(ApiResponse::error("Gagal mengirim email", None)),
            )
                .into_response()
        }
    }
}
