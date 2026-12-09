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
import androidx.compose.material3.Text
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
