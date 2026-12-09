package com.example.ropatiempo

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.time.format.DateTimeFormatter
import java.util.Locale

private val fmt = DateTimeFormatter.ofPattern("EEEE d MMM, HH:mm", Locale.forLanguageTag("es-ES"))

// Estado del aviso automático y permiso de alarmas exactas
@Composable
fun AutoNotificationSection(data: AppData, tick: Int = 0) {
    val context = LocalContext.current
    var refresh by remember { mutableStateOf(0) }
    val exact = remember(tick, refresh) { WakeScheduler.canScheduleExact(context) }
    val next = remember(tick, refresh, data.notify) { WakeScheduler.nextNotification(context, data) }
    val clock = remember(tick, refresh) { WakeScheduler.clockAlarm(context) }

    Column {
        Text("Estado del aviso", style = MaterialTheme.typography.titleMedium)
        Text("Próxima alarma del reloj: ${clock?.format(fmt) ?: "ninguna"}")
        Text("Próximo aviso: ${next?.format(fmt) ?: "ninguno programado"}")
        Text(
            if (exact) "Alarmas exactas: permitidas ✅"
            else "Alarmas exactas: NO permitidas. El aviso puede llegar con retraso."
        )
        if (!exact && Build.VERSION.SDK_INT >= 31) {
            Button(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                        .setData(Uri.parse("package:${context.packageName}"))
                )
            }) { Text("Permitir alarmas exactas") }
        }
        Button(onClick = {
            WakeScheduler.reconcile(context, data)
            refresh++
        }) { Text("Reprogramar y actualizar") }
    }
}

// Datos para diagnosticar por qué un aviso no ha salido
@Composable
fun AlarmDiagnostics() {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    Column {
        Button(onClick = {
            val data = AppStorage(context).load()
            val st = AlarmState(context)
            text = buildString {
                appendLine("Alarmas exactas: ${WakeScheduler.canScheduleExact(context)}")
                appendLine("Notificaciones permitidas: ${hasNotificationPermission(context)}")
                appendLine("Alarma del reloj: ${WakeScheduler.clockAlarm(context)}")
                appendLine("Franja: ${data.notify.windowStartHour}-${data.notify.windowEndHour} h, origen ${data.notify.source}")
                appendLine("Objetivo actual: ${WakeScheduler.findTarget(context, data)}")
                appendLine("Último aviso enviado: ${st.lastNotifiedDate}")
                appendLine("Texto preparado: ${if (st.preparedText != null) "sí" else "no"}")
            }
        }) { Text("Diagnóstico de alarmas") }
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}
