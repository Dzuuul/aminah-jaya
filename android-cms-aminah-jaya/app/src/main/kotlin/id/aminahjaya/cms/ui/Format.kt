package id.aminahjaya.cms.ui

import id.aminahjaya.cms.data.Coupon
import id.aminahjaya.cms.data.DiscountType
import id.aminahjaya.cms.data.parseInstant
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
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

/** 12,5% — at most two decimals. */
fun percent(value: Double): String =
    NumberFormat.getNumberInstance(indonesia).apply { maximumFractionDigits = 2 }.format(value) + "%"

private val dateFormat = DateTimeFormatter.ofPattern("d MMM yyyy, HH.mm", indonesia)
private val dayFormat = DateTimeFormatter.ofPattern("d MMM yyyy", indonesia)

/** `2026-12-10T08:15:30.123Z` → `10 Des 2026, 15.15` in the phone's time zone. */
fun orderDate(iso: String, zone: ZoneId = ZoneId.systemDefault()): String =
    parseInstant(iso)?.let { dateTime(it, zone) } ?: iso

fun dateTime(instant: Instant, zone: ZoneId = ZoneId.systemDefault()): String = instant.atZone(zone).format(dateFormat)

/** `10 Des 2026`. */
fun day(iso: String, zone: ZoneId = ZoneId.systemDefault()): String =
    parseInstant(iso)?.atZone(zone)?.format(dayFormat) ?: iso

fun period(start: Instant, end: Instant, zone: ZoneId = ZoneId.systemDefault()): String =
    "${dateTime(start, zone)} – ${dateTime(end, zone)}"

/** "Baru saja", "5 mnt lalu", "3 jam lalu", "Kemarin", then the date. */
fun relativeTime(iso: String, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): String {
    val then = parseInstant(iso) ?: return iso
    val age = Duration.between(then, now)
    val days = ChronoUnit.DAYS.between(then.atZone(zone).toLocalDate(), now.atZone(zone).toLocalDate())
    return when {
        age.toMinutes() < 1 -> "Baru saja"
        age.toMinutes() < 60 -> "${age.toMinutes()} mnt lalu"
        days == 0L -> "${age.toHours()} jam lalu"
        days == 1L -> "Kemarin"
        else -> then.atZone(zone).format(dayFormat)
    }
}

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

/** Same rule as api-cms `mark_order_paid`: not yet paid, and not cancelled or refunded. */
fun canMarkPaid(status: String, paymentStatus: String?): Boolean =
    paymentStatus != null && paymentStatus !in setOf("paid", "refunded") && status !in setOf("cancelled", "refunded")

/** What the API does to the order status when it is marked paid. */
fun statusAfterPayment(status: String): String = if (status == "pending" || status == "confirmed") "processing" else status

/** Same thresholds as the API's computed product status (0 / ≤15). */
fun stockBadge(stock: Int): Badge = when {
    stock <= 0 -> Badge("Habis", Tone.Bad)
    stock <= 15 -> Badge("Stok $stock", Tone.Warn)
    else -> Badge("Stok $stock", Tone.Good)
}

/** For anything shown between two times and switched on or off: coupons, flash sales, banners. */
fun scheduleBadge(active: Boolean, start: Instant?, end: Instant?, now: Instant = Instant.now()): Badge = when {
    !active -> Badge("Nonaktif", Tone.Neutral)
    end != null && !now.isBefore(end) -> Badge("Berakhir", Tone.Bad)
    start != null && now.isBefore(start) -> Badge("Terjadwal", Tone.Warn)
    else -> Badge("Aktif", Tone.Good)
}

/** Like [scheduleBadge], and a running coupon whose uses are all taken shows that. */
fun couponBadge(coupon: Coupon, now: Instant = Instant.now()): Badge {
    val badge = scheduleBadge(coupon.isActive, coupon.startAt, coupon.endAt, now)
    val limit = coupon.usageLimit
    return if (badge.tone == Tone.Good && limit != null && coupon.usedCount >= limit) Badge("Kuota habis", Tone.Bad) else badge
}

/**
 * The product's discount label, worked out from its prices as api-cms does:
 * 175.000 against 180.000 is "-3%". Null when there is no real discount.
 */
fun discountLabel(price: Long, priceCompare: Long): String? {
    if (priceCompare <= price || priceCompare <= 0) return null
    val pct = Math.round((priceCompare - price) * 100.0 / priceCompare)
    return if (pct >= 1) "-$pct%" else null
}

/** "Diskon 10% · maks Rp 20.000" or "Potongan Rp 15.000". */
fun couponDiscount(coupon: Coupon): String =
    if (coupon.discountType == DiscountType.PERCENTAGE) {
        "Diskon ${percent(coupon.discountValue)}" + (coupon.maxDiscount?.let { " · maks ${rupiah(it)}" } ?: "")
    } else {
        "Potongan ${rupiah(coupon.discountValue)}"
    }

fun blogBadge(isPublished: Boolean, publishedAt: String?, now: Instant = Instant.now()): Badge = when {
    !isPublished -> Badge("Draf", Tone.Neutral)
    publishedAt?.let(::parseInstant)?.isAfter(now) == true -> Badge("Terjadwal", Tone.Warn)
    else -> Badge("Terbit", Tone.Good)
}

/** wa.me wants the number with country code and digits only: 0812… → 62812…. */
fun whatsappNumber(phone: String): String {
    val digits = phone.filter(Char::isDigit)
    return if (digits.startsWith("0")) "62" + digits.drop(1) else digits
}
