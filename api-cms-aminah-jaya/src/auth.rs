use axum::{
    extract::{Request, State},
    http::{header::AUTHORIZATION, StatusCode},
    middleware::Next,
    response::{IntoResponse, Response},
    Json,
};
use jsonwebtoken::{decode, encode, DecodingKey, EncodingKey, Header, Validation};
use serde::{Deserialize, Serialize};
use std::time::{SystemTime, UNIX_EPOCH};
use uuid::Uuid;

use crate::{models::ApiResponse, state::AppState};

pub const MIN_PASSWORD_LEN: usize = 8;

#[derive(Debug, Serialize, Deserialize)]
pub struct Claims {
    pub sub: String,
    pub exp: usize,
}

pub fn create_jwt(user_id: &str) -> Result<String, jsonwebtoken::errors::Error> {
    let secret = std::env::var("JWT_SECRET").expect("JWT_SECRET must be set");
    let expiration = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap()
        .as_secs() + 60 * 60 * 24; // 24 hours

    let claims = Claims {
        sub: user_id.to_owned(),
        exp: expiration as usize,
    };

    encode(
        &Header::default(),
        &claims,
        &EncodingKey::from_secret(secret.as_bytes()),
    )
}

pub fn verify_jwt(token: &str) -> Result<Claims, jsonwebtoken::errors::Error> {
    let secret = std::env::var("JWT_SECRET").expect("JWT_SECRET must be set");
    let validation = Validation::default();

    decode::<Claims>(
        token,
        &DecodingKey::from_secret(secret.as_bytes()),
        &validation,
    )
    .map(|data| data.claims)
}

/// The admin a request was authenticated as; `require_admin` puts it in the request extensions.
#[derive(Clone, Copy)]
pub struct AdminUser {
    pub id: Uuid,
}

/// Middleware for CMS routes: the bearer token must belong to an active row in `users`.
/// Customer tokens are signed with the same secret, so a valid token alone is not enough.
pub async fn require_admin(State(state): State<AppState>, mut req: Request, next: Next) -> Response {
    let user_id = req
        .headers()
        .get(AUTHORIZATION)
        .and_then(|h| h.to_str().ok())
        .and_then(|h| h.strip_prefix("Bearer "))
        .and_then(|token| verify_jwt(token).ok())
        .and_then(|claims| Uuid::parse_str(&claims.sub).ok());
    let Some(id) = user_id else {
        return unauthorized();
    };

    let is_admin = sqlx::query_scalar::<_, bool>(
        "SELECT EXISTS (SELECT 1 FROM users WHERE id = $1 AND is_active)",
    )
    .bind(id)
    .fetch_one(&state.pool)
    .await;

    match is_admin {
        Ok(true) => {
            req.extensions_mut().insert(AdminUser { id });
            next.run(req).await
        }
        Ok(false) => unauthorized(),
        Err(e) => {
            tracing::error!("❌ Database error checking admin token: {:?}", e);
            (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error("Internal server error", None))).into_response()
        }
    }
}

fn unauthorized() -> Response {
    (StatusCode::UNAUTHORIZED, Json(ApiResponse::error("Unauthorized", None))).into_response()
}

pub fn hash_password(password: &str) -> Result<String, bcrypt::BcryptError> {
    bcrypt::hash(password, bcrypt::DEFAULT_COST)
}

pub fn is_bcrypt_hash(stored: &str) -> bool {
    stored.starts_with("$2")
}

/// Checks a password against `users.password_hash`. Rows written before passwords were hashed
/// hold the password itself; those still match (in constant time) so the caller can re-hash them.
pub fn verify_password(password: &str, stored: &str) -> bool {
    if is_bcrypt_hash(stored) {
        bcrypt::verify(password, stored).unwrap_or(false)
    } else {
        !stored.is_empty() && constant_time_eq(password.as_bytes(), stored.as_bytes())
    }
}

/// Compares two byte slices in constant time, so secrets do not leak through timing.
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

/// `api-cms-aminah-jaya set-admin-password <email>`: sets an admin's password to the first line
/// of stdin. For the first password and for recovery, e.g. `docker exec -i <container> ...`.
pub async fn set_admin_password_cli(
    pool: &sqlx::PgPool,
    email: &str,
) -> Result<(), Box<dyn std::error::Error>> {
    let mut line = String::new();
    std::io::stdin().read_line(&mut line)?;
    let password = line.trim_end_matches(['\r', '\n']);
    if password.chars().count() < MIN_PASSWORD_LEN {
        return Err(format!("password must be at least {MIN_PASSWORD_LEN} characters").into());
    }

    let updated = sqlx::query("UPDATE users SET password_hash = $1, updated_at = NOW() WHERE email = $2")
        .bind(hash_password(password)?)
        .bind(email)
        .execute(pool)
        .await?
        .rows_affected();
    if updated == 0 {
        return Err(format!("no admin user with email {email}").into());
    }

    println!("Password updated for {email}");
    Ok(())
}
