use axum::{Extension, Json, response::IntoResponse, http::{StatusCode, HeaderMap}, extract::State};
use crate::models::{LoginResponse, UserProfile, ApiResponse};
use crate::auth::{
    create_jwt, hash_password, is_bcrypt_hash, verify_jwt, verify_password, AdminUser,
    MIN_PASSWORD_LEN,
};
use crate::state::AppState;
use serde::Deserialize;
use uuid::Uuid;

#[derive(Deserialize)]
pub struct LoginPayload {
    pub email: String,
    pub password: String,
}

pub async fn login(
    State(state): State<AppState>,
    Json(payload): Json<LoginPayload>
) -> impl IntoResponse {
    let pool = &state.pool;

    let user_data: Option<(String, String, String, String)> = match sqlx::query_as(
        "SELECT id::TEXT, email, name, password_hash FROM users WHERE email = $1 AND is_active LIMIT 1"
    )
    .bind(&payload.email)
    .fetch_optional(pool)
    .await
    {
        Ok(user) => user,
        Err(e) => {
            tracing::error!("❌ Database error during login: {:?}", e);
            return (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error("Internal server error", None))).into_response();
        }
    };

    let Some((id, email, name, stored)) = user_data else {
        return (StatusCode::UNAUTHORIZED, Json(ApiResponse::error("Invalid credentials", None))).into_response();
    };
    if !verify_password(&payload.password, &stored) {
        return (StatusCode::UNAUTHORIZED, Json(ApiResponse::error("Invalid credentials", None))).into_response();
    }

    // A password still stored as plain text is hashed now that we have it.
    if !is_bcrypt_hash(&stored) {
        let upgraded = match hash_password(&payload.password) {
            Ok(hash) => sqlx::query("UPDATE users SET password_hash = $1, updated_at = NOW() WHERE id::TEXT = $2")
                .bind(hash)
                .bind(&id)
                .execute(pool)
                .await
                .map(|_| ())
                .map_err(|e| e.to_string()),
            Err(e) => Err(e.to_string()),
        };
        if let Err(e) = upgraded {
            tracing::error!("❌ Failed to hash legacy admin password: {}", e);
        }
    }

    match create_jwt(&id) {
        Ok(token) => {
            let response = LoginResponse {
                token,
                user: UserProfile { id, email, name },
            };
            (StatusCode::OK, Json(ApiResponse::success(response))).into_response()
        }
        Err(_) => (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error("Failed to create token", None))).into_response(),
    }
}

#[derive(Deserialize)]
pub struct ChangePasswordPayload {
    pub current_password: String,
    pub new_password: String,
}

pub async fn change_password(
    State(state): State<AppState>,
    Extension(admin): Extension<AdminUser>,
    Json(payload): Json<ChangePasswordPayload>,
) -> impl IntoResponse {
    let pool = &state.pool;

    if payload.new_password.chars().count() < MIN_PASSWORD_LEN {
        let message = format!("Password baru minimal {MIN_PASSWORD_LEN} karakter");
        return (StatusCode::BAD_REQUEST, Json(ApiResponse::error(&message, None))).into_response();
    }

    let stored: String = match sqlx::query_scalar("SELECT password_hash FROM users WHERE id = $1")
        .bind(admin.id)
        .fetch_one(pool)
        .await
    {
        Ok(hash) => hash,
        Err(e) => {
            tracing::error!("❌ Database error reading admin password: {:?}", e);
            return (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error("Internal server error", None))).into_response();
        }
    };
    // 400, not 401: the CMS logs the admin out on any 401.
    if !verify_password(&payload.current_password, &stored) {
        return (StatusCode::BAD_REQUEST, Json(ApiResponse::error("Password saat ini salah", None))).into_response();
    }

    let hash = match hash_password(&payload.new_password) {
        Ok(hash) => hash,
        Err(e) => {
            tracing::error!("❌ Failed to hash password: {:?}", e);
            return (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error("Internal server error", None))).into_response();
        }
    };
    match sqlx::query("UPDATE users SET password_hash = $1, updated_at = NOW() WHERE id = $2")
        .bind(hash)
        .bind(admin.id)
        .execute(pool)
        .await
    {
        Ok(_) => (StatusCode::OK, Json(ApiResponse::success(serde_json::json!({})))).into_response(),
        Err(e) => {
            tracing::error!("❌ Database error updating admin password: {:?}", e);
            (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error("Internal server error", None))).into_response()
        }
    }
}

pub async fn get_me(
    State(state): State<AppState>,
    headers: HeaderMap
) -> impl IntoResponse {
    tracing::info!("🔍 GET /api/auth/me called");
    
    // 1. Extract token from Authorization header
    let auth_header = match headers.get("Authorization").and_then(|h| h.to_str().ok()) {
        Some(h) if h.starts_with("Bearer ") => &h[7..],
        _ => return (StatusCode::UNAUTHORIZED, Json(ApiResponse::error("Missing or invalid token", None))).into_response(),
    };

    // 2. Verify JWT
    let claims = match verify_jwt(auth_header) {
        Ok(c) => c,
        Err(_) => return (StatusCode::UNAUTHORIZED, Json(ApiResponse::error("Invalid token", None))).into_response(),
    };

    // 3. Query user from database using claims.sub (ID)
    let user_id = match Uuid::parse_str(&claims.sub) {
        Ok(id) => id,
        Err(_) => return (StatusCode::BAD_REQUEST, Json(ApiResponse::error("Invalid user ID in token", None))).into_response(),
    };

    let pool = &state.pool;
    let user_result: Result<(String, String, String), sqlx::Error> = sqlx::query_as(
        "SELECT id::TEXT, email, name FROM users WHERE id = $1 LIMIT 1"
    )
    .bind(user_id)
    .fetch_one(pool)
    .await;

    match user_result {
        Ok((id, email, name)) => Json(ApiResponse::success(UserProfile { id, email, name })).into_response(),
        Err(_) => (StatusCode::NOT_FOUND, Json(ApiResponse::error("User not found", None))).into_response(),
    }
}
