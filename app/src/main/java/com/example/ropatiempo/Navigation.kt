package com.example.ropatiempo

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import com.example.ropatiempo.LText as Text
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

enum class Screen {
    MAIN,
    GENERATE,
    MANAGE,
    PLACE_DETAIL,
    ADD_DESTINATION,
    CONFIG,
    CONFIG_SCHEDULE,
    CONFIG_CLOTHING,
    CONFIG_ROUTES,
    TRIP,
    TRANSIT,
    CONFIG_WARDROBE,

    CONFIG_FAVORITES,
    CONFIG_ALERTS,
    CONFIG_ADVANCED,
    ABOUT,
    GUIDE
}

fun Screen.title(): String = when (this) {
    Screen.MAIN -> ""
    Screen.GENERATE -> tr("¿Qué vas a hacer?","What are you up to?","Was hast du vor?")
    Screen.MANAGE -> tr("Destinos","Destinations","Reiseziele")
    Screen.PLACE_DETAIL -> ""
    Screen.ADD_DESTINATION -> tr("Añadir destino","Add destination","Ziel hinzufügen")
    Screen.CONFIG -> tr("Configuración","Settings","Einstellungen")
    Screen.CONFIG_SCHEDULE -> tr("Horarios y viajes puntuales","Schedule and one-off trips","Zeiten und einmalige Reisen")
    Screen.CONFIG_CLOTHING -> tr("Ropa","Clothing","Kleidung")
    Screen.CONFIG_ROUTES -> tr("Mis rutas","My routes","Meine Routen")
    Screen.TRIP -> tr("Próximo trayecto","Next trip","Nächste Fahrt")
    Screen.TRANSIT -> tr("Transporte público","Public transport","Öffentlicher Verkehr")
    Screen.CONFIG_WARDROBE -> tr("Mi armario","My wardrobe","Mein Kleiderschrank")
    Screen.CONFIG_FAVORITES -> tr("Cómo me muevo","How I travel","Wie ich reise")
    Screen.CONFIG_ALERTS -> tr("Avisos de retraso","Delay alerts","Verspätungswarnungen")
    Screen.CONFIG_ADVANCED -> tr("Ajustes avanzados","Advanced settings","Erweiterte Einstellungen")
    Screen.ABOUT -> tr("Privacidad y licencias","Privacy and licences","Datenschutz und Lizenzen")
    Screen.GUIDE -> tr("Guía rápida","Quick guide","Kurzanleitung")
}

// A qué pantalla se vuelve con "atrás" (null en la principal)
fun Screen.parent(): Screen? = when (this) {
    Screen.MAIN -> null
    Screen.MANAGE, Screen.CONFIG, Screen.TRIP, Screen.GUIDE, Screen.GENERATE -> Screen.MAIN
    Screen.PLACE_DETAIL, Screen.ADD_DESTINATION -> Screen.MANAGE
    else -> Screen.CONFIG
}

@Composable
fun ScreenHeader(
    title: String,
    onBack: () -> Unit,
    actionText: String? = null,
    onAction: () -> Unit = {}
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilledTonalIconButton(onClick = onBack, modifier = Modifier.padding(horizontal = 8.dp)) { Text("←", style = MaterialTheme.typography.titleMedium) }
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (actionText != null) {
            FilledTonalButton(onClick = onAction) { Text(actionText) }
        }
    }
}

// Cabecera de la pantalla principal, con el menú desplegable arriba a la derecha
@Composable
fun MainHeader(onManage: () -> Unit, onConfig: () -> Unit, onTrip: () -> Unit = {}, onGuide: () -> Unit = {}, onGenerate: () -> Unit = {}) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(tr("¿Qué me pongo?","What to wear?","Was anziehen?"), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
        Box {
            FilledTonalIconButton(onClick = { open = true }) { Text("☰", style = MaterialTheme.typography.titleMedium) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(text = { Text("✨ " + tr("Generar conjunto","Generate outfit","Outfit generieren")) }, onClick = { open = false; onGenerate() })
                DropdownMenuItem(text = { Text("🚗 " + tr("Próximo trayecto","Next trip","Nächste Fahrt")) }, onClick = { open = false; onTrip() })
                DropdownMenuItem(text = { Text("📍 " + tr("Destinos","Destinations","Reiseziele")) }, onClick = { open = false; onManage() })
                DropdownMenuItem(text = { Text("❓ " + tr("Guía rápida","Quick guide","Kurzanleitung")) }, onClick = { open = false; onGuide() })
                DropdownMenuItem(text = { Text("⚙ " + tr("Configuración","Settings","Einstellungen")) }, onClick = { open = false; onConfig() })
            }
        }
    }
}

@Composable
fun ConfigHome(onOpen: (Screen) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        MenuCard("🗓", tr("Horarios y viajes puntuales","Schedule and one-off trips","Zeiten und einmalige Reisen"), tr("Dónde estás cada día y viajes de unos días","Where you are each day and multi-day trips","Wo du jeden Tag bist und mehrtägige Reisen")) { onOpen(Screen.CONFIG_SCHEDULE) }
        MenuCard("🚇", tr("Transporte público","Public transport","Öffentlicher Verkehr"), tr("Buscar cómo llegar en metro, bus y Cercanías","Find routes by metro, bus and commuter rail","Verbindungen mit Metro, Bus und S-Bahn")) { onOpen(Screen.TRANSIT) }
        MenuCard("👕", tr("Mi armario","My wardrobe","Mein Kleiderschrank"), tr("Tus prendas, su abrigo y el widget","Your garments, their warmth and the widget","Deine Kleidung, Wärme und das Widget")) { onOpen(Screen.CONFIG_WARDROBE) }
        MenuCard("🌡", tr("Ropa y horas","Clothing and times","Kleidung und Zeiten"), tr("A qué temperatura recomienda cada prenda, pijama y despertar","Temperature for each garment, pyjamas and wake-up","Temperaturen, Schlafanzug und Aufstehen")) { onOpen(Screen.CONFIG_CLOTHING) }
        MenuCard("🚦", tr("Avisos de retraso","Delay alerts","Verspätungswarnungen"), tr("Notificación solo si hoy tardas más de lo normal","Notification only if today takes longer than usual","Nur wenn es heute länger dauert")) { onOpen(Screen.CONFIG_ALERTS) }
        MenuCard("🔧", tr("Rutas y favoritos","Routes and favourites","Routen und Favoriten"), tr("Rutas manuales y tus líneas habituales (opcional)","Manual routes and your usual lines (optional)","Manuelle Routen und Lieblingslinien (optional)")) { onOpen(Screen.CONFIG_ROUTES) }
        MenuCard("🚌", tr("Cómo me muevo","How I travel","Wie ich reise"), tr("Tus transportes y líneas favoritos","Your favourite transport and lines","Deine Verkehrsmittel und Linien")) { onOpen(Screen.CONFIG_FAVORITES) }
        MenuCard("⚙", tr("Ajustes avanzados","Advanced settings","Erweiterte Einstellungen"), tr("Margen de lluvia, idioma y asistente de bienvenida","Rain margin, language and welcome assistant","Regenspielraum, Sprache und Assistent")) { onOpen(Screen.CONFIG_ADVANCED) }
        MenuCard("🔒", tr("Privacidad y licencias","Privacy and licences","Datenschutz und Lizenzen"), tr("Qué datos usa la app, de dónde vienen y la licencia","What data the app uses, where it comes from, licence","Welche Daten, Quellen und Lizenz")) { onOpen(Screen.ABOUT) }
    }
}
