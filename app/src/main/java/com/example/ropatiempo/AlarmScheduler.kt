package com.example.ropatiempo

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

data class NextAlarm(val trigger: LocalDateTime, val forDate: LocalDate)

object AlarmScheduler {
    const val EXTRA_DATE = "date"
    const val LEAD_MINUTES = 30L
    private const val CODE_DAILY = 100
    private const val CODE_TEST = 200

    // Próxima alarma: 30 minutos antes de la próxima hora de despertar
    fun nextAlarm(data: AppData, now: LocalDateTime = LocalDateTime.now()): NextAlarm? {
        for (offset in 0..7L) {
            val date = now.toLocalDate().plusDays(offset)
            val wake = data.wakeUps.firstOrNull { date.dayOfWeek in it.days } ?: continue
            val trigger = date.atTime(wake.hour, wake.minute).minusMinutes(LEAD_MINUTES)
            if (trigger.isAfter(now)) return NextAlarm(trigger, date)
        }
        return null
    }

    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun pendingIntent(context: Context, code: Int, date: LocalDate?): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java)
        if (date != null) intent.putExtra(EXTRA_DATE, date.toString())
        return PendingIntent.getBroadcast(
            context, code, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun millis(t: LocalDateTime): Long =
        t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    // Programa (o reprograma) la próxima alarma diaria.
    // Devuelve la alarma programada, o null si no se pudo (sin permiso o sin horas de despertar).
    fun schedule(context: Context, data: AppData): NextAlarm? {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        alarmManager.cancel(pendingIntent(context, CODE_DAILY, null))
        val next = nextAlarm(data) ?: return null
        if (!canScheduleExact(context)) return null
        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            millis(next.trigger),
            pendingIntent(context, CODE_DAILY, next.forDate)
        )
        return next
    }

    // Alarma de prueba dentro de un minuto
    fun scheduleTest(context: Context): Boolean {
        if (!canScheduleExact(context)) return false
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + 60_000,
            pendingIntent(context, CODE_TEST, LocalDate.now())
        )
        return true
    }
}
