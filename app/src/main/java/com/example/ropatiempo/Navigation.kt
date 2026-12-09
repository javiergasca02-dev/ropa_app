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
import androidx.compose.material3.Text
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
    ADVANCED_WAKE
}

fun Screen.title(): String = when (this) {
    Screen.MAIN -> ""
    Screen.MANAGE -> "Destinos"
    Screen.PLACE_DETAIL -> ""
    Screen.ADD_DESTINATION -> "Añadir destino"
    Screen.CONFIG -> "Configuración"
    Screen.CONFIG_SCHEDULE -> "Horarios y viajes puntuales"
    Screen.CONFIG_CLOTHING -> "Ropa"
    Screen.CONFIG_ROUTES -> "Mis rutas"
    Screen.TRIP -> "Próximo trayecto"
    Screen.TRANSIT -> "Transporte público"
    Screen.CONFIG_WARDROBE -> "Mi armario"
    Screen.CONFIG_FAVORITES -> "Cómo me muevo"
    Screen.CONFIG_ALERTS -> "Avisos"
    Screen.CONFIG_ADVANCED -> "Ajustes avanzados"
    Screen.ADVANCED_WAKE -> "Horas de despertar"
}

// A qué pantalla se vuelve con "atrás" (null en la principal)
fun Screen.parent(): Screen? = when (this) {
    Screen.MAIN -> null
    Screen.MANAGE, Screen.CONFIG, Screen.TRIP -> Screen.MAIN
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
fun MainHeader(onManage: () -> Unit, onConfig: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("RopaTiempo", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        Box {
            TextButton(onClick = { open = true }) { Text("☰", style = MaterialTheme.typography.titleLarge) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(
                    text = { Text("Gestionar destinos") },
                    onClick = {
                        open = false
                        onManage()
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
        ConfigRow("Horarios y viajes puntuales", "Dónde estás cada día y viajes de unos días") {
            onOpen(Screen.CONFIG_SCHEDULE)
        }
        ConfigRow("Cómo me muevo", "Tus transportes favoritos y tus líneas") {
            onOpen(Screen.CONFIG_FAVORITES)
        }
        ConfigRow("Mis rutas", "Cómo vas de un sitio a otro: carreteras y líneas") {
            onOpen(Screen.CONFIG_ROUTES)
        }
        ConfigRow("Transporte público", "Buscar líneas de Metro y Cercanías entre dos destinos") {
            onOpen(Screen.TRANSIT)
        }
        ConfigRow("Mi armario", "Tus prendas, su abrigo y el widget") {
            onOpen(Screen.CONFIG_WARDROBE)
        }
        ConfigRow("Ropa", "A qué temperatura recomienda cada prenda") {
            onOpen(Screen.CONFIG_CLOTHING)
        }
        ConfigRow("Avisos", "Notificación de la mañana y permisos") {
            onOpen(Screen.CONFIG_ALERTS)
        }
        ConfigRow("Ajustes avanzados", "Horas de despertar, margen de lluvia y pruebas") {
            onOpen(Screen.CONFIG_ADVANCED)
        }
    }
}