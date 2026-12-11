package id.aminahjaya.cms.ui

import org.junit.Assert.assertEquals
import org.junit.Test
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
}
