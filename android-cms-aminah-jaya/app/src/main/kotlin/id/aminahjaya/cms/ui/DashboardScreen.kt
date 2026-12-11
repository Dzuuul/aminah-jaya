package id.aminahjaya.cms.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.aminahjaya.cms.data.DashboardStats
import id.aminahjaya.cms.data.OrderSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    userName: String?,
    stats: Load<DashboardStats>,
    recentOrders: Load<List<OrderSummary>>,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onOpenOrder: (String) -> Unit,
    onLogout: () -> Unit,
) {
    PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                ScreenHeader(
                    title = "Halo, ${userName?.substringBefore(' ')?.ifBlank { null } ?: "Admin"}",
                    subtitle = "Ringkasan toko Aminah Jaya",
                ) {
                    IconButton(onClick = onLogout) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Keluar", tint = Palette.OnCanvas)
                    }
                }
            }
            item {
                when (stats) {
                    Load.Loading -> LoadingTile("Memuat ringkasan…")
                    is Load.Failed -> ErrorTile(stats.message, onRefresh)
                    is Load.Ready -> KpiGrid(stats.value)
                }
            }
            item {
                Tile(Modifier.fillMaxWidth()) {
                    Text("Pesanan Terbaru", style = MaterialTheme.typography.titleLarge)
                    when (recentOrders) {
                        Load.Loading -> Text("Memuat…", color = Palette.Muted)
                        is Load.Failed -> Text(recentOrders.message, color = Palette.BadDeep)
                        is Load.Ready -> if (recentOrders.value.isEmpty()) {
                            Text("Belum ada pesanan.", color = Palette.Muted)
                        } else {
                            recentOrders.value.forEachIndexed { i, order ->
                                if (i > 0) HorizontalDivider(color = Palette.Border)
                                OrderLine(order, onClick = { onOpenOrder(order.id) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiGrid(stats: DashboardStats) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Kpi("Pendapatan", rupiahShort(stats.totalRevenue), stats.revenueChange, Palette.Butter, Modifier.weight(1f))
            Kpi("Pesanan", number(stats.totalOrders), stats.ordersChange, Palette.Surface, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Kpi("Pelanggan Baru", number(stats.newCustomers), stats.customersChange, Palette.Mint, Modifier.weight(1f))
            Kpi("Stok Produk", number(stats.stockItems), stats.stockChange, Palette.Surface, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Kpi(label: String, value: String, change: Double, color: Color, modifier: Modifier) {
    Tile(modifier, color = color) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = Palette.InkLight)
        Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            percentChange(change),
            style = MaterialTheme.typography.labelMedium,
            color = if (change < 0) Palette.BadDeep else Palette.GoodDeep,
        )
    }
}

/** One order as a compact row: number + customer on the left, total + status on the right. */
@Composable
fun OrderLine(order: OrderSummary, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickableRow(onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(order.orderNumber, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                order.customerName,
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(rupiah(order.grandTotal), fontWeight = FontWeight.Bold)
            StatusBadge(orderBadge(order.status, order.paymentStatus))
        }
    }
}
