package id.aminahjaya.cms.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrdersScreen(
    orders: List<OrderSummary>,
    loading: Boolean,
    loaded: Boolean,
    error: String?,
    hasMore: Boolean,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenOrder: (String) -> Unit,
) {
    PullToRefreshBox(isRefreshing = loading && loaded, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item { ScreenHeader("Pesanan", "Tarik ke bawah untuk memuat ulang") }
            if (!loaded && error == null) item { LoadingTile("Memuat pesanan…") }
            if (loaded && orders.isEmpty()) item { Tile(Modifier.fillMaxWidth()) { Text("Belum ada pesanan.", color = Palette.Muted) } }
            items(orders, key = { it.id }) { order -> OrderCard(order) { onOpenOrder(order.id) } }
            error?.let { item { ErrorTile(it, if (loaded) onLoadMore else onRefresh) } }
            if (hasMore && error == null) {
                item {
                    OutlinedButton(
                        onClick = onLoadMore,
                        enabled = !loading,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Palette.OnCanvas),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (loading) "Memuat…" else "Muat lebih banyak") }
                }
            }
        }
    }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OrderDetailScreen(
    detail: Load<OrderDetail>,
    saving: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onChangeStatus: (String) -> Unit,
) {
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var confirming by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = Palette.OnCanvas)
                }
                Text("Detail Pesanan", style = MaterialTheme.typography.titleLarge, color = Palette.OnCanvas)
            }
        }
        when (detail) {
            Load.Loading -> item { LoadingTile("Memuat pesanan…") }
            is Load.Failed -> item { ErrorTile(detail.message, onRetry) }
            is Load.Ready -> {
                val order = detail.value.summary
                val selected = chosen ?: order.status
                item {
                    Tile(Modifier.fillMaxWidth()) {
                        Text(order.orderNumber, style = MaterialTheme.typography.titleLarge)
                        Text(orderDate(order.orderedAt), color = Palette.Muted, style = MaterialTheme.typography.bodySmall)
                        Text(order.customerName, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusBadge(orderBadge(order.status, order.paymentStatus))
                            order.paymentStatus?.let { StatusBadge(paymentBadge(it)) }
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
                            Text(rupiah(order.grandTotal), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
                item {
                    Tile(Modifier.fillMaxWidth()) {
                        Text("Ubah Status", style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ORDER_STATUSES.forEach { (value, label) ->
                                FilterChip(
                                    selected = selected == value,
                                    onClick = { chosen = value },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Palette.Canvas,
                                        selectedLabelColor = Palette.OnCanvas,
                                    ),
                                )
                            }
                        }
                        Button(
                            onClick = { confirming = true },
                            enabled = !saving && selected != order.status,
                            colors = ButtonDefaults.buttonColors(containerColor = Palette.Canvas),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) { Text(if (saving) "Menyimpan…" else "Simpan Status") }
                    }
                }
            }
        }
    }

    val ready = detail as? Load.Ready
    if (confirming && ready != null) {
        val order = ready.value.summary
        val selected = chosen ?: order.status
        val label = ORDER_STATUSES.firstOrNull { it.first == selected }?.second ?: selected
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Ubah status?") },
            text = { Text("Status pesanan ${order.orderNumber} akan diubah menjadi \"$label\".") },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    chosen = null
                    onChangeStatus(selected)
                }) { Text("Ubah") }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Batal") } },
        )
    }
}
