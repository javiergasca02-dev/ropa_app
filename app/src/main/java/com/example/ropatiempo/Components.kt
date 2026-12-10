package com.example.ropatiempo

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.ropatiempo.LText as Text

// ---------- Tarjetas y filas ----------

// Tarjeta blanca redondeada con título opcional: agrupa ajustes relacionados
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    val body: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (title != null || subtitle != null) Spacer(Modifier.height(8.dp))
            content()
        }
    }
    if (onClick != null) Card(onClick = onClick, modifier = modifier.fillMaxWidth().padding(vertical = 6.dp), colors = colors, elevation = CardDefaults.cardElevation(1.dp), content = body)
    else Card(modifier = modifier.fillMaxWidth().padding(vertical = 6.dp), colors = colors, elevation = CardDefaults.cardElevation(1.dp), content = body)
}

// Fila de ajustes con icono grande, título y explicación; sirve de menú
@Composable
fun MenuCard(icon: String, title: String, subtitle: String, onClick: () -> Unit) {
    SectionCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(44.dp)) {
                Box(contentAlignment = Alignment.Center) { Text(icon, style = MaterialTheme.typography.titleLarge) }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.outline)
        }
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, subtitle: String? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

// ---------- Botones − / + redondos ----------

@Composable
private fun RoundStep(symbol: String, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalIconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(44.dp)) {
        Text(symbol, style = MaterialTheme.typography.titleLarge)
    }
}

// Valor con botones − y + redondos: título a la izquierda, control a la derecha
@Composable
fun ValueStepper(
    title: String,
    value: Int,
    range: IntRange,
    step: Int = 1,
    bigStep: Int? = null,
    format: (Int) -> String = { it.toString() },
    subtitle: String? = null,
    onChange: (Int) -> Unit
) {
    fun go(d: Int) { if (!range.isEmpty()) onChange((value + d).coerceIn(range.first, range.last)) }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        RoundStep("−", value > range.first) { go(-(bigStep ?: step)) }
        Text(format(value), modifier = Modifier.width(68.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        RoundStep("+", value < range.last) { go(bigStep ?: step) }
    }
}

// ---------- Hora ----------

fun fmtTime(minutes: Int): String = if (minutes >= 24 * 60) "24:00" else "%02d:%02d".format(minutes / 60, minutes % 60)

// Hora con − / + de 30 en 30 minutos; al tocar la hora se abre el reloj
// hourOnly: para ajustes que solo guardan horas enteras (sube de hora en hora y el reloj solo deja elegir la hora)
@Composable
fun TimeField(
    title: String,
    minutes: Int,
    onChange: (Int) -> Unit,
    range: IntRange = 0..(24 * 60 - 1),
    hourOnly: Boolean = false,
    subtitle: String? = null
) {
    var open by remember { mutableStateOf(false) }
    val step = if (hourOnly) 60 else 30
    fun go(d: Int) { onChange((minutes + d).coerceIn(range.first, range.last)) }

    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        RoundStep("−", minutes - step >= range.first) { go(-step) }
        Surface(
            onClick = { open = true },
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp)
        ) {
            Text(
                fmtTime(minutes),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        RoundStep("+", minutes + step <= range.last) { go(step) }
    }
    if (open) ClockDialog(title, minutes, hourOnly, range, { open = false }) { onChange(it); open = false }
}

// Reloj redondo estilo alarma del móvil
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClockDialog(title: String, minutes: Int, hourOnly: Boolean, range: IntRange, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState((minutes / 60) % 24, if (hourOnly) 0 else minutes % 60, true)
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp))
                TimePicker(state = state)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancelar") }
                    TextButton(onClick = {
                        val m = state.hour * 60 + (if (hourOnly) 0 else state.minute)
                        onPick((if (m == 0 && range.last >= 24 * 60) 24 * 60 else m).coerceIn(range.first, range.last))
                    }) { Text("Aceptar") }
                }
            }
        }
    }
}

// Hora que se puede dejar sin definir
@Composable
fun OptionalTimeField(title: String, minutes: Int?, default: Int, hourOnly: Boolean = false, subtitle: String? = null, onChange: (Int?) -> Unit) {
    SwitchRow(title, minutes != null, subtitle) { onChange(if (it) default else null) }
    if (minutes != null) TimeField(tr("   Hora", "   Time", "   Uhrzeit"), minutes, { onChange(it) }, hourOnly = hourOnly)
}

// Texto de ayuda pequeño
@Composable
fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
