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
import androidx.compose.material3.TextButton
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
    ADVANCED_WAKE,
    GUIDE
}

fun Screen.title(): String = when (this) {
    Screen.MAIN -> ""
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
    Screen.CONFIG_ALERTS -> tr("Avisos","Notifications","Benachrichtigungen")
    Screen.CONFIG_ADVANCED -> tr("Ajustes avanzados","Advanced settings","Erweiterte Einstellungen")
    Screen.ADVANCED_WAKE -> tr("Horas de despertar","Wake-up times","Weckzeiten")
    Screen.GUIDE -> tr("Guía rápida","Quick guide","Kurzanleitung")
}

// A qué pantalla se vuelve con "atrás" (null en la principal)
fun Screen.parent(): Screen? = when (this) {
    Screen.MAIN -> null
    Screen.MANAGE, Screen.CONFIG, Screen.TRIP, Screen.GUIDE -> Screen.MAIN
    Screen.PLACE_DETAIL, Screen.ADD_DESTINATION -> Screen.MANAGE
    Screen.ADVANCED_WAKE -> Screen.CONFIG_ADVANCED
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
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(onClick = onBack) { Text("←") }
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (actionText != null) {
            TextButton(onClick = onAction) { Text(actionText) }
        }
    }
}

// Cabecera de la pantalla principal, con el menú desplegable arriba a la derecha
@Composable
fun MainHeader(onManage: () -> Unit, onConfig: () -> Unit, onTrip: () -> Unit = {}, onGuide: () -> Unit = {}) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(tr("¿Qué me pongo?","What to wear?","Was anziehen?"), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        Box {
            TextButton(onClick = { open = true }) { Text("☰", style = MaterialTheme.typography.titleLarge) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(
                    text = { Text("🚗 " + tr("Próximo trayecto","Next trip","Nächste Fahrt")) },
                    onClick = {
                        open = false
                        onTrip()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Gestionar destinos") },
                    onClick = {
                        open = false
                        onManage()
                    }
                )
                DropdownMenuItem(
                    text = { Text("❓ " + tr("Guía rápida","Quick guide","Kurzanleitung")) },
                    onClick = {
                        open = false
                        onGuide()
                    }
                )
                DropdownMenuItem(
                    text = { Text("⚙ Configuración") },
                    onClick = {
                        open = false
                        onConfig()
                    }
                )
            }
        }
    }
}

@Composable
fun ConfigRow(title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(subtitle)
    }
}

@Composable
fun ConfigHome(onOpen: (Screen) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.padding(16.dp)) {
        ConfigRow(tr("Horarios y viajes puntuales","Schedule and one-off trips","Zeiten und einmalige Reisen"), tr("Dónde estás cada día y viajes de unos días","Where you are each day and multi-day trips","Wo du jeden Tag bist und mehrtägige Reisen")) {
            onOpen(Screen.CONFIG_SCHEDULE)
        }
        ConfigRow(tr("Cómo me muevo","How I travel","Wie ich reise"), tr("Tus transportes favoritos y tus líneas","Your favourite transport and lines","Deine Verkehrsmittel und Linien")) {
            onOpen(Screen.CONFIG_FAVORITES)
        }
        ConfigRow(tr("Mis rutas","My routes","Meine Routen"), tr("Cómo vas de un sitio a otro: carreteras y líneas","How you get from A to B: roads and lines","Wie du von A nach B kommst: Straßen und Linien")) {
            onOpen(Screen.CONFIG_ROUTES)
        }
        ConfigRow(tr("Transporte público","Public transport","Öffentlicher Verkehr"), tr("Buscar líneas de Metro y Cercanías entre dos destinos","Find metro and commuter lines between two places","Metro- und S-Bahn-Linien zwischen zwei Zielen finden")) {
            onOpen(Screen.TRANSIT)
        }
        ConfigRow(tr("Mi armario","My wardrobe","Mein Kleiderschrank"), tr("Tus prendas, su abrigo y el widget","Your garments, their warmth and the widget","Deine Kleidung, Wärme und das Widget")) {
            onOpen(Screen.CONFIG_WARDROBE)
        }
        ConfigRow(tr("Ropa","Clothing","Kleidung"), tr("A qué temperatura recomienda cada prenda","Temperature for each garment","Ab welcher Temperatur welche Kleidung")) {
            onOpen(Screen.CONFIG_CLOTHING)
        }
        ConfigRow(tr("Avisos","Notifications","Benachrichtigungen"), tr("Notificación de la mañana y permisos","Morning notification and permissions","Morgendliche Benachrichtigung und Berechtigungen")) {
            onOpen(Screen.CONFIG_ALERTS)
        }
        ConfigRow(tr("Ajustes avanzados","Advanced settings","Erweiterte Einstellungen"), tr("Horas de despertar, margen de lluvia y pruebas","Wake-up times, rain margin and tests","Weckzeiten, Regenspielraum und Tests")) {
            onOpen(Screen.CONFIG_ADVANCED)
        }
    }
}