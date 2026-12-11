package id.aminahjaya.cms.data

import org.json.JSONArray
import org.json.JSONObject

// Mirrors api-cms (src/models/mod.rs). Parsers are plain functions so they can be unit-tested.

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

data class Product(
    val id: String,
    val name: String,
    val categoryName: String,
    val price: Double,
    val stock: Int,
    val sku: String?,
    val thumbnailUrl: String?,
)

data class Page<T>(val items: List<T>, val page: Int, val totalPages: Int) {
    val hasMore: Boolean get() = page < totalPages
}

/** `optString` turns JSON null into the text "null"; this does not. */
internal fun JSONObject.stringOrNull(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }

/** Money arrives as a number, or as a string for `rust_decimal::Decimal` fields (orders.grand_total). */
internal fun JSONObject.money(key: String): Double = when (val v = opt(key)) {
    is Number -> v.toDouble()
    is String -> v.toDoubleOrNull() ?: 0.0
    else -> 0.0
}

private inline fun <T> JSONArray?.mapObjects(transform: (JSONObject) -> T): List<T> =
    if (this == null) emptyList() else List(length()) { transform(getJSONObject(it)) }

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

fun parseProduct(json: JSONObject) = Product(
    id = json.getString("id"),
    name = json.optString("name"),
    categoryName = json.optString("category_name"),
    price = json.money("price"),
    stock = json.optInt("stock"),
    sku = json.stringOrNull("sku"),
    thumbnailUrl = json.stringOrNull("thumbnail_url"),
)

fun parseOrderList(json: JSONArray?): List<OrderSummary> = json.mapObjects(::parseOrderSummary)

/** A paginated `ApiResponse`: `data` is the list, `meta` holds `current_page`/`total_pages`. */
fun <T> parsePage(root: JSONObject, parseItem: (JSONObject) -> T): Page<T> {
    val meta = root.optJSONObject("meta")
    return Page(
        items = root.optJSONArray("data").mapObjects(parseItem),
        page = meta?.optInt("current_page", 1) ?: 1,
        totalPages = meta?.optInt("total_pages", 1) ?: 1,
    )
}
