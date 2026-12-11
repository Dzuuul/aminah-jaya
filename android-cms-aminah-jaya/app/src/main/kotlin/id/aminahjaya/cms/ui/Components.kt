package id.aminahjaya.cms.ui

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.aminahjaya.cms.data.ApiException
import id.aminahjaya.cms.data.Page
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

val TileShape = RoundedCornerShape(24.dp)

@Composable
fun Tile(
    modifier: Modifier = Modifier,
    color: Color = Palette.Surface,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Tiles sit on the green canvas, whose content colour is light: reset it to ink.
    CompositionLocalProvider(LocalContentColor provides Palette.Ink) {
        Column(
            modifier = modifier
                .clip(TileShape)
                .background(color)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

/** A tappable row inside a tile. */
fun Modifier.clickableRow(onClick: () -> Unit): Modifier =
    clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 8.dp)

@Composable
fun ScreenHeader(title: String, subtitle: String? = null, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = Palette.OnCanvas)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Palette.OnCanvasMuted)
            }
        }
        action?.invoke()
    }
}

@Composable
fun StatusBadge(badge: Badge, modifier: Modifier = Modifier) {
    val (background, foreground) = when (badge.tone) {
        Tone.Good -> Palette.Mint to Palette.Ink
        Tone.Warn -> Palette.Butter to Palette.Ink
        Tone.Bad -> Palette.BadSoft to Palette.BadDeep
        Tone.Info -> Palette.Canvas to Palette.OnCanvas
        Tone.Neutral -> Palette.Surface2 to Palette.InkLight
    }
    Text(
        text = badge.text,
        style = MaterialTheme.typography.labelMedium,
        color = foreground,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
fun LoadingTile(text: String = "Memuat…") {
    Tile(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Palette.Canvas)
            Text(text, color = Palette.Muted)
        }
    }
}

@Composable
fun ErrorTile(message: String, onRetry: () -> Unit) {
    Tile(Modifier.fillMaxWidth()) {
        Text(message, color = Palette.BadDeep, fontWeight = FontWeight.SemiBold)
        Button(onClick = onRetry, colors = ButtonDefaults.buttonColors(containerColor = Palette.Canvas)) {
            Text("Coba lagi")
        }
    }
}

fun errorMessage(e: Exception): String =
    if (e is ApiException) e.message.orEmpty() else "Data dari server tidak terbaca."

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

/** One request whose result a screen shows. `load()` keeps the old result on screen until the new one arrives. */
class Loader<T>(private val fetch: suspend () -> T) {
    var state: Load<T> by mutableStateOf(Load.Loading)
        private set

    suspend fun load() {
        state = try {
            Load.Ready(fetch())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Load.Failed(errorMessage(e))
        }
    }
}

@Composable
fun <T> rememberLoader(key: Any?, fetch: suspend () -> T): Loader<T> {
    val loader = remember(key) { Loader(fetch) }
    LaunchedEffect(loader) { loader.load() }
    return loader
}

/** A list loaded page by page (`?page=`), kept by the caller so it survives tab switches. */
class PagedLoader<T>(private val fetch: suspend (page: Int) -> Page<T>) {
    var items: List<T> by mutableStateOf(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error: String? by mutableStateOf(null)
        private set
    var hasMore by mutableStateOf(false)
        private set
    var loaded by mutableStateOf(false)
        private set
    private var page = 0

    suspend fun refresh() = load(1)

    suspend fun loadMore() {
        if (!loading && hasMore) load(page + 1)
    }

    fun update(transform: (T) -> T) {
        items = items.map(transform)
    }

    private suspend fun load(target: Int) {
        loading = true
        error = null
        try {
            val result = fetch(target)
            items = if (target == 1) result.items else items + result.items
            page = target
            hasMore = result.hasMore
            loaded = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = errorMessage(e)
        } finally {
            loading = false
        }
    }
}

private val thumbnails = LruCache<String, ImageBitmap>(80)

/** A small, cached thumbnail from a public URL (product images on R2). */
@Composable
fun RemoteImage(url: String?, modifier: Modifier = Modifier) {
    val bitmap by produceState(url?.let { thumbnails.get(it) }, url) {
        if (url != null && value == null) {
            value = withContext(Dispatchers.IO) { runCatching { loadThumbnail(url) }.getOrNull() }
                ?.also { thumbnails.put(url, it) }
        }
    }
    Box(modifier.background(Palette.Surface2)) {
        bitmap?.let {
            Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        }
    }
}

private fun loadThumbnail(url: String, targetPx: Int = 192): ImageBitmap? {
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 15_000
    }
    val bytes = try { conn.inputStream.use { it.readBytes() } } finally { conn.disconnect() }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= targetPx && bounds.outHeight / (sample * 2) >= targetPx) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
}
