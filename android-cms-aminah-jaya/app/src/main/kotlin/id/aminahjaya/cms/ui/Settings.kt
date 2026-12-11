package id.aminahjaya.cms.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.aminahjaya.cms.data.AdminUser
import id.aminahjaya.cms.data.Category
import id.aminahjaya.cms.data.Session
import id.aminahjaya.cms.data.StoreSettings
import kotlinx.coroutines.launch

// ── Menu tab ───────────────────────────────────────────────────────────────

@Composable
fun MenuTab(app: AppContext, session: Session) {
    var confirmLogout by remember { mutableStateOf(false) }
    MenuScreen(user = session.user, unread = app.stores.unreadCount, onOpen = app::open, onLogout = { confirmLogout = true })
    if (confirmLogout) {
        ConfirmDialog(
            "Keluar?",
            "Anda perlu masuk lagi untuk membuka panel admin.",
            "Keluar",
            onConfirm = { session.end() },
            onDismiss = { confirmLogout = false },
        )
    }
}

@Composable
fun MenuScreen(user: AdminUser?, unread: Int, onOpen: (Route) -> Unit, onLogout: () -> Unit) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { ScreenHeader("Lainnya", "Kelola toko dari HP") }
        item {
            Tile(Modifier.fillMaxWidth(), color = Palette.Butter) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(52.dp).clip(CircleShape).background(Palette.Canvas), contentAlignment = Alignment.Center) {
                        Text(user?.name?.trim()?.firstOrNull()?.uppercase() ?: "A", style = MaterialTheme.typography.titleLarge, color = Palette.OnCanvas)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(user?.name ?: "Admin", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(user?.email.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Palette.InkLight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        item { MenuGroup("Toko") {
            MenuRow(AppIcons.People, "Pelanggan", "Daftar & kontak pembeli") { onOpen(Route.Customers) }
            MenuRow(Icons.Filled.Notifications, "Notifikasi", "Pesanan & aktivitas terbaru", badge = unread) { onOpen(Route.Notifications) }
            MenuRow(AppIcons.Category, "Kategori", "Kelompok produk") { onOpen(Route.Categories) }
        } }
        item { MenuGroup("Pemasaran") {
            MenuRow(AppIcons.Ticket, "Kupon", "Kode diskon", tint = Palette.Butter) { onOpen(Route.Coupons) }
            MenuRow(AppIcons.Bolt, "Flash Sale", "Harga spesial terbatas waktu", tint = Palette.Butter) { onOpen(Route.FlashSales) }
            MenuRow(AppIcons.Image, "Banner", "Gambar di beranda toko", tint = Palette.Butter) { onOpen(Route.Banners) }
        } }
        item { MenuGroup("Konten") {
            MenuRow(AppIcons.Article, "Blog", "Artikel toko") { onOpen(Route.Blogs) }
            MenuRow(AppIcons.Document, "Dokumen Legal", "Syarat, privasi, pengembalian") { onOpen(Route.Legal) }
        } }
        item { MenuGroup("Akun") {
            MenuRow(Icons.Filled.Settings, "Pengaturan Toko", "Profil & notifikasi", tint = Palette.Surface2) { onOpen(Route.Settings) }
            MenuRow(Icons.Filled.Lock, "Ganti Password", "Password akun admin", tint = Palette.Surface2) { onOpen(Route.Password) }
            MenuRow(Icons.AutoMirrored.Filled.ExitToApp, "Keluar", "Akhiri sesi di HP ini", tint = Palette.BadSoft, onClick = onLogout)
        } }
    }
}

@Composable
private fun MenuGroup(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = Palette.OnCanvasMuted, modifier = Modifier.padding(start = 8.dp, top = 6.dp))
        Tile(Modifier.fillMaxWidth()) { Column { content() } }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, hint: String, badge: Int = 0, tint: Color = Palette.Mint, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).clickableRow(onClick),
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(tint), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Palette.Ink, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (badge > 0) CountBadge(badge)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Palette.Muted)
    }
}

// ── Categories ─────────────────────────────────────────────────────────────

/** A category being edited in the sheet; [id] null means a new one. */
private data class CategoryDraft(val id: String?, val name: String, val description: String, val imageUrl: String?, val sortOrder: Int)

@Composable
fun CategoriesRoute(app: AppContext) {
    val categories = app.stores.categories
    LaunchedEffect(Unit) { categories.load() }
    val refresh = { app.scope.launch { categories.load() }; Unit }
    var editing by remember { mutableStateOf<CategoryDraft?>(null) }
    val count = (categories.state as? Load.Ready)?.value?.size ?: 0

    ListScreen(
        "Kategori",
        app::back,
        refreshing = categories.loading && categories.loaded,
        onRefresh = refresh,
        addLabel = "Kategori",
        onAdd = { editing = CategoryDraft(null, "", "", null, count + 1) },
    ) {
        loadedItems(categories.state, key = { it.id }, empty = "Belum ada kategori.", onRetry = refresh) { category ->
            CategoryRow(category) {
                editing = CategoryDraft(category.id, category.name, category.description.orEmpty(), category.imageUrl, category.sortOrder)
            }
        }
    }
    editing?.let { CategorySheet(app, it) { editing = null } }
}

@Composable
private fun CategoryRow(category: Category, onClick: () -> Unit) {
    Tile(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            RemoteImage(category.imageUrl, Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)))
            Column(Modifier.weight(1f)) {
                Text(category.name, style = MaterialTheme.typography.titleMedium)
                category.description?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
            Text("#${category.sortOrder}", style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategorySheet(app: AppContext, initial: CategoryDraft, onClose: () -> Unit) {
    val task = app.rememberTask()
    var draft by remember { mutableStateOf(initial) }
    var showErrors by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val photos = rememberPhotoUpload(app.upload, app::notify) { url -> draft = draft.copy(imageUrl = url) }
    val nameError = draft.name.isBlank()
    val reload = { app.reload({ app.stores.categories.load() }) }

    ModalBottomSheet(
        onDismissRequest = { if (!task.busy) onClose() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Palette.Surface,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (draft.id == null) "Kategori baru" else "Edit kategori", style = MaterialTheme.typography.titleLarge, color = Palette.Ink)
            ImageField(draft.imageUrl, photos, aspectRatio = 2f)
            TextInput(
                "Nama",
                draft.name,
                { draft = draft.copy(name = it) },
                capitalization = KeyboardCapitalization.Words,
                isError = showErrors && nameError,
                supporting = if (showErrors && nameError) "Wajib diisi" else null,
            )
            TextInput("Deskripsi", draft.description, { draft = draft.copy(description = it) }, minLines = 2)
            NumberInput("Urutan", draft.sortOrder.toLong(), { draft = draft.copy(sortOrder = it.toInt()) }, maxDigits = 4, supporting = { "Angka kecil tampil lebih dulu" })
            Button(
                onClick = {
                    if (nameError) {
                        showErrors = true
                        return@Button
                    }
                    task.run(if (draft.id == null) "Kategori ditambahkan" else "Kategori disimpan") {
                        val id = draft.id
                        if (id == null) app.api.createCategory(draft.name, draft.description, draft.imageUrl, draft.sortOrder)
                        else app.api.updateCategory(id, draft.name, draft.description, draft.imageUrl, draft.sortOrder)
                        onClose()
                        reload()
                    }
                },
                enabled = !task.busy && photos.pending == 0,
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Canvas),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(if (task.busy) "Menyimpan…" else "Simpan") }
            if (draft.id != null) {
                TextButton(onClick = { confirmDelete = true }, enabled = !task.busy, modifier = Modifier.fillMaxWidth()) {
                    Text("Hapus kategori", color = Palette.BadDeep)
                }
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog("Hapus kategori?", "Kategori ${initial.name} disembunyikan dari toko. Produknya tetap ada.", "Hapus", onConfirm = {
            task.run("Kategori dihapus") {
                app.api.deleteCategory(initial.id!!)
                onClose()
                reload()
            }
        }, onDismiss = { confirmDelete = false })
    }
}

// ── Store settings ─────────────────────────────────────────────────────────

@Composable
fun SettingsRoute(app: AppContext) {
    val settings = rememberLoader(Unit) { app.api.settings() }
    val task = app.rememberTask()
    when (val state = settings.state) {
        Load.Loading -> StackScreen("Pengaturan Toko", onBack = app::back) { item { LoadingTile() } }
        is Load.Failed -> StackScreen("Pengaturan Toko", onBack = app::back) {
            item { ErrorTile(state.message) { app.scope.launch { settings.load() } } }
        }
        is Load.Ready -> SettingsForm(state.value, saving = task.busy, notify = app::notify, onBack = app::back) { draft ->
            task.run("Pengaturan disimpan") {
                app.api.updateSettings(draft)
                app.back()
            }
        }
    }
}

@Composable
fun SettingsForm(initial: StoreSettings, saving: Boolean, notify: (String) -> Unit, onBack: () -> Unit, onSave: (StoreSettings) -> Unit) {
    var draft by remember { mutableStateOf(initial) }
    var showErrors by remember { mutableStateOf(false) }
    val nameError = draft.storeName.isBlank()
    val emailError = draft.storeEmail.isNotBlank() && !draft.storeEmail.contains('@')

    StackScreen(
        "Pengaturan Toko",
        onBack = onBack,
        busy = saving,
        dirty = draft != initial,
        bottomBar = {
            SaveBar("Simpan Pengaturan", enabled = draft != initial, busy = saving) {
                if (nameError || emailError) {
                    showErrors = true
                    notify("Periksa kolom yang ditandai merah.")
                } else {
                    onSave(draft)
                }
            }
        },
    ) {
        item(key = "profile") {
            Section("Profil toko") {
                TextInput(
                    "Nama toko",
                    draft.storeName,
                    { draft = draft.copy(storeName = it) },
                    capitalization = KeyboardCapitalization.Words,
                    isError = showErrors && nameError,
                    supporting = if (showErrors && nameError) "Wajib diisi" else null,
                )
                TextInput(
                    "Email toko",
                    draft.storeEmail,
                    { draft = draft.copy(storeEmail = it.trim()) },
                    keyboardType = KeyboardType.Email,
                    capitalization = KeyboardCapitalization.None,
                    isError = showErrors && emailError,
                    supporting = if (showErrors && emailError) "Format email tidak valid" else null,
                )
                TextInput("Nomor telepon", draft.phoneNumber, { draft = draft.copy(phoneNumber = it) }, keyboardType = KeyboardType.Phone)
                TextInput("Deskripsi toko", draft.storeDescription, { draft = draft.copy(storeDescription = it) }, minLines = 3)
            }
        }
        item(key = "region") {
            Section("Regional") {
                ChoiceChips(listOf("IDR" to "Rupiah (IDR)", "USD" to "Dolar (USD)", "EUR" to "Euro (EUR)"), draft.currency, { draft = draft.copy(currency = it) }, label = "Mata uang")
                ChoiceChips(listOf("id" to "Bahasa Indonesia", "en" to "English"), draft.language, { draft = draft.copy(language = it) }, label = "Bahasa")
            }
        }
        item(key = "notifications") {
            Section("Notifikasi") {
                SwitchRow("Email", draft.emailNotifications, { draft = draft.copy(emailNotifications = it) }, description = "Kirim notifikasi ke email toko")
                SwitchRow("Pesanan baru", draft.orderNotifications, { draft = draft.copy(orderNotifications = it) }, description = "Kabari setiap ada pesanan masuk")
                SwitchRow("Stok menipis", draft.lowStockNotifications, { draft = draft.copy(lowStockNotifications = it) }, description = "Kabari saat stok produk hampir habis")
            }
        }
        item(key = "appearance") {
            Section("Tampilan CMS web", hint = "Berlaku untuk dashboard web; aplikasi ini selalu bertema hijau.") {
                ChoiceChips(listOf("light" to "Terang", "dark" to "Gelap", "system" to "Ikuti sistem"), draft.appearanceMode, { draft = draft.copy(appearanceMode = it) })
            }
        }
    }
}

// ── Password ───────────────────────────────────────────────────────────────

@Composable
fun PasswordRoute(app: AppContext) {
    val task = app.rememberTask()
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showErrors by remember { mutableStateOf(false) }
    val currentError = current.isEmpty()
    val newError = new.length < MIN_PASSWORD
    val confirmError = confirm != new

    StackScreen(
        "Ganti Password",
        onBack = app::back,
        busy = task.busy,
        dirty = current.isNotEmpty() || new.isNotEmpty() || confirm.isNotEmpty(),
        bottomBar = {
            SaveBar("Simpan Password", busy = task.busy) {
                if (currentError || newError || confirmError) {
                    showErrors = true
                } else {
                    task.run("Password berhasil diganti") {
                        app.api.changePassword(current, new)
                        app.back()
                    }
                }
            }
        },
    ) {
        item {
            Section("Password admin", hint = "Berlaku juga untuk login di CMS web.") {
                PasswordInput("Password saat ini", current, { current = it }, isError = showErrors && currentError, supporting = if (showErrors && currentError) "Wajib diisi" else null)
                PasswordInput(
                    "Password baru",
                    new,
                    { new = it },
                    isError = showErrors && newError,
                    supporting = "Minimal $MIN_PASSWORD karakter",
                )
                PasswordInput(
                    "Ulangi password baru",
                    confirm,
                    { confirm = it },
                    isError = showErrors && confirmError,
                    supporting = if (showErrors && confirmError) "Tidak sama dengan password baru" else null,
                )
            }
        }
    }
}

/** Same minimum as api-cms (`auth::MIN_PASSWORD_LEN`). */
private const val MIN_PASSWORD = 8
