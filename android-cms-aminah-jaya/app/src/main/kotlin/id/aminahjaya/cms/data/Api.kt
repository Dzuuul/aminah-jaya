package id.aminahjaya.cms.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/** The same api-cms (and database) the web CMS uses. */
const val API_BASE = "https://api.aminahjaya.com/api"

class ApiException(message: String) : Exception(message)

class LoginResult(val token: String, val user: AdminUser)

class HttpCall(val method: String, val url: String, val headers: Map<String, String>, val body: ByteArray?)

class HttpReply(val code: Int, val body: String)

/**
 * api-cms client. [token] supplies the admin token for each request; [onSessionExpired] runs when the
 * API rejects it (HTTP 401). [transport] performs the HTTP exchange and may throw [IOException].
 */
class Api(
    private val token: () -> String?,
    private val onSessionExpired: () -> Unit,
    private val baseUrl: String = API_BASE,
    private val transport: suspend (HttpCall) -> HttpReply = ::sendWithUrlConnection,
) {

    suspend fun login(email: String, password: String): LoginResult {
        val data = request("POST", "/auth/login", JSONObject().put("email", email).put("password", password), auth = false)
            .getJSONObject("data")
        return LoginResult(data.getString("token"), parseAdminUser(data.getJSONObject("user")))
    }

    suspend fun changePassword(current: String, new: String) {
        request("PATCH", "/auth/password", JSONObject().put("current_password", current).put("new_password", new))
    }

    // ── Dashboard & orders ───────────────────────────────────────────────

    suspend fun dashboardStats(): DashboardStats =
        parseDashboardStats(request("GET", "/dashboard/stats").getJSONObject("data"))

    suspend fun recentOrders(): List<OrderSummary> =
        parseOrderList(request("GET", "/dashboard/recent-orders").optJSONArray("data"))

    suspend fun orders(page: Int, limit: Int = 20): Page<OrderSummary> =
        parsePage(request("GET", "/orders?page=$page&limit=$limit"), ::parseOrderSummary)

    suspend fun order(id: String): OrderDetail =
        parseOrderDetail(request("GET", "/orders/$id").getJSONObject("data"))

    suspend fun updateOrderStatus(id: String, status: String) {
        request("PATCH", "/orders/$id/status", JSONObject().put("status", status))
    }

    /** Manual payment confirmation: payment becomes paid, a waiting order moves to processing. */
    suspend fun markOrderPaid(id: String) {
        request("PATCH", "/orders/$id/mark-paid")
    }

    // ── Catalog ──────────────────────────────────────────────────────────

    suspend fun products(page: Int, limit: Int = 50): Page<Product> =
        parsePage(request("GET", "/products?page=$page&limit=$limit"), ::parseProduct)

    suspend fun product(id: String): ProductDraft =
        parseProductDraft(request("GET", "/products/$id").getJSONObject("data"))

    suspend fun createProduct(draft: ProductDraft) {
        request("POST", "/products", productPayload(draft))
    }

    suspend fun updateProduct(id: String, draft: ProductDraft) {
        request("PATCH", "/products/$id", productPayload(draft))
    }

    /** The quick edit from the list: only price and stock change. */
    suspend fun updatePriceAndStock(id: String, price: Long, stock: Int) {
        request("PATCH", "/products/$id", JSONObject().put("price", price).put("stock", stock))
    }

    /** The API hides the product (status inactive); orders that reference it stay intact. */
    suspend fun deleteProduct(id: String) {
        request("DELETE", "/products/$id")
    }

    suspend fun categories(): List<Category> =
        parseList(request("GET", "/categories").optJSONArray("data"), ::parseCategory)

    suspend fun createCategory(name: String, description: String, imageUrl: String?, sortOrder: Int) {
        request("POST", "/categories", categoryPayload(name, description, imageUrl, sortOrder))
    }

    suspend fun updateCategory(id: String, name: String, description: String, imageUrl: String?, sortOrder: Int) {
        request("PATCH", "/categories/$id", categoryPayload(name, description, imageUrl, sortOrder))
    }

    suspend fun deleteCategory(id: String) {
        request("DELETE", "/categories/$id")
    }

    /** Uploads an image to R2 and returns its public URL. */
    suspend fun upload(bytes: ByteArray, mimeType: String, fileName: String): String {
        val boundary = "----aminah" + UUID.randomUUID().toString().replace("-", "")
        val head = "--$boundary\r\n" +
            "Content-Disposition: form-data; name=\"file\"; filename=\"$fileName\"\r\n" +
            "Content-Type: $mimeType\r\n\r\n"
        val body = head.toByteArray() + bytes + "\r\n--$boundary--\r\n".toByteArray()
        val json = interpret(send("POST", "/upload", body, "multipart/form-data; boundary=$boundary", token()), auth = true)
        return json.getJSONObject("data").getString("url")
    }

    // ── Customers & notifications ────────────────────────────────────────

    suspend fun customers(page: Int, limit: Int = 30): Page<Customer> =
        parsePage(request("GET", "/customers?page=$page&limit=$limit"), ::parseCustomer)

    suspend fun customerStats(): CustomerStats =
        parseCustomerStats(request("GET", "/customers/stats").getJSONObject("data"))

    suspend fun customer(id: String): Customer =
        parseCustomer(request("GET", "/customers/$id").getJSONObject("data"))

    /** The 50 newest. */
    suspend fun notifications(): List<Notification> =
        parseList(request("GET", "/notifications").optJSONArray("data"), ::parseNotification)

    suspend fun unreadNotificationCount(): Int =
        request("GET", "/notifications/unread-count").optInt("count")

    suspend fun markNotificationRead(id: Int) {
        request("PATCH", "/notifications/$id/read")
    }

    // ── Marketing ────────────────────────────────────────────────────────

    suspend fun coupons(page: Int, limit: Int = 30): Page<Coupon> =
        parsePage(request("GET", "/coupons?page=$page&limit=$limit"), ::parseCoupon)

    suspend fun createCoupon(coupon: Coupon) {
        request("POST", "/coupons", couponPayload(coupon))
    }

    suspend fun updateCoupon(id: String, coupon: Coupon) {
        request("PATCH", "/coupons/$id", couponPayload(coupon))
    }

    suspend fun deleteCoupon(id: String) {
        request("DELETE", "/coupons/$id")
    }

    suspend fun flashSales(page: Int, limit: Int = 30): Page<FlashSale> =
        parsePage(request("GET", "/flash-sales?page=$page&limit=$limit"), ::parseFlashSale)

    suspend fun flashSale(id: String): FlashSaleDetail =
        parseFlashSaleDetail(request("GET", "/flash-sales/$id").getJSONObject("data"))

    suspend fun createFlashSale(draft: FlashSaleDraft) {
        request("POST", "/flash-sales", flashSalePayload(draft))
    }

    suspend fun deleteFlashSale(id: String) {
        request("DELETE", "/flash-sales/$id")
    }

    /** Every banner, including inactive and scheduled ones. */
    suspend fun banners(): List<Banner> =
        parseList(request("GET", "/banners/all").optJSONArray("data"), ::parseBanner)

    suspend fun createBanner(banner: Banner) {
        request("POST", "/banners", bannerPayload(banner))
    }

    suspend fun updateBanner(id: String, banner: Banner) {
        request("PATCH", "/banners/$id", bannerPayload(banner))
    }

    suspend fun deleteBanner(id: String) {
        request("DELETE", "/banners/$id")
    }

    // ── Content & settings ───────────────────────────────────────────────

    suspend fun blogs(page: Int, limit: Int = 20): Page<Blog> =
        parsePage(request("GET", "/blogs?page=$page&limit=$limit"), ::parseBlog)

    suspend fun blog(id: String): Blog = parseBlog(request("GET", "/blogs/$id").getJSONObject("data"))

    suspend fun createBlog(draft: BlogDraft) {
        request("POST", "/blogs", blogPayload(draft))
    }

    suspend fun deleteBlog(id: String) {
        request("DELETE", "/blogs/$id")
    }

    suspend fun legalPages(): List<LegalPage> =
        parseList(request("GET", "/legal").optJSONArray("data"), ::parseLegalPage)

    suspend fun updateLegalPage(key: String, title: String, content: String) {
        request("PATCH", "/legal/$key", JSONObject().put("title_id", title.trim()).put("content_id", content))
    }

    suspend fun settings(): StoreSettings = parseSettings(request("GET", "/settings").getJSONObject("data"))

    suspend fun updateSettings(settings: StoreSettings) {
        request("PATCH", "/settings", settingsPayload(settings))
    }

    // ── Transport ────────────────────────────────────────────────────────

    /** Returns the whole response object; runs on the caller's dispatcher apart from the I/O. */
    private suspend fun request(
        method: String,
        path: String,
        body: JSONObject? = null,
        auth: Boolean = true,
    ): JSONObject {
        val bytes = body?.toString()?.toByteArray()
        val type = if (body != null) "application/json; charset=utf-8" else null
        return interpret(send(method, path, bytes, type, if (auth) token() else null), auth)
    }

    private fun interpret(reply: HttpReply, auth: Boolean): JSONObject {
        val code = reply.code
        val text = reply.body
        val json = try { JSONObject(text) } catch (_: JSONException) { null }

        if (code == 401) {
            if (!auth) throw ApiException("Email atau password salah")
            onSessionExpired()
            throw ApiException(SESSION_ENDED)
        }
        if (code !in 200..299 || json?.optBoolean("success") != true) {
            // Some handlers answer with plain text (e.g. "Invalid status value").
            val message = json?.optString("message")?.takeIf { it.isNotBlank() }
                ?: text.takeIf { it.isNotBlank() && it.length < 200 }
                ?: "Server error ($code)"
            throw ApiException(message)
        }
        return json
    }

    private suspend fun send(method: String, path: String, body: ByteArray?, contentType: String?, token: String?): HttpReply {
        val headers = buildMap {
            put("Accept", "application/json")
            token?.let { put("Authorization", "Bearer $it") }
            contentType?.let { put("Content-Type", it) }
        }
        return try {
            transport(HttpCall(method, baseUrl + path, headers, body))
        } catch (_: IOException) {
            throw ApiException("Tidak bisa terhubung ke server. Periksa koneksi internet.")
        }
    }

    companion object {
        const val SESSION_ENDED = "Sesi berakhir. Silakan masuk lagi."
    }
}

/** Android's HttpURLConnection (OkHttp underneath) supports every method the API uses, PATCH included. */
suspend fun sendWithUrlConnection(call: HttpCall): HttpReply = withContext(Dispatchers.IO) {
    val conn = (URL(call.url).openConnection() as HttpURLConnection).apply {
        requestMethod = call.method
        connectTimeout = 15_000
        readTimeout = 60_000
        call.headers.forEach { (name, value) -> setRequestProperty(name, value) }
        if (call.body != null) {
            doOutput = true
            setFixedLengthStreamingMode(call.body.size)
        }
    }
    try {
        call.body?.let { body -> conn.outputStream.use { it.write(body) } }
        val code = conn.responseCode
        val text = (if (code >= 400) conn.errorStream else conn.inputStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        HttpReply(code, text)
    } finally {
        conn.disconnect()
    }
}
