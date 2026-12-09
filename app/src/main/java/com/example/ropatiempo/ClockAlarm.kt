package com.example.ropatiempo

import android.app.AlarmManager
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val clockFormat =
    DateTimeFormatter.ofPattern("EEEE d MMM, HH:mm", Locale.forLanguageTag("es-ES"))

@Composable
fun ClockAlarmInfo() {
    val context = LocalContext.current
    var refresh by remember { mutableStateOf(0) }
    val info = remember(refresh) {
        context.getSystemService(AlarmManager::class.java).nextAlarmClock
    }

    Column {
        Text(
            if (info == null) {
                "Próxima alarma del reloj: ninguna"
            } else {
                "Próxima alarma del reloj: " +
                    Instant.ofEpochMilli(info.triggerTime)
                        .atZone(ZoneId.systemDefault())
                        .format(clockFormat)
            }
        )
        Button(onClick = { refresh++ }) { Text("Actualizar") }
    }
}
