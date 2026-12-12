package id.aminahjaya.cms.ui

import id.aminahjaya.cms.data.Coupon
import id.aminahjaya.cms.data.DiscountType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class FormatTest {

    @Test
    fun `rupiah uses Indonesian grouping`() {
        assertEquals("Rp 185.000", rupiah(185000.0))
        assertEquals("Rp 1.250.001", rupiah(1250000.6))
        assertEquals("Rp 0", rupiah(0.0))
    }

    @Test
    fun `short rupiah for KPI tiles`() {
        assertEquals("Rp 12,5 jt", rupiahShort(12_500_000.0))
        assertEquals("Rp 1,2 M", rupiahShort(1_200_000_000.0))
        assertEquals("Rp 950.000", rupiahShort(950_000.0))
    }

    @Test
    fun `percent change keeps the sign`() {
        assertEquals("+12,5%", percentChange(12.5))
        assertEquals("-3,0%", percentChange(-3.0))
    }

    @Test
    fun `order date is shown in local time`() {
        val jakarta = ZoneId.of("Asia/Jakarta")
        assertEquals("10 Des 2026, 15.15", orderDate("2026-12-10T08:15:30.123456Z", jakarta))
        assertEquals("not a date", orderDate("not a date", jakarta))
    }

    @Test
    fun `unpaid pending order shows payment problem`() {
        assertEquals(Badge("Kadaluarsa", Tone.Bad), orderBadge("pending", "expired"))
        assertEquals(Badge("Gagal", Tone.Bad), orderBadge("pending", "failed"))
        assertEquals(Badge("Menunggu", Tone.Warn), orderBadge("pending", "unpaid"))
        assertEquals(Badge("Dikirim", Tone.Info), orderBadge("shipped", "paid"))
    }

    @Test
    fun `status list matches the API enum`() {
        assertEquals(
            listOf("pending", "confirmed", "processing", "shipped", "delivered", "cancelled", "refunded"),
            ORDER_STATUSES.map { it.first },
        )
    }

    @Test
    fun `stock badge follows API thresholds`() {
        assertEquals(Tone.Bad, stockBadge(0).tone)
        assertEquals(Tone.Warn, stockBadge(15).tone)
        assertEquals(Tone.Good, stockBadge(16).tone)
    }

    private val now = Instant.parse("2026-12-11T10:00:00Z")
    private val jakarta = ZoneId.of("Asia/Jakarta")

    @Test
    fun `schedule badge follows active flag and time window`() {
        val hour = 3600L
        assertEquals("Nonaktif", scheduleBadge(false, null, null, now).text)
        assertEquals("Aktif", scheduleBadge(true, null, null, now).text)
        assertEquals("Terjadwal", scheduleBadge(true, now.plusSeconds(hour), null, now).text)
        assertEquals("Berakhir", scheduleBadge(true, null, now, now).text)
        assertEquals("Aktif", scheduleBadge(true, now.minusSeconds(hour), now.plusSeconds(hour), now).text)
    }

    @Test
    fun `coupon text and badge`() {
        val coupon = Coupon(code = "HEMAT", discountValue = 12.5, maxDiscount = 20_000.0,
            startAt = now.minusSeconds(60), endAt = now.plusSeconds(60), usageLimit = 5, usedCount = 5)
        assertEquals("Diskon 12,5% · maks Rp 20.000", couponDiscount(coupon))
        assertEquals("Potongan Rp 15.000", couponDiscount(coupon.copy(discountType = DiscountType.FIXED, discountValue = 15_000.0)))
        assertEquals("Kuota habis", couponBadge(coupon, now).text)
        assertEquals("Aktif", couponBadge(coupon.copy(usageLimit = null), now).text)
        assertEquals("Nonaktif", couponBadge(coupon.copy(isActive = false), now).text)
        assertEquals("Berakhir", couponBadge(coupon.copy(endAt = now), now).text)
    }

    @Test
    fun `relative time in Indonesian`() {
        assertEquals("Baru saja", relativeTime("2026-12-11T09:59:30Z", now, jakarta))
        assertEquals("5 mnt lalu", relativeTime("2026-12-11T09:55:00Z", now, jakarta))
        assertEquals("3 jam lalu", relativeTime("2026-12-11T07:00:00Z", now, jakarta))
        assertEquals("Kemarin", relativeTime("2026-12-10T09:00:00Z", now, jakarta))
        assertEquals("1 Des 2026", relativeTime("2026-12-01T09:00:00Z", now, jakarta))
        assertEquals("bukan tanggal", relativeTime("bukan tanggal", now, jakarta))
    }

    @Test
    fun `blog badge and whatsapp number`() {
        assertEquals("Draf", blogBadge(false, null, now).text)
        assertEquals("Terjadwal", blogBadge(true, "2026-12-12T00:00:00Z", now).text)
        assertEquals("Terbit", blogBadge(true, "2026-12-01T00:00:00Z", now).text)
        assertEquals("6281234567890", whatsappNumber("0812-3456-7890"))
        assertEquals("6281234567890", whatsappNumber("+62 812 3456 7890"))
    }

    @Test
    fun `discount label comes from the prices like api-cms`() {
        assertEquals("-3%", discountLabel(175_000, 180_000))
        assertEquals("-17%", discountLabel(5_000, 6_000))
        assertEquals("-30%", discountLabel(70_000, 100_000))
        assertEquals(null, discountLabel(175_000, 0))
        assertEquals(null, discountLabel(175_000, 175_000))
        assertEquals(null, discountLabel(180_000, 175_000))
        assertEquals(null, discountLabel(199_500, 200_000))
    }

    @Test
    fun `mark paid follows the API rule`() {
        assertEquals(true, canMarkPaid("pending", "unpaid"))
        assertEquals(true, canMarkPaid("shipped", "failed"))
        assertEquals(false, canMarkPaid("pending", "paid"))
        assertEquals(false, canMarkPaid("cancelled", "unpaid"))
        assertEquals(false, canMarkPaid("refunded", "unpaid"))
        assertEquals(false, canMarkPaid("pending", null))
        assertEquals("processing", statusAfterPayment("pending"))
        assertEquals("processing", statusAfterPayment("confirmed"))
        assertEquals("shipped", statusAfterPayment("shipped"))
    }
}
