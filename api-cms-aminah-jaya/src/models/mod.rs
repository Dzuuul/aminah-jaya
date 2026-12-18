use serde::{Deserialize, Serialize};
use serde_json::Value;
use sqlx::FromRow;
use chrono::{DateTime, Utc};
use uuid::Uuid;
use rust_decimal::Decimal;

#[derive(Debug, Serialize)]
pub struct ApiResponse<T> {
    pub success: bool,
    pub message: String,
    pub data: T,
    pub meta: Value,
    pub errors: Option<Value>,
}

#[derive(Debug, Deserialize)]
pub struct PaginationQuery {
    pub page: Option<i64>,
    pub limit: Option<i64>,
}

impl PaginationQuery {
    pub fn offset(&self) -> i64 {
        let page = self.page.unwrap_or(1).max(1);
        let limit = self.limit.unwrap_or(10).max(1);
        (page - 1) * limit
    }

    pub fn limit(&self) -> i64 {
        self.limit.unwrap_or(10).max(1)
    }
}

#[derive(Debug, Serialize)]
pub struct PaginationMeta {
    pub current_page: i64,
    pub total_pages: i64,
    pub total_items: i64,
    pub items_per_page: i64,
}

impl<T> ApiResponse<T> {
    pub fn success(data: T) -> Self {
        Self {
            success: true,
            message: "OK".to_string(),
            data,
            meta: serde_json::json!({}),
            errors: None,
        }
    }

    pub fn paginated(data: T, meta: PaginationMeta) -> Self {
        Self {
            success: true,
            message: "OK".to_string(),
            data,
            meta: serde_json::to_value(meta).unwrap_or(serde_json::json!({})),
            errors: None,
        }
    }
}

impl ApiResponse<()> {
    pub fn error(message: &str, errors: Option<Value>) -> Self {
        Self {
            success: false,
            message: message.to_string(),
            data: (),
            meta: serde_json::json!({}),
            errors,
        }
    }
}

// ── Auth ───────────────────────────────────────────────────────────────────

#[derive(Debug, Serialize, Deserialize)]
pub struct LoginResponse {
    pub token: String,
    pub user: UserProfile,
}

#[derive(Debug, Serialize, Deserialize)]
pub struct UserProfile {
    pub id: String,
    pub email: String,
    pub name: String,
}

// ── Dashboard ──────────────────────────────────────────────────────────────

#[derive(Debug, Serialize, Deserialize)]
pub struct DashboardStats {
    pub total_revenue: f64,
    pub total_orders: i64,
    pub new_customers: i64,
    pub stock_items: i64,
    pub revenue_change: f64,
    pub orders_change: f64,
    pub customers_change: f64,
    pub stock_change: f64,
}

#[derive(Debug, Serialize, Deserialize)]
pub struct PerformanceStats {
    pub sales_growth: f64,
    pub top_selling_product: String,
    pub conversion_rate: f64,
}

#[derive(Debug, Serialize, Deserialize, FromRow)]
pub struct RecentOrder {
    pub id: Uuid,
    pub order_number: String,
    pub customer_name: String,
    pub product_name: String,
    pub grand_total: f64,
    pub status: String,
    pub ordered_at: DateTime<Utc>,
}

// ── Products ───────────────────────────────────────────────────────────────

#[derive(Debug, Serialize, Deserialize, FromRow)]
pub struct ProductImage {
    pub id: Uuid,
    pub product_id: Uuid,
    pub url: String,
    pub alt_text: Option<String>,
    pub sort_order: i32,
    pub is_primary: bool,
}

#[derive(Debug, Serialize, Deserialize, FromRow)]
pub struct Product {
    pub id: Uuid,
    pub name: String,
    pub slug: String,
    pub weight_gram: i32,
    pub description: Option<String>,
    pub category_id: Option<Uuid>,
    pub category_name: String,   // joined from categories
    pub price: f64,
    pub price_compare: Option<f64>,
    pub stock: i32,
    pub status: String,          // computed: In Stock / Low Stock / Out of Stock
    pub sku: Option<String>,
    pub thumbnail_url: Option<String>, // First image from product_images
    pub subtitle: Option<String>,
    pub rating: Option<f64>,
    pub reviews_count: Option<i32>,
    pub sold_count: Option<String>,
    pub certifications: Option<Value>,
    pub variants_chips: Option<Value>,
    pub ingredients: Option<Value>,
    pub how_to_use: Option<Value>,
    pub story: Option<Value>,
    pub macro_detail: Option<Value>,
    pub benefits: Option<Value>,
    pub dosage: Option<Value>,
    /// Dihitung dari `price` & `price_compare` (lihat `discount_label`), bukan dari kolom DB.
    #[sqlx(skip)]
    pub discount_label: Option<String>,
    pub wa_message_template: Option<String>,
    pub is_featured: bool,
    pub product_type: String,    // 'fashion' | 'food_beverage' | 'general'
    pub colors: Option<Value>,   // fashion: [{"name":"Merah","image_url":"..."}]
    pub sizes: Option<Value>,    // fashion: ["S","M","L"]
    pub bpom_number: Option<String>,
    pub net_weight: Option<String>,
    pub expiry_info: Option<String>,
    pub created_at: DateTime<Utc>,
    // Flash sale yang sedang berjalan untuk produk ini (lihat `FLASH_SALE_JOIN`)
    pub flash_price: Option<f64>,
    pub flash_stock: Option<i32>,
    pub flash_ends_at: Option<DateTime<Utc>>,
    #[sqlx(skip)]
    pub images: Vec<ProductImage>,     // Full gallery
}

/// Label diskon produk, dihitung dari harga jual dan harga coret supaya
/// selalu cocok dengan harga yang tampil. Contoh: 175.000 vs 180.000 → "-3%".
/// Tanpa harga coret, harga coret ≤ harga, atau potongan < 1% → `None`.
pub fn discount_label(price: f64, price_compare: Option<f64>) -> Option<String> {
    let compare = price_compare.filter(|c| c.is_finite() && *c > 0.0 && *c > price)?;
    let pct = ((compare - price) / compare * 100.0).round() as i64;
    (pct >= 1).then(|| format!("-{pct}%"))
}

impl Product {
    pub fn with_computed_discount(mut self) -> Self {
        self.discount_label = discount_label(self.price, self.price_compare);
        self
    }
}

#[derive(Debug, Deserialize)]
pub struct CreateProductPayload {
    pub name: String,
    pub category_id: Option<Uuid>,
    pub price: f64,
    pub price_compare: Option<f64>,
    pub stock: i32,
    pub sku: Option<String>,
    pub image_urls: Vec<String>,
    pub description: Option<String>,
    pub slug: Option<String>,
    pub weight_gram: Option<i32>,
    pub subtitle: Option<String>,
    pub rating: Option<f64>,
    pub reviews_count: Option<i32>,
    pub sold_count: Option<String>,
    pub certifications: Option<Vec<String>>,
    pub variants_chips: Option<Vec<String>>,
    pub ingredients: Option<Value>,
    pub how_to_use: Option<Value>,
    pub story: Option<Value>,
    pub macro_detail: Option<Value>,
    pub benefits: Option<Value>,
    pub dosage: Option<Value>,
    pub wa_message_template: Option<String>,
    pub is_featured: Option<bool>,
    pub product_type: Option<String>,
    pub colors: Option<Value>,
    pub sizes: Option<Vec<String>>,
    pub bpom_number: Option<String>,
    pub net_weight: Option<String>,
    pub expiry_info: Option<String>,
}

#[derive(Debug, Deserialize)]
pub struct UpdateProductPayload {
    pub name: Option<String>,
    pub category_id: Option<Uuid>,
    pub price: Option<f64>,
    pub price_compare: Option<f64>,
    pub stock: Option<i32>,
    pub sku: Option<String>,
    pub image_urls: Option<Vec<String>>,
    pub description: Option<String>,
    pub slug: Option<String>,
    pub weight_gram: Option<i32>,
    pub subtitle: Option<String>,
    pub rating: Option<f64>,
    pub reviews_count: Option<i32>,
    pub sold_count: Option<String>,
    pub certifications: Option<Vec<String>>,
    pub variants_chips: Option<Vec<String>>,
    pub ingredients: Option<Value>,
    pub how_to_use: Option<Value>,
    pub story: Option<Value>,
    pub macro_detail: Option<Value>,
    pub benefits: Option<Value>,
    pub dosage: Option<Value>,
    pub wa_message_template: Option<String>,
    pub is_featured: Option<bool>,
    pub product_type: Option<String>,
    pub colors: Option<Value>,
    pub sizes: Option<Vec<String>>,
    pub bpom_number: Option<String>,
    pub net_weight: Option<String>,
    pub expiry_info: Option<String>,
}

// ── Orders ─────────────────────────────────────────────────────────────────

#[derive(Debug, Serialize, Deserialize, FromRow)]
pub struct Order {
    pub id: Uuid,
    pub order_number: String,
    pub customer_name: String,
    pub product_name: String,   // first product name from order_items (dipakai di list/tabel)
    pub grand_total: Decimal,
    pub status: String,
    pub payment_status: String,
    pub ordered_at: DateTime<Utc>,
    #[sqlx(skip)]
    pub items: Vec<AdminOrderItem>,   // rincian lengkap per item, diisi manual di get_order
    /// Pengiriman, hanya diisi di get_order (null di daftar pesanan).
    #[sqlx(skip)]
    pub shipping: Option<OrderShipping>,
}

#[derive(Debug, Serialize, Deserialize, FromRow)]
pub struct OrderShipping {
    /// "nama penerima | no HP | alamat", seperti yang dikirim halaman checkout.
    pub address: Option<String>,
    pub city: Option<String>,
    pub province: Option<String>,
    pub postal_code: Option<String>,
    pub courier: Option<String>,
    pub courier_service: Option<String>,
    pub tracking_number: Option<String>,
    pub cost: f64,
    pub notes: Option<String>,
    pub payment_method: Option<String>,
}

#[derive(Debug, Serialize, Deserialize, FromRow)]
pub struct AdminOrderItem {
    pub id: Uuid,
    pub product_id: Uuid,
    pub product_name: String,
    pub variant_label: Option<String>,
    pub quantity: i32,
    pub unit_price: f64,
    pub subtotal: f64,
}

#[derive(Debug, Deserialize)]
pub struct UpdateOrderStatusPayload {
    pub status: String,
    /// Opsional: nomor resi dan nama kurir, dilihat customer di halaman pesanannya.
    pub tracking_number: Option<String>,
    pub courier: Option<String>,
}

// ── Customers (mapped from contacts table) ─────────────────────────────────

#[derive(Debug, Serialize, Deserialize, FromRow)]
pub struct Customer {
    pub id: Uuid,
    pub name: String,        // display_name or wa_name
    pub phone: String,       // wa_phone
    pub city: Option<String>,
    pub total_orders: i64,
    pub total_spent: f64,
    pub is_blocked: bool,
    pub first_seen_at: DateTime<Utc>,
}

#[derive(Debug, Serialize, Deserialize)]
pub struct CustomerStats {
    pub total_customers: i64,
    pub active_customers: i64,
    pub total_revenue: f64,
}

// ── Categories ─────────────────────────────────────────────────────────────

#[derive(Debug, Serialize, Deserialize, FromRow)]
pub struct Category {
    pub id: Uuid,
    pub name: String,
    pub slug: String,
    pub image_url: Option<String>,
    pub description: Option<String>,
    pub sort_order: i32,
}

#[derive(Debug, Deserialize)]
pub struct CreateCategoryPayload {
    pub name: String,
    pub image_url: Option<String>,
    pub description: Option<String>,
    pub sort_order: Option<i32>,
}

#[derive(Debug, Deserialize)]
pub struct UpdateCategoryPayload {
    pub name: Option<String>,
    pub image_url: Option<String>,
    pub description: Option<String>,
    pub sort_order: Option<i32>,
}

// ── Flash Sale ─────────────────────────────────────────────────────────────

#[derive(Debug, Serialize, Deserialize, FromRow)]
pub struct FlashSale {
    pub id: Uuid,
    pub name: String,
    pub description: Option<String>,
    pub start_at: DateTime<Utc>,
    pub end_at: DateTime<Utc>,
    pub is_active: bool,
    pub created_at: DateTime<Utc>,
    pub updated_at: DateTime<Utc>,
}

#[derive(Debug, Serialize, Deserialize, FromRow)]
pub struct FlashSaleItem {
    pub id: Uuid,
    pub flash_sale_id: Uuid,
    pub product_id: Uuid,
    pub sale_price: f64,
    pub stock_limit: i32,
    pub sold_count: i32,
    pub sort_order: i32,
    // Joined fields
    pub product_name: String,
    pub product_slug: String,
    pub product_thumbnail: Option<String>,
    pub original_price: f64,
}

#[derive(Debug, Deserialize)]
pub struct CreateFlashSalePayload {
    pub name: String,
    pub description: Option<String>,
    pub start_at: DateTime<Utc>,
    pub end_at: DateTime<Utc>,
    pub items: Vec<CreateFlashSaleItemPayload>,
}

#[derive(Debug, Deserialize)]
pub struct CreateFlashSaleItemPayload {
    pub product_id: Uuid,
    pub sale_price: f64,
    pub stock_limit: i32,
}

// ── Blogs ──────────────────────────────────────────────────────────────────

#[derive(Debug, Serialize, Deserialize, FromRow)]
pub struct Blog {
    pub id: Uuid,
    pub title: String,
    pub slug: String,
    pub excerpt: Option<String>,
    pub content: String,
    pub image_url: Option<String>,
    pub cta_product_id: Option<Uuid>,
    pub author_id: Option<Uuid>,
    pub is_published: bool,
    pub published_at: Option<DateTime<Utc>>,
    pub created_at: DateTime<Utc>,
    pub updated_at: DateTime<Utc>,
    // Joined fields
    #[sqlx(default)]
    pub cta_product_name: Option<String>,
    #[sqlx(default)]
    pub cta_product_price: Option<f64>,
    #[sqlx(default)]
    pub cta_product_slug: Option<String>,
}

#[derive(Debug, Deserialize)]
pub struct CreateBlogPayload {
    pub title: String,
    pub excerpt: Option<String>,
    pub content: String,
    pub image_url: Option<String>,
    pub cta_product_id: Option<Uuid>,
    pub is_published: bool,
    pub published_at: Option<DateTime<Utc>>,
}

// ── Banners ────────────────────────────────────────────────────────────────

#[derive(Debug, Serialize, Deserialize, FromRow)]
pub struct Banner {
    pub id: Uuid,
    pub image_url: String,
    pub link_url: Option<String>,
    pub sort_order: i32,
    pub is_active: bool,
    pub starts_at: Option<DateTime<Utc>>,
    pub ends_at: Option<DateTime<Utc>>,
    pub created_at: DateTime<Utc>,
}

#[derive(Debug, Deserialize)]
pub struct CreateBannerPayload {
    pub image_url: String,
    pub link_url: Option<String>,
    pub sort_order: Option<i32>,
    pub starts_at: Option<DateTime<Utc>>,
    pub ends_at: Option<DateTime<Utc>>,
}

#[derive(Debug, Deserialize)]
pub struct UpdateBannerPayload {
    pub image_url: Option<String>,
    pub link_url: Option<String>,
    pub sort_order: Option<i32>,
    pub is_active: Option<bool>,
    pub starts_at: Option<DateTime<Utc>>,
    pub ends_at: Option<DateTime<Utc>>,
}
// ── Coupons ────────────────────────────────────────────────────────────────
#[derive(Debug, Serialize, Deserialize, FromRow)]
pub struct Coupon {
    pub id: Uuid,
    pub code: String,
    pub discount_type: String,
    pub discount_value: f64,
    pub min_purchase: f64,
    pub max_discount: Option<f64>,
    pub start_at: DateTime<Utc>,
    pub end_at: DateTime<Utc>,
    pub usage_limit: Option<i32>,
    pub used_count: i32,
    pub is_active: bool,
    pub created_at: DateTime<Utc>,
    pub updated_at: DateTime<Utc>,
}

#[derive(Debug, Deserialize)]
pub struct CreateCouponPayload {
    pub code: String,
    pub discount_type: String,
    pub discount_value: f64,
    pub min_purchase: Option<f64>,
    pub max_discount: Option<f64>,
    pub start_at: DateTime<Utc>,
    pub end_at: DateTime<Utc>,
    pub usage_limit: Option<i32>,
    pub is_active: Option<bool>,
}

#[derive(Debug, Serialize)]
pub struct CustomerAvailableCoupon {
    pub id: Uuid,
    pub code: String,
    pub discount_type: String,
    pub discount_value: f64,
    pub min_purchase: f64,
    pub max_discount: Option<f64>,
    pub start_at: DateTime<Utc>,
    pub end_at: DateTime<Utc>,
    pub can_use: bool,
    pub disabled_reason: Option<String>,
    pub estimated_discount: Option<f64>,
}

#[derive(Debug, Deserialize)]
pub struct UpdateCouponPayload {
    pub code: Option<String>,
    pub discount_type: Option<String>,
    pub discount_value: Option<f64>,
    pub min_purchase: Option<f64>,
    pub max_discount: Option<f64>,
    pub start_at: Option<DateTime<Utc>>,
    pub end_at: Option<DateTime<Utc>>,
    pub usage_limit: Option<i32>,
    pub is_active: Option<bool>,
}

#[derive(Debug, Serialize, Deserialize, FromRow)]
pub struct Notification {
    pub id: i32,
    pub user_id: Option<Uuid>,
    pub contact_id: Option<Uuid>,
    pub title: String,
    pub message: String,
    #[serde(rename = "type")]
    #[sqlx(rename = "type")]
    pub type_: String,
    pub is_read: bool,
    pub link: Option<String>,
    pub created_at: DateTime<Utc>,
}

// ── Legal Pages ────────────────────────────────────────────────────────────

#[derive(Debug, Serialize, Deserialize, FromRow)]
pub struct LegalPage {
    pub key: String,
    pub title_id: String,
    pub content_id: String,
    pub updated_at: DateTime<Utc>,
}

#[derive(Debug, Deserialize)]
pub struct UpdateLegalPagePayload {
    pub title_id: String,
    pub content_id: String,
}

// ── Storefront Customers ──────────────────────────────────────────────────

#[derive(Debug, Serialize, Deserialize, FromRow)]
pub struct StorefrontCustomer {
    pub id: Uuid,
    pub email: String,
    pub name: String,
    pub phone: Option<String>,
    pub created_at: chrono::DateTime<chrono::Utc>,
}

#[derive(Debug, Clone, serde::Serialize, serde::Deserialize, sqlx::FromRow)]
pub struct CustomerAddress {
    pub id: Uuid,
    pub customer_id: Uuid,
    pub label: Option<String>,
    pub recipient_name: String,
    pub recipient_phone: String,
    pub address: String,
    pub province: Option<String>,
    pub city: Option<String>,
    pub district: Option<String>,
    pub postal_code: Option<String>,
    pub lat: Option<f64>,
    pub lng: Option<f64>,
    pub is_default: bool,
    pub created_at: chrono::DateTime<chrono::Utc>,
}

#[derive(Debug, Deserialize)]
pub struct UpdateCustomerProfilePayload {
    pub name: String,
    pub phone: Option<String>,
    pub email: String,
    pub password: Option<String>,
}

#[derive(Debug, Deserialize)]
pub struct RegisterCustomerPayload {
    pub email: String,
    pub password: String,
    pub name: String,
    pub phone: Option<String>,
}

#[derive(Debug, Deserialize)]
pub struct LoginCustomerPayload {
    pub identity: String,
    pub password: String,
}

#[derive(Debug, Deserialize)]
pub struct GoogleAuthPayload {
    pub id_token: String,
}

// ── Cart ───────────────────────────────────────────────────────────────────

#[derive(Debug, Serialize, Deserialize, FromRow)]
pub struct CartItem {
    pub id: Uuid,
    pub customer_id: Uuid,
    pub product_id: Uuid,
    pub quantity: i32,
    pub variant_label: Option<String>,
    pub created_at: DateTime<Utc>,
    // Joined fields
    pub product_name: String,
    /// Harga yang benar-benar ditagih: harga flash sale kalau kuotanya cukup, selain itu harga normal.
    pub product_price: f64,
    pub product_regular_price: f64,
    pub product_thumbnail: Option<String>,
    pub product_slug: String,
    pub product_weight_gram: i32,
    pub product_stock: i32,
    /// `false` kalau produk sudah dihapus admin.
    pub product_available: bool,
    pub flash_sale_item_id: Option<Uuid>,
}

#[derive(Debug, Deserialize)]
pub struct AddToCartPayload {
    pub product_id: Uuid,
    pub quantity: i32,
    pub variant_label: Option<String>,
}

#[derive(Debug, Deserialize)]
pub struct UpdateCartItemPayload {
    pub quantity: i32,
}

// ── Favorites ──────────────────────────────────────────────────────────────

#[derive(Debug, Serialize, Deserialize, FromRow)]
pub struct CustomerFavorite {
    pub id: Uuid,
    pub customer_id: Uuid,
    pub product_id: Uuid,
    pub folder_name: String,
    pub variant_label: Option<String>,
    pub created_at: DateTime<Utc>,
    // Joined product fields
    #[sqlx(default)]
    pub product_name: Option<String>,
    #[sqlx(default)]
    pub product_price: Option<f64>,
    #[sqlx(default)]
    pub product_thumbnail: Option<String>,
    #[sqlx(default)]
    pub product_slug: Option<String>,
}

#[derive(Debug, Deserialize)]
pub struct AddFavoritePayload {
    pub product_id: Uuid,
    pub folder_name: Option<String>,
    pub variant_label: Option<String>,
}

// ── Collections ────────────────────────────────────────────────────────────

#[derive(Debug, Serialize, Deserialize, FromRow)]
pub struct Collection {
    pub id: Uuid,
    pub name: String,
    pub slug: String,
    pub image_url: Option<String>,
    pub description: Option<String>,
    pub sort_order: i32,
    pub created_at: DateTime<Utc>,
    pub updated_at: DateTime<Utc>,
    #[sqlx(skip)]
    pub product_ids: Option<Vec<Uuid>>, // linked product ids
}

#[derive(Debug, Deserialize)]
pub struct CreateCollectionPayload {
    pub name: String,
    pub image_url: Option<String>,
    pub description: Option<String>,
    pub sort_order: Option<i32>,
    pub product_ids: Option<Vec<Uuid>>,
}

#[derive(Debug, Deserialize)]
pub struct UpdateCollectionPayload {
    pub name: Option<String>,
    pub image_url: Option<String>,
    pub description: Option<String>,
    pub sort_order: Option<i32>,
    pub product_ids: Option<Vec<Uuid>>,
}


#[cfg(test)]
mod tests {
    use super::discount_label;

    #[test]
    fn discount_label_from_prices() {
        assert_eq!(discount_label(175_000.0, Some(180_000.0)).as_deref(), Some("-3%"));
        assert_eq!(discount_label(5_000.0, Some(6_000.0)).as_deref(), Some("-17%"));
        assert_eq!(discount_label(400_000.0, Some(450_000.0)).as_deref(), Some("-11%"));
        assert_eq!(discount_label(70_000.0, Some(100_000.0)).as_deref(), Some("-30%"));
    }

    #[test]
    fn discount_label_none_without_real_discount() {
        assert_eq!(discount_label(175_000.0, None), None);
        assert_eq!(discount_label(175_000.0, Some(0.0)), None);
        assert_eq!(discount_label(175_000.0, Some(175_000.0)), None);
        assert_eq!(discount_label(180_000.0, Some(175_000.0)), None);
        // potongan di bawah 1% tidak diberi label "-0%"
        assert_eq!(discount_label(199_500.0, Some(200_000.0)), None);
    }
}
