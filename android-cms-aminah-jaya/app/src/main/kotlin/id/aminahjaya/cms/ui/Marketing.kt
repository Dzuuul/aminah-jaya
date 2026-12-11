package id.aminahjaya.cms.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.aminahjaya.cms.data.Banner
import id.aminahjaya.cms.data.Coupon
import id.aminahjaya.cms.data.DiscountType
import id.aminahjaya.cms.data.FlashSale
import id.aminahjaya.cms.data.FlashSaleDetail
import id.aminahjaya.cms.data.FlashSaleDraft
import id.aminahjaya.cms.data.FlashSaleItemDraft
import id.aminahjaya.cms.data.Product
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

// ── Coupons ────────────────────────────────────────────────────────────────

@Composable
fun CouponsRoute(app: AppContext) {
    val coupons = app.stores.coupons
    LaunchedEffect(Unit) { coupons.refresh() }
    val refresh = { app.scope.launch { coupons.refresh() }; Unit }
    ListScreen(
        "Kupon",
        app::back,
        refreshing = coupons.loading && coupons.loaded,
        onRefresh = refresh,
        addLabel = "Kupon",
        onAdd = { app.open(Route.CouponEdit(null)) },
    ) {
        pagedItems(
            coupons,
            coupons.items,
            key = { it.id.orEmpty() },
            empty = "Belum ada kupon. Ketuk + Kupon untuk membuat.",
            onRefresh = refresh,
            onLoadMore = { app.scope.launch { coupons.loadMore() } },
        ) { coupon -> CouponRow(coupon) { app.open(Route.CouponEdit(coupon)) } }
    }
}

@Composable
fun CouponRow(coupon: Coupon, onClick: () -> Unit) {
    Tile(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                Text(
                    coupon.code,
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Palette.Butter)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            StatusBadge(couponBadge(coupon))
        }
        Text(couponDiscount(coupon), fontWeight = FontWeight.SemiBold)
        val usage = coupon.usageLimit?.let { "Dipakai ${coupon.usedCount}/$it" } ?: "Dipakai ${coupon.usedCount}×"
        Text(
            listOfNotNull(coupon.minPurchase.takeIf { it > 0 }?.let { "Min. belanja ${rupiah(it)}" }, usage).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = Palette.Muted,
        )
        Text(period(coupon.startAt, coupon.endAt), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
    }
}

/** Starts now, runs 30 days to the end of that day. */
fun newCoupon(zone: ZoneId = ZoneId.systemDefault()): Coupon = Coupon(
    startAt = Instant.now().truncatedTo(ChronoUnit.MINUTES),
    endAt = LocalDate.now(zone).plusDays(30).atTime(23, 59).atZone(zone).toInstant(),
)

@Composable
fun CouponFormRoute(app: AppContext, coupon: Coupon?) {
    val task = app.rememberTask()
    val id = coupon?.id
    CouponForm(
        initial = coupon ?: remember { newCoupon() },
        saving = task.busy,
        notify = app::notify,
        onBack = app::back,
        onSave = { draft ->
            task.run(if (id == null) "Kupon dibuat" else "Kupon disimpan") {
                if (id == null) app.api.createCoupon(draft) else app.api.updateCoupon(id, draft)
                app.back()
                app.reload({ app.stores.coupons.refresh() })
            }
        },
        onDelete = id?.let {
            {
                task.run("Kupon dihapus") {
                    app.api.deleteCoupon(it)
                    app.back()
                    app.reload({ app.stores.coupons.refresh() })
                }
            }
        },
    )
}

@Composable
fun CouponForm(
    initial: Coupon,
    saving: Boolean,
    notify: (String) -> Unit,
    onBack: () -> Unit,
    onSave: (Coupon) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val isNew = initial.id == null
    var draft by remember { mutableStateOf(initial) }
    var showErrors by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val percentage = draft.discountType == DiscountType.PERCENTAGE

    // The API keeps a limit it already has when sent none, so an edit cannot remove one.
    val maxLocked = !isNew && initial.maxDiscount != null
    val usageLocked = !isNew && initial.usageLimit != null
    val codeError = draft.code.isBlank()
    val valueError = draft.discountValue <= 0 || (percentage && draft.discountValue > 100)
    val maxError = percentage && maxLocked && draft.maxDiscount == null
    val usageError = usageLocked && draft.usageLimit == null
    val periodError = !draft.endAt.isAfter(draft.startAt)
    val invalid = codeError || valueError || maxError || usageError || periodError

    StackScreen(
        title = if (isNew) "Kupon Baru" else "Edit Kupon",
        onBack = onBack,
        busy = saving,
        dirty = draft != initial,
        action = onDelete?.let { { DeleteAction(enabled = !saving) { confirmDelete = true } } },
        bottomBar = {
            SaveBar(if (isNew) "Buat Kupon" else "Simpan Perubahan", enabled = isNew || draft != initial, busy = saving) {
                if (invalid) {
                    showErrors = true
                    notify("Periksa kolom yang ditandai merah.")
                } else {
                    onSave(draft)
                }
            }
        },
    ) {
        item(key = "code") {
            Section("Kode & diskon") {
                TextInput(
                    "Kode kupon",
                    draft.code,
                    { v -> draft = draft.copy(code = v.uppercase().filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(30)) },
                    capitalization = KeyboardCapitalization.Characters,
                    placeholder = "Contoh: HEMAT10",
                    isError = showErrors && codeError,
                    supporting = if (showErrors && codeError) "Wajib diisi" else "Huruf besar, angka, - atau _",
                )
                ChoiceChips(
                    listOf(DiscountType.PERCENTAGE to "Persen (%)", DiscountType.FIXED to "Potongan (Rp)"),
                    draft.discountType,
                    { draft = draft.copy(discountType = it) },
                    label = "Jenis diskon",
                )
                // Separate fields per type, so switching type starts from a clean number.
                key(draft.discountType) {
                    NumberInput(
                        if (percentage) "Besar diskon" else "Nominal potongan",
                        Math.round(draft.discountValue),
                        { draft = draft.copy(discountValue = it.toDouble()) },
                        prefix = if (percentage) null else "Rp ",
                        suffix = if (percentage) "%" else null,
                        maxDigits = if (percentage) 3 else 12,
                        isError = showErrors && valueError,
                        supporting = {
                            when {
                                showErrors && valueError -> if (percentage) "Isi 1–100" else "Wajib diisi"
                                !percentage && it > 0 -> rupiah(it.toDouble())
                                else -> null
                            }
                        },
                    )
                }
                if (percentage) {
                    NumberInput(
                        "Maks. potongan",
                        Math.round(draft.maxDiscount ?: 0.0),
                        { draft = draft.copy(maxDiscount = it.takeIf { v -> v > 0 }?.toDouble()) },
                        prefix = "Rp ",
                        isError = showErrors && maxError,
                        supporting = {
                            when {
                                maxLocked -> "Sudah diatur: bisa diubah, tidak bisa dikosongkan"
                                it > 0 -> rupiah(it.toDouble())
                                else -> "Kosongkan jika tanpa batas"
                            }
                        },
                    )
                }
                NumberInput(
                    "Min. belanja",
                    Math.round(draft.minPurchase),
                    { draft = draft.copy(minPurchase = it.toDouble()) },
                    prefix = "Rp ",
                    supporting = { if (it > 0) rupiah(it.toDouble()) else "Kosongkan jika tanpa minimum" },
                )
            }
        }
        item(key = "period") {
            Section("Masa berlaku") {
                DateTimeInput("Mulai", draft.startAt, { draft = draft.copy(startAt = it) })
                DateTimeInput("Berakhir", draft.endAt, { draft = draft.copy(endAt = it) }, isError = showErrors && periodError)
                if (showErrors && periodError) Text("Waktu berakhir harus setelah waktu mulai.", color = Palette.BadDeep, style = MaterialTheme.typography.bodySmall)
            }
        }
        item(key = "usage") {
            Section("Pemakaian") {
                NumberInput(
                    "Batas pemakaian",
                    draft.usageLimit?.toLong() ?: 0L,
                    { draft = draft.copy(usageLimit = it.takeIf { v -> v > 0 }?.toInt()) },
                    suffix = "kali",
                    maxDigits = 7,
                    isError = showErrors && usageError,
                    supporting = { if (usageLocked) "Sudah diatur: bisa diubah, tidak bisa dikosongkan" else "Kosongkan jika tanpa batas" },
                )
                if (!isNew) InfoLine("Sudah dipakai", "${initial.usedCount} kali")
                SwitchRow("Aktif", draft.isActive, { draft = draft.copy(isActive = it) }, description = "Kupon nonaktif tidak bisa dipakai pembeli")
            }
        }
    }

    if (confirmDelete && onDelete != null) {
        ConfirmDialog("Hapus kupon?", "Kupon ${initial.code} akan dihapus permanen.", "Hapus", onConfirm = onDelete, onDismiss = { confirmDelete = false })
    }
}

// ── Flash sales ────────────────────────────────────────────────────────────

@Composable
fun FlashSalesRoute(app: AppContext) {
    val sales = app.stores.flashSales
    LaunchedEffect(Unit) { sales.refresh() }
    val refresh = { app.scope.launch { sales.refresh() }; Unit }
    ListScreen(
        "Flash Sale",
        app::back,
        refreshing = sales.loading && sales.loaded,
        onRefresh = refresh,
        addLabel = "Flash sale",
        onAdd = { app.open(Route.FlashSaleNew) },
    ) {
        pagedItems(
            sales,
            sales.items,
            key = { it.id },
            empty = "Belum ada flash sale.",
            onRefresh = refresh,
            onLoadMore = { app.scope.launch { sales.loadMore() } },
        ) { sale -> FlashSaleRow(sale) { app.open(Route.FlashSaleDetail(sale.id)) } }
    }
}

@Composable
fun FlashSaleRow(sale: FlashSale, onClick: () -> Unit) {
    Tile(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(sale.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            StatusBadge(scheduleBadge(sale.isActive, sale.startAt, sale.endAt))
        }
        sale.description?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.InkLight, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        Text(period(sale.startAt, sale.endAt), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
    }
}

@Composable
fun FlashSaleDetailRoute(app: AppContext, id: String) {
    val detail = rememberLoader(id) { app.api.flashSale(id) }
    val task = app.rememberTask()
    FlashSaleDetailScreen(
        detail = detail.state,
        deleting = task.busy,
        onBack = app::back,
        onRetry = { app.scope.launch { detail.load() } },
        onDelete = {
            task.run("Flash sale dihapus") {
                app.api.deleteFlashSale(id)
                app.back()
                app.reload({ app.stores.flashSales.refresh() })
            }
        },
    )
}

@Composable
fun FlashSaleDetailScreen(detail: Load<FlashSaleDetail>, deleting: Boolean, onBack: () -> Unit, onRetry: () -> Unit, onDelete: () -> Unit) {
    var confirmDelete by remember { mutableStateOf(false) }
    StackScreen(
        "Flash Sale",
        onBack = onBack,
        busy = deleting,
        action = if (detail is Load.Ready) { { DeleteAction(enabled = !deleting) { confirmDelete = true } } } else null,
    ) {
        when (detail) {
            Load.Loading -> item { LoadingTile() }
            is Load.Failed -> item { ErrorTile(detail.message, onRetry) }
            is Load.Ready -> {
                val sale = detail.value.sale
                item {
                    Tile(Modifier.fillMaxWidth()) {
                        Text(sale.name, style = MaterialTheme.typography.titleLarge)
                        StatusBadge(scheduleBadge(sale.isActive, sale.startAt, sale.endAt))
                        InfoLine("Periode", period(sale.startAt, sale.endAt))
                        sale.description?.let { Text(it, color = Palette.InkLight) }
                        Text(
                            "Flash sale tidak bisa diubah setelah dibuat. Untuk mengubahnya, hapus lalu buat lagi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.Muted,
                        )
                    }
                }
                item {
                    Section("Produk (${detail.value.items.size})") {
                        if (detail.value.items.isEmpty()) Text("Tidak ada produk.", color = Palette.Muted)
                        detail.value.items.forEach { item ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                                RemoteImage(item.thumbnailUrl, Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(item.productName, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(rupiah(item.salePrice), fontWeight = FontWeight.Bold)
                                        Text(
                                            rupiah(item.originalPrice),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Palette.Muted,
                                            textDecoration = TextDecoration.LineThrough,
                                        )
                                    }
                                    val fraction = if (item.stockLimit > 0) item.soldCount.toFloat() / item.stockLimit else 0f
                                    LinearProgressIndicator(
                                        progress = { fraction.coerceIn(0f, 1f) },
                                        color = Palette.Canvas,
                                        trackColor = Palette.Surface2,
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                                    )
                                    Text("Terjual ${item.soldCount} dari ${item.stockLimit}", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog("Hapus flash sale?", "Harga produk kembali normal.", "Hapus", onConfirm = onDelete, onDismiss = { confirmDelete = false })
    }
}

/** A product in a new flash sale, with what the admin typed for it. */
data class SaleLine(val product: Product, val salePrice: Long, val stockLimit: Long)

@Composable
fun FlashSaleFormRoute(app: AppContext) {
    val task = app.rememberTask()
    var picking by remember { mutableStateOf(false) }
    var lines by remember { mutableStateOf(emptyList<SaleLine>()) }
    FlashSaleForm(
        lines = lines,
        onLinesChange = { lines = it },
        saving = task.busy,
        notify = app::notify,
        onBack = app::back,
        onAddProduct = { picking = true },
        onSave = { draft ->
            task.run("Flash sale dibuat") {
                app.api.createFlashSale(draft)
                app.back()
                app.reload({ app.stores.flashSales.refresh() })
            }
        },
    )
    if (picking) {
        ProductPickerSheet(
            app,
            exclude = lines.map { it.product.id }.toSet(),
            onPick = { product ->
                lines = lines + SaleLine(product, salePrice = 0, stockLimit = product.stock.coerceAtLeast(0).toLong())
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
fun FlashSaleForm(
    lines: List<SaleLine>,
    onLinesChange: (List<SaleLine>) -> Unit,
    saving: Boolean,
    notify: (String) -> Unit,
    onBack: () -> Unit,
    onAddProduct: () -> Unit,
    onSave: (FlashSaleDraft) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var start by remember { mutableStateOf(Instant.now().truncatedTo(ChronoUnit.HOURS).plus(1, ChronoUnit.HOURS)) }
    var end by remember { mutableStateOf(start.plus(1, ChronoUnit.DAYS)) }
    var showErrors by remember { mutableStateOf(false) }

    fun lineError(line: SaleLine): String? = when {
        line.salePrice <= 0 -> "Isi harga flash sale"
        line.salePrice >= Math.round(line.product.price) -> "Harus di bawah ${rupiah(line.product.price)}"
        line.stockLimit <= 0 -> "Isi kuota"
        else -> null
    }
    val nameError = name.isBlank()
    val periodError = !end.isAfter(start)
    val itemsError = lines.isEmpty()
    val invalid = nameError || periodError || itemsError || lines.any { lineError(it) != null }

    StackScreen(
        "Flash Sale Baru",
        onBack = onBack,
        busy = saving,
        dirty = name.isNotBlank() || description.isNotBlank() || lines.isNotEmpty(),
        bottomBar = {
            SaveBar("Buat Flash Sale", busy = saving) {
                if (invalid) {
                    showErrors = true
                    notify(if (itemsError) "Tambahkan minimal satu produk." else "Periksa kolom yang ditandai merah.")
                } else {
                    onSave(FlashSaleDraft(name, description, start, end, lines.map { FlashSaleItemDraft(it.product.id, it.salePrice, it.stockLimit.toInt()) }))
                }
            }
        },
    ) {
        item(key = "info") {
            Section("Informasi") {
                TextInput(
                    "Nama flash sale",
                    name,
                    { name = it },
                    capitalization = KeyboardCapitalization.Words,
                    placeholder = "Contoh: Flash Sale Gajian",
                    isError = showErrors && nameError,
                    supporting = if (showErrors && nameError) "Wajib diisi" else null,
                )
                TextInput("Deskripsi", description, { description = it }, minLines = 2)
                DateTimeInput("Mulai", start, { start = it })
                DateTimeInput("Berakhir", end, { end = it }, isError = showErrors && periodError)
                if (showErrors && periodError) Text("Waktu berakhir harus setelah waktu mulai.", color = Palette.BadDeep, style = MaterialTheme.typography.bodySmall)
                Text("Zona waktu: ${zone.id}", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
        }
        item(key = "items") {
            Section("Produk", hint = "Harga flash sale harus di bawah harga normal. Kuota = jumlah yang dijual dengan harga ini.") {
                lines.forEachIndexed { index, line ->
                    key(line.product.id) {
                        val error = if (showErrors) lineError(line) else null
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChosenProduct(
                                line.product.name,
                                line.product.thumbnailUrl,
                                "Harga normal ${rupiah(line.product.price)} · stok ${line.product.stock}",
                                onRemove = { onLinesChange(lines - line) },
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                NumberInput(
                                    "Harga flash",
                                    line.salePrice,
                                    { v -> onLinesChange(lines.toMutableList().also { it[index] = line.copy(salePrice = v) }) },
                                    Modifier.weight(1.4f),
                                    prefix = "Rp ",
                                    isError = error != null && error != "Isi kuota",
                                    supporting = {
                                        if (it > 0 && line.product.price > 0) "Hemat ${percent(Math.round((1 - it / line.product.price) * 1000) / 10.0)}" else null
                                    },
                                )
                                NumberInput(
                                    "Kuota",
                                    line.stockLimit,
                                    { v -> onLinesChange(lines.toMutableList().also { it[index] = line.copy(stockLimit = v) }) },
                                    Modifier.weight(1f),
                                    maxDigits = 6,
                                    isError = error == "Isi kuota",
                                )
                            }
                            if (error != null) Text(error, color = Palette.BadDeep, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (showErrors && itemsError) Text("Tambahkan minimal satu produk.", color = Palette.BadDeep, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = onAddProduct, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("+ Tambah produk") }
            }
        }
    }
}

// ── Banners ────────────────────────────────────────────────────────────────

@Composable
fun BannersRoute(app: AppContext) {
    val banners = app.stores.banners
    LaunchedEffect(Unit) { banners.load() }
    val refresh = { app.scope.launch { banners.load() }; Unit }
    ListScreen(
        "Banner",
        app::back,
        refreshing = banners.loading && banners.loaded,
        onRefresh = refresh,
        addLabel = "Banner",
        onAdd = { app.open(Route.BannerEdit(null)) },
    ) {
        loadedItems(
            (banners.state as? Load.Ready)?.let { Load.Ready(it.value.sortedBy { b -> b.sortOrder }) } ?: banners.state,
            key = { it.id.orEmpty() },
            empty = "Belum ada banner.",
            onRetry = refresh,
        ) { banner -> BannerRow(banner) { app.open(Route.BannerEdit(banner)) } }
    }
}

@Composable
fun BannerRow(banner: Banner, onClick: () -> Unit) {
    Tile(Modifier.fillMaxWidth(), onClick = onClick) {
        RemoteImage(banner.imageUrl, Modifier.fillMaxWidth().aspectRatio(BANNER_RATIO).clip(RoundedCornerShape(16.dp)), sizePx = 540)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusBadge(scheduleBadge(banner.isActive, banner.startsAt, banner.endsAt))
            Text("Urutan ${banner.sortOrder}", style = MaterialTheme.typography.labelMedium, color = Palette.Muted, modifier = Modifier.weight(1f))
        }
        Text(banner.linkUrl.ifBlank { "Tanpa link" }, style = MaterialTheme.typography.bodySmall, color = Palette.InkLight, maxLines = 1, overflow = TextOverflow.Ellipsis)
        schedule(banner)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Muted) }
    }
}

private const val BANNER_RATIO = 2f

private fun schedule(banner: Banner): String? = when {
    banner.startsAt != null && banner.endsAt != null -> period(banner.startsAt, banner.endsAt)
    banner.startsAt != null -> "Mulai ${dateTime(banner.startsAt)}"
    banner.endsAt != null -> "Sampai ${dateTime(banner.endsAt)}"
    else -> null
}

@Composable
fun BannerFormRoute(app: AppContext, banner: Banner?) {
    val task = app.rememberTask()
    val id = banner?.id
    var draft by remember { mutableStateOf(banner ?: Banner()) }
    val photos = rememberPhotoUpload(app.upload, app::notify) { url -> draft = draft.copy(imageUrl = url) }
    BannerForm(
        initial = banner ?: remember { Banner() },
        draft = draft,
        onChange = { draft = it },
        photos = photos,
        saving = task.busy,
        notify = app::notify,
        onBack = app::back,
        onSave = {
            task.run(if (id == null) "Banner ditambahkan" else "Banner disimpan") {
                if (id == null) app.api.createBanner(draft) else app.api.updateBanner(id, draft)
                app.back()
                app.reload({ app.stores.banners.load() })
            }
        },
        onDelete = id?.let {
            {
                task.run("Banner dihapus") {
                    app.api.deleteBanner(it)
                    app.back()
                    app.reload({ app.stores.banners.load() })
                }
            }
        },
    )
}

@Composable
fun BannerForm(
    initial: Banner,
    draft: Banner,
    onChange: (Banner) -> Unit,
    photos: PhotoUpload,
    saving: Boolean,
    notify: (String) -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val isNew = initial.id == null
    var showErrors by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val imageError = draft.imageUrl.isBlank()
    val periodError = draft.startsAt != null && draft.endsAt != null && !draft.endsAt.isAfter(draft.startsAt)

    StackScreen(
        title = if (isNew) "Banner Baru" else "Edit Banner",
        onBack = onBack,
        busy = saving,
        dirty = draft != initial,
        action = onDelete?.let { { DeleteAction(enabled = !saving) { confirmDelete = true } } },
        bottomBar = {
            SaveBar(
                if (photos.pending > 0) "Mengunggah foto…" else if (isNew) "Tambah Banner" else "Simpan Perubahan",
                enabled = photos.pending == 0 && (isNew || draft != initial),
                busy = saving,
            ) {
                if (imageError || periodError) {
                    showErrors = true
                    notify(if (imageError) "Pilih gambar banner dulu." else "Periksa jadwal tayang.")
                } else {
                    onSave()
                }
            }
        },
    ) {
        item(key = "image") {
            Section("Gambar", hint = "Gunakan gambar lebar (sekitar 2:1) agar tidak terpotong.") {
                ImageField(draft.imageUrl.ifBlank { null }, photos, aspectRatio = BANNER_RATIO, isError = showErrors && imageError)
            }
        }
        item(key = "link") {
            Section("Tampilan") {
                TextInput(
                    "Link tujuan",
                    draft.linkUrl,
                    { onChange(draft.copy(linkUrl = it.trim())) },
                    placeholder = "/products/madu-hutan",
                    keyboardType = KeyboardType.Uri,
                    capitalization = KeyboardCapitalization.None,
                    supporting = "Halaman yang dibuka saat banner diketuk (opsional)",
                )
                NumberInput(
                    "Urutan",
                    draft.sortOrder.toLong(),
                    { onChange(draft.copy(sortOrder = it.toInt())) },
                    maxDigits = 4,
                    supporting = { "Angka kecil tampil lebih dulu" },
                )
                SwitchRow("Tampilkan", draft.isActive, { onChange(draft.copy(isActive = it)) }, description = "Matikan untuk menyembunyikan tanpa menghapus")
            }
        }
        item(key = "schedule") {
            Section("Jadwal tayang", hint = "Opsional. Tanpa jadwal, banner tampil selama aktif.") {
                DateTimeInput(
                    "Mulai tayang",
                    draft.startsAt,
                    { onChange(draft.copy(startsAt = it)) },
                    onClear = if (isNew || initial.startsAt == null) { { onChange(draft.copy(startsAt = null)) } } else null,
                    placeholder = "Langsung",
                )
                DateTimeInput(
                    "Selesai tayang",
                    draft.endsAt,
                    { onChange(draft.copy(endsAt = it)) },
                    onClear = if (isNew || initial.endsAt == null) { { onChange(draft.copy(endsAt = null)) } } else null,
                    placeholder = "Tanpa batas",
                    isError = showErrors && periodError,
                )
                if (showErrors && periodError) Text("Selesai tayang harus setelah mulai tayang.", color = Palette.BadDeep, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (confirmDelete && onDelete != null) {
        ConfirmDialog("Hapus banner?", "Banner ini akan hilang dari halaman toko.", "Hapus", onConfirm = onDelete, onDismiss = { confirmDelete = false })
    }
}
