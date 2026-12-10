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
        "Retrasos en tu trayecto",
        NotificationManager.IMPORTANCE_HIGH
    )
    channel.description = "Avisa por la mañana si hoy tardas más de lo normal"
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

