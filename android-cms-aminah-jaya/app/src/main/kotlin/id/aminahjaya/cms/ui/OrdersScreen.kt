package id.aminahjaya.cms.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.aminahjaya.cms.data.OrderDetail
import id.aminahjaya.cms.data.OrderSummary
import kotlinx.coroutines.launch

@Composable
fun OrdersTab(app: AppContext) {
    val orders = app.stores.orders
    LaunchedEffect(Unit) { if (!orders.loaded) orders.refresh() }
    OrdersScreen(
        orders = orders,
        onRefresh = { app.scope.launch { orders.refresh() } },
        onLoadMore = { app.scope.launch { orders.loadMore() } },
        onOpenOrder = { app.open(Route.Order(it)) },
    )
}

@Composable
fun OrdersScreen(
    orders: PagedLoader<OrderSummary>,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenOrder: (String) -> Unit,
) {
    ListScaffold(refreshing = orders.loading && orders.loaded, onRefresh = onRefresh) {
        item { ScreenHeader("Pesanan", "Terbaru di atas · tarik ke bawah untuk memuat ulang") }
        pagedItems(orders, orders.items, key = { it.id }, empty = "Belum ada pesanan.", onRefresh = onRefresh, onLoadMore = onLoadMore) { order ->
            OrderCard(order) { onOpenOrder(order.id) }
        }
    }
}

@Composable
fun OrderRoute(app: AppContext, orderId: String) {
    val detail = rememberLoader(orderId) { app.api.order(orderId) }
    val task = app.rememberTask()
    OrderDetailScreen(
        detail = detail.state,
        saving = task.busy,
        onBack = app::back,
        onRetry = { app.scope.launch { detail.load() } },
        onMarkPaid = {
            task.run("Pesanan ditandai lunas") {
                app.api.markOrderPaid(orderId)
                app.stores.orders.update {
                    if (it.id == orderId) it.copy(paymentStatus = "paid", status = statusAfterPayment(it.status)) else it
                }
                detail.load()
                app.reload({ app.stores.recent.load() }, { app.stores.stats.load() })
            }
        },
        onChangeStatus = { status ->
            task.run("Status pesanan diperbarui") {
                app.api.updateOrderStatus(orderId, status)
                app.stores.orders.update { if (it.id == orderId) it.copy(status = status) else it }
                detail.load()
                app.reload({ app.stores.recent.load() }, { app.stores.stats.load() })
            }
        },
    )
}

@Composable
private fun OrderCard(order: OrderSummary, onClick: () -> Unit) {
    Tile(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                order.orderNumber,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            StatusBadge(orderBadge(order.status, order.paymentStatus))
        }
        Column {
            Text(order.customerName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                order.productName,
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(orderDate(order.orderedAt), style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.weight(1f))
            Text(rupiah(order.grandTotal), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
fun OrderDetailScreen(
    detail: Load<OrderDetail>,
    saving: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onMarkPaid: () -> Unit,
    onChangeStatus: (String) -> Unit,
) {
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    var confirmingPaid by rememberSaveable { mutableStateOf(false) }
    val order = (detail as? Load.Ready)?.value?.summary
    // Once saved, the reloaded order carries the chosen status and the bar goes away.
    val changed = order != null && chosen != null && chosen != order.status

    StackScreen(
        title = "Detail Pesanan",
        onBack = onBack,
        busy = saving,
        bottomBar = if (changed || saving) {
            { SaveBar("Simpan Status", busy = saving) { confirming = true } }
        } else {
            null
        },
    ) {
        when (detail) {
            Load.Loading -> item { LoadingTile("Memuat pesanan…") }
            is Load.Failed -> item { ErrorTile(detail.message, onRetry) }
            is Load.Ready -> {
                val summary = detail.value.summary
                val selected = chosen ?: summary.status
                item {
                    Tile(Modifier.fillMaxWidth()) {
                        Text(summary.orderNumber, style = MaterialTheme.typography.titleLarge)
                        Text(orderDate(summary.orderedAt), color = Palette.Muted, style = MaterialTheme.typography.bodySmall)
                        Text(summary.customerName, fontWeight = FontWeight.SemiBold)
                        StatusBadge(orderBadge(summary.status, summary.paymentStatus))
                    }
                }
                summary.paymentStatus?.let { payment ->
                    item {
                        Section("Pembayaran") {
                            StatusBadge(paymentBadge(payment))
                            if (canMarkPaid(summary.status, payment)) {
                                Text(
                                    "Sudah menerima transfer atau bayar di tempat? Tandai lunas di sini.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Palette.Muted,
                                )
                                Button(
                                    onClick = { confirmingPaid = true },
                                    enabled = !saving,
                                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Canvas, contentColor = Palette.OnCanvas),
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                ) { Text("Tandai Dibayar") }
                            }
                        }
                    }
                }
                item {
                    Tile(Modifier.fillMaxWidth()) {
                        Text("Rincian Item", style = MaterialTheme.typography.titleMedium)
                        if (detail.value.items.isEmpty()) Text("Tidak ada rincian item.", color = Palette.Muted)
                        detail.value.items.forEachIndexed { i, item ->
                            if (i > 0) HorizontalDivider(color = Palette.Border)
                            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.productName, fontWeight = FontWeight.SemiBold)
                                    item.variantLabel?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Muted) }
                                    Text(
                                        "${item.quantity} × ${rupiah(item.unitPrice)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Palette.Muted,
                                    )
                                }
                                Text(rupiah(item.subtotal), fontWeight = FontWeight.SemiBold)
                            }
                        }
                        HorizontalDivider(color = Palette.Inset, thickness = 2.dp)
                        Row {
                            Text("Total", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text(rupiah(summary.grandTotal), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
                item {
                    Section("Ubah Status", hint = "Pilih status baru, lalu simpan di bawah.") {
                        ChoiceChips(ORDER_STATUSES, selected, onSelect = { chosen = it })
                    }
                }
            }
        }
    }

    if (confirmingPaid && order != null) {
        AlertDialog(
            onDismissRequest = { confirmingPaid = false },
            title = { Text("Tandai lunas?") },
            text = {
                Text(
                    "Pastikan pembayaran ${order.orderNumber} sebesar ${rupiah(order.grandTotal)} sudah diterima." +
                        if (statusAfterPayment(order.status) != order.status) " Pesanan akan pindah ke \"Diproses\"." else "",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmingPaid = false
                    onMarkPaid()
                }) { Text("Tandai Dibayar") }
            },
            dismissButton = { TextButton(onClick = { confirmingPaid = false }) { Text("Batal") } },
        )
    }

    if (confirming && order != null) {
        val selected = chosen ?: order.status
        val label = ORDER_STATUSES.firstOrNull { it.first == selected }?.second ?: selected
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Ubah status?") },
            text = { Text("Status pesanan ${order.orderNumber} akan diubah menjadi \"$label\".") },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onChangeStatus(selected)
                }) { Text("Ubah") }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Batal") } },
        )
    }
}
