package id.aminahjaya.cms.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import id.aminahjaya.cms.data.Api
import id.aminahjaya.cms.data.Banner
import id.aminahjaya.cms.data.Coupon
import id.aminahjaya.cms.data.Customer
import id.aminahjaya.cms.data.LegalPage
import id.aminahjaya.cms.data.Session
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class Tab(val label: String, val icon: ImageVector) {
    Dashboard("Ringkasan", Icons.Filled.Home),
    Orders("Pesanan", Icons.Filled.ShoppingCart),
    Products("Produk", Icons.AutoMirrored.Filled.List),
    Menu("Lainnya", Icons.Filled.Menu),
}

/** Screens opened on top of the tabs. */
sealed interface Route {
    data class Order(val id: String) : Route
    data class ProductEdit(val id: String?) : Route
    data object Categories : Route
    data object Customers : Route
    data class CustomerDetail(val customer: Customer) : Route
    data object Notifications : Route
    data object Coupons : Route
    data class CouponEdit(val coupon: Coupon?) : Route
    data object FlashSales : Route
    data class FlashSaleDetail(val id: String) : Route
    data object FlashSaleNew : Route
    data object Banners : Route
    data class BannerEdit(val banner: Banner?) : Route
    data object Blogs : Route
    data class BlogDetail(val id: String) : Route
    data object BlogNew : Route
    data object Legal : Route
    data class LegalEdit(val page: LegalPage) : Route
    data object Settings : Route
    data object Password : Route
}

/** Lists shared by several screens, kept while the admin moves around so going back is instant. */
class Stores(api: Api) {
    val stats = Loader { api.dashboardStats() }
    val recent = Loader { api.recentOrders() }
    val unread = Loader { api.unreadNotificationCount() }
    val orders = PagedLoader { api.orders(it) }
    val products = PagedLoader { api.products(it) }
    val categories = Loader { api.categories() }
    val customers = PagedLoader { api.customers(it) }
    val customerStats = Loader { api.customerStats() }
    val notifications = Loader { api.notifications() }
    val coupons = PagedLoader { api.coupons(it) }
    val flashSales = PagedLoader { api.flashSales(it) }
    val banners = Loader { api.banners() }
    val blogs = PagedLoader { api.blogs(it) }
    val legal = Loader { api.legalPages() }

    val unreadCount: Int get() = (unread.state as? Load.Ready)?.value ?: 0
}

internal class Entry(val id: Long, val route: Route)

/** What every screen gets: the API, shared lists, navigation, messages and photo upload. */
class AppContext(
    val api: Api,
    val stores: Stores,
    /** Outlives single screens: a save started on a screen finishes after leaving it. */
    val scope: CoroutineScope,
    private val snackbar: SnackbarHostState,
    private val savedStates: SaveableStateHolder,
    val upload: suspend (Uri) -> String,
) {
    internal val stack = mutableStateListOf<Entry>()
    private var nextId = 0L

    fun open(route: Route) {
        stack += Entry(nextId++, route)
    }

    fun back() {
        stack.removeLastOrNull()?.let { savedStates.removeState(it.id) }
    }

    fun notify(message: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }

    /** Reloads in the background, e.g. a list after one of its items changed. */
    fun reload(vararg loads: suspend () -> Unit) {
        loads.forEach { scope.launch { it() } }
    }
}

@Composable
fun AppContext.rememberTask(): Task = remember { Task(scope, ::notify) }

@Composable
fun CmsApp(session: Session, api: Api) {
    AminahTheme {
        val token = session.token
        if (token == null) {
            LoginScreen(session.endedReason) { email, password ->
                val result = api.login(email, password)
                session.start(result.token, result.user)
            }
        } else {
            // A new login starts from fresh state.
            key(token) { MainScreen(session, api) }
        }
    }
}

@Composable
private fun MainScreen(session: Session, api: Api) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val savedStates = rememberSaveableStateHolder()
    val app = remember {
        AppContext(api, Stores(api), scope, snackbar, savedStates) { uri ->
            val image = withContext(Dispatchers.IO) { prepareImage(context.contentResolver, uri) }
            api.upload(image.bytes, image.mimeType, image.fileName)
        }
    }
    var tab by rememberSaveable { mutableStateOf(Tab.Dashboard) }

    LaunchedEffect(tab) { if (tab == Tab.Dashboard || tab == Tab.Menu) app.stores.unread.load() }
    BackHandler(enabled = app.stack.isNotEmpty()) { app.back() }
    BackHandler(enabled = app.stack.isEmpty() && tab != Tab.Dashboard) { tab = Tab.Dashboard }

    val top = app.stack.lastOrNull()
    AppShell(
        tab = tab,
        onSelectTab = { tab = it },
        showNavigation = top == null,
        unread = app.stores.unreadCount,
        snackbar = snackbar,
    ) {
        if (top != null) {
            savedStates.SaveableStateProvider(top.id) { RouteScreen(app, top.route) }
        } else {
            savedStates.SaveableStateProvider("tab-${tab.name}") {
                when (tab) {
                    Tab.Dashboard -> DashboardTab(app, session)
                    Tab.Orders -> OrdersTab(app)
                    Tab.Products -> ProductsTab(app)
                    Tab.Menu -> MenuTab(app, session)
                }
            }
        }
    }
}

@Composable
private fun RouteScreen(app: AppContext, route: Route) {
    when (route) {
        is Route.Order -> OrderRoute(app, route.id)
        is Route.ProductEdit -> ProductFormRoute(app, route.id)
        Route.Categories -> CategoriesRoute(app)
        Route.Customers -> CustomersRoute(app)
        is Route.CustomerDetail -> CustomerDetailRoute(app, route.customer)
        Route.Notifications -> NotificationsRoute(app)
        Route.Coupons -> CouponsRoute(app)
        is Route.CouponEdit -> CouponFormRoute(app, route.coupon)
        Route.FlashSales -> FlashSalesRoute(app)
        is Route.FlashSaleDetail -> FlashSaleDetailRoute(app, route.id)
        Route.FlashSaleNew -> FlashSaleFormRoute(app)
        Route.Banners -> BannersRoute(app)
        is Route.BannerEdit -> BannerFormRoute(app, route.banner)
        Route.Blogs -> BlogsRoute(app)
        is Route.BlogDetail -> BlogDetailRoute(app, route.id)
        Route.BlogNew -> BlogFormRoute(app)
        Route.Legal -> LegalRoute(app)
        is Route.LegalEdit -> LegalFormRoute(app, route.page)
        Route.Settings -> SettingsRoute(app)
        Route.Password -> PasswordRoute(app)
    }
}

/** The screen frame: green canvas, snackbars and the bottom navigation. */
@Composable
internal fun AppShell(
    tab: Tab,
    onSelectTab: (Tab) -> Unit,
    showNavigation: Boolean,
    unread: Int,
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
                            icon = {
                                BadgedBox(badge = {
                                    if (t == Tab.Menu && unread > 0) {
                                        Badge(containerColor = Palette.Butter, contentColor = Palette.Ink) {
                                            Text(if (unread > 99) "99+" else unread.toString())
                                        }
                                    }
                                }) { Icon(t.icon, contentDescription = null) }
                            },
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
