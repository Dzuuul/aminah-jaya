package id.aminahjaya.cms.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.Socket
import java.net.URI
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Runs the real client against an api-cms with a throw-away database. Skipped unless
 * CMS_API_TEST_BASE (e.g. http://127.0.0.1:8091/api), CMS_API_TEST_EMAIL and
 * CMS_API_TEST_PASSWORD are set. Never point it at production: it creates and deletes data.
 */
class ApiContractTest {
    private val base = System.getenv("CMS_API_TEST_BASE")
    private val email get() = System.getenv("CMS_API_TEST_EMAIL")!!
    private val password get() = System.getenv("CMS_API_TEST_PASSWORD")!!
    private var token: String? = null
    private var expired = false
    private val api by lazy { Api({ token }, { expired = true }, base!!, ::socketTransport) }

    @Before
    fun requireServer() {
        assumeTrue("CMS_API_TEST_BASE not set", base != null)
        check(!base!!.contains("aminahjaya.com")) { "refusing to run against production" }
        runBlocking {
            token = api.login(email, password).token
        }
    }

    @Test
    fun `wrong password and missing token are rejected`() = runBlocking {
        val message = runCatching { api.login(email, "salah-banget") }.exceptionOrNull()?.message
        assertEquals("Email atau password salah", message)
        token = null
        assertEquals(Api.SESSION_ENDED, runCatching { api.orders(1) }.exceptionOrNull()?.message)
        assertTrue(expired)
    }

    @Test
    fun `dashboard, orders, customers and notifications load`() = runBlocking {
        api.dashboardStats()
        api.recentOrders()
        assertEquals(1, api.orders(1).page)
        api.customers(1)
        api.customerStats()
        api.notifications()
        assertTrue(api.unreadNotificationCount() >= 0)
    }

    @Test
    fun `an unpaid order can be marked paid once`() = runBlocking {
        // Orders come from the storefront checkout; the test database needs one unpaid pending order.
        val order = allOrders().firstOrNull { it.status == "pending" && it.paymentStatus == "unpaid" }
        assumeTrue("no unpaid pending order in the test database", order != null)
        api.markOrderPaid(order!!.id)
        val after = api.order(order.id).summary
        assertEquals("paid", after.paymentStatus)
        assertEquals("processing", after.status)
        assertEquals("Pesanan ini sudah lunas.", runCatching { api.markOrderPaid(order.id) }.exceptionOrNull()?.message)
        val invalid = runCatching { api.updateOrderStatus(order.id, "paid") }.exceptionOrNull()?.message
        assertTrue(invalid, invalid!!.startsWith("Status pesanan tidak valid"))
    }

    @Test
    fun `product lifecycle keeps every field the app edits`() = runBlocking {
        val categoryName = "Uji Kategori ${System.nanoTime()}"
        api.createCategory(categoryName, "dari tes", null, 3)
        val category = api.categories().first { it.name == categoryName }
        val name = "Produk Uji ${System.nanoTime()}"
        val draft = ProductDraft(
            name = name, subtitle = "Sub", categoryId = category.id, productType = ProductType.FASHION,
            price = 150_000, priceCompare = 200_000, stock = 7, sku = "UJI-${System.nanoTime()}", weightGram = 250,
            discountLabel = "–25%", isFeatured = true, description = "Deskripsi",
            colors = listOf(ProductColor("Merah", null), ProductColor("Biru", "https://example.com/b.jpg")),
            sizes = listOf("S", "M"), variantsChips = listOf("Original"),
            bpomNumber = "MD 1", netWeight = "250 g", expiryInfo = "12 bulan",
            imageUrls = listOf("https://example.com/1.jpg", "https://example.com/2.jpg"),
        )
        api.createProduct(draft)
        val listed = allProducts().first { it.name == name }
        assertEquals(category.name, listed.categoryName)
        assertEquals("https://example.com/1.jpg", listed.thumbnailUrl)

        val saved = api.product(listed.id)
        assertEquals(draft.copy(slug = slugify(name)), saved)

        val edited = saved.copy(price = 99_000, stock = 0, sizes = listOf("L"), productType = ProductType.FOOD,
            imageUrls = listOf("https://example.com/2.jpg"))
        api.updateProduct(listed.id, edited)
        assertEquals(edited, api.product(listed.id))

        api.updateCategory(category.id, "$categoryName 2", "ubah", "https://example.com/c.jpg", 4)
        assertEquals("https://example.com/c.jpg", api.categories().first { it.id == category.id }.imageUrl)

        api.deleteProduct(listed.id)
        assertFalse(allProducts().any { it.id == listed.id })
        api.deleteCategory(category.id)
        assertFalse(api.categories().any { it.id == category.id })
    }

    @Test
    fun `coupons, banners and flash sales round-trip`() = runBlocking {
        val start = Instant.now().truncatedTo(ChronoUnit.SECONDS)
        val coupon = Coupon(code = "uji${System.nanoTime() % 100000}", discountType = DiscountType.PERCENTAGE,
            discountValue = 10.0, minPurchase = 50_000.0, maxDiscount = 20_000.0, startAt = start,
            endAt = start.plus(7, ChronoUnit.DAYS), usageLimit = 5)
        api.createCoupon(coupon)
        val created = api.coupons(1).items.first { it.code == coupon.code.uppercase() }
        assertEquals(coupon.copy(id = created.id, code = coupon.code.uppercase()), created)
        api.updateCoupon(created.id!!, created.copy(discountType = DiscountType.FIXED, discountValue = 15_000.0, isActive = false))
        val updated = api.coupons(1).items.first { it.id == created.id }
        assertEquals(DiscountType.FIXED, updated.discountType)
        assertFalse(updated.isActive)
        api.deleteCoupon(created.id!!)
        assertFalse(api.coupons(1).items.any { it.id == created.id })

        val banner = Banner(imageUrl = "https://example.com/banner.jpg", linkUrl = "/shop", sortOrder = 2,
            startsAt = start, endsAt = start.plus(1, ChronoUnit.DAYS))
        api.createBanner(banner)
        val savedBanner = api.banners().first { it.imageUrl == banner.imageUrl }
        assertEquals(banner.copy(id = savedBanner.id), savedBanner)
        api.updateBanner(savedBanner.id!!, savedBanner.copy(isActive = false, sortOrder = 9))
        assertEquals(9, api.banners().first { it.id == savedBanner.id }.sortOrder)
        api.deleteBanner(savedBanner.id!!)
        assertFalse(api.banners().any { it.id == savedBanner.id })

        val name = "Produk Flash ${System.nanoTime()}"
        api.createProduct(ProductDraft(name = name, price = 100_000, stock = 10))
        // A second product without SKU must not collide with the first one.
        api.createProduct(ProductDraft(name = "$name B", price = 1_000, stock = 1))
        val product = allProducts().first { it.name == name }
        val sale = FlashSaleDraft("Flash Uji", "deskripsi", start, start.plus(2, ChronoUnit.HOURS),
            listOf(FlashSaleItemDraft(product.id, 80_000, 4)))
        api.createFlashSale(sale)
        val listedSale = api.flashSales(1).items.first { it.name == "Flash Uji" }
        val detail = api.flashSale(listedSale.id)
        assertEquals(start, detail.sale.startAt)
        assertEquals(80_000.0, detail.items.single().salePrice, 0.0)
        assertEquals(100_000.0, detail.items.single().originalPrice, 0.0)
        api.deleteFlashSale(listedSale.id)
        api.deleteProduct(product.id)
    }

    @Test
    fun `blogs, legal pages and settings round-trip`() = runBlocking {
        val title = "Artikel Uji ${System.nanoTime()}"
        api.createBlog(BlogDraft(title = title, excerpt = "Ringkas", content = "# Judul\n\nIsi.", isPublished = false))
        val blog = api.blogs(1).items.first { it.title == title }
        val full = api.blog(blog.id)
        assertEquals("# Judul\n\nIsi.", full.content)
        assertFalse(full.isPublished)
        api.deleteBlog(blog.id)
        assertFalse(api.blogs(1).items.any { it.id == blog.id })

        val page = api.legalPages().first()
        api.updateLegalPage(page.key, page.title, page.content + "\n\nTambahan uji.")
        assertTrue(api.legalPages().first { it.key == page.key }.content.endsWith("Tambahan uji."))
        api.updateLegalPage(page.key, page.title, page.content)

        val settings = api.settings()
        api.updateSettings(settings.copy(storeName = "Toko Uji", lowStockNotifications = !settings.lowStockNotifications))
        val changed = api.settings()
        assertEquals("Toko Uji", changed.storeName)
        assertEquals(!settings.lowStockNotifications, changed.lowStockNotifications)
        api.updateSettings(settings)
    }

    @Test
    fun `uploads are multipart and only accept media`() = runBlocking {
        val html = runCatching { api.upload("<b>x</b>".toByteArray(), "text/html", "x.html") }.exceptionOrNull()
        assertNotNull(html)
        assertTrue(html!!.message!!.contains("Tipe file tidak didukung"))
        // The test server has no real R2 bucket: reaching it proves the multipart body was accepted.
        try {
            api.upload(ByteArray(64) { it.toByte() }, "image/jpeg", "foto.jpg")
            fail("expected the fake R2 bucket to fail")
        } catch (e: ApiException) {
            assertTrue(e.message, e.message!!.contains("R2"))
        }
    }

    @Test
    fun `change password then change it back`() = runBlocking {
        val current = password
        val wrong = runCatching { api.changePassword("bukan-ini-123", "Baru-12345") }.exceptionOrNull()?.message
        assertEquals("Password saat ini salah", wrong)
        api.changePassword(current, "Baru-12345")
        api.login(email, "Baru-12345")
        api.changePassword("Baru-12345", current)
    }

    private suspend fun allOrders(): List<OrderSummary> {
        val all = mutableListOf<OrderSummary>()
        var page = 1
        do {
            val result = api.orders(page++)
            all += result.items
        } while (result.hasMore)
        return all
    }

    private suspend fun allProducts(): List<Product> {
        val all = mutableListOf<Product>()
        var page = 1
        do {
            val result = api.products(page++)
            all += result.items
        } while (result.hasMore)
        return all
    }

    /** Minimal HTTP/1.1 exchange: the desktop JDK's HttpURLConnection refuses PATCH (Android's does not). */
    private suspend fun socketTransport(call: HttpCall): HttpReply = withContext(Dispatchers.IO) {
        val url = URI(call.url)
        Socket(url.host, url.port).use { socket ->
            socket.soTimeout = 30_000
            val target = url.rawPath + (url.rawQuery?.let { "?$it" } ?: "")
            val head = buildString {
                append("${call.method} $target HTTP/1.1\r\n")
                append("Host: ${url.host}:${url.port}\r\nConnection: close\r\n")
                call.headers.forEach { (name, value) -> append("$name: $value\r\n") }
                append("Content-Length: ${call.body?.size ?: 0}\r\n\r\n")
            }
            val out = socket.getOutputStream()
            out.write(head.toByteArray())
            call.body?.let { out.write(it) }
            out.flush()
            val raw = socket.getInputStream().readBytes()
            val split = String(raw, Charsets.ISO_8859_1).indexOf("\r\n\r\n")
            val headers = String(raw, 0, split, Charsets.ISO_8859_1)
            var body = raw.copyOfRange(split + 4, raw.size)
            if (headers.lowercase().contains("transfer-encoding: chunked")) body = dechunk(body)
            HttpReply(headers.lineSequence().first().split(" ")[1].toInt(), String(body))
        }
    }

    private fun dechunk(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        var i = 0
        while (true) {
            val lineEnd = String(data, i, data.size - i, Charsets.ISO_8859_1).indexOf("\r\n") + i
            val size = String(data, i, lineEnd - i, Charsets.ISO_8859_1).substringBefore(';').trim().toInt(16)
            if (size == 0) return out.toByteArray()
            out.write(data, lineEnd + 2, size)
            i = lineEnd + 2 + size + 2
        }
    }
}
