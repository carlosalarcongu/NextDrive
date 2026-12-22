package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import kotlin.coroutines.resume

/**
 * El holograma con el diseño real del coche: se recorta el vehículo de su foto (sin el fondo)
 * en el propio móvil y se guarda para no repetir el trabajo. Si el recorte no está disponible
 * (sin Google Play services), el holograma usa la foto completa.
 */
object HoloCutout {

    private const val MAX_SIDE = 1280

    /** Recorte ya guardado o null. No hace trabajo pesado: apto para la primera pintura. */
    fun cached(context: Context, imageUri: String): Bitmap? =
        cacheFile(context, imageUri).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }

    /** Devuelve el coche recortado (fondo transparente, ajustado a sus bordes) o null. */
    suspend fun cutout(context: Context, imageUri: String): Bitmap? {
        cached(context, imageUri)?.let { return it }
        val source = withContext(Dispatchers.IO) { loadScaled(context, imageUri) } ?: return null
        val foreground = runCatching { segment(source) }.getOrNull() ?: return null
        val trimmed = withContext(Dispatchers.Default) { trimToContent(foreground) } ?: return null
        withContext(Dispatchers.IO) {
            runCatching {
                val file = cacheFile(context, imageUri)
                file.parentFile?.mkdirs()
                file.outputStream().use { trimmed.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        return trimmed
    }

    private suspend fun segment(bitmap: Bitmap): Bitmap? {
        val options = SubjectSegmenterOptions.Builder().enableForegroundBitmap().build()
        val segmenter = SubjectSegmentation.getClient(options)
        try {
            return suspendCancellableCoroutine { cont ->
                segmenter.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { cont.resume(it.foregroundBitmap) }
                    .addOnFailureListener { cont.resume(null) }
            }
        } finally {
            segmenter.close()
        }
    }

    /** Recorta los márgenes transparentes; null si no queda nada visible (no había coche). */
    fun trimToContent(bitmap: Bitmap, alphaThreshold: Int = 24): Bitmap? {
        val w = bitmap.width; val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val box = contentBounds(w, h, alphaThreshold) { x, y -> pixels[y * w + x] ushr 24 } ?: return null
        val (left, top, right, bottom) = box
        // Un recorte diminuto no es un coche: mejor la foto completa
        if ((right - left + 1) * (bottom - top + 1) < w * h * 0.02) return null
        return Bitmap.createBitmap(bitmap, left, top, right - left + 1, bottom - top + 1)
    }

    /** Caja (izquierda, arriba, derecha, abajo) de los píxeles con opacidad suficiente. */
    internal fun contentBounds(width: Int, height: Int, threshold: Int, alphaAt: (Int, Int) -> Int): List<Int>? {
        var left = width; var top = height; var right = -1; var bottom = -1
        for (y in 0 until height) for (x in 0 until width) {
            if (alphaAt(x, y) >= threshold) {
                if (x < left) left = x; if (x > right) right = x
                if (y < top) top = y; if (y > bottom) bottom = y
            }
        }
        return if (right < 0) null else listOf(left, top, right, bottom)
    }

    /** La foto a un tamaño manejable (como mucho [maxSide] de lado) y derecha, aunque se hiciera con el móvil girado. */
    internal fun loadScaled(context: Context, imageUri: String, maxSide: Int = MAX_SIDE): Bitmap? = try {
        val uri = Uri.parse(imageUri)
        fun open() = if (uri.scheme == "file") FileInputStream(File(uri.path!!)) else context.contentResolver.openInputStream(uri)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxSide || bounds.outHeight / (sample * 2) >= maxSide) sample *= 2
        val degrees = runCatching { open()?.use { rotationOf(ExifInterface(it)) } }.getOrNull() ?: 0
        open()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }?.let { fit(it, maxSide, degrees) }
    } catch (e: Exception) { null }

    private fun rotationOf(exif: ExifInterface) = when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90; ExifInterface.ORIENTATION_ROTATE_180 -> 180; ExifInterface.ORIENTATION_ROTATE_270 -> 270; else -> 0
    }

    /** El muestreo solo reduce a la mitad cada vez: aquí se ajusta al tamaño exacto y se endereza. */
    internal fun fit(b: Bitmap, maxSide: Int, degrees: Int): Bitmap {
        val k = (maxSide.toFloat() / maxOf(b.width, b.height)).coerceAtMost(1f)
        if (k == 1f && degrees == 0) return b
        val out = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postScale(k, k); postRotate(degrees.toFloat()) }, true)
        if (out !== b) b.recycle()
        return out
    }

    private fun cacheFile(context: Context, imageUri: String): File {
        val hash = MessageDigest.getInstance("SHA-1").digest(imageUri.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(context.filesDir, "holo_cutouts/$hash.png")
    }

    /** Copia una foto elegida o hecha con la cámara al almacenamiento de la app y devuelve su URI estable. */
    fun keepVehiclePhoto(context: Context, source: Uri, vehicleId: Long): String? = runCatching {
        val dir = File(context.filesDir, "vehicles").apply { mkdirs() }
        val file = File(dir, "vehiculo_${vehicleId}_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(source)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
        Uri.fromFile(file).toString()
    }.getOrNull()

    fun newCameraUri(context: Context): Uri {
        val dir = File(context.cacheDir, "tickets").apply { mkdirs() }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(dir, "coche_${System.currentTimeMillis()}.jpg"))
    }
}
