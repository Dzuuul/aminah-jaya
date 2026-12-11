package id.aminahjaya.cms.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductsScreen(
    products: List<Product>,
    loading: Boolean,
    loaded: Boolean,
    error: String?,
    hasMore: Boolean,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onEdit: (Product) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(products, query) {
        val q = query.trim()
        if (q.isEmpty()) products
        else products.filter { it.name.contains(q, ignoreCase = true) || it.sku?.contains(q, ignoreCase = true) == true }
    }

    PullToRefreshBox(isRefreshing = loading && loaded, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item { ScreenHeader("Produk", "Ketuk produk untuk ubah harga & stok") }
            item {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Cari nama atau SKU") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Palette.Surface,
                        unfocusedContainerColor = Palette.Surface,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (!loaded && error == null) item { LoadingTile("Memuat produk…") }
            if (loaded && shown.isEmpty()) {
                item {
                    Tile(Modifier.fillMaxWidth()) {
                        Text(if (query.isBlank()) "Belum ada produk." else "Tidak ada produk yang cocok.", color = Palette.Muted)
                    }
                }
            }
            items(shown, key = { it.id }) { product -> ProductRow(product) { onEdit(product) } }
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
private fun ProductRow(product: Product, onClick: () -> Unit) {
    Tile(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            RemoteImage(product.thumbnailUrl, Modifier.size(60.dp).clip(RoundedCornerShape(14.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(product.name, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(product.categoryName, product.sku).joinToString(" · "),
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

/** Edits only price and stock; the rest of the product stays as it is in the web CMS. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductEditSheet(product: Product, saving: Boolean, onDismiss: () -> Unit, onSave: (price: Long, stock: Int) -> Unit) {
    var price by rememberSaveable(product.id) { mutableStateOf(Math.round(product.price).toString()) }
    var stock by rememberSaveable(product.id) { mutableStateOf(product.stock.toString()) }
    val priceValue = price.toLongOrNull()
    val stockValue = stock.toIntOrNull()
    val valid = priceValue != null && priceValue >= 0 && stockValue != null && stockValue >= 0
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
            Text(product.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
            OutlinedTextField(
                value = stock,
                onValueChange = { v -> stock = v.filter(Char::isDigit).take(7) },
                label = { Text("Stok") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { onSave(priceValue!!, stockValue!!) },
                enabled = valid && changed && !saving,
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Canvas),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(if (saving) "Menyimpan…" else "Simpan") }
        }
    }
}
