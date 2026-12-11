package id.aminahjaya.cms.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.OffsetDateTime

// Mirrors api-cms (src/models/mod.rs). Parsers and payload builders are plain functions so they
// can be unit-tested and checked against a local api-cms.

data class AdminUser(val name: String, val email: String)

data class DashboardStats(
    val totalRevenue: Double,
    val totalOrders: Long,
    val newCustomers: Long,
    val stockItems: Long,
    val revenueChange: Double,
    val ordersChange: Double,
    val customersChange: Double,
    val stockChange: Double,
)

data class OrderSummary(
    val id: String,
    val orderNumber: String,
    val customerName: String,
    val productName: String,
    val grandTotal: Double,
    val status: String,
    /** Absent in /dashboard/recent-orders. */
    val paymentStatus: String?,
    val orderedAt: String,
)

data class OrderItem(
    val productName: String,
    val variantLabel: String?,
    val quantity: Int,
    val unitPrice: Double,
    val subtotal: Double,
)

data class OrderDetail(val summary: OrderSummary, val items: List<OrderItem>)

/** A row of the product list. */
data class Product(
    val id: String,
    val name: String,
    val categoryName: String,
    val price: Double,
    val stock: Int,
    val sku: String?,
    val thumbnailUrl: String?,
)

data class ProductColor(val name: String, val imageUrl: String?)

object ProductType {
    const val GENERAL = "general"
    const val FASHION = "fashion"
    const val FOOD = "food_beverage"
}

/**
 * The fields of a product the app edits. Rich storefront content (ingredients, story, benefits…)
 * is never sent, and the API keeps it as it is.
 */
data class ProductDraft(
    val name: String = "",
    val subtitle: String = "",
    val categoryId: String? = null,
    val productType: String = ProductType.GENERAL,
    val price: Long = 0,
    val priceCompare: Long = 0,
    val stock: Int = 0,
    val sku: String = "",
    val slug: String = "",
    val weightGram: Int = 0,
    val discountLabel: String = "",
    val isFeatured: Boolean = false,
    val description: String = "",
    val colors: List<ProductColor> = emptyList(),
    val sizes: List<String> = emptyList(),
    val variantsChips: List<String> = emptyList(),
    val bpomNumber: String = "",
    val netWeight: String = "",
    val expiryInfo: String = "",
    val imageUrls: List<String> = emptyList(),
)

data class Category(
    val id: String,
    val name: String,
    val description: String?,
    val imageUrl: String?,
    val sortOrder: Int,
)

data class Customer(
    val id: String,
    val name: String,
    val phone: String,
    val city: String?,
    val totalOrders: Long,
    val totalSpent: Double,
    val isBlocked: Boolean,
    val firstSeenAt: String,
)

data class CustomerStats(val totalCustomers: Long, val activeCustomers: Long, val totalRevenue: Double)

data class Notification(
    val id: Int,
    val title: String,
    val message: String,
    val type: String,
    val isRead: Boolean,
    val link: String?,
    val createdAt: String,
) {
    /** The order a notification is about, when its link points at one (`/orders/<uuid>`). */
    val orderId: String? get() = link?.let { ORDER_LINK.find(it)?.groupValues?.get(1) }
}

private val ORDER_LINK = Regex("""/orders/([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})""")

object DiscountType {
    const val PERCENTAGE = "percentage"
    const val FIXED = "fixed"
}

data class Coupon(
    val id: String? = null,
    val code: String = "",
    val discountType: String = DiscountType.PERCENTAGE,
    val discountValue: Double = 0.0,
    val minPurchase: Double = 0.0,
    val maxDiscount: Double? = null,
    val startAt: Instant = Instant.now(),
    val endAt: Instant = Instant.now(),
    val usageLimit: Int? = null,
    val usedCount: Int = 0,
    val isActive: Boolean = true,
)

data class FlashSale(
    val id: String,
    val name: String,
    val description: String?,
    val startAt: Instant,
    val endAt: Instant,
    val isActive: Boolean,
)

data class FlashSaleItem(
    val productName: String,
    val thumbnailUrl: String?,
    val salePrice: Double,
    val originalPrice: Double,
    val stockLimit: Int,
    val soldCount: Int,
)

data class FlashSaleDetail(val sale: FlashSale, val items: List<FlashSaleItem>)

data class FlashSaleItemDraft(val productId: String, val salePrice: Long, val stockLimit: Int)

data class FlashSaleDraft(
    val name: String,
    val description: String,
    val startAt: Instant,
    val endAt: Instant,
    val items: List<FlashSaleItemDraft>,
)

data class Banner(
    val id: String? = null,
    val imageUrl: String = "",
    val linkUrl: String = "",
    val sortOrder: Int = 0,
    val isActive: Boolean = true,
    val startsAt: Instant? = null,
    val endsAt: Instant? = null,
)

data class Blog(
    val id: String,
    val title: String,
    val excerpt: String?,
    val content: String,
    val imageUrl: String?,
    val isPublished: Boolean,
    val publishedAt: String?,
    val createdAt: String,
    val ctaProductName: String?,
)

data class BlogDraft(
    val title: String = "",
    val excerpt: String = "",
    val content: String = "",
    val imageUrl: String? = null,
    val ctaProductId: String? = null,
    val isPublished: Boolean = true,
    val publishedAt: Instant = Instant.now(),
)

data class LegalPage(val key: String, val title: String, val content: String, val updatedAt: String)

data class StoreSettings(
    val storeName: String,
    val storeEmail: String,
    val phoneNumber: String,
    val storeDescription: String,
    val currency: String,
    val language: String,
    val emailNotifications: Boolean,
    val orderNotifications: Boolean,
    val lowStockNotifications: Boolean,
    val appearanceMode: String,
)

// ── Parsing ────────────────────────────────────────────────────────────────

/** `optString` turns JSON null into the text "null"; this does not. */
internal fun JSONObject.stringOrNull(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }

/** Money arrives as a number, or as a string for `rust_decimal::Decimal` fields (orders.grand_total). */
internal fun JSONObject.money(key: String): Double = when (val v = opt(key)) {
    is Number -> v.toDouble()
    is String -> v.toDoubleOrNull() ?: 0.0
    else -> 0.0
}

internal fun JSONObject.moneyOrNull(key: String): Double? = if (isNull(key)) null else money(key)

internal fun JSONObject.intOrNull(key: String): Int? = if (isNull(key)) null else optInt(key)

/** chrono's `DateTime<Utc>`: RFC 3339 with `Z` or an offset. */
fun parseInstant(iso: String): Instant? = runCatching { OffsetDateTime.parse(iso).toInstant() }.getOrNull()

private fun JSONObject.instant(key: String): Instant = stringOrNull(key)?.let(::parseInstant) ?: Instant.EPOCH

private fun JSONObject.instantOrNull(key: String): Instant? = stringOrNull(key)?.let(::parseInstant)

private inline fun <T> JSONArray?.mapObjects(transform: (JSONObject) -> T): List<T> =
    if (this == null) emptyList() else List(length()) { transform(getJSONObject(it)) }

private fun JSONObject.strings(key: String): List<String> {
    val array = optJSONArray(key) ?: return emptyList()
    return List(array.length()) { array.optString(it) }.filter { it.isNotBlank() }
}

fun parseAdminUser(json: JSONObject) = AdminUser(
    name = json.optString("name"),
    email = json.optString("email"),
)

fun parseDashboardStats(json: JSONObject) = DashboardStats(
    totalRevenue = json.money("total_revenue"),
    totalOrders = json.optLong("total_orders"),
    newCustomers = json.optLong("new_customers"),
    stockItems = json.optLong("stock_items"),
    revenueChange = json.optDouble("revenue_change", 0.0),
    ordersChange = json.optDouble("orders_change", 0.0),
    customersChange = json.optDouble("customers_change", 0.0),
    stockChange = json.optDouble("stock_change", 0.0),
)

fun parseOrderSummary(json: JSONObject) = OrderSummary(
    id = json.getString("id"),
    orderNumber = json.optString("order_number"),
    customerName = json.optString("customer_name"),
    productName = json.optString("product_name"),
    grandTotal = json.money("grand_total"),
    status = json.optString("status"),
    paymentStatus = json.stringOrNull("payment_status"),
    orderedAt = json.optString("ordered_at"),
)

fun parseOrderDetail(json: JSONObject) = OrderDetail(
    summary = parseOrderSummary(json),
    items = json.optJSONArray("items").mapObjects {
        OrderItem(
            productName = it.optString("product_name"),
            variantLabel = it.stringOrNull("variant_label"),
            quantity = it.optInt("quantity"),
            unitPrice = it.money("unit_price"),
            subtotal = it.money("subtotal"),
        )
    },
)

fun parseOrderList(json: JSONArray?): List<OrderSummary> = json.mapObjects(::parseOrderSummary)

fun parseProduct(json: JSONObject) = Product(
    id = json.getString("id"),
    name = json.optString("name"),
    categoryName = json.optString("category_name"),
    price = json.money("price"),
    stock = json.optInt("stock"),
    sku = json.stringOrNull("sku"),
    thumbnailUrl = json.stringOrNull("thumbnail_url"),
)

fun parseProductDraft(json: JSONObject) = ProductDraft(
    name = json.optString("name"),
    subtitle = json.stringOrNull("subtitle").orEmpty(),
    categoryId = json.stringOrNull("category_id"),
    productType = json.stringOrNull("product_type") ?: ProductType.GENERAL,
    price = Math.round(json.money("price")),
    priceCompare = Math.round(json.moneyOrNull("price_compare") ?: 0.0),
    stock = json.optInt("stock"),
    sku = json.stringOrNull("sku").orEmpty(),
    slug = json.stringOrNull("slug").orEmpty(),
    weightGram = json.optInt("weight_gram"),
    discountLabel = json.stringOrNull("discount_label").orEmpty(),
    isFeatured = json.optBoolean("is_featured"),
    description = json.stringOrNull("description").orEmpty(),
    colors = json.optJSONArray("colors").mapObjects { ProductColor(it.optString("name"), it.stringOrNull("image_url")) },
    sizes = json.strings("sizes"),
    variantsChips = json.strings("variants_chips"),
    bpomNumber = json.stringOrNull("bpom_number").orEmpty(),
    netWeight = json.stringOrNull("net_weight").orEmpty(),
    expiryInfo = json.stringOrNull("expiry_info").orEmpty(),
    imageUrls = json.optJSONArray("images")
        .mapObjects { it.optInt("sort_order") to it.optString("url") }
        .sortedBy { it.first }
        .map { it.second }
        .filter { it.isNotBlank() },
)

fun parseCategory(json: JSONObject) = Category(
    id = json.getString("id"),
    name = json.optString("name"),
    description = json.stringOrNull("description"),
    imageUrl = json.stringOrNull("image_url"),
    sortOrder = json.optInt("sort_order"),
)

fun parseCustomer(json: JSONObject) = Customer(
    id = json.getString("id"),
    name = json.optString("name"),
    phone = json.optString("phone"),
    city = json.stringOrNull("city"),
    totalOrders = json.optLong("total_orders"),
    totalSpent = json.money("total_spent"),
    isBlocked = json.optBoolean("is_blocked"),
    firstSeenAt = json.optString("first_seen_at"),
)

fun parseCustomerStats(json: JSONObject) = CustomerStats(
    totalCustomers = json.optLong("total_customers"),
    activeCustomers = json.optLong("active_customers"),
    totalRevenue = json.money("total_revenue"),
)

fun parseNotification(json: JSONObject) = Notification(
    id = json.getInt("id"),
    title = json.optString("title"),
    message = json.optString("message"),
    type = json.optString("type"),
    isRead = json.optBoolean("is_read"),
    link = json.stringOrNull("link"),
    createdAt = json.optString("created_at"),
)

fun parseCoupon(json: JSONObject) = Coupon(
    id = json.getString("id"),
    code = json.optString("code"),
    discountType = json.optString("discount_type"),
    discountValue = json.money("discount_value"),
    minPurchase = json.money("min_purchase"),
    maxDiscount = json.moneyOrNull("max_discount"),
    startAt = json.instant("start_at"),
    endAt = json.instant("end_at"),
    usageLimit = json.intOrNull("usage_limit"),
    usedCount = json.optInt("used_count"),
    isActive = json.optBoolean("is_active"),
)

fun parseFlashSale(json: JSONObject) = FlashSale(
    id = json.getString("id"),
    name = json.optString("name"),
    description = json.stringOrNull("description"),
    startAt = json.instant("start_at"),
    endAt = json.instant("end_at"),
    isActive = json.optBoolean("is_active"),
)

fun parseFlashSaleDetail(json: JSONObject) = FlashSaleDetail(
    sale = parseFlashSale(json.getJSONObject("sale")),
    items = json.optJSONArray("items").mapObjects {
        FlashSaleItem(
            productName = it.optString("product_name"),
            thumbnailUrl = it.stringOrNull("product_thumbnail"),
            salePrice = it.money("sale_price"),
            originalPrice = it.money("original_price"),
            stockLimit = it.optInt("stock_limit"),
            soldCount = it.optInt("sold_count"),
        )
    },
)

fun parseBanner(json: JSONObject) = Banner(
    id = json.getString("id"),
    imageUrl = json.optString("image_url"),
    linkUrl = json.stringOrNull("link_url").orEmpty(),
    sortOrder = json.optInt("sort_order"),
    isActive = json.optBoolean("is_active"),
    startsAt = json.instantOrNull("starts_at"),
    endsAt = json.instantOrNull("ends_at"),
)

fun parseBlog(json: JSONObject) = Blog(
    id = json.getString("id"),
    title = json.optString("title"),
    excerpt = json.stringOrNull("excerpt"),
    content = json.optString("content"),
    imageUrl = json.stringOrNull("image_url"),
    isPublished = json.optBoolean("is_published"),
    publishedAt = json.stringOrNull("published_at"),
    createdAt = json.optString("created_at"),
    ctaProductName = json.stringOrNull("cta_product_name"),
)

fun parseLegalPage(json: JSONObject) = LegalPage(
    key = json.optString("key"),
    title = json.optString("title_id"),
    content = json.optString("content_id"),
    updatedAt = json.optString("updated_at"),
)

fun parseSettings(json: JSONObject) = StoreSettings(
    storeName = json.optString("store_name"),
    storeEmail = json.optString("store_email"),
    phoneNumber = json.optString("phone_number"),
    storeDescription = json.stringOrNull("store_description").orEmpty(),
    currency = json.optString("currency", "IDR"),
    language = json.optString("language", "id"),
    emailNotifications = json.optBoolean("email_notifications"),
    orderNotifications = json.optBoolean("order_notifications"),
    lowStockNotifications = json.optBoolean("low_stock_notifications"),
    appearanceMode = json.optString("appearance_mode", "light"),
)

/** A paginated `ApiResponse`: `data` is the list, `meta` holds `current_page`/`total_pages`. */
fun <T> parsePage(root: JSONObject, parseItem: (JSONObject) -> T): Page<T> {
    val meta = root.optJSONObject("meta")
    return Page(
        items = root.optJSONArray("data").mapObjects(parseItem),
        page = meta?.optInt("current_page", 1) ?: 1,
        totalPages = meta?.optInt("total_pages", 1) ?: 1,
    )
}

fun <T> parseList(array: JSONArray?, parseItem: (JSONObject) -> T): List<T> = array.mapObjects(parseItem)

data class Page<T>(val items: List<T>, val page: Int, val totalPages: Int) {
    val hasMore: Boolean get() = page < totalPages
}

// ── Payloads ───────────────────────────────────────────────────────────────

private fun JSONObject.putText(key: String, value: String): JSONObject = put(key, value.trim())

private fun strings(values: List<String>) = JSONArray(values.map { it.trim() }.filter { it.isNotEmpty() })

/** Lower-case words joined by "-", e.g. "Madu Hutan 500 g" → "madu-hutan-500-g". */
fun slugify(text: String): String =
    text.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

/** For create and update alike: an update overwrites exactly these fields. */
fun productPayload(draft: ProductDraft): JSONObject = JSONObject()
    .putText("name", draft.name)
    .putText("subtitle", draft.subtitle)
    .put("category_id", draft.categoryId ?: JSONObject.NULL)
    .put("product_type", draft.productType)
    .put("price", draft.price)
    .put("price_compare", draft.priceCompare)
    .put("stock", draft.stock)
    // Unique column: an empty SKU must be NULL, or a second product without one is rejected.
    .put("sku", draft.sku.trim().ifEmpty { null } ?: JSONObject.NULL)
    .put("slug", draft.slug.trim().ifEmpty { slugify(draft.name) })
    .put("weight_gram", draft.weightGram)
    .putText("discount_label", draft.discountLabel)
    .put("is_featured", draft.isFeatured)
    .putText("description", draft.description)
    .put(
        "colors",
        JSONArray(
            draft.colors.filter { it.name.isNotBlank() }.map {
                JSONObject().put("name", it.name.trim()).put("image_url", it.imageUrl.orEmpty())
            }
        ),
    )
    .put("sizes", strings(draft.sizes))
    .put("variants_chips", strings(draft.variantsChips))
    .putText("bpom_number", draft.bpomNumber)
    .putText("net_weight", draft.netWeight)
    .putText("expiry_info", draft.expiryInfo)
    .put("image_urls", JSONArray(draft.imageUrls))

fun categoryPayload(name: String, description: String, imageUrl: String?, sortOrder: Int): JSONObject = JSONObject()
    .putText("name", name)
    .putText("description", description)
    .put("image_url", imageUrl ?: JSONObject.NULL)
    .put("sort_order", sortOrder)

fun couponPayload(coupon: Coupon): JSONObject = JSONObject()
    .put("code", coupon.code.trim().uppercase())
    .put("discount_type", coupon.discountType)
    .put("discount_value", coupon.discountValue)
    .put("min_purchase", coupon.minPurchase)
    .put("max_discount", coupon.maxDiscount ?: JSONObject.NULL)
    .put("start_at", coupon.startAt.toString())
    .put("end_at", coupon.endAt.toString())
    .put("usage_limit", coupon.usageLimit ?: JSONObject.NULL)
    .put("is_active", coupon.isActive)

fun flashSalePayload(draft: FlashSaleDraft): JSONObject = JSONObject()
    .putText("name", draft.name)
    .putText("description", draft.description)
    .put("start_at", draft.startAt.toString())
    .put("end_at", draft.endAt.toString())
    .put(
        "items",
        JSONArray(
            draft.items.map {
                JSONObject().put("product_id", it.productId).put("sale_price", it.salePrice).put("stock_limit", it.stockLimit)
            }
        ),
    )

fun bannerPayload(banner: Banner): JSONObject = JSONObject()
    .put("image_url", banner.imageUrl)
    // The storefront treats "" as no link, and only a string (not null) can clear it on update.
    .put("link_url", banner.linkUrl.trim())
    .put("sort_order", banner.sortOrder)
    .put("is_active", banner.isActive)
    .put("starts_at", banner.startsAt?.toString() ?: JSONObject.NULL)
    .put("ends_at", banner.endsAt?.toString() ?: JSONObject.NULL)

fun blogPayload(draft: BlogDraft): JSONObject = JSONObject()
    .putText("title", draft.title)
    .putText("excerpt", draft.excerpt)
    .put("content", draft.content)
    .put("image_url", draft.imageUrl ?: JSONObject.NULL)
    .put("cta_product_id", draft.ctaProductId ?: JSONObject.NULL)
    .put("is_published", draft.isPublished)
    .put("published_at", draft.publishedAt.toString())

fun settingsPayload(s: StoreSettings): JSONObject = JSONObject()
    .putText("store_name", s.storeName)
    .putText("store_email", s.storeEmail)
    .putText("phone_number", s.phoneNumber)
    .putText("store_description", s.storeDescription)
    .put("currency", s.currency)
    .put("language", s.language)
    .put("email_notifications", s.emailNotifications)
    .put("order_notifications", s.orderNotifications)
    .put("low_stock_notifications", s.lowStockNotifications)
    .put("appearance_mode", s.appearanceMode)
