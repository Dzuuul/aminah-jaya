package id.aminahjaya.cms.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import id.aminahjaya.cms.data.Api
import id.aminahjaya.cms.data.Product
import id.aminahjaya.cms.data.Session
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

internal enum class Tab(val label: String, val icon: ImageVector) {
    Dashboard("Ringkasan", Icons.Filled.Home),
    Orders("Pesanan", Icons.Filled.ShoppingCart),
    Products("Produk", Icons.AutoMirrored.Filled.List),
}

@Composable
fun CmsApp(session: Session, api: Api) {
    AminahTheme {
        val token = session.token
        if (token == null) {
            LoginScreen(session.endedReason) { email, password -> api.login(email, password) }
        } else {
            // A new login starts from fresh state.
            key(token) { MainScreen(session, api) }
        }
    }
}

@Composable
private fun MainScreen(session: Session, api: Api) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    fun notify(message: String) {
        scope.launch { snackbar.showSnackbar(message) }
    }

    var tab by rememberSaveable { mutableStateOf(Tab.Dashboard) }
    var openOrderId by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Product?>(null) }
    var savingProduct by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }

    val stats = remember { Loader { api.dashboardStats() } }
    val recent = remember { Loader { api.recentOrders() } }
    var dashboardRefreshing by remember { mutableStateOf(false) }
    val orders = remember { PagedLoader { api.orders(it) } }
    val products = remember { PagedLoader { api.products(it) } }

    suspend fun loadDashboard() = coroutineScope {
        launch { stats.load() }
        launch { recent.load() }
    }
    LaunchedEffect(Unit) { loadDashboard() }
    LaunchedEffect(tab) {
        when (tab) {
            Tab.Orders -> if (!orders.loaded) orders.refresh()
            Tab.Products -> if (!products.loaded) products.refresh()
            Tab.Dashboard -> Unit
        }
    }

    BackHandler(enabled = openOrderId != null) { openOrderId = null }
    BackHandler(enabled = openOrderId == null && tab != Tab.Dashboard) { tab = Tab.Dashboard }

    val orderId = openOrderId
    AppShell(tab = tab, onSelectTab = { tab = it }, showNavigation = orderId == null, snackbar = snackbar) {
        if (orderId != null) {
            val detail = rememberLoader(orderId) { api.order(orderId) }
            var savingStatus by remember(orderId) { mutableStateOf(false) }
            OrderDetailScreen(
                detail = detail.state,
                saving = savingStatus,
                onBack = { openOrderId = null },
                onRetry = { scope.launch { detail.load() } },
                onChangeStatus = { status ->
                    scope.launch {
                        savingStatus = true
                        try {
                            api.updateOrderStatus(orderId, status)
                            orders.update { if (it.id == orderId) it.copy(status = status) else it }
                            detail.load()
                            notify("Status pesanan diperbarui")
                            recent.load()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            notify(errorMessage(e))
                        } finally {
                            savingStatus = false
                        }
                    }
                },
            )
        } else {
            when (tab) {
                Tab.Dashboard -> DashboardScreen(
                    userName = session.user?.name,
                    stats = stats.state,
                    recentOrders = recent.state,
                    refreshing = dashboardRefreshing,
                    onRefresh = {
                        scope.launch {
                            dashboardRefreshing = true
                            loadDashboard()
                            dashboardRefreshing = false
                        }
                    },
                    onOpenOrder = { openOrderId = it },
                    onLogout = { confirmLogout = true },
                )
                Tab.Orders -> OrdersScreen(
                    orders = orders.items,
                    loading = orders.loading,
                    loaded = orders.loaded,
                    error = orders.error,
                    hasMore = orders.hasMore,
                    onRefresh = { scope.launch { orders.refresh() } },
                    onLoadMore = { scope.launch { orders.loadMore() } },
                    onOpenOrder = { openOrderId = it },
                )
                Tab.Products -> ProductsScreen(
                    products = products.items,
                    loading = products.loading,
                    loaded = products.loaded,
                    error = products.error,
                    hasMore = products.hasMore,
                    onRefresh = { scope.launch { products.refresh() } },
                    onLoadMore = { scope.launch { products.loadMore() } },
                    onEdit = { editing = it },
                )
            }
        }
    }

    editing?.let { product ->
        ProductEditSheet(
            product = product,
            saving = savingProduct,
            onDismiss = { if (!savingProduct) editing = null },
            onSave = { price, stock ->
                scope.launch {
                    savingProduct = true
                    try {
                        api.updateProductPriceStock(product.id, price, stock)
                        products.update { if (it.id == product.id) it.copy(price = price.toDouble(), stock = stock) else it }
                        editing = null
                        notify("${product.name} diperbarui")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        notify(errorMessage(e))
                    } finally {
                        savingProduct = false
                    }
                }
            },
        )
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Keluar?") },
            text = { Text("Anda perlu masuk lagi untuk membuka panel admin.") },
            confirmButton = { TextButton(onClick = { session.end() }) { Text("Keluar") } },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Batal") } },
        )
    }
}

/** The screen frame: green canvas, snackbars and the bottom navigation. */
@Composable
internal fun AppShell(
    tab: Tab,
    onSelectTab: (Tab) -> Unit,
    showNavigation: Boolean,
    snackbar: SnackbarHostState,
    content: @Composable () -> Unit,
) {
    Scaffold(
        containerColor = Palette.Canvas,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (showNavigation) {
                NavigationBar(containerColor = Palette.CanvasDeep) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = { onSelectTab(t) },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Palette.Ink,
                                selectedTextColor = Palette.OnCanvas,
                                indicatorColor = Palette.Butter,
                                unselectedIconColor = Palette.OnCanvasMuted,
                                unselectedTextColor = Palette.OnCanvasMuted,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) { content() }
    }
}
