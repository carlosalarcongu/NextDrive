package com.carlosalarcongu.nextdrive.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.ui.*
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Hojas de contactos de los hologramas 3D: cada fila es un vehículo y cada columna, un giro. */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Holo3DSheetTest {
    private val tint = Color(0xFF35E6FF)
    private val w = 330; private val h = 170

    private fun sheet(name: String, rows: List<Pair<String, (Float) -> Bitmap>>, turns: List<Float>) {
        val dir = System.getenv("CLAUDE_JOB_DIR")?.let { File(it, "tmp") } ?: return
        val out = Bitmap.createBitmap(w * turns.size, h * rows.size, Bitmap.Config.ARGB_8888); val c = Canvas(out); c.drawColor(0xFF050B14.toInt())
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = 13f }
        rows.forEachIndexed { y, (text, draw) -> turns.forEachIndexed { x, t -> c.drawBitmap(draw(t), (x * w).toFloat(), (y * h).toFloat(), null) }; c.drawText(text, 6f, y * h + 14f, label) }
        File(dir, "$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shot(scene: HoloScene, layers: HoloLayers?, factory: Boolean, moto: Boolean, style: HoloStyle = HoloStyle.CLASICO): (Float) -> Bitmap = { turn ->
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val size = Size(w.toFloat(), h.toFloat())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(b.asImageBitmap()), size) {
            val r = layers?.let { holoRect(size, it.image.width, it.image.height, moto, factory) }
            drawHolo3D(scene, layers, r, turn, 0f, tint, style, HoloPainter(), moto)
        }
        b
    }

    @Test fun `maquetas de todas las carrocerias`() {
        val cars = listOf(
            Triple("Volkswagen", "Golf", 2016), Triple("BMW", "Serie 3", 2020), Triple("Audi", "A6 Avant", 2016), Triple("Toyota", "RAV4", 2021), Triple("Mercedes-Benz", "Clase G", 2019),
            Triple("Porsche", "911", 2021), Triple("Mazda", "MX-5", 2018), Triple("Volkswagen", "Transporter", 2018), Triple("Toyota", "Hilux", 2018), Triple("Volkswagen", "Golf", 1978), Triple("Yamaha", "MT-07", 2020), Triple("Fiat", "500", 2010), Triple("Ferrari", "458 Italia", 2012), Triple("Tesla", "Model 3", 2024))
        val rows = cars.map { (b, m, y) -> val d = CarDesigns.designFor(b, m, y); "$b $m $y · ${d.body}" to shot(HoloScene(HoloMeshes.of(d), null), null, false, d.body == BodyStyle.MOTO) }
        sheet("holo3d_maquetas", rows, listOf(0f, 32f, 90f, 150f, 212f, -58f))
        val golf = HoloScene(HoloMeshes.of(CarDesigns.designFor("Volkswagen", "Golf", 2016)), null)
        sheet("holo3d_acabados", HoloStyle.entries.map { it.name to shot(golf, null, false, false, it) }, listOf(0f, 32f, 90f, 150f, 212f, -58f))
    }

    @Test fun `fotos con relieve`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val all = FactoryDesigns.all(context); val poor = ArrayList<String>()
        val rows = all.map { f ->
            val bmp = context.assets.open(f.asset).use { BitmapFactory.decodeStream(it) }
            val d = CarDesigns.designFor(f.brand, f.models.first(), f.fromYear)
            val mesh = HoloMeshes.of(d); val relief = HoloReliefs.of(bmp, mesh, true, HoloReliefs.known[f.id])
            if (relief.match < 0.8f) poor += "${f.id} ${relief.match}"
            Triple(f, relief, HoloScene(mesh, relief))
        }
        println("RELIEVE medio=${rows.map { it.second.match }.average()} flojos=$poor")
        println("GIROS " + rows.joinToString { "${it.first.id}:${it.second.yaw.toInt()}/${it.second.pitch.toInt()}/${"%.2f".format(it.second.match)}" })
        val pick = rows.filterIndexed { i, _ -> i % 14 == 9 || rows[i].first.id in listOf("mb_190", "bmw5_f10", "mb_e_w213", "meriva_a", "mb_gls_x166", "mb_sl_r107", "amarok", "duke125", "mb_190sl", "mb_slk_r171") }
        sheet("holo3d_fotos", pick.map { (f, r, s) -> val l = HoloImages.layers(context.assets.open(f.asset).use { BitmapFactory.decodeStream(it) }); "${f.id} ${r.yaw}/${r.pitch} ${"%.2f".format(r.match)}" to shot(s, l, true, CarDesigns.designFor(f.brand, f.models.first(), f.fromYear).body == BodyStyle.MOTO) }, listOf(0f, -25f, 25f, 60f, 100f, 150f, 210f, 240f, 290f))
        assertTrue(rows.map { it.second.match }.average() > 0.82)
        // Fotos cuyo punto de vista se conoce de verlas: morro cerca, de costado y zaga cerca
        fun yaw(id: String) = rows.first { it.first.id == id }.second.yaw
        for (id in listOf("mb_c_w205", "yaris4", "laguna2", "mb_amggt", "clio5")) assertTrue("$id ${yaw(id)}", yaw(id) < -14f)
        for (id in listOf("mb_190", "golf2", "bmw5_f10", "p307", "polo6")) assertTrue("$id ${yaw(id)}", yaw(id) in -12f..12f)
        for (id in listOf("a5_8t", "focus3", "juke1", "mb_gls_x166", "rav4_5")) assertTrue("$id ${yaw(id)}", yaw(id) > 12f)
    }
}
