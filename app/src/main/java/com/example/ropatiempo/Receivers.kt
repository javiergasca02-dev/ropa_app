package com.example.ropatiempo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    WakeScheduler.ACTION_CHECK -> WakeScheduler.reconcile(context)
                    WakeScheduler.ACTION_DELAY -> {
                        withTimeoutOrNull(60_000) { runCatching { DelayWatch.run(context) } }
                        WakeScheduler.reconcile(context)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}

// Reprograma todo tras reiniciar o actualizar la app
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        WakeScheduler.reconcile(context)
        // Al actualizar la app entra la ropa nueva del catálogo y el widget se rehace sin tener que abrirla
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                withTimeoutOrNull(50_000) {
                    runCatching {
                        val storage = AppStorage(context)
                        storage.save(Photos.importCatalog(context, storage.load()))
                        WidgetFlags.forceRefresh = true
                        WearWidget().updateAll(context)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
