package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.carlosalarcongu.nextdrive.data.Document
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Registro de fotos del coche. Cada foto es un documento con un tipo propio y la fecha en el nombre: así entra en
 * la copia de seguridad, se borra con el coche y no hace falta cambiar la base de datos.
 */
internal object PhotoLog {
    const val MIME = "image/x-nextdrive-photo"
    fun isPhoto(d: Document) = d.mimeType == MIME
    fun takenAt(d: Document): Long = d.name.toLongOrNull() ?: 0L
    fun entry(vehicleId: Long, uri: String, takenAt: Long) = Document(vehicleId = vehicleId, name = takenAt.toString(), uriString = uri, mimeType = MIME)

    /** Por meses, el más reciente primero. */
    fun byMonth(photos: List<Document>, locale: Locale = Locale.getDefault()): List<Pair<String, List<Document>>> {
        val f = SimpleDateFormat("LLLL yyyy", locale)
        return photos.sortedByDescending(::takenAt).groupBy { f.format(Date(takenAt(it))).replaceFirstChar { c -> c.titlecase(locale) } }.toList()
    }

    /** Cuándo se hizo la foto según ella misma; [fallback] si no lo dice o la fecha no tiene sentido. */
    fun dateOf(context: Context, uri: Uri, fallback: Long): Long = runCatching {
        val exif = context.contentResolver.openInputStream(uri)!!.use { ExifInterface(it) }
        parseExif(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: exif.getAttribute(ExifInterface.TAG_DATETIME), fallback)
    }.getOrDefault(fallback)

    internal fun parseExif(text: String?, fallback: Long): Long {
        val t = runCatching { SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).apply { isLenient = false; timeZone = TimeZone.getDefault() }.parse(text!!)!!.time }.getOrNull()
        return t?.takeIf { it in 1..fallback } ?: fallback
    }
}

/** Acceso discreto al registro, sobre la imagen del coche: solo una cámara y, si hay, cuántas fotos. */
@Composable
internal fun PhotosChip(count: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val label = tr("Fotos del coche")
    Box(modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Row(Modifier.background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.PhotoCamera, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
            if (count > 0) { Spacer(Modifier.width(6.dp)); Text("$count", color = Color.White, style = MaterialTheme.typography.labelMedium) }
        }
    }
}

@Composable
fun PhotosScreen(vehicleId: Long, viewModel: NextDriveViewModel, onNavigateBack: () -> Unit) {
    val context = LocalContext.current; val prefs = LocalUserPrefs.current; val scope = rememberCoroutineScope(); val feedback = rememberFeedback()
    val stored by viewModel.getPhotosForVehicle(vehicleId).collectAsState(initial = null)
    var viewing by rememberSaveable { mutableStateOf<Long?>(null) }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pending; pending = null
        if (uri != null) { if (ok) { viewModel.addDocument(PhotoLog.entry(vehicleId, uri, System.currentTimeMillis())); feedback(FeedbackType.SUCCESS) } else PrivateFiles.fileOf(context, uri)?.delete() }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val now = System.currentTimeMillis()
            val failed = withContext(Dispatchers.IO) { uris.count { u -> val date = PhotoLog.dateOf(context, u, now); PrivateFiles.keep(context, u)?.also { viewModel.addDocument(PhotoLog.entry(vehicleId, it, date)) } == null } }
            feedback(if (failed == 0) FeedbackType.SUCCESS else FeedbackType.ERROR)
            if (failed > 0) android.widget.Toast.makeText(context, I18n.tr("Alguna foto no se ha podido guardar"), android.widget.Toast.LENGTH_LONG).show()
        }
    }
    fun shoot() {
        val uri = PrivateFiles.uriFor(context, PrivateFiles.newFile(context, "foto.jpg")); pending = uri
        runCatching { camera.launch(Uri.parse(uri)) }.onFailure { pending = null; android.widget.Toast.makeText(context, I18n.tr("No hay ninguna app de cámara"), android.widget.Toast.LENGTH_SHORT).show() }
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(topBar = {
            NdTopBar("Fotos", onBack = onNavigateBack, actions = {
                FloatingAction(Icons.Default.AddPhotoAlternate, "Añadir de la galería") { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                FloatingAction(Icons.Default.PhotoCamera, "Hacer foto") { shoot() }
            })
        }) { padding ->
            val photos = stored
            if (photos != null && photos.isEmpty()) Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyState(Icons.Default.PhotoCamera, "Sin fotos todavía", "Guarda aquí cómo está tu coche: un golpe, una reforma o un viaje.", actionLabel = "Hacer foto") { shoot() }
            } else LazyVerticalGrid(GridCells.Adaptive(108.dp), Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PhotoLog.byMonth(photos.orEmpty()).forEach { (month, list) ->
                    item(key = month, span = { GridItemSpan(maxLineSpan) }) { Text(month, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) }
                    items(list, key = { it.id }) { p -> Thumb(p, "${tr("Foto")} ${formatDate(PhotoLog.takenAt(p), prefs)}", Modifier.animateItem()) { viewing = p.id } }
                }
            }
        }
        stored?.firstOrNull { it.id == viewing }?.let { p ->
            AttachmentViewer(Attachment(p.uriString, formatDate(PhotoLog.takenAt(p), prefs), "image/*"), onDelete = { viewing = null; feedback(FeedbackType.WARNING); viewModel.deletePhoto(p) }) { viewing = null }
        }
    }
}

@Composable
private fun Thumb(p: Document, label: String, modifier: Modifier, onClick: () -> Unit) {
    val state = rememberPage(Attachment(p.uriString, label, "image/*"), 0, 420)
    Box(modifier.aspectRatio(1f).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        when (state) {
            PreviewState.Loading -> {}
            PreviewState.Failed -> Icon(Icons.Default.BrokenImage, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            is PreviewState.Ready -> Image(state.page.image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}
