package com.example.ropatiempo

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.example.ropatiempo.LText as Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.UUID

enum class TransportType(
    val label: String,
    val emoji: String,
    val outdoor: Boolean,  // te mojas si llueve (se usará en el aviso de lluvia)
    val hasLine: Boolean   // tiene sentido indicar una línea
) {
    COCHE("Coche", "🚗", false, true),
    MOTO("Moto", "🏍️", true, true),
    BICI("Bici", "🚲", true, false),
    A_PIE("A pie", "🚶", true, false),
    BUS("Autobús", "🚌", false, true),
    METRO("Metro", "🚇", false, true),
    CERCANIAS("Cercanías", "🚆", false, true),
    TRAM("Metro ligero / tranvía", "🚊", false, true)
}

data class Transport(
    val id: String,
    val type: TransportType,
    val line: String,   // vacío si no se indica
    val path: List<Pair<Double, Double>> = emptyList()   // trazado (lat, lon) si se calculó por direcciones
)

fun Transport.displayName(): String =
    "${type.emoji} ${type.label}" + if (line.isNotBlank()) " $line" else ""

// Selector de un transporte (o ninguno), usado al editar un tramo del horario
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransportPicker(
    label: String,
    transports: List<Transport>,
    selectedId: String?,
    onSelect: (String?) -> Unit
) {
    Text(label)
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        FilterChip(
            selected = selectedId == null,
            onClick = { onSelect(null) },
            label = { Text("Ninguno") }
        )
        transports.forEach { t ->
            FilterChip(
                selected = t.id == selectedId,
                onClick = { onSelect(t.id) },
                label = { Text(t.displayName()) }
            )
        }
    }
}

@Composable
fun TransportScreen(data: AppData, onChange: (AppData) -> Unit, modifier: Modifier = Modifier) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Transport?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    LazyColumn(modifier.padding(16.dp)) {
        item {
            Column {
                Text("Tus formas de moverte. En cada tramo del horario eliges la preferida y una de respaldo.")
                Spacer(Modifier.height(8.dp))
                message?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        items(data.transports) { t ->
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(t.displayName(), style = MaterialTheme.typography.titleMedium)
                Row {
                    TextButton(onClick = { editing = t }) { Text("Editar") }
                    TextButton(onClick = {
                        val used = data.blocks.any { it.preferredId == t.id || it.backupId == t.id }
                        if (used) {
                            message = "${t.displayName()} se usa en algún tramo del horario. Cámbialo allí antes de borrarlo."
                        } else {
                            onChange(data.copy(transports = data.transports.filter { it.id != t.id }))
                            message = null
                        }
                    }) { Text("Borrar") }
                }
            }
        }
        item {
            Button(onClick = { adding = true }) { Text("Añadir transporte") }
        }
    }

    if (adding) {
        TransportDialog(
            initial = null,
            onSave = {
                onChange(data.copy(transports = data.transports + it))
                adding = false
            },
            onDismiss = { adding = false }
        )
    }
    editing?.let { old ->
        TransportDialog(
            initial = old,
            onSave = { new ->
                onChange(data.copy(transports = data.transports.map { t -> if (t.id == old.id) new else t }))
                editing = null
            },
            onDismiss = { editing = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransportDialog(initial: Transport?, onSave: (Transport) -> Unit, onDismiss: () -> Unit) {
    var type by remember { mutableStateOf(initial?.type ?: TransportType.COCHE) }
    var line by remember { mutableStateOf(initial?.line ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nuevo transporte" else "Editar transporte") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tipo")
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TransportType.values().forEach { t ->
                        FilterChip(
                            selected = t == type,
                            onClick = { type = t },
                            label = { Text("${t.emoji} ${t.label}") }
                        )
                    }
                }
                if (type.hasLine) {
                    OutlinedTextField(
                        value = line,
                        onValueChange = { line = it },
                        label = { Text(type.lineHint()) },
                        singleLine = true
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    Transport(
                        initial?.id ?: UUID.randomUUID().toString(),
                        type,
                        if (type.hasLine) line.trim() else ""
                    )
                )
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}