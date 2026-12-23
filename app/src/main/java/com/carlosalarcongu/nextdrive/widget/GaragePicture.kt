package com.carlosalarcongu.nextdrive.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.carlosalarcongu.nextdrive.data.Vehicle
import com.carlosalarcongu.nextdrive.ui.*

/** El garaje en primera persona dibujado como imagen para el widget (un widget no puede usar Compose). */
internal object GaragePicture {
    const val W = 900
    const val H = 560

    fun render(context: Context, vehicles: List<Vehicle>, prefs: UserPrefs): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val count = vehicles.size
        val style = GarageStyle.of(prefs)
        val sign = style.light.color?.toArgb() ?: 0xFF00E5FF.toInt()
        CanvasDrawScope().draw(Density(2f), LayoutDirection.Ltr, Canvas(bmp.asImageBitmap()), Size(W.toFloat(), H.toFloat())) {
            // Encuadre más cerrado que en la app: el widget es apaisado y pequeño
            val pr = Projector(size.width, size.height, 0f, GarageView.of(size.width, size.height, count, 0f, wide = 1.9f))
            drawGarageRoom(count, pr, style.accent(vehicles.firstOrNull()?.let { parseHoloColor(it.colorHex) }), style = style)
            vehicles.indices.sortedByDescending { GarageCamera.slotZ(it, count) }.forEach { i -> drawCar(context, vehicles[i], i, pr, count, HoloStyle.of(prefs.holoStyle), style.bay(i, count)) }
        }
        val c = android.graphics.Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD); letterSpacing = 0.12f; color = sign; textSize = 34f; setShadowLayer(14f, 0f, 0f, sign) }
        val owner = prefs.ownerName.trim()
        val title = I18n.tr(if (owner.isEmpty()) "GARAJE" else "GARAJE DE ${owner.uppercase()}")
        while (p.measureText(title) > W * 0.9f) p.textSize -= 2f
        c.drawText(title, W / 2f, 58f, p)
        if (count == 0) c.drawText(I18n.tr("Tu garaje está vacío"), W / 2f, H * 0.6f, p.apply { textSize = 28f; clearShadowLayer(); color = 0xCCFFFFFF.toInt() })
        // Esquinas redondeadas también en los móviles que no recortan los widgets
        val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(out).drawRoundRect(0f, 0f, W.toFloat(), H.toFloat(), 48f, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.BitmapShader(bmp, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP) })
        return out
    }

    private fun DrawScope.drawCar(context: Context, v: Vehicle, index: Int, pr: Projector, count: Int, holo: HoloStyle, bay: HoloBay) {
        val z = GarageCamera.slotZ(index, count); val side = GarageCamera.side(index, count)
        val tint = parseHoloColor(v.colorHex) ?: HoloCyan
        val floor = pr.pt(GarageCamera.slotX(index, count), 0f, z); val s = pr.scale(z)
        val moto = CarCatalog.bodyStyleFor(v.brand, v.model) == BodyStyle.MOTO
        // 4,7 m de coche; los de los lados, girados, se ven más cortos
        val w = 4.7f * s * (if (side == 0) 1f else 0.74f); val h = 4.7f * s / 2.3f
        val own = v.mainPhoto
        val factory = if (own == null) FactoryDesigns.find(context, v.brand, v.model, v.modelYear) else null
        val layers = if (own == null) factory?.let { FactoryDesigns.loadLayers(context, it) }
        else HoloImages.get(own) ?: HoloCutout.cached(context, own)?.let(HoloImages::layers)
        val design = CarDesigns.designFor(v.brand, v.model, v.modelYear)
        val scene = layers?.scene(design, factory, CornerPhotos.parse(v.cornerPhotos).cornerOf(own)) ?: HoloScene(HoloMeshes.of(design), null)
        translate(floor.x - w / 2, floor.y - h * 0.94f) {
            scale(if (side > 0) -1f else 1f, 1f, pivot = Offset(w / 2, h / 2)) {
                if (layers != null) {
                    val iw = layers.image.width; val ih = layers.image.height
                    val k = minOf(w / iw, h * (if (moto) 0.78f else 1f) / ih); val dw = iw * k; val dh = ih * k
                    val at = Rect(Offset((w - dw) / 2, h - dh), Size(dw, dh))
                    HoloBay.around(scene, layers, at, Size(w, h), moto)?.let { drawBay(it, bay) }
                    drawHoloLayers(layers, at, tint, holo)
                } else CanvasDrawScope().draw(this, layoutDirection, drawContext.canvas, Size(w, h)) {
                    HoloBay.around(scene, null, null, size, moto)?.let { drawBay(it, bay) }
                    drawHolo3D(scene, null, null, 0f, 0f, tint, holo, HoloPainter(), design.body == BodyStyle.MOTO)
                }
            }
        }
    }
}
