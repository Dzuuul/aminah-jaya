package id.aminahjaya.cms.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fixtures follow how api-cms serializes its structs (serde defaults: Decimal as string, Option as null). */
class ModelsTest {

    @Test
    fun `order list page parses Decimal total sent as string`() {
        val root = JSONObject(
            """
            {"success":true,"message":"OK","errors":null,
             "meta":{"current_page":1,"total_pages":3,"total_items":45,"items_per_page":20},
             "data":[{"id":"5a1d1f1e-0000-4000-8000-000000000001","order_number":"AJ-20261210-0001",
                      "customer_name":"Siti Aminah","product_name":"Madu Hutan 500 g",
                      "grand_total":"185000.00","status":"pending","payment_status":"expired",
                      "ordered_at":"2026-12-10T08:15:30.123456Z","items":[]}]}
            """
        )
        val page = parsePage(root, ::parseOrderSummary)
        assertEquals(1, page.items.size)
        assertTrue(page.hasMore)
        val order = page.items.single()
        assertEquals(185000.0, order.grandTotal, 0.0)
        assertEquals("expired", order.paymentStatus)
        assertEquals("AJ-20261210-0001", order.orderNumber)
    }

    @Test
    fun `recent orders have numeric total and no payment status`() {
        val orders = parseOrderList(
            JSONObject(
                """{"data":[{"id":"a","order_number":"AJ-1","customer_name":"Budi","product_name":"Kurma",
                   "grand_total":99000.5,"status":"shipped","ordered_at":"2026-12-09T01:00:00Z"}]}"""
            ).getJSONArray("data")
        )
        assertEquals(99000.5, orders.single().grandTotal, 0.0)
        assertNull(orders.single().paymentStatus)
    }

    @Test
    fun `order detail parses items and null variant`() {
        val detail = parseOrderDetail(
            JSONObject(
                """{"id":"o1","order_number":"AJ-2","customer_name":"Rina","product_name":"Teh",
                   "grand_total":"60000","status":"confirmed","payment_status":"paid","ordered_at":"2026-12-09T01:00:00Z",
                   "items":[{"id":"i1","product_id":"p1","product_name":"Teh Hijau","variant_label":null,
                             "quantity":2,"unit_price":30000.0,"subtotal":60000.0}]}"""
            )
        )
        val item = detail.items.single()
        assertEquals("Teh Hijau", item.productName)
        assertNull(item.variantLabel)
        assertEquals(2, item.quantity)
        assertEquals(60000.0, item.subtotal, 0.0)
        assertEquals(60000.0, detail.summary.grandTotal, 0.0)
    }

    @Test
    fun `product parses nullable sku and thumbnail`() {
        val page = parsePage(
            JSONObject(
                """{"success":true,"meta":{"current_page":2,"total_pages":2},
                   "data":[{"id":"p1","name":"Minyak Zaitun","category_name":"Uncategorized","price":125000.0,
                            "stock":12,"sku":null,"thumbnail_url":null,"status":"Low Stock"}]}"""
            ),
            ::parseProduct,
        )
        val product = page.items.single()
        assertNull(product.sku)
        assertNull(product.thumbnailUrl)
        assertEquals(12, product.stock)
        assertFalse(page.hasMore)
    }

    @Test
    fun `dashboard stats parse`() {
        val stats = parseDashboardStats(
            JSONObject(
                """{"total_revenue":12500000.0,"total_orders":156,"new_customers":12,"stock_items":340,
                   "revenue_change":12.5,"orders_change":-3.0,"customers_change":0.0,"stock_change":1.25}"""
            )
        )
        assertEquals(12_500_000.0, stats.totalRevenue, 0.0)
        assertEquals(156L, stats.totalOrders)
        assertEquals(-3.0, stats.ordersChange, 0.0)
    }

    @Test
    fun `missing meta means a single page`() {
        val page = parsePage(JSONObject("""{"data":[]}"""), ::parseProduct)
        assertEquals(1, page.page)
        assertFalse(page.hasMore)
    }

    @Test
    fun `notification link to an order exposes the order id`() {
        val id = "3f2b1c4d-5e6f-4a7b-8c9d-0e1f2a3b4c5d"
        val withLink = parseNotification(JSONObject("""{"id":7,"title":"Pesanan baru","message":"m","type":"order","is_read":false,"link":"/orders/$id","created_at":"2026-12-11T10:00:00Z"}"""))
        assertEquals(id, withLink.orderId)
        val without = parseNotification(JSONObject("""{"id":8,"title":"t","message":"m","type":"info","is_read":true,"link":null,"created_at":"2026-12-11T10:00:00Z"}"""))
        assertNull(without.link)
        assertNull(without.orderId)
    }

    @Test
    fun `product payload makes a slug and sends a blank SKU as null`() {
        val payload = productPayload(ProductDraft(name = "  Madu Hutan 500 g ", price = 85_000, sku = "  "))
        assertEquals("madu-hutan-500-g", payload.getString("slug"))
        assertEquals("Madu Hutan 500 g", payload.getString("name"))
        assertTrue(payload.isNull("sku"))
        assertTrue(payload.isNull("category_id"))
        // Rich storefront content is never sent, so an update keeps it.
        assertFalse(payload.has("ingredients"))
        assertFalse(payload.has("benefits"))
    }

    @Test
    fun `banner payload sends an empty link so an update can clear it`() {
        val payload = bannerPayload(Banner(imageUrl = "https://example.com/b.jpg", linkUrl = "  "))
        assertEquals("", payload.getString("link_url"))
        assertTrue(payload.isNull("starts_at"))
    }
}
