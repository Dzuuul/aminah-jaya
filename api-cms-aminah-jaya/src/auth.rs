use axum::{
    extract::{Request, State},
    http::{header::AUTHORIZATION, HeaderMap, StatusCode},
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

const RESET_TOKEN_MINUTES: u64 = 30;

/// Signing key of a customer's password-reset token. It includes the current password hash, so a
/// token stops working once the password changes and can never pass as a login token.
fn reset_key(password_hash: &str) -> Vec<u8> {
    let secret = std::env::var("JWT_SECRET").expect("JWT_SECRET must be set");
    format!("{secret}:password-reset:{password_hash}").into_bytes()
}

pub fn create_reset_token(
    customer_id: Uuid,
    password_hash: &str,
) -> Result<String, jsonwebtoken::errors::Error> {
    let now = SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_secs();
    let claims = Claims {
        sub: customer_id.to_string(),
        exp: (now + RESET_TOKEN_MINUTES * 60) as usize,
    };
    encode(&Header::default(), &claims, &EncodingKey::from_secret(&reset_key(password_hash)))
}

pub fn verify_reset_token(token: &str, customer_id: Uuid, password_hash: &str) -> bool {
    decode::<Claims>(
        token,
        &DecodingKey::from_secret(&reset_key(password_hash)),
        &Validation::default(),
    )
    .is_ok_and(|data| data.claims.sub == customer_id.to_string())
}

/// The admin a request was authenticated as; `require_admin` puts it in the request extensions.
#[derive(Clone, Copy)]
pub struct AdminUser {
    pub id: Uuid,
}

/// The id in a valid bearer token, admin or customer. Customer handlers look it up in
/// `customer_id` columns, so an admin token finds nothing there.
pub fn token_subject(headers: &HeaderMap) -> Option<Uuid> {
    headers
        .get(AUTHORIZATION)
        .and_then(|h| h.to_str().ok())
        .and_then(|h| h.strip_prefix("Bearer "))
        .and_then(|token| verify_jwt(token).ok())
        .and_then(|claims| Uuid::parse_str(&claims.sub).ok())
}

/// The active admin the request's token belongs to. Customer tokens are signed with the same
/// secret, so a valid token alone is not enough.
pub async fn admin_from_headers(
    pool: &sqlx::PgPool,
    headers: &HeaderMap,
) -> Result<Option<AdminUser>, sqlx::Error> {
    let Some(id) = token_subject(headers) else {
        return Ok(None);
    };
    let is_admin: bool =
        sqlx::query_scalar("SELECT EXISTS (SELECT 1 FROM users WHERE id = $1 AND is_active)")
            .bind(id)
            .fetch_one(pool)
            .await?;
    Ok(is_admin.then_some(AdminUser { id }))
}

/// Middleware for CMS routes: the bearer token must belong to an active row in `users`.
pub async fn require_admin(State(state): State<AppState>, mut req: Request, next: Next) -> Response {
    match admin_from_headers(&state.pool, req.headers()).await {
        Ok(Some(admin)) => {
            req.extensions_mut().insert(admin);
            next.run(req).await
        }
        Ok(None) => unauthorized(),
        Err(e) => {
            tracing::error!("❌ Database error checking admin token: {:?}", e);
            (StatusCode::INTERNAL_SERVER_ERROR, Json(ApiResponse::error("Internal server error", None))).into_response()
        }
    }
}

pub fn unauthorized() -> Response {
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

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reset_token_is_bound_to_customer_and_password() {
        std::env::set_var("JWT_SECRET", "test-secret");
        let (id, other) = (Uuid::from_u128(1), Uuid::from_u128(2));
        let token = create_reset_token(id, "old-hash").unwrap();

        assert!(verify_reset_token(&token, id, "old-hash"));
        // sudah dipakai: hash kata sandinya berubah
        assert!(!verify_reset_token(&token, id, "new-hash"));
        assert!(!verify_reset_token(&token, other, "old-hash"));
        // bukan token login, dan token login bukan token reset
        assert!(verify_jwt(&token).is_err());
        assert!(!verify_reset_token(&create_jwt(&id.to_string()).unwrap(), id, "old-hash"));
    }
}
