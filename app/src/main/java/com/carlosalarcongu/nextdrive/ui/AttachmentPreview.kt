package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.carlosalarcongu.nextdrive.data.Expense
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Un archivo que se puede ver dentro de la app: documento del vehículo o adjunto de un gasto. */
data class Attachment(val uri: String, val name: String, val mime: String?)

internal fun attachmentsOf(e: Expense): List<Attachment> =
    e.attachedDocumentsUris?.split(",")?.filter { it.isNotBlank() }.orEmpty().map { Attachment(it, e.title, null) }

/** Lee imágenes y páginas de PDF a un tamaño razonable para la pantalla. */
internal object AttachmentLoader {
    class Page(val image: ImageBitmap, val pages: Int)

    fun mimeOf(context: Context, a: Attachment): String {
        a.mime?.takeIf { it != "application/octet-stream" }?.let { return it }
        val uri = Uri.parse(a.uri)
        return runCatching { context.contentResolver.getType(uri) }.getOrNull() ?: if (a.uri.endsWith(".pdf", true)) "application/pdf" else "image/*"
    }

    fun load(context: Context, a: Attachment, page: Int, maxPx: Int): Page? = runCatching {
        val uri = Uri.parse(a.uri)
        if (mimeOf(context, a) == "application/pdf") pdf(context, uri, page, maxPx) else image(context, uri, maxPx)?.let { Page(it.asImageBitmap(), 1) }
    }.getOrNull()

    private fun image(context: Context, uri: Uri, maxPx: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 28) runCatching { // respeta el giro con que se hizo la foto
            val source = if (uri.scheme == "file") ImageDecoder.createSource(File(uri.path!!)) else ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val k = maxOf(info.size.width, info.size.height).toFloat() / maxPx
                if (k > 1f) d.setTargetSize((info.size.width / k).toInt().coerceAtLeast(1), (info.size.height / k).toInt().coerceAtLeast(1))
            }
        }
        fun open() = if (uri.scheme == "file") File(uri.path!!).inputStream() else context.contentResolver.openInputStream(uri)
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, size) }
        var sample = 1
        while (maxOf(size.outWidth, size.outHeight) / (sample * 2) >= maxPx) sample *= 2
        return open()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
    }

    private fun pdf(context: Context, uri: Uri, page: Int, maxPx: Int): Page? {
        val fd = if (uri.scheme == "file") ParcelFileDescriptor.open(File(uri.path!!), ParcelFileDescriptor.MODE_READ_ONLY) else context.contentResolver.openFileDescriptor(uri, "r")
        return fd?.use { PdfRenderer(it).use { r ->
            if (r.pageCount == 0) return@use null
            r.openPage(page.coerceIn(0, r.pageCount - 1)).use { p ->
                val k = maxPx.toFloat() / maxOf(p.width, p.height)
                val bmp = Bitmap.createBitmap((p.width * k).toInt().coerceAtLeast(1), (p.height * k).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                bmp.eraseColor(android.graphics.Color.WHITE)
                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                Page(bmp.asImageBitmap(), r.pageCount)
            }
        } }
    }

    fun openOutside(context: Context, a: Attachment) {
        val uri = Uri.parse(a.uri)
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeOf(context, a)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
            .onFailure { Toast.makeText(context, I18n.tr("No hay ninguna app para abrir este archivo"), Toast.LENGTH_SHORT).show() }
    }
}

internal sealed interface PreviewState { data object Loading : PreviewState; data object Failed : PreviewState; class Ready(val page: AttachmentLoader.Page) : PreviewState }

@Composable
internal fun rememberPage(a: Attachment, page: Int, maxPx: Int): PreviewState {
    val context = LocalContext.current
    var state by remember(a.uri) { mutableStateOf<PreviewState>(PreviewState.Loading) }
    LaunchedEffect(a.uri, page, maxPx) {
        val p = withContext(Dispatchers.IO) { AttachmentLoader.load(context, a, page, maxPx) }
        state = if (p == null) PreviewState.Failed else PreviewState.Ready(p)
    }
    return state
}

/** Vista previa a todo el ancho: la imagen entera, o el PDF pasando sus páginas sin salir de la lista. */
@Composable
internal fun AttachmentPreview(a: Attachment, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val context = LocalContext.current
    var page by remember(a.uri) { mutableIntStateOf(0) }
    val state = rememberPage(a, page, 1400)
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .clickable(onClickLabel = tr("Ver en grande"), onClick = onOpen),
        contentAlignment = Alignment.Center
    ) {
        when (state) {
            PreviewState.Loading -> CircularProgressIndicator(Modifier.padding(80.dp))
            PreviewState.Failed -> Column(Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val pdf = remember(a.uri) { AttachmentLoader.mimeOf(context, a) == "application/pdf" }
                Icon(if (pdf) Icons.Default.PictureAsPdf else Icons.Default.BrokenImage, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("No se puede previsualizar: el archivo se ha movido o borrado", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            is PreviewState.Ready -> {
                val img = state.page.image
                Image(img, contentDescription = tr("Vista previa") + ": " + a.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().aspectRatio((img.width.toFloat() / img.height).coerceIn(0.62f, 3f)))
                if (state.page.pages > 1) PageControls(page, state.page.pages, Modifier.align(Alignment.BottomCenter).padding(10.dp)) { page = it }
            }
        }
    }
}

@Composable
private fun PageControls(page: Int, pages: Int, modifier: Modifier = Modifier, onPage: (Int) -> Unit) {
    Row(modifier.background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(50)), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onPage(page - 1) }, enabled = page > 0) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, tr("Página anterior"), tint = Color.White.copy(alpha = if (page > 0) 1f else 0.3f)) }
        Text("${page + 1} / $pages", color = Color.White, style = MaterialTheme.typography.labelLarge)
        IconButton(onClick = { onPage(page + 1) }, enabled = page < pages - 1) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, tr("Página siguiente"), tint = Color.White.copy(alpha = if (page < pages - 1) 1f else 0.3f)) }
    }
}

/** Visor a pantalla completa dentro de la app: se amplía con dos dedos. */
@Composable
internal fun AttachmentViewer(a: Attachment, onDelete: (() -> Unit)? = null, onClose: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onClose)
    var page by remember(a.uri) { mutableIntStateOf(0) }
    var zoom by remember(a.uri, page) { mutableFloatStateOf(1f) }
    var pan by remember(a.uri, page) { mutableStateOf(Offset.Zero) }
    val state = rememberPage(a, page, 2600)
    Box(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(a.uri, page) {
            detectTransformGestures { _, drag, z, _ ->
                zoom = (zoom * z).coerceIn(1f, 6f)
                val mx = size.width * (zoom - 1) / 2; val my = size.height * (zoom - 1) / 2
                pan = Offset((pan.x + drag.x).coerceIn(-mx, mx), (pan.y + drag.y).coerceIn(-my, my))
            }
        }
    ) {
        when (state) {
            PreviewState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            PreviewState.Failed -> Text("No se puede previsualizar: el archivo se ha movido o borrado", color = Color.White, modifier = Modifier.align(Alignment.Center).padding(32.dp))
            is PreviewState.Ready -> {
                Image(state.page.image, contentDescription = a.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y })
                if (state.page.pages > 1) PageControls(page, state.page.pages, Modifier.align(Alignment.BottomCenter).padding(24.dp)) { page = it }
            }
        }
        Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.5f)).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, tr("Cerrar"), tint = Color.White) }
            Text(a.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (onDelete != null) IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, tr("Borrar"), tint = Color.White) }
            IconButton(onClick = { AttachmentLoader.openOutside(context, a) }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, tr("Abrir con otra app"), tint = Color.White) }
        }
    }
}

/** Adjuntos de un registro en miniaturas grandes; cada uno se quita por separado ([onRemove] null = solo ver). */
@Composable
internal fun AttachmentStrip(items: List<Attachment>, onOpen: (Attachment) -> Unit, onRemove: ((String) -> Unit)? = null, modifier: Modifier = Modifier, big: Boolean = false) {
    if (items.isEmpty()) return
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { a -> key(a.uri) {
            val state = rememberPage(a, 0, if (big) 1000 else 600)
            Box(Modifier.size(width = if (big) 210.dp else 132.dp, height = if (big) 280.dp else 176.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerLowest).clickable(onClickLabel = tr("Ver en grande")) { onOpen(a) }, contentAlignment = Alignment.Center) {
                when (state) {
                    PreviewState.Loading -> CircularProgressIndicator(Modifier.size(24.dp))
                    PreviewState.Failed -> Icon(Icons.Default.BrokenImage, tr("Archivo no disponible"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    is PreviewState.Ready -> Image(state.page.image, contentDescription = tr(a.name), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize())
                }
                if (onRemove != null) IconButton(onClick = { onRemove(a.uri) }, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(32.dp).background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(50))) {
                    Icon(Icons.Default.Close, tr("Quitar adjunto"), tint = Color.White, modifier = Modifier.size(18.dp))
                }
                if (big) Text(a.name, color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 10.dp, vertical = 6.dp))
            }
        } }
    }
}

/** Adjuntos de un registro que se está editando: miniaturas y botón para añadir más. */
@Composable
internal fun AttachmentsSection(uris: List<String>, color: Color, onAdd: () -> Unit, onOpen: (Attachment) -> Unit, onRemove: (String) -> Unit) {
    FormSection("Tickets y adjuntos", Icons.Default.AttachFile, color) {
        if (uris.isEmpty()) Text("El ticket que escanees se queda guardado aquí", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AttachmentStrip(uris.mapIndexed { i, u -> Attachment(u, I18n.tr("Adjunto ${i + 1}"), null) }, onOpen, onRemove)
        OutlinedButton(onClick = onAdd) { Icon(Icons.Default.AttachFile, null); Spacer(Modifier.width(6.dp)); Text("Adjuntar foto o PDF") }
    }
}
