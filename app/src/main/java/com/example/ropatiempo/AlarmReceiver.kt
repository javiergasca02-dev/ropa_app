package com.example.ropatiempo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

// Se ejecuta cuando suena la alarma
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val date = intent.getStringExtra(AlarmScheduler.EXTRA_DATE)
            ?.let { LocalDate.parse(it) } ?: LocalDate.now()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val data = AppStorage(context).load()

                // Lo primero, dejar programada la siguiente alarma: si falla la descarga, no se rompe la cadena
                AlarmScheduler.schedule(context, data)

                val text = try {
                    withTimeout(8_000) { planDay(data, date)?.toText() }
                        ?: "No hay datos del tiempo para este día."
                } catch (e: Exception) {
                    "No se pudo consultar el tiempo. Abre la app para verlo."
                }
                showNotification(context, "Qué ponerte hoy", text)
            } finally {
                pending.finish()
            }
        }
    }
}

// Reprograma la alarma tras reiniciar, actualizar la app o conceder el permiso
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmScheduler.schedule(context, AppStorage(context).load())
    }
}
