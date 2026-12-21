package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.content.res.Resources
import android.os.Build
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Traducción de la interfaz. El español es el idioma de origen: cada texto de la app se busca
 * tal cual en `assets/i18n/translations.tsv` (columnas es, en, fr, it, ar). Los textos con datos
 * variables se traducen con plantillas en las que `{}` marca cada dato ("Fuente: {}"); el dato
 * capturado se traduce a su vez, así "Fuente: copia guardada" queda entero en el idioma elegido.
 * Lo que no está en el diccionario (marcas, modelos, matrículas, normas de aceite) se deja igual.
 */
object I18n {
    /** Idiomas de la interfaz, con su nombre en su propio idioma. */
    val languages = linkedMapOf("es" to "Español", "en" to "English", "fr" to "Français", "it" to "Italiano", "ar" to "العربية")
    private val columns = listOf("es", "en", "fr", "it", "ar")

    @Volatile var current: String = "es"
        private set

    private class Template(val regex: Regex, val out: String)
    private class Table(val exact: Map<String, String>, val lower: Map<String, String>, val templates: List<Template>)

    @Volatile private var tables: Map<String, Table>? = null
    private val cache = ConcurrentHashMap<String, String>()

    /** "SYSTEM" se resuelve con el idioma del teléfono (español si no es uno de los disponibles). */
    fun resolve(pref: String?, context: Context? = null): String {
        val p = pref?.lowercase(Locale.ROOT)
        if (p != null && p in languages) return p
        val sys = runCatching {
            // El de la app (Android 13+ permite elegirlo por app) y, si no, el del teléfono
            val cfg = context?.resources?.configuration ?: Resources.getSystem().configuration
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) cfg.locales[0].language else @Suppress("DEPRECATION") cfg.locale.language
        }.getOrNull() ?: Locale.getDefault().language
        return if (sys in languages) sys else "es"
    }

    /** Locale para fechas y números; el árabe usa cifras latinas para no romper los campos numéricos. */
    fun localeFor(lang: String): Locale = when (lang) {
        "ar" -> Locale.forLanguageTag("ar-u-nu-latn")
        else -> Locale.forLanguageTag(lang)
    }

    fun isRtl(lang: String = current) = lang == "ar"

    /** Cambia el idioma activo (y el Locale por defecto, que usan los formateadores de fechas). */
    fun setLanguage(lang: String) {
        val l = if (lang in languages) lang else "es"
        if (l != current) { current = l; cache.clear() }
        Locale.setDefault(localeFor(l))
    }

    fun ensureLoaded(context: Context) {
        if (tables != null) return
        synchronized(this) {
            if (tables != null) return
            tables = runCatching { context.applicationContext.assets.open("i18n/translations.tsv").bufferedReader(Charsets.UTF_8).use { load(it.readText()) } }
                .getOrElse { emptyMap() }
        }
    }

    /** Carga un diccionario desde texto TSV (también lo usan los tests). */
    fun loadFrom(tsv: String) { tables = load(tsv); cache.clear() }

    private fun load(tsv: String): Map<String, Table> {
        val exact = columns.drop(1).associateWith { HashMap<String, String>() }
        val templates = columns.drop(1).associateWith { ArrayList<Template>() }
        tsv.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.forEach { line ->
            val cells = line.split('\t').map { it.replace("\\n", "\n") }
            val src = cells[0]
            for (i in 1 until columns.size) {
                val dst = cells.getOrNull(i)?.takeIf { it.isNotEmpty() } ?: continue
                val lang = columns[i]
                if ("{}" in src) {
                    val pattern = src.split("{}").joinToString("(.+?)") { Regex.escape(it) }
                    templates.getValue(lang) += Template(Regex("^$pattern$", RegexOption.DOT_MATCHES_ALL), dst)
                } else exact.getValue(lang)[src] = dst
            }
        }
        return columns.drop(1).associateWith { lang ->
            val ex = exact.getValue(lang)
            // Las plantillas más largas (más texto fijo) primero: son las más específicas
            Table(ex, ex.entries.associate { it.key.lowercase() to it.value }, templates.getValue(lang).sortedByDescending { it.regex.pattern.length })
        }
    }

    /** Traduce un texto de la interfaz al idioma activo. */
    fun tr(text: String, lang: String = current): String {
        if (lang == "es" || text.isBlank()) return text
        val table = tables?.get(lang) ?: return text
        return cache.getOrPut("$lang\u0000$text") { translate(text, table, 0) }
    }

    private fun translate(text: String, t: Table, depth: Int): String {
        t.exact[text]?.let { return it }
        val trimmed = text.trim()
        if (trimmed != text && trimmed.isNotEmpty()) {
            val inner = translate(trimmed, t, depth)
            if (inner != trimmed) return text.replace(trimmed, inner)
        }
        // MAYÚSCULAS de un texto que el diccionario tiene en minúsculas (títulos, rótulos)
        t.lower[text.lowercase()]?.let { found ->
            return when {
                text == text.uppercase() -> found.uppercase()
                found == found.uppercase() -> found.lowercase().replaceFirstChar { it.titlecase() }
                else -> found
            }
        }
        if (depth < 3) {
            for (tpl in t.templates) {
                val m = tpl.regex.matchEntire(text) ?: continue
                var i = 0
                return Regex("\\{\\}").replace(tpl.out) {
                    val v = m.groupValues.getOrElse(++i) { "" }
                    Regex.escapeReplacement(translate(v, t, depth + 1))
                }
            }
            // Asterisco de obligatorio o dos puntos finales
            for (suffix in listOf("*", ":", ".", "…")) if (text.length > 1 && text.endsWith(suffix)) {
                val base = text.dropLast(1)
                val tr = translate(base, t, depth + 1)
                if (tr != base) return tr + suffix
            }
            // Partes separadas por " · " o " | "
            for (sep in listOf(" · ", " | ", " / ")) if (sep in text) {
                val parts = text.split(sep)
                val out = parts.map { translate(it, t, depth + 1) }
                if (out != parts) return out.joinToString(sep)
            }
        }
        return text
    }
}

/** Texto de recursos traducido al idioma elegido en ajustes (para avisos fuera de la interfaz). */
fun Context.trString(id: Int, vararg args: Any): String = trText(getString(id, *args))

fun Context.trText(text: String): String {
    I18n.ensureLoaded(this)
    return I18n.tr(text, I18n.resolve(PrefsStore.load(this).language, this))
}

/** Idioma activo de la interfaz (lo provee MainActivity; por defecto, español). */
val LocalAppLanguage = staticCompositionLocalOf { "es" }

/** Traduce [text] al idioma de la interfaz. */
@Composable @ReadOnlyComposable
fun tr(text: String): String = I18n.tr(text, LocalAppLanguage.current)

/**
 * Texto traducido. Sustituye a `material3.Text` en todo el paquete `ui` (las declaraciones del
 * propio paquete tienen prioridad sobre `import androidx.compose.material3.*`), de modo que
 * cualquier `Text("…")` de la app sale en el idioma elegido sin tocar cada pantalla.
 */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current
) {
    val lang = LocalAppLanguage.current
    if (lang != "es") I18n.ensureLoaded(LocalContext.current)
    androidx.compose.material3.Text(
        I18n.tr(text, lang), modifier, color, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing,
        textDecoration, textAlign, lineHeight, overflow, softWrap, maxLines, minLines, onTextLayout, style
    )
}
