use axum::{Json, response::IntoResponse, http::{StatusCode, HeaderMap}, extract::State};
use crate::models::{ApiResponse, StorefrontCustomer, RegisterCustomerPayload, LoginCustomerPayload, LoginResponse, UserProfile, GoogleAuthPayload};
use crate::auth::{create_jwt, create_reset_token, verify_jwt, verify_reset_token, MIN_PASSWORD_LEN};
use crate::integrasi::IntegrasiClient;
use crate::state::AppState;
use uuid::Uuid;
use axum::response::Response;
use bcrypt::{hash, verify, DEFAULT_COST};
use std::collections::HashMap;
use std::sync::{LazyLock, Mutex};
use std::time::{Duration, Instant};

fn password_too_short() -> Response {
    let message = format!("Kata sandi minimal {MIN_PASSWORD_LEN} karakter");
    (StatusCode::BAD_REQUEST, Json(ApiResponse::error(&message, None))).into_response()
}

pub async fn register(
    State(state): State<AppState>,
    Json(payload): Json<RegisterCustomerPayload>
) -> impl IntoResponse {
    let pool = &state.pool;
    if payload.password.chars().count() < MIN_PASSWORD_LEN {
        return password_too_short();
    }

    let email = if payload.email.trim().is_empty() {
        if let Some(ref phone) = payload.phone {
            let clean_phone = phone.trim();
            if !clean_phone.is_empty() {
                // Check if phone number is already registered
                let phone_exists: bool = sqlx::query_scalar(
                    "SELECT EXISTS(SELECT 1 FROM storefront_customers WHERE phone = $1)"
                )
                .bind(clean_phone)
                .fetch_one(pool)
                .await
                .unwrap_or(false);

                if phone_exists {
                    return (StatusCode::CONFLICT, Json(ApiResponse::error("Nomor HP sudah terdaftar", None))).into_response();
                }

                format!("phone-{}@aminahjaya.com", clean_phone)
            } else {
                return (StatusCode::BAD_REQUEST, Json(ApiResponse::error("Email atau Nomor HP wajib diisi", None))).into_response();
            }
        } else {
            return (StatusCode::BAD_REQUEST, Json(ApiResponse::error("Email atau Nomor HP wajib diisi", None))).into_response();
        }
    } else {
        payload.email.trim().to_string()
    };

    let password_hash = match hash(payload.password, DEFAULT_COST) {
        Ok(h) => h,
        Err(_) => return (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error("Gagal memproses kata sandi", None))).into_response(),
    };

    let result = sqlx::query_as::<_, StorefrontCustomer>(
        r#"INSERT INTO storefront_customers (email, password_hash, name, phone)
           VALUES ($1, $2, $3, $4)
           RETURNING id, email, name, phone, created_at"#
    )
    .bind(&email)
    .bind(password_hash)
    .bind(&payload.name)
    .bind(&payload.phone)
    .fetch_one(pool)
    .await;

    match result {
        Ok(customer) => (StatusCode::CREATED, Json(ApiResponse::success(customer))).into_response(),
        Err(e) => {
            let err_msg = e.to_string();
            if err_msg.contains("unique constraint") {
                let friendly_msg = if err_msg.contains("email") {
                    "Email sudah terdaftar"
                } else if err_msg.contains("phone") {
                    "Nomor HP sudah terdaftar"
                } else {
                    "Email atau Nomor HP sudah terdaftar"
                };
                (StatusCode::CONFLICT, Json(ApiResponse::error(friendly_msg, None))).into_response()
            } else {
                (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error(&err_msg, None))).into_response()
            }
        }
    }
}

pub async fn login(
    State(state): State<AppState>,
    Json(payload): Json<LoginCustomerPayload>
) -> impl IntoResponse {
    let pool = &state.pool;

    let customer_data: Option<(Uuid, String, String, String)> = sqlx::query_as(
        "SELECT id, email, name, password_hash FROM storefront_customers WHERE email = $1 OR phone = $1 LIMIT 1"
    )
    .bind(&payload.identity)
    .fetch_optional(pool)
    .await
    .unwrap_or(None);

    if let Some((id, email, name, hash)) = customer_data {
        if verify(payload.password, &hash).unwrap_or(false) {
            match create_jwt(&id.to_string()) {
                Ok(token) => {
                    let response = LoginResponse {
                        token,
                        user: UserProfile { 
                            id: id.to_string(), 
                            email, 
                            name 
                        },
                    };
                    return (StatusCode::OK, Json(ApiResponse::success(response))).into_response();
                }
                Err(_) => return (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error("Failed to create token", None))).into_response(),
            }
        }
    }

    (StatusCode::UNAUTHORIZED, Json(ApiResponse::error("Invalid credentials", None))).into_response()
}

pub async fn get_me(
    State(state): State<AppState>,
    headers: HeaderMap
) -> impl IntoResponse {
    let auth_header = match headers.get("Authorization").and_then(|h| h.to_str().ok()) {
        Some(h) if h.starts_with("Bearer ") => &h[7..],
        _ => return (StatusCode::UNAUTHORIZED, Json(ApiResponse::error("Missing or invalid token", None))).into_response(),
    };

    let claims = match verify_jwt(auth_header) {
        Ok(c) => c,
        Err(_) => return (StatusCode::UNAUTHORIZED, Json(ApiResponse::error("Invalid token", None))).into_response(),
    };

    let customer_id = match Uuid::parse_str(&claims.sub) {
        Ok(id) => id,
        Err(_) => return (StatusCode::BAD_REQUEST, Json(ApiResponse::error("Invalid customer ID in token", None))).into_response(),
    };

    let pool = &state.pool;
    let customer: Option<StorefrontCustomer> = sqlx::query_as(
        "SELECT id, email, name, phone, created_at FROM storefront_customers WHERE id = $1 LIMIT 1"
    )
    .bind(customer_id)
    .fetch_optional(pool)
    .await
    .unwrap_or(None);

    match customer {
        Some(c) => Json(ApiResponse::success(c)).into_response(),
        None => (StatusCode::NOT_FOUND, Json(ApiResponse::error("Customer not found", None))).into_response(),
    }
}

pub async fn google_login(
    State(state): State<AppState>,
    Json(payload): Json<GoogleAuthPayload>
) -> impl IntoResponse {
    let pool = &state.pool;

    // 1. Verify token with Google
    let client = reqwest::Client::new();
    let res = client
        .get(format!("https://oauth2.googleapis.com/tokeninfo?id_token={}", payload.id_token))
        .send()
        .await;

    let google_user = match res {
        Ok(r) if r.status().is_success() => {
            match r.json::<serde_json::Value>().await {
                Ok(json) => json,
                Err(_) => return (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error("Failed to parse Google response", None))).into_response(),
            }
        },
        _ => return (StatusCode::UNAUTHORIZED, Json(ApiResponse::error("Invalid Google token", None))).into_response(),
    };

    let email = google_user["email"].as_str().unwrap_or("");
    let name = google_user["name"].as_str().unwrap_or("Google User");
    
    if email.is_empty() {
        return (StatusCode::BAD_REQUEST, Json(ApiResponse::error("Google token missing email", None))).into_response();
    }

    // 2. Find or Create customer
    let mut customer = sqlx::query_as::<_, StorefrontCustomer>(
        "SELECT id, email, name, phone, created_at FROM storefront_customers WHERE email = $1 LIMIT 1"
    )
    .bind(email)
    .fetch_optional(pool)
    .await
    .unwrap_or(None);

    if customer.is_none() {
        // Auto-register using UPSERT to avoid race conditions
        let result = sqlx::query_as::<_, StorefrontCustomer>(
            r#"INSERT INTO storefront_customers (email, password_hash, name, phone)
               VALUES ($1, $2, $3, $4)
               ON CONFLICT (email) DO UPDATE
                 SET name = COALESCE(storefront_customers.name, EXCLUDED.name)
               RETURNING id, email, name, phone, created_at"#
        )
        .bind(email)
        .bind("") // No password for OAuth users
        .bind(name)
        .bind("")
        .fetch_one(pool)
        .await;

        match result {
            Ok(c) => customer = Some(c),
            Err(e) => return (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error(&e.to_string(), None))).into_response(),
        }
    }

    let customer = customer.unwrap();

    // 3. Create JWT
    match create_jwt(&customer.id.to_string()) {
        Ok(token) => {
            let response = LoginResponse {
                token,
                user: UserProfile { 
                    id: customer.id.to_string(), 
                    email: customer.email, 
                    name: customer.name 
                },
            };
            (StatusCode::OK, Json(ApiResponse::success(response))).into_response()
        }
        Err(_) => (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error("Failed to create token", None))).into_response(),
    }
}

pub async fn update_profile(
    State(state): State<AppState>,
    headers: HeaderMap,
    Json(payload): Json<crate::models::UpdateCustomerProfilePayload>
) -> impl IntoResponse {
    let auth_header = match headers.get("Authorization").and_then(|h| h.to_str().ok()) {
        Some(h) if h.starts_with("Bearer ") => &h[7..],
        _ => return (StatusCode::UNAUTHORIZED, Json(ApiResponse::error("Missing or invalid token", None))).into_response(),
    };

    let claims = match verify_jwt(auth_header) {
        Ok(c) => c,
        Err(_) => return (StatusCode::UNAUTHORIZED, Json(ApiResponse::error("Invalid token", None))).into_response(),
    };

    let customer_id = match Uuid::parse_str(&claims.sub) {
        Ok(id) => id,
        Err(_) => return (StatusCode::BAD_REQUEST, Json(ApiResponse::error("Invalid customer ID in token", None))).into_response(),
    };

    let pool = &state.pool;

    // Check if email is already taken by another customer
    let email_taken: bool = sqlx::query_scalar(
        "SELECT EXISTS(SELECT 1 FROM storefront_customers WHERE email = $1 AND id != $2)"
    )
    .bind(&payload.email)
    .bind(customer_id)
    .fetch_one(pool)
    .await
    .unwrap_or(false);

    if email_taken {
        return (StatusCode::CONFLICT, Json(ApiResponse::error("Email sudah terdaftar", None))).into_response();
    }

    // Update password if provided
    if let Some(ref pwd) = payload.password {
        if !pwd.trim().is_empty() {
            if pwd.chars().count() < MIN_PASSWORD_LEN {
                return password_too_short();
            }
            match hash(pwd, DEFAULT_COST) {
                Ok(h) => {
                    let _ = sqlx::query(
                        "UPDATE storefront_customers SET password_hash = $1 WHERE id = $2"
                    )
                    .bind(h)
                    .bind(customer_id)
                    .execute(pool)
                    .await;
                }
                Err(_) => return (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error("Gagal memproses kata sandi", None))).into_response(),
            }
        }
    }

    let result = sqlx::query_as::<_, StorefrontCustomer>(
        r#"UPDATE storefront_customers 
           SET name = $1, phone = $2, email = $3
           WHERE id = $4
           RETURNING id, email, name, phone, created_at"#
    )
    .bind(&payload.name)
    .bind(&payload.phone)
    .bind(&payload.email)
    .bind(customer_id)
    .fetch_one(pool)
    .await;

    match result {
        Ok(customer) => (StatusCode::OK, Json(ApiResponse::success(customer))).into_response(),
        Err(e) => (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error(&e.to_string(), None))).into_response(),
    }
}

/// One reset email per account in this window, so the form cannot flood someone's inbox.
const RESET_EMAIL_INTERVAL: Duration = Duration::from_secs(120);

fn may_send_reset_email(customer_id: Uuid) -> bool {
    static LAST_SENT: LazyLock<Mutex<HashMap<Uuid, Instant>>> = LazyLock::new(Default::default);
    let mut sent = LAST_SENT.lock().unwrap_or_else(|e| e.into_inner());
    sent.retain(|_, at| at.elapsed() < RESET_EMAIL_INTERVAL);
    if sent.contains_key(&customer_id) {
        return false;
    }
    sent.insert(customer_id, Instant::now());
    true
}

#[derive(Debug, serde::Deserialize)]
pub struct ForgotPasswordPayload {
    pub email: String,
}

/// POST /api/customer/password/forgot: emails a reset link. The answer is the same whether or not
/// the email has an account, so it does not reveal who shops here.
pub async fn forgot_password(
    State(state): State<AppState>,
    Json(payload): Json<ForgotPasswordPayload>,
) -> Response {
    let integrasi = match IntegrasiClient::from_env() {
        Ok(client) => client,
        Err(e) => {
            tracing::error!("Password reset email unavailable: {e}");
            return (
                StatusCode::SERVICE_UNAVAILABLE,
                Json(ApiResponse::error("Reset lewat email belum tersedia. Hubungi admin lewat WhatsApp.", None)),
            )
                .into_response();
        }
    };

    let customer: Option<(Uuid, String, String, String)> = match sqlx::query_as(
        "SELECT id, email, name, password_hash FROM storefront_customers WHERE LOWER(email) = LOWER($1) LIMIT 1",
    )
    .bind(payload.email.trim())
    .fetch_optional(&state.pool)
    .await
    {
        Ok(row) => row,
        Err(e) => {
            tracing::error!("Failed to look up customer for password reset: {e}");
            return (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error("Terjadi gangguan di server", None))).into_response();
        }
    };

    if let Some((id, email, name, password_hash)) = customer {
        if may_send_reset_email(id) {
            let token = match create_reset_token(id, &password_hash) {
                Ok(token) => token,
                Err(e) => {
                    tracing::error!("Failed to sign password reset token: {e}");
                    return (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error("Terjadi gangguan di server", None))).into_response();
                }
            };
            let storefront = std::env::var("STOREFRONT_URL")
                .ok()
                .filter(|url| !url.trim().is_empty())
                .unwrap_or_else(|| "https://aminahjaya.com".into());
            let reset_url = format!("{}/reset-password?id={id}&token={token}", storefront.trim_end_matches('/'));
            // In the background, so the response time does not give the account away either.
            tokio::spawn(async move {
                if let Err(e) = integrasi.send_password_reset(&email, &name, &reset_url).await {
                    tracing::error!("Failed to send password reset email: {e}");
                }
            });
        }
    }

    Json(ApiResponse::success(serde_json::json!({}))).into_response()
}

#[derive(Debug, serde::Deserialize)]
pub struct ResetPasswordPayload {
    pub id: Uuid,
    pub token: String,
    pub password: String,
}

/// POST /api/customer/password/reset: sets a new password with the token from the email.
pub async fn reset_password(
    State(state): State<AppState>,
    Json(payload): Json<ResetPasswordPayload>,
) -> Response {
    if payload.password.chars().count() < MIN_PASSWORD_LEN {
        return password_too_short();
    }
    let server_error = || {
        (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error("Terjadi gangguan di server", None))).into_response()
    };
    let expired = || {
        (
            StatusCode::BAD_REQUEST,
            Json(ApiResponse::error("Tautan reset sudah tidak berlaku. Minta tautan baru.", None)),
        )
            .into_response()
    };

    let current: Option<String> =
        match sqlx::query_scalar("SELECT password_hash FROM storefront_customers WHERE id = $1")
            .bind(payload.id)
            .fetch_optional(&state.pool)
            .await
        {
            Ok(hash) => hash,
            Err(e) => {
                tracing::error!("Failed to load customer for password reset: {e}");
                return server_error();
            }
        };
    let Some(current) = current.filter(|h| verify_reset_token(&payload.token, payload.id, h)) else {
        return expired();
    };

    let Ok(new_hash) = hash(&payload.password, DEFAULT_COST) else {
        return server_error();
    };
    // Matching the old hash too makes the token single-use even for two simultaneous requests.
    match sqlx::query("UPDATE storefront_customers SET password_hash = $1 WHERE id = $2 AND password_hash = $3")
        .bind(new_hash)
        .bind(payload.id)
        .bind(current)
        .execute(&state.pool)
        .await
    {
        Ok(r) if r.rows_affected() > 0 => Json(ApiResponse::success(serde_json::json!({}))).into_response(),
        Ok(_) => expired(),
        Err(e) => {
            tracing::error!("Failed to reset customer password: {e}");
            server_error()
        }
    }
}
