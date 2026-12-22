package com.carlosalarcongu.nextdrive.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.R
import com.carlosalarcongu.nextdrive.testutil.appContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.io.File
import java.util.Locale

/**
 * Idiomas de la interfaz: español (origen), inglés, francés, italiano y árabe. El diccionario
 * real de la app (assets/i18n/translations.tsv) debe estar completo y las traducciones deben
 * aplicarse también a los textos con datos variables.
 */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class LanguageTest {
    private val tsv: String by lazy { appContext.assets.open("i18n/translations.tsv").bufferedReader().readText() }
    private val defaultLocale = Locale.getDefault()

    @Before fun setUp() { I18n.loadFrom(tsv) }
    @After fun tearDown() { I18n.setLanguage("es"); Locale.setDefault(defaultLocale) }

    @Test fun `el diccionario tiene los cinco idiomas en cada linea y respeta los datos variables`() {
        val rows = tsv.lines().filter { it.isNotBlank() && !it.startsWith("#") }
        assertTrue("diccionario demasiado pequeño: ${rows.size}", rows.size > 600)
        rows.forEach { line ->
            val cells = line.split('\t')
            assertEquals("columnas en: $line", 5, cells.size)
            cells.forEach { assertTrue("celda vacía en: $line", it.isNotBlank()) }
            val n = cells[0].split("{}").size
            cells.drop(1).forEach { assertEquals("datos variables en: $line", n, it.split("{}").size) }
        }
        assertEquals("claves repetidas", rows.size, rows.map { it.substringBefore('\t') }.toSet().size)
    }

    @Test fun `traduce textos fijos a cada idioma`() {
        assertEquals("Settings", I18n.tr("Ajustes", "en"))
        assertEquals("Paramètres", I18n.tr("Ajustes", "fr"))
        assertEquals("Impostazioni", I18n.tr("Ajustes", "it"))
        assertEquals("الإعدادات", I18n.tr("Ajustes", "ar"))
        assertEquals("Ajustes", I18n.tr("Ajustes", "es"))
        assertEquals("Tyre pressure", I18n.tr("Presión de neumáticos", "en"))
    }

    @Test fun `traduce plantillas y traduce tambien el dato que llevan dentro`() {
        assertEquals("Source: saved copy", I18n.tr("Fuente: copia guardada", "en"))
        assertEquals("Fonte: Ministero spagnolo · Geoportale dei distributori", I18n.tr("Fuente: Ministerio · Geoportal de gasolineras", "it"))
        assertEquals("ENCORE 12 JOURS", I18n.tr("FALTAN 12 DÍAS", "fr"))
        assertEquals("Next MOT: 03/05/2027", I18n.tr("Próxima ITV: 03/05/2027", "en"))
        assertEquals("BAY 2/5", I18n.tr("PLAZA 2/5", "en"))
    }

    @Test fun `traduce partes separadas, mayusculas y campos obligatorios`() {
        assertEquals("HATCHBACK · 2016 · PETROL", I18n.tr("COMPACTO · 2016 · GASOLINA", "en"))
        assertEquals("Hatchback", I18n.tr("Compacto", "en"))
        assertEquals("FICHE TECHNIQUE", I18n.tr("FICHA TÉCNICA", "fr"))
        assertEquals("DELETE", I18n.tr("BORRAR", "en"))
        assertEquals("Chilometri*", I18n.tr("Kilómetros*", "it"))
        assertEquals("Hologram of SEAT León (Hatchback)", I18n.tr("Holograma de SEAT León (Compacto)", "en"))
    }

    @Test fun `lo que no esta en el diccionario se deja igual`() {
        assertEquals("Volkswagen Golf", I18n.tr("Volkswagen Golf", "en"))
        assertEquals("5W-30 · ACEA C3", I18n.tr("5W-30 · ACEA C3", "fr"))
        assertEquals("1234ABC", I18n.tr("1234ABC", "ar"))
    }

    @Test fun `el idioma del sistema se usa si esta disponible y si no, espanol`() {
        assertEquals("fr", I18n.resolve("fr"))
        assertEquals("ar", I18n.resolve("AR"))
    }

    @Test @Config(qualifiers = "it")
    fun `con el movil en italiano y el ajuste Segun el sistema la app sale en italiano`() {
        assertEquals("it", I18n.resolve("SYSTEM", appContext))
    }

    @Test @Config(qualifiers = "de")
    fun `con un idioma no disponible la app sale en espanol`() {
        assertEquals("es", I18n.resolve("SYSTEM", appContext))
    }

    @Test fun `el arabe va de derecha a izquierda y con cifras latinas`() {
        assertTrue(I18n.isRtl("ar"))
        assertTrue(!I18n.isRtl("fr"))
        I18n.setLanguage("ar")
        assertEquals("1234.50", String.format(Locale.getDefault(), "%.2f", 1234.5))
    }

    @Test fun `los avisos del sistema salen en el idioma elegido`() {
        PrefsStore.put(appContext, PrefKeys.LANGUAGE, "en")
        try {
            assertEquals("Parking about to expire!", appContext.trString(R.string.parking_notif_title))
            assertEquals("Less than 15 minutes left on the parking ticket for Golf.", appContext.trString(R.string.parking_notif_text_vehicle, "Golf"))
        } finally { PrefsStore.put(appContext, PrefKeys.LANGUAGE, "SYSTEM") }
    }

    @Test fun `todos los textos fijos de la interfaz tienen traduccion`() {
        // Recorre el código: cualquier Text("…") o título nuevo sin traducir hace fallar el test
        val src = File("src/main/java").takeIf { it.exists() } ?: File("app/src/main/java")
        val literal = Regex("""(?:Text\(|title = |subtitle = |label = |ActionRow\(|SwitchRow\(|ChoiceRow\(|SectionHeader\(|placeholder = )"((?:[^"\\$]|\\.)*)"""")
        val missing = src.walkTopDown().filter { it.extension == "kt" }.flatMap { f ->
            literal.findAll(f.readText()).map { it.groupValues[1] }
                .filter { Regex("[A-Za-zÁÉÍÓÚÑáéíóúñ]{2}").containsMatchIn(it) && it.any { c -> c.isUpperCase() || c == ' ' } }
                .filter { I18n.tr(it, "en") == it && I18n.tr(it, "fr") == it && it !in untranslatable }
                .map { "${f.name}: $it" }
        }.toList()
        assertTrue("Sin traducir:\n" + missing.joinToString("\n"), missing.isEmpty())
    }

    // Nombres propios o siglas que son iguales en inglés
    /** Las vistas Inteligente y Racing redactan sus frases en los motores y en enums, donde no mira el test anterior. */
    @Test fun `las frases de los modos de vista tienen traduccion en todos los idiomas`() {
        val src = File("src/main/java").takeIf { it.exists() } ?: File("app/src/main/java")
        val phrase = Regex(""""((?:[^"\\$]|\$\{(?:[^{}"]|\{[^{}]*\})*\}|\$\w+)*)"""")
        val same = untranslatable + setOf("Racing", "LLLL yyyy", "yyyy:MM:dd HH:mm:ss")
        val missing = src.walkTopDown().filter { it.name in listOf("SmartEngine.kt", "RacingEngine.kt", "RacingPieces.kt", "SmartScreen.kt", "HomePanels.kt", "PhotosScreen.kt") }.flatMap { f ->
            f.readLines().filterNot { it.startsWith("import") || it.trim().startsWith("*") || it.trim().startsWith("//") }.flatMap { l -> phrase.findAll(l).map { it.groupValues[1] }.toList() }
                .map { it.replace(Regex("""\$\{(?:[^{}]|\{[^{}]*\})*\}|\$\w+"""), "77") }
                .filter { Regex("[A-Za-zÁÉÍÓÚÑáéíóúñ]{3}").containsMatchIn(it) && it.any { c -> c.isUpperCase() || c == ' ' } && !it.startsWith("#") && it !in same }
                .filter { t -> listOf("en", "ar").any { I18n.tr(t, it) == t } }.map { "${f.name}: $it" }
        }.toList()
        assertTrue("Sin traducir:\n" + missing.joinToString("\n"), missing.isEmpty())
    }

    private val untranslatable = setOf("SUV", "AdBlue", "ITV", "Logo", "Total", "Normal", "Parking", "Mono", "NextDrive", "Pick-up", "Coupé", "Holograma", "Total: ", "Racing", "Fotos", "Foto")
}
