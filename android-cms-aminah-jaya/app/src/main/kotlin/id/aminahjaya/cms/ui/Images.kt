package id.aminahjaya.cms.ui

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import id.aminahjaya.cms.data.ApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.min

class PreparedImage(val bytes: ByteArray, val mimeType: String, val fileName: String)

/**
 * Shrinks a picked photo to at most [maxPx] on its long side, turns it upright (camera photos carry
 * their rotation in EXIF) and encodes it as WebP — JPEG before Android 11, which lacks lossy WebP.
 * A 12 MP camera photo goes from ~4 MB to a few hundred KB, well under the API's 10 MB limit.
 */
fun prepareImage(resolver: ContentResolver, uri: Uri, maxPx: Int = 1600): PreparedImage {
    try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw ApiException("File ini bukan foto yang bisa dibaca.")

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw ApiException("File ini bukan foto yang bisa dibaca.")

        val rotation = resolver.openInputStream(uri)?.use { exifRotation(it) } ?: 0
        val scale = min(1f, maxPx.toFloat() / max(decoded.width, decoded.height))
        val matrix = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            if (rotation != 0) postRotate(rotation.toFloat())
        }
        var bitmap = if (matrix.isIdentity) decoded else Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)

        val webp = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        if (!webp && bitmap.hasAlpha()) {
            // JPEG has no transparency: put transparent PNGs on white rather than black.
            val flat = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            Canvas(flat).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(bitmap, 0f, 0f, null) }
            bitmap = flat
        }
        val out = ByteArrayOutputStream()
        @Suppress("NewApi") // guarded by `webp`
        val format = if (webp) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.JPEG
        bitmap.compress(format, 82, out)
        val extension = if (webp) "webp" else "jpg"
        return PreparedImage(out.toByteArray(), if (webp) "image/webp" else "image/jpeg", "foto-${System.currentTimeMillis()}.$extension")
    } catch (e: IOException) {
        throw ApiException("Foto tidak bisa dibuka. Coba foto lain.")
    } catch (e: OutOfMemoryError) {
        throw ApiException("Foto terlalu besar untuk diproses.")
    }
}

private fun exifRotation(stream: java.io.InputStream): Int =
    when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90
        ExifInterface.ORIENTATION_ROTATE_180 -> 180
        ExifInterface.ORIENTATION_ROTATE_270 -> 270
        else -> 0
    }

/**
 * Picks photos from the gallery or the camera and uploads them one after another, in the order
 * chosen. [pending] counts photos still uploading; a form should not save while it is above 0.
 */
@Stable
class PhotoUpload internal constructor(
    private val scope: CoroutineScope,
    private val upload: suspend (Uri) -> String,
    private val notify: (String) -> Unit,
    private val onUploaded: () -> (String) -> Unit,
) {
    var pending by mutableIntStateOf(0)
        private set

    /** The gallery-or-camera sheet is open. */
    var choosing by mutableStateOf(false)

    internal var openGallery: () -> Unit = {}
    internal var openCamera: () -> Unit = {}

    internal fun start(uris: List<Uri>) {
        if (uris.isEmpty()) return
        pending += uris.size
        scope.launch {
            for (uri in uris) {
                try {
                    val url = upload(uri)
                    onUploaded()(url)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    notify(errorMessage(e))
                } finally {
                    pending--
                }
            }
        }
    }
}

@Composable
fun rememberPhotoUpload(
    upload: suspend (Uri) -> String,
    notify: (String) -> Unit,
    multiple: Boolean = false,
    onUploaded: (String) -> Unit,
): PhotoUpload {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onUploaded)
    val photos = remember { PhotoUpload(scope, upload, notify) { latest } }

    val pickOne = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        photos.start(listOfNotNull(uri))
    }
    val pickMany = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK)) { uris ->
        photos.start(uris)
    }
    // Survives the activity being recreated while the camera app is in front.
    var cameraTarget by rememberSaveable { mutableStateOf<String?>(null) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val target = cameraTarget
        cameraTarget = null
        if (saved && target != null) photos.start(listOf(Uri.parse(target)))
    }

    photos.openGallery = {
        val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        if (multiple) pickMany.launch(request) else pickOne.launch(request)
    }
    photos.openCamera = {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        // Photos already uploaded are no longer needed.
        dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 60 * 60 * 1000 }?.forEach { it.delete() }
        val file = File(dir, "foto-${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        cameraTarget = uri.toString()
        try {
            takePicture.launch(uri)
        } catch (e: ActivityNotFoundException) {
            cameraTarget = null
            notify("Tidak ada aplikasi kamera di HP ini.")
        }
    }
    return photos
}

private const val MAX_PICK = 8

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhotoSourceSheet(photos: PhotoUpload) {
    if (!photos.choosing) return
    ModalBottomSheet(
        onDismissRequest = { photos.choosing = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Palette.Surface,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Tambah foto", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 8.dp))
            SourceRow(AppIcons.Gallery, "Pilih dari galeri", "Foto yang sudah ada di HP") {
                photos.choosing = false
                photos.openGallery()
            }
            SourceRow(AppIcons.Camera, "Ambil foto", "Buka kamera sekarang") {
                photos.choosing = false
                photos.openCamera()
            }
        }
    }
}

@Composable
private fun SourceRow(icon: ImageVector, title: String, hint: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(Palette.Mint), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Palette.Ink)
        }
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Palette.Ink)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
    }
}

/**
 * Product photos, three to a row. The first is the cover; tapping a photo offers to make it the
 * cover or remove it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoGrid(urls: List<String>, photos: PhotoUpload, onChange: (List<String>) -> Unit) {
    PhotoSourceSheet(photos)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 8.dp
        // Rounded to whole dp: three tiles plus gaps must not exceed the row, or the third wraps.
        val size = ((maxWidth - gap * 2) / 3).value.toInt().dp
        FlowRow(horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
            urls.forEachIndexed { index, url ->
                var menu by remember { mutableStateOf(false) }
                Box(Modifier.size(size)) {
                    RemoteImage(
                        url,
                        Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).clickable { menu = true },
                        sizePx = 320,
                    )
                    if (index == 0) {
                        StatusBadge(Badge("Utama", Tone.Warn), Modifier.align(Alignment.TopStart).padding(6.dp))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (index > 0) {
                            DropdownMenuItem(text = { Text("Jadikan foto utama") }, onClick = {
                                menu = false
                                onChange(listOf(url) + (urls - url))
                            })
                        }
                        DropdownMenuItem(text = { Text("Hapus foto", color = Palette.BadDeep) }, onClick = {
                            menu = false
                            onChange(urls - url)
                        })
                    }
                }
            }
            repeat(photos.pending) {
                Box(Modifier.size(size).clip(RoundedCornerShape(16.dp)).background(Palette.Surface2), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = Palette.Canvas)
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .size(size)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Palette.Surface2)
                    .clickable { photos.choosing = true },
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = Palette.Canvas)
                Text("Tambah foto", style = MaterialTheme.typography.labelMedium, color = Palette.Canvas)
            }
        }
    }
}

/** One picture (banner, cover, category): a large preview with a replace button. */
@Composable
fun ImageField(url: String?, photos: PhotoUpload, aspectRatio: Float = 16f / 9f, isError: Boolean = false) {
    PhotoSourceSheet(photos)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .clip(RoundedCornerShape(18.dp))
            .background(if (isError) Palette.BadSoft else Palette.Surface2)
            .clickable(enabled = photos.pending == 0) { photos.choosing = true },
        contentAlignment = Alignment.Center,
    ) {
        when {
            photos.pending > 0 -> CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp, color = Palette.Canvas)
            url == null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(AppIcons.Image, contentDescription = null, tint = Palette.Canvas, modifier = Modifier.size(32.dp))
                Text("Ketuk untuk pilih foto", style = MaterialTheme.typography.labelLarge, color = Palette.Canvas)
            }
            else -> {
                RemoteImage(url, Modifier.fillMaxSize(), sizePx = 720)
                Button(
                    onClick = { photos.choosing = true },
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Surface, contentColor = Palette.Ink),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).heightIn(min = 40.dp),
                ) { Text("Ganti foto") }
            }
        }
    }
}
