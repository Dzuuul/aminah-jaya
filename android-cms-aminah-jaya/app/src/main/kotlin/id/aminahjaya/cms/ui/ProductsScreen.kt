package id.aminahjaya.cms.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.aminahjaya.cms.data.Product
import kotlinx.coroutines.launch

@Composable
fun ProductsTab(app: AppContext) {
    val products = app.stores.products
    var editing by remember { mutableStateOf<Product?>(null) }
    val task = app.rememberTask()
    LaunchedEffect(Unit) { if (!products.loaded) products.refresh() }

    ProductsScreen(
        products = products,
        onRefresh = { app.scope.launch { products.refresh() } },
        onLoadMore = { app.scope.launch { products.loadMore() } },
        onSelect = { editing = it },
        onAdd = { app.open(Route.ProductEdit(null)) },
    )

    editing?.let { product ->
        ProductQuickSheet(
            product = product,
            saving = task.busy,
            onDismiss = { if (!task.busy) editing = null },
            onOpenFull = {
                editing = null
                app.open(Route.ProductEdit(product.id))
            },
            onSave = { price, stock ->
                task.run("${product.name} diperbarui") {
                    app.api.updatePriceAndStock(product.id, price, stock)
                    products.update { if (it.id == product.id) it.copy(price = price.toDouble(), stock = stock) else it }
                    editing = null
                    app.reload({ app.stores.stats.load() })
                }
            },
        )
    }
}

@Composable
fun ProductsScreen(
    products: PagedLoader<Product>,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onSelect: (Product) -> Unit,
    onAdd: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(products.items, query) {
        val q = query.trim()
        if (q.isEmpty()) products.items
        else products.items.filter { it.name.contains(q, ignoreCase = true) || it.sku?.contains(q, ignoreCase = true) == true }
    }

    ListScaffold(refreshing = products.loading && products.loaded, onRefresh = onRefresh, addLabel = "Produk", onAdd = onAdd) {
        item { ScreenHeader("Produk", "Ketuk produk untuk ubah harga & stok") }
        item { SearchField(query, { query = it }, "Cari nama atau SKU") }
        pagedItems(
            products,
            shown,
            key = { it.id },
            empty = if (query.isBlank()) "Belum ada produk." else "Tidak ada produk yang cocok.",
            onRefresh = onRefresh,
            onLoadMore = onLoadMore,
        ) { product -> ProductRow(product) { onSelect(product) } }
    }
}

/** The pill-shaped search box at the top of a list; it filters what is loaded. */
@Composable
fun SearchField(query: String, onChange: (String) -> Unit, placeholder: String) {
    TextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(50),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Palette.Surface,
            unfocusedContainerColor = Palette.Surface,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun ProductRow(product: Product, onClick: () -> Unit) {
    Tile(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            RemoteImage(product.thumbnailUrl, Modifier.size(60.dp).clip(RoundedCornerShape(14.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(product.name, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(product.categoryName.ifBlank { null }, product.sku).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(rupiah(product.price), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    StatusBadge(stockBadge(product.stock))
                }
            }
        }
    }
}

/** Price and stock in two taps; everything else is one more tap away. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductQuickSheet(
    product: Product,
    saving: Boolean,
    onDismiss: () -> Unit,
    onOpenFull: () -> Unit,
    onSave: (price: Long, stock: Int) -> Unit,
) {
    var price by rememberSaveable(product.id) { mutableStateOf(Math.round(product.price).toString()) }
    var stock by rememberSaveable(product.id) { mutableStateOf(product.stock.toString()) }
    val priceValue = price.toLongOrNull()
    val stockValue = stock.toIntOrNull() ?: 0
    val valid = priceValue != null && priceValue > 0
    val changed = priceValue != Math.round(product.price) || stockValue != product.stock

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Palette.Surface,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RemoteImage(product.thumbnailUrl, Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)))
                Text(product.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            OutlinedTextField(
                value = price,
                onValueChange = { v -> price = v.filter(Char::isDigit).take(12) },
                label = { Text("Harga") },
                prefix = { Text("Rp ") },
                supportingText = { priceValue?.let { Text(rupiah(it.toDouble())) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stepper("−", enabled = stockValue > 0) { stock = (stockValue - 1).coerceAtLeast(0).toString() }
                OutlinedTextField(
                    value = stock,
                    onValueChange = { v -> stock = v.filter(Char::isDigit).take(7) },
                    label = { Text("Stok") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    modifier = Modifier.weight(1f),
                )
                Stepper("+") { stock = (stockValue + 1).toString() }
            }
            Button(
                onClick = { onSave(priceValue!!, stockValue) },
                enabled = valid && changed && !saving,
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Canvas),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(if (saving) "Menyimpan…" else "Simpan") }
            OutlinedButton(
                onClick = onOpenFull,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("Edit detail lengkap") }
        }
    }
}

@Composable
private fun Stepper(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Palette.Mint, contentColor = Palette.Ink),
        modifier = Modifier.size(52.dp),
    ) { Text(label, style = MaterialTheme.typography.titleLarge) }
}
