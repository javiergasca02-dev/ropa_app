package com.example.ropatiempo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import com.example.ropatiempo.LText as Text
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotifySettingsSection(data: AppData, onChange: (AppData) -> Unit) {
    val n = data.notify
    fun update(new: NotifySettings) = onChange(data.copy(notify = new))

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = n.enabled, onCheckedChange = { update(n.copy(enabled = it)) })
            Spacer(Modifier.width(8.dp))
            Text("Enviar notificación (de momento el widget la sustituye; las alarmas siguen refrescando el widget)")
        }
        Spacer(Modifier.height(8.dp))
        Text("¿De dónde sale tu hora de despertar?")
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = n.source == WakeSource.CLOCK,
                onClick = { update(n.copy(source = WakeSource.CLOCK)) },
                label = { Text("Alarma del reloj") }
            )
            FilterChip(
                selected = n.source == WakeSource.FIXED,
                onClick = { update(n.copy(source = WakeSource.FIXED)) },
                label = { Text("Horas fijas") }
            )
        }
        Spacer(Modifier.height(8.dp))

        if (n.source == WakeSource.CLOCK) {
            Text("Solo se avisa de alarmas del reloj que suenen dentro de esta franja:")
            NumberSetting(
                title = "Desde las",
                value = n.windowStartHour,
                range = 0..(n.windowEndHour - 1),
                format = { "$it:00" }
            ) { update(n.copy(windowStartHour = it)) }
            NumberSetting(
                title = "Hasta las",
                value = n.windowEndHour,
                range = (n.windowStartHour + 1)..24,
                format = { "$it:00" }
            ) { update(n.copy(windowEndHour = it)) }
        } else {
            Text("Se usan las horas de despertar de la pestaña Horarios.")
        }

        Spacer(Modifier.height(8.dp))
        NumberSetting(
            title = "Adelanto del aviso sobre la alarma (0 = a la misma hora)",
            value = n.leadMinutes,
            range = 0..60,
            bigStep = 5,
            format = { "$it min" }
        ) { update(n.copy(leadMinutes = it)) }
    }
}
