package id.aminahjaya.cms.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.aminahjaya.cms.data.Blog
import id.aminahjaya.cms.data.BlogDraft
import id.aminahjaya.cms.data.LegalPage
import id.aminahjaya.cms.data.Product
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.temporal.ChronoUnit

// ── Blog ───────────────────────────────────────────────────────────────────

@Composable
fun BlogsRoute(app: AppContext) {
    val blogs = app.stores.blogs
    LaunchedEffect(Unit) { blogs.refresh() }
    val refresh = { app.scope.launch { blogs.refresh() }; Unit }
    ListScreen(
        "Blog",
        app::back,
        refreshing = blogs.loading && blogs.loaded,
        onRefresh = refresh,
        addLabel = "Artikel",
        onAdd = { app.open(Route.BlogNew) },
    ) {
        pagedItems(
            blogs,
            blogs.items,
            key = { it.id },
            empty = "Belum ada artikel.",
            onRefresh = refresh,
            onLoadMore = { app.scope.launch { blogs.loadMore() } },
        ) { blog -> BlogRow(blog) { app.open(Route.BlogDetail(blog.id)) } }
    }
}

@Composable
fun BlogRow(blog: Blog, onClick: () -> Unit) {
    Tile(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            RemoteImage(blog.imageUrl, Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(blog.title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusBadge(blogBadge(blog.isPublished, blog.publishedAt))
                    Text(day(blog.publishedAt ?: blog.createdAt), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
            }
        }
    }
}

@Composable
fun BlogDetailRoute(app: AppContext, id: String) {
    val blog = rememberLoader(id) { app.api.blog(id) }
    val task = app.rememberTask()
    var confirmDelete by remember { mutableStateOf(false) }
    StackScreen(
        "Artikel",
        onBack = app::back,
        busy = task.busy,
        action = if (blog.state is Load.Ready) { { DeleteAction(enabled = !task.busy) { confirmDelete = true } } } else null,
    ) {
        when (val state = blog.state) {
            Load.Loading -> item { LoadingTile() }
            is Load.Failed -> item { ErrorTile(state.message) { app.scope.launch { blog.load() } } }
            is Load.Ready -> {
                val b = state.value
                b.imageUrl?.let { url ->
                    item { RemoteImage(url, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(24.dp)), sizePx = 720) }
                }
                item {
                    Tile(Modifier.fillMaxWidth()) {
                        Text(b.title, style = MaterialTheme.typography.titleLarge)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusBadge(blogBadge(b.isPublished, b.publishedAt))
                            Text(orderDate(b.publishedAt ?: b.createdAt), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        }
                        b.excerpt?.let { Text(it, fontStyle = FontStyle.Italic, color = Palette.InkLight) }
                        Text(b.content, style = MaterialTheme.typography.bodyLarge)
                        b.ctaProductName?.let { InfoLine("Produk terkait", it) }
                    }
                }
                item {
                    Text(
                        "Artikel tidak bisa diubah setelah dibuat, sama seperti di CMS web. Untuk mengubahnya, hapus lalu buat lagi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.OnCanvasMuted,
                    )
                }
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog("Hapus artikel?", "Artikel akan hilang dari blog toko.", "Hapus", onConfirm = {
            task.run("Artikel dihapus") {
                app.api.deleteBlog(id)
                app.back()
                app.reload({ app.stores.blogs.refresh() })
            }
        }, onDismiss = { confirmDelete = false })
    }
}

@Composable
fun BlogFormRoute(app: AppContext) {
    val task = app.rememberTask()
    val initial = remember { BlogDraft(publishedAt = Instant.now().truncatedTo(ChronoUnit.MINUTES)) }
    var draft by remember { mutableStateOf(initial) }
    var product by remember { mutableStateOf<Product?>(null) }
    var picking by remember { mutableStateOf(false) }
    val photos = rememberPhotoUpload(app.upload, app::notify) { url -> draft = draft.copy(imageUrl = url) }

    BlogForm(
        initial = initial,
        draft = draft,
        onChange = { draft = it },
        product = product,
        onPickProduct = { picking = true },
        onClearProduct = {
            product = null
            draft = draft.copy(ctaProductId = null)
        },
        photos = photos,
        saving = task.busy,
        notify = app::notify,
        onBack = app::back,
        onSave = {
            task.run(if (draft.isPublished) "Artikel diterbitkan" else "Draf disimpan") {
                app.api.createBlog(draft)
                app.back()
                app.reload({ app.stores.blogs.refresh() })
            }
        },
    )
    if (picking) {
        ProductPickerSheet(app, onPick = {
            product = it
            draft = draft.copy(ctaProductId = it.id)
            picking = false
        }, onDismiss = { picking = false })
    }
}

@Composable
fun BlogForm(
    initial: BlogDraft,
    draft: BlogDraft,
    onChange: (BlogDraft) -> Unit,
    product: Product?,
    onPickProduct: () -> Unit,
    onClearProduct: () -> Unit,
    photos: PhotoUpload,
    saving: Boolean,
    notify: (String) -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit,
) {
    var showErrors by remember { mutableStateOf(false) }
    val titleError = draft.title.isBlank()
    val contentError = draft.content.isBlank()

    StackScreen(
        "Artikel Baru",
        onBack = onBack,
        busy = saving,
        dirty = draft != initial,
        bottomBar = {
            SaveBar(
                when {
                    photos.pending > 0 -> "Mengunggah foto…"
                    draft.isPublished -> "Terbitkan"
                    else -> "Simpan Draf"
                },
                enabled = photos.pending == 0,
                busy = saving,
            ) {
                if (titleError || contentError) {
                    showErrors = true
                    notify("Judul dan isi artikel wajib diisi.")
                } else {
                    onSave()
                }
            }
        },
    ) {
        item(key = "cover") {
            Section("Gambar sampul", hint = "Opsional") {
                ImageField(draft.imageUrl, photos)
            }
        }
        item(key = "text") {
            Section("Tulisan") {
                TextInput(
                    "Judul",
                    draft.title,
                    { onChange(draft.copy(title = it)) },
                    capitalization = KeyboardCapitalization.Words,
                    isError = showErrors && titleError,
                    supporting = if (showErrors && titleError) "Wajib diisi" else null,
                )
                TextInput("Ringkasan", draft.excerpt, { onChange(draft.copy(excerpt = it)) }, minLines = 2, supporting = "Tampil di daftar artikel")
                TextInput(
                    "Isi artikel",
                    draft.content,
                    { onChange(draft.copy(content = it)) },
                    minLines = 10,
                    isError = showErrors && contentError,
                    supporting = if (showErrors && contentError) "Wajib diisi" else null,
                )
            }
        }
        item(key = "publish") {
            Section("Terbit") {
                if (product != null) {
                    Text("Produk terkait", style = MaterialTheme.typography.labelLarge)
                    ChosenProduct(product.name, product.thumbnailUrl, rupiah(product.price), onRemove = onClearProduct)
                } else {
                    PickerRow("Produk terkait", null, "Opsional: tombol beli di akhir artikel", onClick = onPickProduct)
                }
                SwitchRow("Terbitkan", draft.isPublished, { onChange(draft.copy(isPublished = it)) }, description = "Matikan untuk menyimpan sebagai draf")
                if (draft.isPublished) DateTimeInput("Tanggal terbit", draft.publishedAt, { onChange(draft.copy(publishedAt = it)) })
            }
        }
    }
}

// ── Legal pages ────────────────────────────────────────────────────────────

@Composable
fun LegalRoute(app: AppContext) {
    val legal = app.stores.legal
    LaunchedEffect(Unit) { legal.load() }
    val refresh = { app.scope.launch { legal.load() }; Unit }
    ListScreen("Dokumen Legal", app::back, refreshing = legal.loading && legal.loaded, onRefresh = refresh) {
        loadedItems(legal.state, key = { it.key }, empty = "Belum ada dokumen.", onRetry = refresh) { page ->
            Tile(Modifier.fillMaxWidth(), onClick = { app.open(Route.LegalEdit(page)) }) {
                Text(page.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    "/${page.key} · diperbarui ${relativeTime(page.updatedAt).replaceFirstChar { it.lowercase() }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Muted,
                )
            }
        }
    }
}

@Composable
fun LegalFormRoute(app: AppContext, page: LegalPage) {
    val task = app.rememberTask()
    var title by remember { mutableStateOf(page.title) }
    var content by remember { mutableStateOf(page.content) }
    val dirty = title != page.title || content != page.content
    StackScreen(
        "Edit Dokumen",
        onBack = app::back,
        busy = task.busy,
        dirty = dirty,
        bottomBar = {
            SaveBar("Simpan Dokumen", enabled = dirty && title.isNotBlank(), busy = task.busy) {
                task.run("Dokumen disimpan") {
                    app.api.updateLegalPage(page.key, title, content)
                    app.back()
                    app.reload({ app.stores.legal.load() })
                }
            }
        },
    ) {
        item {
            Section(page.title, hint = "Tampil di toko pada /${page.key}") {
                TextInput("Judul", title, { title = it }, isError = title.isBlank(), supporting = if (title.isBlank()) "Wajib diisi" else null)
                TextInput("Isi", content, { content = it }, minLines = 14)
            }
        }
    }
}
