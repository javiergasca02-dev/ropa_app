package com.example.ropatiempo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val wakeMillis = intent.getLongExtra(WakeScheduler.EXTRA_WAKE, 0L)
        val test = intent.getBooleanExtra(WakeScheduler.EXTRA_TEST, false)
        val pending = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    WakeScheduler.ACTION_CHECK -> WakeScheduler.reconcile(context)
                    WakeScheduler.ACTION_PREPARE -> prepare(context, wakeMillis, test)
                    WakeScheduler.ACTION_SHOW -> show(context, wakeMillis, test)
                }
            } finally {
                pending.finish()
            }
        }
    }
}

// Reprograma todo tras reiniciar, actualizar la app o conceder el permiso de alarmas
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        WakeScheduler.reconcile(context)
    }
}

private suspend fun computePlanText(data: AppData, wake: LocalDateTime, test: Boolean): String? =
    try {
        withTimeout(45_000) {
            val start = if (test) {
                LocalTime.now().hour.coerceAtMost(data.clothing.endHourFor(wake.toLocalDate()) - 1)
            } else {
                wake.hour
            }
            val from = if (test) LocalDateTime.now() else wake
            planDay(data, wake.toLocalDate(), start)?.toNotificationText(data, from)
                ?: "No hay datos del tiempo para este día."
        }
    } catch (e: Exception) {
        null
    }

// 5 minutos antes: comprueba que la alarma sigue igual y deja preparado el texto
private suspend fun prepare(context: Context, wakeMillis: Long, test: Boolean) {
    val data = AppStorage(context).load()
    val wake = WakeScheduler.fromMillis(wakeMillis)

    if (!test) {
        val current = WakeScheduler.findTarget(context, data)
        if (current == null || current != wake) {
            // La alarma ha cambiado o desaparecido: se recalcula todo
            WakeScheduler.reconcile(context, data)
            return
        }
    }

    if (!data.notify.enabled && !test) {
        // Sin notificación: se refresca el widget con datos nuevos justo antes de la hora de la alarma
        WidgetFlags.forceRefresh = true
        WearWidget().updateAll(context)
        return
    }
    val text = computePlanText(data, wake, test) ?: return
    val state = AlarmState(context)
    state.preparedFor = wakeMillis
    state.preparedText = text
}

// A la hora del aviso: muestra el texto ya preparado, sin depender de la red
private suspend fun show(context: Context, wakeMillis: Long, test: Boolean) {
    val data = AppStorage(context).load()
    val state = AlarmState(context)
    val wake = WakeScheduler.fromMillis(wakeMillis)
    val date = wake.toLocalDate().toString()

    if (!test && state.lastNotifiedDate == date) return // ya se avisó ese día

    if (!data.notify.enabled && !test) {
        WidgetFlags.forceRefresh = true
        WearWidget().updateAll(context)
        state.lastNotifiedDate = date
        WakeScheduler.reconcile(context, data)
        return
    }

    val text = (if (state.preparedFor == wakeMillis) state.preparedText else null)
        ?: computePlanText(data, wake, test)
        ?: "No se pudo consultar el tiempo. Abre la app para verlo."

    showNotification(context, if (test) "Qué ponerte hoy (prueba)" else "Qué ponerte hoy", text)

    state.preparedText = null
    state.preparedFor = 0L
    if (!test) {
        state.lastNotifiedDate = date
        WakeScheduler.reconcile(context, data)
    }
}
