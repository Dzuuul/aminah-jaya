package id.aminahjaya.cms.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.aminahjaya.cms.data.Category
import id.aminahjaya.cms.data.Product
import id.aminahjaya.cms.data.ProductColor
import id.aminahjaya.cms.data.ProductDraft
import id.aminahjaya.cms.data.ProductType
import id.aminahjaya.cms.data.slugify
import kotlinx.coroutines.launch

val PRODUCT_TYPES = listOf(
    ProductType.GENERAL to "Umum",
    ProductType.FASHION to "Fashion",
    ProductType.FOOD to "Makanan & minuman",
)

@Composable
fun ProductFormRoute(app: AppContext, productId: String?) {
    val categories = app.stores.categories
    LaunchedEffect(Unit) { if (!categories.loaded) categories.load() }
    val task = app.rememberTask()
    val title = if (productId == null) "Produk Baru" else "Edit Produk"

    // A route keeps its product id, so this branch never flips for a composition.
    val loader = if (productId == null) null else rememberLoader(productId) { app.api.product(productId) }
    val state = loader?.state ?: Load.Ready(remember { ProductDraft() })
    when (state) {
        Load.Loading -> StackScreen(title, onBack = app::back) { item { LoadingTile("Memuat produk…") } }
        is Load.Failed -> StackScreen(title, onBack = app::back) {
            item { ErrorTile(state.message) { app.scope.launch { loader?.load() } } }
        }
        is Load.Ready -> ProductForm(
            initial = state.value,
            isNew = productId == null,
            categories = (categories.state as? Load.Ready)?.value.orEmpty(),
            saving = task.busy,
            upload = app.upload,
            notify = app::notify,
            onBack = app::back,
            onSave = { draft ->
                task.run(if (productId == null) "Produk ditambahkan" else "Produk disimpan") {
                    if (productId == null) app.api.createProduct(draft) else app.api.updateProduct(productId, draft)
                    app.back()
                    app.reload({ app.stores.products.refresh() }, { app.stores.stats.load() })
                }
            },
            onDelete = productId?.let { id ->
                {
                    task.run("Produk dihapus") {
                        app.api.deleteProduct(id)
                        app.back()
                        app.reload({ app.stores.products.refresh() }, { app.stores.stats.load() })
                    }
                }
            },
        )
    }
}

@Composable
fun ProductForm(
    initial: ProductDraft,
    isNew: Boolean,
    categories: List<Category>,
    saving: Boolean,
    upload: suspend (Uri) -> String,
    notify: (String) -> Unit,
    onBack: () -> Unit,
    onSave: (ProductDraft) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var draft by remember { mutableStateOf(initial) }
    var showErrors by remember { mutableStateOf(false) }
    var pickingCategory by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val photos = rememberPhotoUpload(upload, notify, multiple = true) { url -> draft = draft.copy(imageUrls = draft.imageUrls + url) }

    val nameError = draft.name.isBlank()
    val priceError = draft.price <= 0
    val compareError = draft.priceCompare in 1..draft.price
    val fashion = draft.productType == ProductType.FASHION
    val food = draft.productType == ProductType.FOOD

    StackScreen(
        title = if (isNew) "Produk Baru" else "Edit Produk",
        onBack = onBack,
        busy = saving,
        dirty = draft != initial,
        action = onDelete?.let { { DeleteAction(enabled = !saving) { confirmDelete = true } } },
        bottomBar = {
            SaveBar(
                label = when {
                    photos.pending > 0 -> "Mengunggah foto…"
                    isNew -> "Tambah Produk"
                    else -> "Simpan Perubahan"
                },
                enabled = photos.pending == 0 && (isNew || draft != initial),
                busy = saving,
            ) {
                if (nameError || priceError || compareError) {
                    showErrors = true
                    notify("Periksa kolom yang ditandai merah.")
                } else {
                    onSave(draft)
                }
            }
        },
    ) {
        item(key = "photos") {
            Section("Foto produk", hint = "Foto pertama jadi foto utama. Ketuk foto untuk mengaturnya.") {
                PhotoGrid(draft.imageUrls, photos) { draft = draft.copy(imageUrls = it) }
            }
        }
        item(key = "info") {
            Section("Informasi") {
                TextInput(
                    "Nama produk",
                    draft.name,
                    { draft = draft.copy(name = it) },
                    capitalization = KeyboardCapitalization.Words,
                    isError = showErrors && nameError,
                    supporting = if (showErrors && nameError) "Wajib diisi" else null,
                )
                TextInput("Subjudul", draft.subtitle, { draft = draft.copy(subtitle = it) }, placeholder = "Contoh: Madu murni 500 g")
                PickerRow(
                    "Kategori",
                    categories.firstOrNull { it.id == draft.categoryId }?.name,
                    placeholder = if (categories.isEmpty() && draft.categoryId != null) "Memuat…" else "Pilih kategori",
                    onClick = { pickingCategory = true },
                )
                ChoiceChips(PRODUCT_TYPES, draft.productType, { draft = draft.copy(productType = it) }, label = "Jenis produk")
                TextInput("Deskripsi", draft.description, { draft = draft.copy(description = it) }, minLines = 4)
            }
        }
        item(key = "price") {
            Section("Harga & stok") {
                NumberInput(
                    "Harga jual",
                    draft.price,
                    { draft = draft.copy(price = it) },
                    prefix = "Rp ",
                    isError = showErrors && priceError,
                    supporting = { if (showErrors && priceError) "Wajib diisi" else if (it > 0) rupiah(it.toDouble()) else null },
                )
                NumberInput(
                    "Harga coret",
                    draft.priceCompare,
                    { draft = draft.copy(priceCompare = it) },
                    prefix = "Rp ",
                    isError = showErrors && compareError,
                    supporting = {
                        if (showErrors && compareError) {
                            "Harus lebih tinggi dari harga jual"
                        } else {
                            discountLabel(draft.price, it)?.let { label -> "Label diskon otomatis: $label" }
                                ?: "Opsional: harga sebelum diskon"
                        }
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberInput("Stok", draft.stock.toLong(), { draft = draft.copy(stock = it.toInt()) }, Modifier.weight(1f), maxDigits = 7)
                    NumberInput("Berat kirim", draft.weightGram.toLong(), { draft = draft.copy(weightGram = it.toInt()) }, Modifier.weight(1f), suffix = "g", maxDigits = 6)
                }
                TextInput(
                    "SKU",
                    draft.sku,
                    { draft = draft.copy(sku = it.uppercase()) },
                    capitalization = KeyboardCapitalization.Characters,
                    supporting = "Opsional, tidak boleh sama dengan produk lain",
                )
            }
        }
        item(key = "variants") {
            Section("Varian", hint = if (fashion) "Pilihan yang muncul saat pembeli memesan." else null) {
                if (fashion) {
                    TagsInput(
                        "Warna",
                        draft.colors.map { it.name },
                        { names -> draft = draft.copy(colors = names.map { n -> draft.colors.firstOrNull { it.name == n } ?: ProductColor(n, null) }) },
                        placeholder = "Contoh: Hitam",
                    )
                    TagsInput("Ukuran", draft.sizes, { draft = draft.copy(sizes = it) }, placeholder = "Contoh: S, M, L")
                } else {
                    TagsInput(
                        if (food) "Varian rasa" else "Varian / pilihan",
                        draft.variantsChips,
                        { draft = draft.copy(variantsChips = it) },
                        placeholder = "Contoh: Original",
                    )
                }
            }
        }
        if (food) {
            item(key = "legal") {
                Section("Legalitas & kemasan") {
                    TextInput("Nomor BPOM", draft.bpomNumber, { draft = draft.copy(bpomNumber = it) }, capitalization = KeyboardCapitalization.Characters, placeholder = "BPOM RI MD 123456789012")
                    TextInput("Berat bersih", draft.netWeight, { draft = draft.copy(netWeight = it) }, placeholder = "Contoh: 500 g")
                    TextInput("Masa simpan", draft.expiryInfo, { draft = draft.copy(expiryInfo = it) }, placeholder = "Contoh: 12 bulan sejak produksi")
                }
            }
        }
        item(key = "more") {
            Section("Lainnya") {
                SwitchRow("Produk unggulan", draft.isFeatured, { draft = draft.copy(isFeatured = it) }, description = "Ditonjolkan di halaman toko")
                TextInput(
                    "Slug",
                    draft.slug,
                    { draft = draft.copy(slug = it.lowercase().replace(' ', '-').filter { c -> c in 'a'..'z' || c in '0'..'9' || c == '-' }) },
                    capitalization = KeyboardCapitalization.None,
                    keyboardType = KeyboardType.Uri,
                    supporting = if (draft.slug.isBlank()) {
                        "Kosongkan untuk otomatis: ${slugify(draft.name).ifBlank { "dari nama produk" }}"
                    } else {
                        "Bagian alamat halaman produk"
                    },
                )
                Text(
                    "Bahan, cara pakai, cerita dan manfaat produk diatur dari CMS web; aplikasi ini tidak mengubahnya.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Muted,
                )
            }
        }
    }

    if (pickingCategory) {
        CategoryPickerSheet(
            categories = categories,
            selectedId = draft.categoryId,
            onPick = {
                draft = draft.copy(categoryId = it.id)
                pickingCategory = false
            },
            onDismiss = { pickingCategory = false },
        )
    }
    if (confirmDelete && onDelete != null) {
        ConfirmDialog(
            title = "Hapus produk?",
            text = "${draft.name} tidak lagi tampil di toko. Pesanan lama yang memuatnya tetap utuh.",
            confirmLabel = "Hapus",
            onConfirm = onDelete,
            onDismiss = { confirmDelete = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryPickerSheet(categories: List<Category>, selectedId: String?, onPick: (Category) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Palette.Surface) {
        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).navigationBarsPadding()) {
            Text("Pilih kategori", style = MaterialTheme.typography.titleLarge, color = Palette.Ink, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            if (categories.isEmpty()) {
                Text("Belum ada kategori. Tambahkan dari menu Lainnya → Kategori.", color = Palette.Muted, modifier = Modifier.padding(20.dp))
            }
            LazyColumn {
                items(categories, key = { it.id }) { category ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth().clickableRow { onPick(category) }.padding(horizontal = 20.dp),
                    ) {
                        RemoteImage(category.imageUrl, Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
                        Text(category.name, style = MaterialTheme.typography.bodyLarge, color = Palette.Ink, modifier = Modifier.weight(1f))
                        RadioButton(
                            selected = category.id == selectedId,
                            onClick = { onPick(category) },
                            colors = RadioButtonDefaults.colors(selectedColor = Palette.Canvas),
                        )
                    }
                }
            }
        }
    }
}

/** Choose a product from the catalogue (flash sale items, blog call-to-action). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductPickerSheet(app: AppContext, exclude: Set<String> = emptySet(), onPick: (Product) -> Unit, onDismiss: () -> Unit) {
    val products = app.stores.products
    LaunchedEffect(Unit) { if (!products.loaded) products.refresh() }
    var query by remember { mutableStateOf("") }
    val shown = remember(products.items, query, exclude) {
        val q = query.trim()
        products.items.filter { it.id !in exclude && (q.isEmpty() || it.name.contains(q, ignoreCase = true) || it.sku?.contains(q, ignoreCase = true) == true) }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Palette.Canvas,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f)) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Pilih produk", style = MaterialTheme.typography.titleLarge, color = Palette.OnCanvas)
                SearchField(query, { query = it }, "Cari nama atau SKU")
            }
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.navigationBarsPadding(),
            ) {
                pagedItems(
                    products,
                    shown,
                    key = { it.id },
                    empty = "Tidak ada produk yang cocok.",
                    onRefresh = { app.scope.launch { products.refresh() } },
                    onLoadMore = { app.scope.launch { products.loadMore() } },
                ) { product -> ProductRow(product) { onPick(product) } }
            }
        }
    }
}

/** A product chosen inside a form: thumbnail, name, price and a remove action. */
@Composable
fun ChosenProduct(name: String, thumbnailUrl: String?, detail: String, onRemove: (() -> Unit)?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Palette.Surface2).padding(10.dp),
    ) {
        RemoteImage(thumbnailUrl, Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)))
        Column(Modifier.weight(1f)) {
            Text(name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
        if (onRemove != null) {
            androidx.compose.material3.TextButton(onClick = onRemove) { Text("Hapus", color = Palette.BadDeep) }
        }
    }
}
