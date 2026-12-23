package com.carlosalarcongu.nextdrive.ui

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class FactoryDesignsTest {
    private fun d(id: String, brand: String, models: String, from: Int, to: Int?, exclude: String = "") =
        FactoryDesign(id, brand, models.split(','), from, to, exclude.split(',').filter { it.isNotBlank() }.toSet(), "a", "CC0", "", "https://x", null)

    private val sample = listOf(
        d("golf6", "Volkswagen", "Golf", 2008, 2011), d("golf7", "Volkswagen", "Golf", 2012, 2018), d("golf8", "Volkswagen", "Golf", 2019, null),
        d("prius3", "Toyota", "Prius", 2009, 2015), d("priusplus", "Toyota", "Prius+,Prius Plus", 2010, 2021),
        d("cc", "Mercedes-Benz", "Clase C", 2014, 2020), d("cla", "Mercedes-Benz", "Clase CLA,CLA", 2013, 2018),
        d("megane4", "Renault", "Megane", 2016, 2023, "e-tech"), d("yaris4", "Toyota", "Yaris", 2020, null)
    )
    private fun id(brand: String?, model: String?, year: Int?) = FactoryDesigns.find(sample, brand, model, year)?.id

    @Test fun `cada anio lleva a su generacion`() {
        assertEquals("golf6", id("Volkswagen", "Golf", 2011)); assertEquals("golf7", id("vw", "golf gti", 2012))
        assertEquals("golf8", id("Volkswagen", "Golf", 2024)); assertEquals("golf8", id("Volkswagen", "Golf", null))
    }

    @Test fun `un anio sin foto no se sustituye por otra generacion`() {
        assertNull(id("Volkswagen", "Golf", 1995)); assertNull(id("Mercedes-Benz", "Clase C", 2023))
    }

    @Test fun `el Prius mas no se confunde con el Prius`() {
        assertEquals("priusplus", id("Toyota", "Prius+", 2010)); assertEquals("priusplus", id("Toyota", "Prius Plus", 2012))
        assertEquals("prius3", id("Toyota", "Prius", 2010))
    }

    @Test fun `los Mercedes se reconocen por clase o por numero`() {
        assertEquals("cc", id("Mercedes-Benz", "Clase C 220", 2016)); assertEquals("cc", id("Mercedes", "C220 CDI", 2016))
        assertEquals("cla", id("Mercedes-Benz", "CLA 200", 2015)); assertEquals("cla", id("Mercedes-Benz", "Clase CLA", 2015))
    }

    @Test fun `otra carroceria u otro coche con el mismo nombre no usa la foto`() {
        assertNull(id("Volkswagen", "Golf Variant", 2015)); assertNull(id("Volkswagen", "Golf Sportsvan", 2015))
        assertNull(id("Mercedes-Benz", "C220 Coupé", 2016)); assertNull(id("Renault", "Mégane E-Tech", 2022))
        assertNull(id("Toyota", "Yaris Cross", 2022)); assertNull(id(null, "Golf", 2015)); assertNull(id("Seat", "Golf", 2015))
    }

    // ------------------------------------------------------------ índice que se incluye en la app

    private val assets = File("src/main/assets/holo")
    private val bundled by lazy { FactoryDesigns.parse(File(assets, "index.tsv").readText()) }

    @Test fun `cada diseno incluido tiene imagen, autor, licencia libre y enlace`() {
        assertTrue(bundled.size >= 30)
        assertEquals("ids repetidos", bundled.size, bundled.map { it.id }.toSet().size)
        bundled.forEach { b ->
            val img = File(assets, "${b.id}.webp")
            assertTrue("falta ${b.id}", img.exists()); assertTrue("${b.id} pesa ${img.length()}", img.length() in 3_000..200_000)
            assertTrue(b.id, b.author.isNotBlank()); assertTrue(b.id, b.sourceUrl.startsWith("https://commons.wikimedia.org/"))
            assertTrue("${b.id}: ${b.license}", Regex("^(CC0|Public domain|Attribution|CC BY(-SA)? [\\d.]+.*)$").matches(b.license))
            assertTrue(b.id, b.toYear == null || b.toYear!! >= b.fromYear)
        }
        assertEquals("imágenes sin entrada", bundled.map { "${it.id}.webp" }.toSet(), assets.list()!!.filter { it.endsWith(".webp") }.toSet() - views.map { File(it.asset).name }.toSet())
    }

    private val views by lazy { FactoryViews.parse(File(assets, "views.tsv").readText()) }

    @Test fun `cada delantera o trasera incluida tiene imagen, autor, licencia libre y un diseño al que pertenece`() {
        val ids = bundled.map { it.id }.toSet()
        assertTrue("solo ${views.size}", views.size >= 100)
        assertEquals("vistas repetidas", views.size, views.map { it.asset }.toSet().size)
        views.forEach { v ->
            assertTrue(v.asset, v.design in ids)
            val img = File("src/main/assets", v.asset); assertTrue("falta ${v.asset}", img.exists()); assertTrue("${v.asset} pesa ${img.length()}", img.length() in 2_000..80_000)
            assertTrue(v.asset, v.author.isNotBlank()); assertTrue(v.asset, v.sourceUrl.startsWith("https://commons.wikimedia.org/"))
            assertTrue("${v.asset}: ${v.license}", Regex("^(CC0|Public domain|Attribution|CC BY(-SA)? [\\d.]+.*)$").matches(v.license))
            assertTrue("${v.asset} ${v.yaw}", if (v.side == HoloSide.FRONT) v.yaw in -165f..-15f else v.yaw in 15f..165f)
        }
    }

    @Test fun `dos fotos no compiten por el mismo modelo y anio`() {
        bundled.forEach { a ->
            bundled.filter { it !== a && it.brand == a.brand && it.models.any { m -> m in a.models } }.forEach { b ->
                val overlap = a.fromYear <= (b.toYear ?: 9999) && b.fromYear <= (a.toYear ?: 9999)
                assertFalse("${a.id} y ${b.id} se solapan", overlap)
            }
        }
    }

    @Test fun `todas las marcas de coches traen disenos de sobra`() {
        val count = bundled.groupingBy { it.brand }.eachCount()
        // Polestar solo ha hecho seis coches (y un lavado de cara)
        CarCatalog.modelNames.keys.filter { it != "KTM" }.forEach { brand ->
            assertTrue("$brand tiene ${count[brand] ?: 0}", (count[brand] ?: 0) >= if (brand == "Polestar") 7 else 10)
        }
        assertEquals("marcas mal escritas", emptySet<String>(), count.keys - CarCatalog.modelNames.keys)
    }

    @Test fun `todo modelo con foto se encuentra y tiene carroceria en el catalogo`() {
        bundled.forEach { d ->
            assertTrue("${d.id}: ${d.models} no está en el catálogo", d.models.any { m -> CarCatalog.modelNames.getValue(d.brand).any { CarDesigns.norm(it) == CarDesigns.norm(m) } })
            d.models.forEach { m -> assertEquals("${d.brand} $m ${d.fromYear}", d.id, FactoryDesigns.find(bundled, d.brand, m, d.fromYear)?.id) }
        }
    }
}
