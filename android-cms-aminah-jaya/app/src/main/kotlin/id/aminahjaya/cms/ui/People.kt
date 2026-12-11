package id.aminahjaya.cms.ui

import android.content.ActivityNotFoundException
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.aminahjaya.cms.data.Customer
import id.aminahjaya.cms.data.CustomerStats
import id.aminahjaya.cms.data.Notification
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// ── Customers ──────────────────────────────────────────────────────────────

@Composable
fun CustomersRoute(app: AppContext) {
    val customers = app.stores.customers
    val stats = app.stores.customerStats
    LaunchedEffect(Unit) {
        launch { customers.refresh() }
        launch { stats.load() }
    }
    CustomersScreen(
        customers = customers,
        stats = stats.state,
        onBack = app::back,
        onRefresh = {
            app.scope.launch { customers.refresh() }
            app.scope.launch { stats.load() }
        },
        onLoadMore = { app.scope.launch { customers.loadMore() } },
        onOpen = { app.open(Route.CustomerDetail(it)) },
    )
}

@Composable
fun CustomersScreen(
    customers: PagedLoader<Customer>,
    stats: Load<CustomerStats>,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpen: (Customer) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(customers.items, query) {
        val q = query.trim()
        if (q.isEmpty()) customers.items
        else customers.items.filter {
            it.name.contains(q, ignoreCase = true) || it.phone.contains(q) || it.city?.contains(q, ignoreCase = true) == true
        }
    }
    ListScreen("Pelanggan", onBack, refreshing = customers.loading && customers.loaded, onRefresh = onRefresh) {
        (stats as? Load.Ready)?.value?.let { s ->
            item(key = "stats") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MiniStat("Pelanggan", number(s.totalCustomers), Palette.Butter, Modifier.weight(1f))
                    MiniStat("Pernah beli", number(s.activeCustomers), Palette.Mint, Modifier.weight(1f))
                    MiniStat("Pendapatan", rupiahShort(s.totalRevenue), Palette.Surface, Modifier.weight(1f))
                }
            }
        }
        item(key = "search") { SearchField(query, { query = it }, "Cari nama, nomor, atau kota") }
        pagedItems(
            customers,
            shown,
            key = { it.id },
            empty = if (query.isBlank()) "Belum ada pelanggan." else "Tidak ada pelanggan yang cocok.",
            onRefresh = onRefresh,
            onLoadMore = onLoadMore,
        ) { customer -> CustomerRow(customer) { onOpen(customer) } }
    }
}

@Composable
private fun MiniStat(label: String, value: String, color: Color, modifier: Modifier) {
    Tile(modifier, color = color) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Palette.InkLight, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Avatar(name: String, size: Dp, color: Color = Palette.Mint) {
    Box(Modifier.size(size).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        Text(
            name.trim().firstOrNull()?.uppercase() ?: "?",
            style = if (size > 48.dp) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
            color = Palette.Ink,
        )
    }
}

@Composable
private fun CustomerRow(customer: Customer, onClick: () -> Unit) {
    Tile(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(customer.name, 44.dp)
            Column(Modifier.weight(1f)) {
                Text(customer.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(customer.phone, customer.city).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                if (customer.isBlocked) StatusBadge(Badge("Diblokir", Tone.Bad))
                else Text(rupiahShort(customer.totalSpent), fontWeight = FontWeight.SemiBold)
                Text("${customer.totalOrders} pesanan", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
        }
    }
}

@Composable
fun CustomerDetailRoute(app: AppContext, customer: Customer) {
    val uri = LocalUriHandler.current
    fun open(link: String, missing: String) {
        try {
            uri.openUri(link)
        } catch (e: ActivityNotFoundException) {
            app.notify(missing)
        } catch (e: IllegalArgumentException) {
            app.notify(missing)
        }
    }
    CustomerDetailScreen(
        customer = customer,
        onBack = app::back,
        onWhatsapp = { open("https://wa.me/${whatsappNumber(customer.phone)}", "WhatsApp tidak bisa dibuka.") },
        onCall = { open("tel:${customer.phone.filter { it.isDigit() || it == '+' }}", "Tidak ada aplikasi telepon.") },
    )
}

@Composable
fun CustomerDetailScreen(customer: Customer, onBack: () -> Unit, onWhatsapp: () -> Unit, onCall: () -> Unit) {
    StackScreen("Pelanggan", onBack = onBack) {
        item {
            Tile(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Avatar(customer.name, 64.dp, Palette.Butter)
                    Column(Modifier.weight(1f)) {
                        Text(customer.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(customer.phone, color = Palette.Muted)
                    }
                }
                StatusBadge(if (customer.isBlocked) Badge("Diblokir", Tone.Bad) else Badge("Aktif", Tone.Good))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ContactButton("WhatsApp", AppIcons.Chat, Palette.Canvas, Palette.OnCanvas, onWhatsapp, Modifier.weight(1f))
                    ContactButton("Telepon", Icons.Filled.Call, Palette.Mint, Palette.Ink, onCall, Modifier.weight(1f))
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniStat("Total pesanan", number(customer.totalOrders), Palette.Butter, Modifier.weight(1f))
                MiniStat("Total belanja", rupiah(customer.totalSpent), Palette.Mint, Modifier.weight(1f))
            }
        }
        item {
            Section("Info") {
                InfoLine("Kota", customer.city ?: "Belum diisi")
                InfoLine("Pelanggan sejak", day(customer.firstSeenAt))
                Text("Total belanja hanya menghitung pesanan yang sudah dibayar.", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
        }
    }
}

@Composable
private fun ContactButton(label: String, icon: ImageVector, container: Color, content: Color, onClick: () -> Unit, modifier: Modifier) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
        modifier = modifier.height(52.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(label, modifier = Modifier.padding(start = 8.dp))
    }
}

// ── Notifications ──────────────────────────────────────────────────────────

@Composable
fun NotificationsRoute(app: AppContext) {
    val notifications = app.stores.notifications
    LaunchedEffect(Unit) { notifications.load() }
    // Marked as read during this visit, shown at once before the list reloads.
    var read by remember { mutableStateOf(emptySet<Int>()) }
    val items = (notifications.state as? Load.Ready)?.value.orEmpty()
    val unread = items.filter { !it.isRead && it.id !in read }.map { it.id }

    fun markRead(ids: List<Int>) {
        if (ids.isEmpty()) return
        read = read + ids
        app.scope.launch {
            var failed = false
            for (id in ids) {
                try {
                    app.api.markNotificationRead(id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    read = read - id
                    failed = true
                }
            }
            if (failed) app.notify("Sebagian notifikasi gagal ditandai dibaca.")
            app.stores.unread.load()
        }
    }

    NotificationsScreen(
        state = notifications.state,
        isUnread = { !it.isRead && it.id !in read },
        refreshing = notifications.loading && notifications.loaded,
        onBack = app::back,
        onRefresh = {
            app.scope.launch { notifications.load() }
            app.scope.launch { app.stores.unread.load() }
        },
        onMarkAll = if (unread.isNotEmpty()) { { markRead(unread) } } else null,
        onOpen = { notification ->
            if (!notification.isRead && notification.id !in read) markRead(listOf(notification.id))
            notification.orderId?.let { app.open(Route.Order(it)) }
        },
    )
}

@Composable
fun NotificationsScreen(
    state: Load<List<Notification>>,
    isUnread: (Notification) -> Boolean,
    refreshing: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onMarkAll: (() -> Unit)?,
    onOpen: (Notification) -> Unit,
) {
    ListScreen(
        "Notifikasi",
        onBack,
        refreshing = refreshing,
        onRefresh = onRefresh,
        action = onMarkAll?.let { { TextButton(onClick = it) { Text("Tandai dibaca", color = Palette.Butter) } } },
    ) {
        loadedItems(state, key = { it.id }, empty = "Belum ada notifikasi.", onRetry = onRefresh) { notification ->
            NotificationRow(notification, isUnread(notification)) { onOpen(notification) }
        }
    }
}

@Composable
private fun NotificationRow(notification: Notification, unread: Boolean, onClick: () -> Unit) {
    Tile(Modifier.fillMaxWidth(), color = if (unread) Palette.Surface else Palette.Surface2, onClick = onClick) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.padding(top = 6.dp).size(10.dp).clip(CircleShape)
                    .background(if (unread) Palette.Butter else Color.Transparent),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(notification.title, fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold)
                Text(notification.message, style = MaterialTheme.typography.bodyMedium, color = Palette.InkLight, maxLines = 4, overflow = TextOverflow.Ellipsis)
                Row {
                    Text(relativeTime(notification.createdAt), style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.weight(1f))
                    if (notification.orderId != null) Text("Lihat pesanan ›", style = MaterialTheme.typography.labelMedium, color = Palette.Canvas)
                }
            }
        }
    }
}
