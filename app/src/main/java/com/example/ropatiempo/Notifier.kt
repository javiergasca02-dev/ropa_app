package com.example.ropatiempo

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import com.example.ropatiempo.LText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.time.LocalDate
import kotlinx.coroutines.launch

private const val CHANNEL_ID = "plan_diario"

fun ensureChannel(context: Context) {
    val channel = NotificationChannel(
        CHANNEL_ID,
        "Recomendación de ropa",
        NotificationManager.IMPORTANCE_HIGH
    )
    channel.description = "Qué ropa llevar según el tiempo del día"
    context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
}

fun hasNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

// Muestra la recomendación: plegada enseña la conclusión, desplegada todas las líneas
@SuppressLint("MissingPermission")
fun showNotification(context: Context, title: String, text: String) {
    if (!hasNotificationPermission(context)) return
    ensureChannel(context)
    val openApp = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
    )
    L.load(context)
    val title = T(title)
    val text = T(text)
    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle(title)
        .setContentText(text.lines().last())
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setContentIntent(openApp)
        .setAutoCancel(true)
        .build()
    NotificationManagerCompat.from(context).notify(1, notification)
}

@Composable
fun NotificationTest(data: AppData) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }

    fun send() {
        scope.launch {
            message = "Calculando…"
            try {
                val plan = planDay(data, LocalDate.now())
                if (plan == null) {
                    message = "No hay datos para hoy"
                } else {
                    showNotification(context, "Qué ponerte hoy", plan.toText())
                    message = "Notificación enviada"
                }
            } catch (e: Exception) {
                message = "No se pudo calcular: ${e.message}"
            }
        }
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) send()
        else message = "Sin permiso de notificaciones no puedo avisarte. " +
            "Puedes darlo en los ajustes del móvil, en Aplicaciones > RopaTiempo > Notificaciones."
    }

    Column {
        Button(onClick = {
            if (hasNotificationPermission(context)) send()
            else launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }) { Text("Enviar notificación de prueba") }
        message?.let { Text(it) }
    }
}
