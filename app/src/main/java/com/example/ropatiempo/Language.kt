package com.example.ropatiempo

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class Lang(val flag: String, val label: String) {
    ES("🇪🇸", "Español"), EN("🇬🇧", "English"), DE("🇩🇪", "Deutsch")
}

// Idioma de la interfaz. Los textos se eligen con tr("español", "english", "deutsch").
object L {
    var current by mutableStateOf(Lang.ES)
    private fun prefs(c: Context) = c.getSharedPreferences("ropatiempo_lang", Context.MODE_PRIVATE)

    fun locale(): java.util.Locale = when (current) {
        Lang.ES -> java.util.Locale.forLanguageTag("es-ES")
        Lang.EN -> java.util.Locale.forLanguageTag("en-GB")
        Lang.DE -> java.util.Locale.forLanguageTag("de-DE")
    }

    fun isChosen(c: Context) = prefs(c).contains("lang")

    fun load(c: Context) {
        current = runCatching { Lang.valueOf(prefs(c).getString("lang", "ES") ?: "ES") }.getOrDefault(Lang.ES)
    }

    fun set(c: Context, l: Lang) {
        prefs(c).edit().putString("lang", l.name).apply()
        current = l
    }
}

fun tr(es: String, en: String, de: String): String = when (L.current) {
    Lang.ES -> es
    Lang.EN -> en
    Lang.DE -> de
}

// Pantalla de bienvenida: se elige el idioma con las banderas
@Composable
fun LanguageChooser(onChosen: (Lang) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("🌦👕", fontSize = 56.sp)
        Spacer(Modifier.height(16.dp))
        Text("Idioma · Language · Sprache", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(24.dp))
        Lang.values().forEach { l ->
            Button(onClick = { onChosen(l) }, modifier = Modifier.padding(vertical = 6.dp)) {
                Text("${l.flag}  ${l.label}", fontSize = 22.sp)
            }
        }
    }
}

// Selector de idioma para Ajustes
@Composable
fun LanguageSwitcher() {
    val context = androidx.compose.ui.platform.LocalContext.current
    Column {
        Text(tr("Idioma", "Language", "Sprache"), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Lang.values().forEach { l -> Button(onClick = { L.set(context, l) }) { Text(l.flag) } }
        }
    }
}

// ---------- Traducción por frases ----------
private class Dict(val regex: Regex, val map: Map<String, String>)

private fun flip(s: String): String = if (s.isNotEmpty() && s[0].isLetter())
    (if (s[0].isUpperCase()) s[0].lowercaseChar() else s[0].uppercaseChar()) + s.substring(1) else s

private fun buildDict(col: Int): Dict {
    val m = HashMap<String, String>()
    for (e in GLOSSARY) {
        m[e[0]] = e[col]
        m.getOrPut(flip(e[0])) { flip(e[col]) }
    }
    val keys = m.keys.sortedByDescending { it.length }
    val rx = Regex("(?<![\\p{L}])(" + keys.joinToString("|") { Regex.escape(it) } + ")(?![\\p{L}])")
    return Dict(rx, m)
}

private val dictEn by lazy { buildDict(1) }
private val dictDe by lazy { buildDict(2) }
private val cacheEn = HashMap<String, String>()
private val cacheDe = HashMap<String, String>()

// Traduce un texto escrito en español (también si lleva datos dentro, como horas o nombres)
fun T(s: String): String {
    if (L.current == Lang.ES || s.isBlank()) return s
    val cache = if (L.current == Lang.EN) cacheEn else cacheDe
    cache[s]?.let { return it }
    val d = if (L.current == Lang.EN) dictEn else dictDe
    val r = d.regex.replace(s) { d.map[it.value] ?: it.value }
    if (cache.size > 2000) cache.clear()
    cache[s] = r
    return r
}

// Text de Material que traduce solo
@Composable
fun LText(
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
    style: TextStyle = LocalTextStyle.current
) {
    Text(
        T(text), modifier, color, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing, textDecoration,
        textAlign, lineHeight, overflow, softWrap, maxLines, minLines, style = style
    )
}
