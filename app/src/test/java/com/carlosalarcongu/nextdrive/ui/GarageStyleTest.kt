package com.carlosalarcongu.nextdrive.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.testutil.appContext
import com.carlosalarcongu.nextdrive.testutil.vehicle
import com.carlosalarcongu.nextdrive.widget.GaragePicture
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GarageStyleTest {
    @Test fun `claves desconocidas caen en el aspecto original`() {
        assertEquals(GarageStyle(), GarageStyle.of(UserPrefs(garageTheme = "?", garageLight = "?", garageFloor = "?")))
        assertEquals(HoloStyle.CLASICO, HoloStyle.of("?")); assertEquals(GarageOrder.PRINCIPAL, GarageOrder.of("?"))
        assertEquals(HoloCyan, GarageStyle().accent(null)); assertEquals(GarageLight.ROJO.color, GarageStyle(light = GarageLight.ROJO).accent(HoloCyan))
    }

    @Test fun `todos los ambientes son oscuros para que se vean los hologramas`() = GarageTheme.entries.forEach { t ->
        listOf(t.wall, t.wallLow, t.ceiling, t.floor, t.floorFar, t.ground).forEach { assertTrue(t.name, it.luminance() < 0.12f) }
    }

    @Test fun `la plaza bordea al coche sin pisarlo ni alejarse de el`() {
        val area = Size(490f, 220f)
        listOf("Tesla" to "Model 3", "Dacia" to "Dokker", "BMW" to "Serie 3").forEach { (brand, model) ->
            val scene = HoloScene(HoloMeshes.of(CarDesigns.designFor(brand, model, 2020)), null); val mesh = scene.mesh
            val shape = HoloBay.around(scene, null, null, area, false)!!
            val at = scene.place(null, null, area, false); val l = mesh.length / 2; val w = mesh.width * 0.46f
            val xy = FloatArray(8); HoloCamera(scene.yaw, scene.pitch, mesh).project(floatArrayOf(mesh.cx - l, 0f, w, mesh.cx + l, 0f, w, mesh.cx + l, 0f, -w, mesh.cx - l, 0f, -w), xy, FloatArray(4))
            for (i in 0..3) {
                val x = at.x + xy[i * 2] * at.scale; val y = at.y + xy[i * 2 + 1] * at.scale
                // Dentro del cuadrilátero: siempre al mismo lado de sus cuatro líneas
                val sides = (0..3).map { k -> val a = shape.corners[k]; val b = shape.corners[(k + 1) % 4]; (b.x - a.x) * (y - a.y) - (b.y - a.y) * (x - a.x) }
                assertTrue("$model $i $sides", sides.all { it > 0 } || sides.all { it < 0 })
                val c = shape.corners[i]; assertTrue("$model $i", kotlin.math.hypot(c.x - x, c.y - y) < 0.7f * shape.meter)
            }
        }
        val moto = HoloBay.around(null, null, androidx.compose.ui.geometry.Rect(100f, 20f, 300f, 180f), area, true)!!
        assertTrue(moto.corners.take(2).all { it.y > 180f } && moto.corners[0].x < 100f && moto.corners[1].x > 300f)
        assertEquals("P-03", GarageStyle().bay(2).label); assertNull(GarageStyle(numbers = false).bay(2).label)
    }

    @Test fun `orden de los coches`() {
        val a = vehicle(1, "Golf", "Volkswagen").copy(year = 2010, currentKm = 5); val b = vehicle(2, "Ibiza", "SEAT").copy(year = null, currentKm = 90); val c = vehicle(3, "A3", "Audi").copy(year = 1999, currentKm = null)
        val l = listOf(a, b, c)
        assertEquals(listOf(1L, 2L, 3L), GarageOrder.PRINCIPAL.sort(l).map { it.id }); assertEquals(listOf(3L, 2L, 1L), GarageOrder.NOMBRE.sort(l).map { it.id })
        assertEquals(listOf(2L, 1L, 3L), GarageOrder.KILOMETROS.sort(l).map { it.id }); assertEquals(listOf(3L, 1L, 2L), GarageOrder.ANTIGUEDAD.sort(l).map { it.id })
    }

    @Test fun `el garaje personalizado se guarda y se restablece`() {
        PrefsStore.put(appContext, PrefKeys.GARAGE_THEME, "NEON"); PrefsStore.put(appContext, PrefKeys.GARAGE_NAMES, false); PrefsStore.put(appContext, PrefKeys.OWNER_NAME, "Ana")
        PrefsStore.load(appContext).let { assertEquals("NEON", it.garageTheme); assertFalse(it.garageNames) }
        PrefsStore.resetGarage(appContext)
        PrefsStore.load(appContext).let { assertEquals("INDUSTRIAL", it.garageTheme); assertTrue(it.garageNames); assertEquals("Ana", it.ownerName) }
    }

    @Test fun `el widget se dibuja con cada ambiente`() {
        val cars = listOf(vehicle(1, "Prius+", "Toyota", colorHex = "#00E5FF").copy(year = 2010), vehicle(2, "Dokker", "Dacia", colorHex = "#FF5252").copy(year = 2015), vehicle(3, "Golf", "Volkswagen", colorHex = "#69F0AE").copy(year = 2016))
        val dir = System.getenv("CLAUDE_JOB_DIR")?.let { File(it, "tmp") }?.takeIf { it.isDirectory }
        val floors = GarageFloorStyle.entries; val holos = HoloStyle.entries
        val colors = GarageTheme.entries.mapIndexed { i, t ->
            val b = GaragePicture.render(appContext, cars, UserPrefs(garageTheme = t.name, garageFloor = floors[i % 3].name, holoStyle = holos[i % 3].name))
            dir?.let { d -> File(d, "tema_${t.name}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            b.getPixel(12, b.height - 60)
        }
        assertEquals("cada ambiente tiene su color", GarageTheme.entries.size, colors.toSet().size)
    }

    // ------------------------------------------------------------------ Capas del holograma

    @Test fun `las lineas marcan el contorno y el halo desborda la silueta`() {
        val car = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
        Canvas(car).drawRect(50f, 25f, 150f, 75f, Paint().apply { color = Color.GRAY })
        val l = HoloImages.layers(car)
        val edges = l.edges!!.asAndroidBitmap(); val glow = l.glow!!.asAndroidBitmap()
        fun a(b: Bitmap, x: Int, y: Int) = b.getPixel(x, y) ushr 24
        assertEquals(200, edges.width); assertTrue(a(edges, 50, 50) > 200); assertEquals(0, a(edges, 100, 50)); assertEquals(0, a(edges, 20, 50))
        assertTrue(a(glow, glow.width / 2, glow.height / 2) > 200)
        val left = (HoloImages.GLOW_PAD + 0.25f) / (1 + 2 * HoloImages.GLOW_PAD) * glow.width
        assertTrue("el halo sale de la silueta", a(glow, left.toInt() - 2, glow.height / 2) in 20..200); assertEquals(0, a(glow, 0, 0))
        assertTrue("las máscaras pesan poco", l.bytes < 200 * 100 * 6)
    }

    @Test fun `la caja del coche siempre es algo mayor que en pantalla`() {
        var w = 5f; while (w < 5000f) { val b = CarBox.baseFor(w); assertTrue("$w -> $b", b >= w && b <= w * 1.41f); w *= 1.13f }
    }

    @Test fun `la imagen cabe en su hueco`() {
        val area = Size(400f, 300f)
        for (moto in listOf(true, false)) for (f in listOf(true, false)) holoRect(area, 1280, 500, moto, f).let { assertTrue(it.width <= 400.1f && it.top >= -0.1f && it.bottom <= 300.1f) }
    }
}
