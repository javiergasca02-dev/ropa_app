package com.example.ropatiempo

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

// Programa la comprobación de retrasos de la mañana (no necesita permisos especiales)
object WakeScheduler {
    const val ACTION_DELAY = "com.example.ropatiempo.DELAY"
    const val ACTION_CHECK = "com.example.ropatiempo.CHECK"
    private const val CODE_DELAY = 101
    private const val CODE_CHECK = 103
    private const val CHECK_MINUTES = 60L   // cada cuánto se revisa si ha cambiado la alarma

    fun toMillis(t: LocalDateTime): Long = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    fun fromMillis(ms: Long): LocalDateTime = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDateTime()

    // Próxima alarma del reloj del móvil
    fun clockAlarm(context: Context): LocalDateTime? =
        context.getSystemService(AlarmManager::class.java).nextAlarmClock?.let { fromMillis(it.triggerTime) }

    private fun pending(context: Context, code: Int, action: String): PendingIntent =
        PendingIntent.getBroadcast(
            context, code, Intent(context, AlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    // Cuándo comprobar: 10 min antes de tu alarma del reloj, o antes de la hora de alarma recomendada
    fun target(context: Context): LocalDateTime? {
        val now = LocalDateTime.now()
        clockAlarm(context)?.takeIf { it.isBefore(now.plusHours(16)) }?.let { return it.minusMinutes(10) }
        return null
    }

    fun reconcile(context: Context, data: AppData = AppStorage(context).load()) {
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(pending(context, CODE_DELAY, ACTION_DELAY))
        val now = System.currentTimeMillis()
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, now + CHECK_MINUTES * 60_000, pending(context, CODE_CHECK, ACTION_CHECK))
        if (!data.commute.delayAlerts) return
        val t = target(context) ?: return
        val at = maxOf(toMillis(t), now + 10_000)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context, CODE_DELAY, ACTION_DELAY))
    }
}
