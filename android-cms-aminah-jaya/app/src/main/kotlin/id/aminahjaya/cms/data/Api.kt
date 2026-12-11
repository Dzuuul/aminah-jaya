package id.aminahjaya.cms.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** The same api-cms (and database) the web CMS uses. */
const val API_BASE = "https://api.aminahjaya.com/api"

class ApiException(message: String) : Exception(message)

class Api(private val session: Session) {

    suspend fun login(email: String, password: String) {
        val data = request("POST", "/auth/login", JSONObject().put("email", email).put("password", password), auth = false)
            .getJSONObject("data")
        session.start(data.getString("token"), parseAdminUser(data.getJSONObject("user")))
    }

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

    suspend fun products(page: Int, limit: Int = 50): Page<Product> =
        parsePage(request("GET", "/products?page=$page&limit=$limit"), ::parseProduct)

    /** Only price and stock are sent; the API leaves every other field (images, variants) as it is. */
    suspend fun updateProductPriceStock(id: String, price: Long, stock: Int) {
        request("PATCH", "/products/$id", JSONObject().put("price", price).put("stock", stock))
    }

    /** Returns the whole `ApiResponse` object; runs on the caller's dispatcher apart from the I/O. */
    private suspend fun request(
        method: String,
        path: String,
        body: JSONObject? = null,
        auth: Boolean = true,
    ): JSONObject {
        val token = if (auth) session.token else null
        val (code, text) = send(method, path, body, token)
        val json = try { JSONObject(text) } catch (_: JSONException) { null }

        if (code == 401) {
            if (!auth) throw ApiException("Email atau password salah")
            session.end(SESSION_ENDED)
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

    private suspend fun send(method: String, path: String, body: JSONObject?, token: String?): Pair<Int, String> =
        withContext(Dispatchers.IO) {
            val conn = (URL(API_BASE + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/json")
                token?.let { setRequestProperty("Authorization", "Bearer $it") }
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
            }
            try {
                body?.let { conn.outputStream.use { out -> out.write(it.toString().toByteArray()) } }
                val code = conn.responseCode
                val text = (if (code >= 400) conn.errorStream else conn.inputStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                code to text
            } catch (_: IOException) {
                throw ApiException("Tidak bisa terhubung ke server. Periksa koneksi internet.")
            } finally {
                conn.disconnect()
            }
        }

    private companion object {
        const val SESSION_ENDED = "Sesi berakhir. Silakan masuk lagi."
    }
}
