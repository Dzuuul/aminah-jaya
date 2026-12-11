package id.aminahjaya.cms.ui

import java.text.NumberFormat
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val indonesia = Locale("id", "ID")

fun rupiah(amount: Double): String =
    "Rp " + NumberFormat.getIntegerInstance(indonesia).format(Math.round(amount))

/** Short form for KPI tiles: Rp 12,3 jt / Rp 1,2 M. */
fun rupiahShort(amount: Double): String = when {
    amount >= 1e9 -> String.format(indonesia, "Rp %.1f M", amount / 1e9)
    amount >= 1e6 -> String.format(indonesia, "Rp %.1f jt", amount / 1e6)
    else -> rupiah(amount)
}

fun percentChange(value: Double): String = String.format(indonesia, "%+.1f%%", value)

fun number(value: Long): String = NumberFormat.getIntegerInstance(indonesia).format(value)

private val dateFormat = DateTimeFormatter.ofPattern("d MMM yyyy, HH.mm", indonesia)

/** `2026-12-10T08:15:30.123Z` → `10 Des 2026, 15.15` in the phone's time zone. */
fun orderDate(iso: String, zone: ZoneId = ZoneId.systemDefault()): String =
    runCatching { OffsetDateTime.parse(iso).atZoneSameInstant(zone).format(dateFormat) }.getOrDefault(iso)

enum class Tone { Good, Warn, Bad, Info, Neutral }

data class Badge(val text: String, val tone: Tone)

/** Statuses the API accepts (`orders.status` enum), in workflow order. */
val ORDER_STATUSES = listOf(
    "pending" to "Menunggu",
    "confirmed" to "Dikonfirmasi",
    "processing" to "Diproses",
    "shipped" to "Dikirim",
    "delivered" to "Diterima",
    "cancelled" to "Dibatalkan",
    "refunded" to "Dikembalikan",
)

/** Same rules as the web CMS order table: an unpaid order shows its payment problem. */
fun orderBadge(status: String, paymentStatus: String?): Badge {
    if (status == "pending") {
        when (paymentStatus) {
            "expired" -> return Badge("Kadaluarsa", Tone.Bad)
            "failed" -> return Badge("Gagal", Tone.Bad)
        }
    }
    return when (status) {
        "pending" -> Badge("Menunggu", Tone.Warn)
        "confirmed" -> Badge("Dikonfirmasi", Tone.Info)
        "processing" -> Badge("Diproses", Tone.Info)
        "shipped" -> Badge("Dikirim", Tone.Info)
        "delivered" -> Badge("Diterima", Tone.Good)
        "cancelled" -> Badge("Dibatalkan", Tone.Bad)
        "refunded" -> Badge("Dikembalikan", Tone.Neutral)
        else -> Badge(status, Tone.Neutral)
    }
}

fun paymentBadge(paymentStatus: String): Badge = when (paymentStatus) {
    "paid" -> Badge("Lunas", Tone.Good)
    "unpaid" -> Badge("Belum dibayar", Tone.Warn)
    "pending" -> Badge("Menunggu pembayaran", Tone.Warn)
    "failed" -> Badge("Pembayaran gagal", Tone.Bad)
    "expired" -> Badge("Pembayaran kadaluarsa", Tone.Bad)
    "refunded" -> Badge("Dana dikembalikan", Tone.Neutral)
    else -> Badge(paymentStatus, Tone.Neutral)
}

/** Same thresholds as the API's computed product status (0 / ≤15). */
fun stockBadge(stock: Int): Badge = when {
    stock <= 0 -> Badge("Habis", Tone.Bad)
    stock <= 15 -> Badge("Stok $stock", Tone.Warn)
    else -> Badge("Stok $stock", Tone.Good)
}
