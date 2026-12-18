use axum::{
    extract::{Path, State, Query},
    http::{HeaderMap, StatusCode},
    Json,
};
use crate::models::{ApiResponse, Blog, CreateBlogPayload, PaginationQuery, PaginationMeta};
use crate::state::AppState;
use uuid::Uuid;

/// Articles a visitor may read. Drafts and scheduled articles are for the CMS only.
const PUBLISHED: &str = "(b.is_published AND (b.published_at IS NULL OR b.published_at <= NOW()))";

async fn is_admin(state: &AppState, headers: &HeaderMap) -> Result<bool, (StatusCode, String)> {
    crate::auth::admin_from_headers(&state.pool, headers)
        .await
        .map(|admin| admin.is_some())
        .map_err(|e| (StatusCode::INTERNAL_SERVER_ERROR, e.to_string()))
}

/// GET /api/blogs: every article for an admin token, only the published ones otherwise.
pub async fn list_blogs(
    State(state): State<AppState>,
    headers: HeaderMap,
    Query(pagination): Query<PaginationQuery>,
) -> Result<Json<ApiResponse<Vec<Blog>>>, (StatusCode, String)> {
    let limit = pagination.limit();
    let offset = pagination.offset();
    let all = is_admin(&state, &headers).await?;

    let sql = format!(
        r#"
        SELECT b.id, b.title, b.slug, b.excerpt, b.content, b.image_url, b.cta_product_id, b.author_id, b.is_published, b.published_at, b.created_at, b.updated_at,
               p.name as cta_product_name, p.price::FLOAT8 as cta_product_price, p.slug as cta_product_slug
        FROM blogs b
        LEFT JOIN products p ON p.id = b.cta_product_id AND p.status != 'inactive'
        WHERE $3 OR {PUBLISHED}
        ORDER BY COALESCE(b.published_at, b.created_at) DESC LIMIT $1 OFFSET $2
        "#
    );
    let blogs = sqlx::query_as::<_, Blog>(&sql)
    .bind(limit)
    .bind(offset)
    .bind(all)
    .fetch_all(&state.pool)
    .await
    .map_err(|e| (StatusCode::INTERNAL_SERVER_ERROR, e.to_string()))?;

    let total: (i64,) = sqlx::query_as(&format!("SELECT COUNT(*) FROM blogs b WHERE $1 OR {PUBLISHED}"))
        .bind(all)
        .fetch_one(&state.pool)
        .await
        .map_err(|e| (StatusCode::INTERNAL_SERVER_ERROR, e.to_string()))?;

    Ok(Json(ApiResponse::paginated(blogs, PaginationMeta {
        current_page: pagination.page.unwrap_or(1),
        total_pages: (total.0 as f64 / limit as f64).ceil() as i64,
        total_items: total.0,
        items_per_page: limit,
    })))
}

pub async fn get_latest_blogs(
    State(state): State<AppState>,
) -> Result<Json<ApiResponse<Vec<Blog>>>, (StatusCode, String)> {
    let sql = format!(
        r#"
        SELECT b.id, b.title, b.slug, b.excerpt, b.content, b.image_url, b.cta_product_id, b.author_id, b.is_published, b.published_at, b.created_at, b.updated_at,
               p.name as cta_product_name, p.price::FLOAT8 as cta_product_price, p.slug as cta_product_slug
        FROM blogs b
        LEFT JOIN products p ON p.id = b.cta_product_id AND p.status != 'inactive'
        WHERE {PUBLISHED}
        ORDER BY b.published_at DESC LIMIT 3
        "#
    );
    let blogs = sqlx::query_as::<_, Blog>(&sql)
    .fetch_all(&state.pool)
    .await
    .map_err(|e| (StatusCode::INTERNAL_SERVER_ERROR, e.to_string()))?;

    Ok(Json(ApiResponse::success(blogs)))
}

pub async fn create_blog(
    State(state): State<AppState>,
    Json(payload): Json<CreateBlogPayload>,
) -> Result<Json<ApiResponse<Blog>>, (StatusCode, String)> {
    let slug = payload.title.to_lowercase().replace(' ', "-");
    
    let published_at = if payload.is_published {
        Some(payload.published_at.unwrap_or_else(chrono::Utc::now))
    } else {
        payload.published_at
    };

    let blog = sqlx::query_as::<_, Blog>(
        r#"
        INSERT INTO blogs (title, slug, excerpt, content, image_url, cta_product_id, is_published, published_at)
        VALUES ($1, $2, $3, $4, $5, $6, $7, $8)
        RETURNING *
        "#
    )
    .bind(&payload.title)
    .bind(&slug)
    .bind(&payload.excerpt)
    .bind(&payload.content)
    .bind(&payload.image_url)
    .bind(payload.cta_product_id)
    .bind(payload.is_published)
    .bind(published_at)
    .fetch_one(&state.pool)
    .await
    .map_err(|e| (StatusCode::INTERNAL_SERVER_ERROR, e.to_string()))?;

    Ok(Json(ApiResponse::success(blog)))
}

pub async fn get_blog(
    State(state): State<AppState>,
    headers: HeaderMap,
    Path(id): Path<Uuid>,
) -> Result<Json<ApiResponse<Blog>>, (StatusCode, String)> {
    let all = is_admin(&state, &headers).await?;
    let sql = format!(
        r#"
        SELECT b.id, b.title, b.slug, b.excerpt, b.content, b.image_url, b.cta_product_id, b.author_id, b.is_published, b.published_at, b.created_at, b.updated_at,
               p.name as cta_product_name, p.price::FLOAT8 as cta_product_price, p.slug as cta_product_slug
        FROM blogs b
        LEFT JOIN products p ON p.id = b.cta_product_id AND p.status != 'inactive'
        WHERE b.id = $1 AND ($2 OR {PUBLISHED})
        "#
    );
    let blog = sqlx::query_as::<_, Blog>(&sql)
    .bind(id)
    .bind(all)
    .fetch_one(&state.pool)
    .await
    .map_err(|_| (StatusCode::NOT_FOUND, "Blog not found".to_string()))?;

    Ok(Json(ApiResponse::success(blog)))
}

pub async fn delete_blog(
    State(state): State<AppState>,
    Path(id): Path<Uuid>,
) -> Result<Json<ApiResponse<()>>, (StatusCode, String)> {
    sqlx::query("DELETE FROM blogs WHERE id = $1")
        .bind(id)
        .execute(&state.pool)
        .await
        .map_err(|e| (StatusCode::INTERNAL_SERVER_ERROR, e.to_string()))?;

    Ok(Json(ApiResponse::success(())))
}
