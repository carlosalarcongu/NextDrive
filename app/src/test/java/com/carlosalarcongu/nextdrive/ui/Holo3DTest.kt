package com.carlosalarcongu.nextdrive.ui

import androidx.compose.ui.geometry.Offset
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Holo3DTest {
    private fun car(b: String, m: String, y: Int) = CarDesigns.designFor(b, m, y)
    private val cars = listOf(car("Volkswagen", "Golf", 2016), car("BMW", "Serie 3", 2020), car("Porsche", "911", 2021), car("Mazda", "MX-5", 2018), car("Toyota", "Hilux", 2018),
        car("Volkswagen", "Transporter", 2018), car("Mercedes-Benz", "Clase G", 2019), car("Yamaha", "MT-07", 2020), car("Marca rara", "Modelo raro", 1965))

    @Test fun `todas las generaciones conocidas tienen maqueta sana y a escala`() {
        var n = 0
        for ((brand, models) in CarGenerations.data) for (model in models.keys) for (g in CarDesigns.generationsFor(brand, model)) {
            val d = car(brand, model, g.fromYear); val m = HoloMeshes.of(d); val name = "$brand $model ${g.fromYear}"; n++
            assertTrue(name, m.xyz.all { it.isFinite() } && m.normals.all { it.isFinite() })
            assertTrue("$name vertices ${m.vertices}", m.vertices in 300..8000)
            for (list in listOf(m.body, m.decals, m.lines, m.edges)) assertTrue(name, list.all { it in 0 until m.vertices })
            if (d.body != BodyStyle.MOTO) {
                assertEquals(name, d.lengthM, m.length, 0.05f); assertTrue("$name alto ${m.height}", abs(m.height - d.heightM) < 0.35f)
                assertTrue("$name ancho ${m.width}", m.width in d.lengthM * 0.35f..d.lengthM * 0.66f)
            }
        }
        assertTrue("generaciones: $n", n > 100)
    }

    @Test fun `la maqueta es simetrica y sus caras miran hacia fuera`() {
        for (d in cars) {
            val m = HoloMeshes.of(d)
            if (d.body != BodyStyle.MOTO) {
                val right = (0 until m.vertices).filter { m.xyz[it * 3 + 2] > 0.05f }.sumOf { m.xyz[it * 3 + 2].toDouble() }; val left = (0 until m.vertices).filter { m.xyz[it * 3 + 2] < -0.05f }.sumOf { -m.xyz[it * 3 + 2].toDouble() }
                assertEquals("${d.model}", right, left, right * 0.02)
            }
            // Volumen con signo: positivo si las caras miran hacia fuera
            var v = 0.0
            for (t in m.body.indices step 3) {
                val (a, b, c) = List(3) { k -> val i = m.body[t + k] * 3; Triple(m.xyz[i] - m.cx.toDouble(), m.xyz[i + 1] - m.cy.toDouble(), m.xyz[i + 2].toDouble()) }
                v += a.first * (b.second * c.third - b.third * c.second) - a.second * (b.first * c.third - b.third * c.first) + a.third * (b.first * c.second - b.second * c.first)
            }
            assertTrue("${d.model} $v", v > 0)
        }
    }

    @Test fun `proyectar y deshacer devuelve el mismo punto`() {
        val m = HoloMeshes.of(cars[0]); val back = FloatArray(3)
        for (yaw in listOf(-170f, -32f, 0f, 75f)) {
            val cam = HoloCamera(yaw, 9f, m); val xy = FloatArray(m.vertices * 2); val z = FloatArray(m.vertices); cam.project(m.xyz, xy, z)
            for (i in 0 until m.vertices step 37) { cam.unproject(xy[i * 2], xy[i * 2 + 1], z[i], back, 0); for (k in 0..2) assertEquals(m.xyz[i * 3 + k], back[k], 0.002f) }
        }
        // Negativo = el morro se acerca, y al arrastrar a la derecha lo cercano va a la derecha
        val nose = floatArrayOf(m.length, m.cy, 0f); val xy = FloatArray(2); val z = FloatArray(1)
        HoloCamera(-30f, 0f, m).project(nose, xy, z); assertTrue(z[0] > 0.5f && xy[0] > 0); val before = xy[0]
        HoloCamera(-20f, 0f, m).project(nose, xy, z); assertTrue(xy[0] > before)
    }

    /** Silueta de la propia maqueta desde un ángulo conocido, como si fuera la foto recortada. */
    private fun photo(m: HoloMesh, yaw: Float, pitch: Float): HoloRelief {
        val view = HoloReliefs.Projected(m, HoloCamera(yaw, pitch, m)); val w = 180; val h = (w * view.h / view.w).toInt()
        val z = FloatArray(w * h); view.raster(w, h, z)
        return HoloReliefs.of(w, h, BooleanArray(w * h) { z[it] > HoloReliefs.NOTHING }, 4f, m, false)
    }

    @Test fun `encuentra desde donde se hizo la foto`() {
        for (d in cars.take(3)) for (yaw in listOf(-40f, -20f, 215f)) {
            val r = photo(HoloMeshes.of(d), yaw, 8f)
            assertTrue("${d.model} $yaw -> ${r.yaw} (${r.match})", abs(HoloTurn.wrap(r.yaw - yaw)) <= 10f && r.match > 0.9f)
        }
    }

    @Test fun `la foto con relieve vista desde su sitio no se deforma`() {
        val m = HoloMeshes.of(cars[1]); val r = photo(m, -30f, 8f)
        val n = r.points.size / 3; val xy = FloatArray(n * 2); val z = FloatArray(n)
        HoloCamera(r.yaw, r.pitch, r.mesh!!).project(r.points, xy, z)
        val w = 180 * 4f / r.pixelsPerMeter; val step = xy[2] - xy[0]
        assertEquals(w / HoloRelief.COLUMNS, step, 0.002f)
        for (row in 0..HoloRelief.ROWS) for (c in 0..HoloRelief.COLUMNS) { val i = row * (HoloRelief.COLUMNS + 1) + c; assertEquals(xy[0] + step * c, xy[i * 2], 0.003f); assertEquals(xy[row * (HoloRelief.COLUMNS + 1) * 2 + 1], xy[i * 2 + 1], 0.003f) }
        assertTrue("hay profundidad", z.max() - z.min() > 0.8f)
    }

    @Test fun `la maqueta se amolda al coche de la foto y se viste con ella por los dos lados`() {
        // La "foto" es de un BMW Serie 3 y la maqueta de partida, la de un Audi A4 algo distinto
        val real = HoloMeshes.of(cars[1]); val base = HoloMeshes.of(car("Audi", "A4", 1998)); val yaw = -4f; val pitch = 6f
        val view = HoloReliefs.Projected(real, HoloCamera(yaw, pitch, real)); val w = 200; val h = (w * view.h / view.w).toInt()
        val z = FloatArray(w * h); view.raster(w, h, z); val inside = BooleanArray(w * h) { z[it] > HoloReliefs.NOTHING }
        fun likeness(m: HoloMesh): Float {
            val q = FloatArray(w * h); HoloReliefs.Projected(m, HoloCamera(yaw, pitch, m)).raster(w, h, q)
            var both = 0; var any = 0; for (i in q.indices) { val a = q[i] > HoloReliefs.NOTHING; if (a && inside[i]) both++; if (a || inside[i]) any++ }; return both / any.toFloat()
        }
        val fitted = HoloMould.fit(base, inside, w, h, 0, 0, w - 1, h - 1, yaw, pitch)
        assertTrue("antes ${likeness(base)}, después ${likeness(fitted)}", likeness(fitted) > likeness(base) && likeness(fitted) > 0.93f)
        assertTrue(fitted.xyz.all { it.isFinite() } && fitted.height in base.height * 0.8f..base.height * 1.2f)

        val r = HoloReliefs.of(w, h, inside, 4f, base, true); val wrap = r.wrap!!; val m = r.mesh!!
        for (i in 0 until m.vertices) { assertTrue(wrap.weight[i] in 0f..1f && wrap.weightTwin[i] in 0f..1f); assertTrue(wrap.uv[i * 2] in -0.2f..1.2f && wrap.uv[i * 2 + 1] in -0.2f..1.2f) }
        fun side(s: Float) = (0 until m.vertices).filter { m.normals[it * 3 + 2] * s > 0.9f && m.xyz[it * 3 + 1] in m.height * 0.3f..m.height * 0.6f && m.xyz[it * 3] in m.length * 0.3f..m.length * 0.7f }
        assertTrue("costado de la foto", side(1f).map { wrap.weight[it] }.average() > 0.9); assertTrue("costado reflejado", side(-1f).map { wrap.weightTwin[it] }.average() > 0.9)
        assertTrue("la zaga no sale en la foto", (0 until m.vertices).filter { m.normals[it * 3] < -0.95f }.all { wrap.cover[it] < 0.3f })
        // Una moto no se viste, y una foto sin recortar tampoco
        assertNull(photo(HoloMeshes.of(cars[7]), -20f, 8f).wrap); assertNull(HoloReliefs.flat(300, 200, base).wrap)
    }

    @Test fun `la foto deja paso a la maqueta y vuelve por el otro costado`() {
        assertEquals(1f, HoloTurn.photo(0f), 0f); assertEquals(1f, HoloTurn.photo(-20f), 0f); assertEquals(0f, HoloTurn.photo(40f), 0f)
        var last = 1f; for (a in 0..60) { val p = HoloTurn.photo(a.toFloat()); assertTrue(p <= last && last - p < 0.12f); last = p }
        assertEquals(360f, HoloTurn.home(300f), 0f); assertEquals(-10f, HoloTurn.wrap(710f), 0.001f); assertEquals(180f, HoloTurn.wrap(-180f), 0f)
        val m = HoloMeshes.of(cars[0]); val scene = HoloScene(m, HoloRelief(FloatArray(0), -30f, 8f, 100f, 400f, 0.5f, 0.5f, 0.9f))
        assertEquals(1f, scene.view(0f).weight, 0f); assertFalse(scene.view(0f).mirrored)
        assertEquals(0f, scene.view(90f).weight, 0f)
        scene.view(240f).let { assertEquals(1f, it.weight, 0.01f); assertTrue(it.mirrored) } // −30 + 240 = 210 = 180 − (−30)
        assertEquals(1f, scene.view(720f).weight, 0f)
        // Foto de frente: no hay otro costado que enseñar
        assertFalse(HoloScene(m, HoloRelief(FloatArray(0), -85f, 8f, 100f, 400f, 0.5f, 0.5f, 0.9f)).view(-10f).mirrored)
        assertEquals(0f, HoloScene(m, null).view(0f).weight, 0f)
    }

    /** Foto simulada: la silueta de la maqueta vista desde [yaw], en gris medio. */
    private fun layers(m: HoloMesh, yaw: Float): HoloLayers {
        val view = HoloReliefs.Projected(m, HoloCamera(yaw, 8f, m)); val w = 240; val h = (w * view.h / view.w).toInt(); val z = FloatArray(w * h); view.raster(w, h, z)
        return HoloImages.layers(android.graphics.Bitmap.createBitmap(IntArray(w * h) { if (z[it] > HoloReliefs.NOTHING) 0xFF909090.toInt() else 0 }, w, h, android.graphics.Bitmap.Config.ARGB_8888))
    }

    @Test fun `con cuatro fotos cada lado del holograma sale de la suya`() {
        val d = cars[0]; val m = HoloMeshes.of(d); val by = Corner.entries.associateWith { layers(m, it.yaw) }; val main = Corner.entries.first { it.front }
        val shots = Corner.entries.filter { it != main }.map { HoloShotSource(it.name, it.yaw, Corner.DOUBT, false) }
        val scene = by.getValue(main).fullScene(d, null, main, shots) { by.getValue(Corner.valueOf(it.key)) }
        assertEquals("ninguna se descarta", 3, scene.shots.size)
        for (c in Corner.entries) {
            val v = scene.view(scene.turnTo(c.yaw)); val yaw = (v.shot?.relief ?: scene.relief!!).yaw
            assertFalse("$c enseña un reflejo", v.mirrored); assertEquals("$c", 1f, v.weight, 0.02f)
            assertTrue("$c -> $yaw", abs(HoloTurn.wrap(yaw - c.yaw)) <= 20f)
        }
        // Entre las cuatro visten los cuatro costados: ninguno se queda sin foto
        val wraps = listOfNotNull(scene.wrap) + scene.shots.mapNotNull { it.relief.wrap }; assertEquals(4, wraps.size); val n = scene.mesh.normals
        for ((name, axis, sign) in listOf(Triple("morro", 0, 1f), Triple("zaga", 0, -1f), Triple("derecha", 2, 1f), Triple("izquierda", 2, -1f))) {
            val spots = (0 until scene.mesh.vertices).filter { n[it * 3 + axis] * sign > 0.9f }
            assertTrue(name, spots.isNotEmpty()); assertTrue("$name ${spots.map { i -> wraps.maxOf { it.weight[i] } }.average()}", spots.map { i -> wraps.maxOf { it.weight[i] } }.average() > 0.8)
        }
        // La escena de una sola foto sigue intacta
        assertTrue(by.getValue(main).readyScene(d)!!.shots.isEmpty())
    }

    @Test fun `la foto de la trasera se enseña al pedir la trasera y una que no encaja se descarta`() {
        val d = cars[1]; val m = HoloMeshes.of(d); val main = layers(m, -40f); val rear = layers(m, 62f)
        val scene = main.fullScene(d, null, null, listOf(HoloShotSource("r", 62f, 24, true))) { rear }
        assertSame(rear, scene.view(scene.turnTo(HoloSide.REAR.yaw)).shot?.layers); assertNull(scene.view(0f).shot)
        val post = android.graphics.Bitmap.createBitmap(200, 100, android.graphics.Bitmap.Config.ARGB_8888).apply { android.graphics.Canvas(this).drawRect(98f, 0f, 102f, 100f, android.graphics.Paint().apply { color = -1 }) }
        assertTrue(layers(m, -40f).fullScene(d, null, null, listOf(HoloShotSource("x", 62f, 24, true))) { HoloImages.layers(post) }.shots.isEmpty())
    }

    /** El botón nunca debe dejar el coche a medio camino de su foto, la hicieran por el costado que la hicieran. */
    @Test fun `delantera y trasera llegan siempre a una foto entera`() {
        val d = cars[1]; val m = HoloMeshes.of(d); val main = layers(m, -15f)
        for ((f, r) in listOf(-60f to 60f, -120f to 115f, -105f to 75f, -75f to 105f)) {
            val by = mapOf("f" to layers(m, f), "r" to layers(m, r))
            val scene = main.fullScene(d, null, null, listOf(HoloShotSource("f", f, 12, true), HoloShotSource("r", r, 12, true))) { by.getValue(it.key) }
            assertEquals("$f y $r", 2, scene.shots.size)
            for ((side, key) in listOf(HoloSide.FRONT to "f", HoloSide.REAR to "r")) scene.view(scene.turnTo(side.yaw)).let {
                assertEquals("$side con fotos a $f y $r", 1f, it.weight, 0.02f); assertSame("$side con fotos a $f y $r", by.getValue(key), it.shot?.layers)
            }
        }
    }

    @Test fun `al dar la vuelta entera siempre cabe en su hueco`() {
        val area = androidx.compose.ui.geometry.Size(400f, 220f)
        for (d in cars) for (yaw in listOf(-85f, -45f, 0f, 30f, 200f)) {
            val m = HoloMeshes.of(d); val view = HoloReliefs.Projected(m, HoloCamera(yaw, 8f, m)); val ppm = 100f; val painter = HoloPainter()
            val scene = HoloScene(m, HoloRelief(FloatArray(0), yaw, 8f, ppm, view.w * ppm, -view.x0 / view.w, -view.y0 / view.h, 0.9f))
            val r = holoRect(area, (view.w * ppm).toInt(), (view.h * ppm).toInt(), false, false)
            var last: HoloPlace? = null
            for (turn in 0..360 step 3) {
                painter.look(m, HoloCamera(yaw + turn, 8f, m))
                val base = HoloPlace(r.width / view.w, r.left + r.width * scene.relief!!.originX, r.top + r.height * scene.relief.originY)
                val at = scene.fit(base, painter, turn.toFloat(), area); val name = "${d.model} $yaw+$turn"
                assertTrue(name, at.x + painter.left * at.scale > -4f && at.x + painter.right * at.scale < area.width + 4f)
                last?.let { assertTrue("$name salta", abs(it.scale - at.scale) / at.scale < 0.2f && abs(it.x - at.x) < 26f) }
                last = at
            }
        }
    }

    @Test fun `la inclinacion da relieve y se acostumbra a la postura`() {
        val f = TiltFilter(); assertEquals(Offset.Zero, f.next(0.1f, 0.7f))
        var o = Offset.Zero; repeat(25) { o = f.next(-0.4f, 0.7f) }
        assertTrue("$o", o.x > 6f && abs(o.y) < 0.1f)
        repeat(50) { o = f.next(5f, -9f) }; assertTrue(abs(o.x) <= TiltFilter.MAX_YAW && abs(o.y) <= TiltFilter.MAX_PITCH)
        val g = TiltFilter(); g.next(0f, 0.7f); repeat(1500) { o = g.next(0.3f, 0.7f) }
        assertTrue("$o", abs(o.x) < 0.5f)
    }
}
