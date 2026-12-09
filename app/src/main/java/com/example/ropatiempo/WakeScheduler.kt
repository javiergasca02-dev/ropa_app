package com.example.ropatiempo

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

// Estado que cambia solo (no son ajustes del usuario)
class AlarmState(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("ropatiempo_state", Context.MODE_PRIVATE)

    var lastNotifiedDate: String?
        get() = prefs.getString("lastNotified", null)
        set(v) { prefs.edit().putString("lastNotified", v).apply() }

    var preparedFor: Long
        get() = prefs.getLong("preparedFor", 0L)
        set(v) { prefs.edit().putLong("preparedFor", v).apply() }

    var preparedText: String?
        get() = prefs.getString("preparedText", null)
        set(v) { prefs.edit().putString("preparedText", v).apply() }
}

object WakeScheduler {
    const val ACTION_PREPARE = "com.example.ropatiempo.PREPARE"
    const val ACTION_SHOW = "com.example.ropatiempo.SHOW"
    const val ACTION_CHECK = "com.example.ropatiempo.CHECK"
    const val EXTRA_WAKE = "wake"
    const val EXTRA_TEST = "test"

    private const val CODE_PREPARE = 101
    private const val CODE_SHOW = 102
    private const val CODE_CHECK = 103
    private const val CODE_TEST_PREPARE = 201
    private const val CODE_TEST_SHOW = 202

    private const val PREPARE_MINUTES = 5L          // con alarma exacta: cuánto antes se prepara el texto
    private const val PREPARE_MINUTES_INEXACT = 20L // sin permiso de alarma exacta: más margen, Android puede retrasar
    private const val CHECK_MINUTES = 60L   // cada cuánto se revisa si ha cambiado la alarma

    fun toMillis(t: LocalDateTime): Long =
        t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun fromMillis(ms: Long): LocalDateTime =
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDateTime()

    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    // Próxima alarma del reloj del móvil
    fun clockAlarm(context: Context): LocalDateTime? {
        val info = context.getSystemService(AlarmManager::class.java).nextAlarmClock ?: return null
        return fromMillis(info.triggerTime)
    }

    private fun nextFixedWake(data: AppData, skipDate: String?): LocalDateTime? {
        val now = LocalDateTime.now()
        for (offset in 0..7L) {
            val date = now.toLocalDate().plusDays(offset)
            if (date.toString() == skipDate) continue
            val wake = data.wakeUps.firstOrNull { date.dayOfWeek in it.days } ?: continue
            val dt = date.atTime(wake.hour, wake.minute)
            if (dt.isAfter(now)) return dt
        }
        return null
    }

    // La hora de despertar para la que toca avisar, o null si no hay ninguna pendiente
    fun findTarget(context: Context, data: AppData): LocalDateTime? {
        val skip = AlarmState(context).lastNotifiedDate
        val n = data.notify
        return when (n.source) {
            WakeSource.CLOCK -> clockAlarm(context)?.takeIf {
                it.hour >= n.windowStartHour && it.hour < n.windowEndHour &&
                    it.toLocalDate().toString() != skip
            }
            WakeSource.FIXED -> nextFixedWake(data, skip)
        }
    }

    // Cuándo llegará el próximo aviso (para enseñarlo en Ajustes)
    fun nextNotification(context: Context, data: AppData): LocalDateTime? {
        val wake = findTarget(context, data) ?: return null
        val at = wake.minusMinutes(data.notify.leadMinutes.toLong())
        val now = LocalDateTime.now()
        return if (at.isAfter(now)) at else now
    }

    private fun pending(
        context: Context, code: Int, action: String, wakeMillis: Long, test: Boolean
    ): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(action)
            .putExtra(EXTRA_WAKE, wakeMillis)
            .putExtra(EXTRA_TEST, test)
        return PendingIntent.getBroadcast(
            context, code, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    // Pone al día todas las alarmas según el estado actual
    fun reconcile(context: Context, data: AppData = AppStorage(context).load()) {
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(pending(context, CODE_PREPARE, ACTION_PREPARE, 0L, false))
        am.cancel(pending(context, CODE_SHOW, ACTION_SHOW, 0L, false))

        // Revisión periódica: detecta si has cambiado o creado alarmas en el reloj
        val now = System.currentTimeMillis()
        am.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            now + CHECK_MINUTES * 60_000,
            pending(context, CODE_CHECK, ACTION_CHECK, 0L, false)
        )

        val wake = findTarget(context, data) ?: return
        val exact = canScheduleExact(context)

        val wakeMillis = toMillis(wake)
        // Si el aviso ya "debería" haber salido, se manda lo antes posible
        val showAt = maxOf(wakeMillis - data.notify.leadMinutes * 60_000L, now + 10_000)
        val prepMin = if (exact) PREPARE_MINUTES else PREPARE_MINUTES_INEXACT
        val prepareAt = maxOf(showAt - prepMin * 60_000, now + 3_000)

        val prepare = pending(context, CODE_PREPARE, ACTION_PREPARE, wakeMillis, false)
        val show = pending(context, CODE_SHOW, ACTION_SHOW, wakeMillis, false)
        if (exact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, prepareAt, prepare)
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, showAt, show)
        } else {
            // Sin permiso exacto: avisos aproximados (pueden llegar con algunos minutos de retraso)
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, prepareAt, prepare)
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, showAt, show)
        }
    }

    // Prueba: prepara en 5 segundos y muestra la notificación al cabo de 1 minuto
    fun scheduleTest(context: Context): Boolean {
        if (!canScheduleExact(context)) return false
        val am = context.getSystemService(AlarmManager::class.java)
        val now = System.currentTimeMillis()
        am.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, now + 5_000,
            pending(context, CODE_TEST_PREPARE, ACTION_PREPARE, now + 60_000, true)
        )
        am.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, now + 60_000,
            pending(context, CODE_TEST_SHOW, ACTION_SHOW, now + 60_000, true)
        )
        return true
    }
}
