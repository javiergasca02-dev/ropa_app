package com.example.ropatiempo

import android.content.Context
import java.time.LocalDateTime
import kotlin.math.max

// Aviso de la mañana solo si hay algo raro: hoy tardas bastante más de lo habitual o hay incidencias en tu ruta
object DelayWatch {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("ropatiempo_commute", Context.MODE_PRIVATE)

    // Cuánto tardas normalmente (media móvil de los días sin retraso)
    fun usual(c: Context, destId: String, mode: TravelMode): Int? =
        prefs(c).getInt("base|$destId|${mode.name}", -1).takeIf { it > 0 }

    suspend fun run(context: Context, test: Boolean = false): String? {
        val data = AppStorage(context).load()
        if (!data.commute.delayAlerts && !test) return null
        val now = LocalDateTime.now()
        val plan = (computeCommute(context, data, now) as? CommuteResult.Plan)?.plan ?: return null
        if (plan.mode == TravelMode.OTHER) return null
        if (!test && plan.start.toLocalDate() != now.toLocalDate()) return null

        val p = prefs(context)
        val key = "base|${plan.dest.id}|${plan.mode.name}"
        val usual = p.getInt(key, -1)
        val delayed = usual > 0 && plan.minutes - usual >= max(8, (usual * 0.3).toInt())
        if (usual < 0) p.edit().putInt(key, plan.minutes).apply()
        else if (!delayed) p.edit().putInt(key, (usual * 4 + plan.minutes + 2) / 5).apply()

        val routes = withAutoRoutes(data, plan)
        val problems = runCatching { incidentReport(routes, now, plan.start.plusHours(1)).lines }
            .getOrDefault(emptyList()).filter { it.startsWith("⚠") }.take(2)

        if (!delayed && problems.isEmpty() && !test) return null
        val doneKey = "delay|${plan.start.toLocalDate()}|${plan.dest.id}"
        if (!test && p.getBoolean(doneKey, false)) return null

        val parts = mutableListOf<String>()
        if (delayed) parts += tr(
            "Hoy tardas ${plan.minutes} min en vez de los $usual habituales. Sal a las ${plan.leave.format(hm)} y pon la alarma a las ${plan.wake.format(hm)}.",
            "Today it takes ${plan.minutes} min instead of the usual $usual. Leave at ${plan.leave.format(hm)} and set the alarm for ${plan.wake.format(hm)}.",
            "Heute dauert es ${plan.minutes} Min. statt der üblichen $usual. Geh um ${plan.leave.format(hm)} los und stelle den Wecker auf ${plan.wake.format(hm)}."
        )
        parts += problems
        if (parts.isEmpty()) parts += tr("Sin retrasos: ${plan.minutes} min a ${plan.dest.name}.", "No delays: ${plan.minutes} min to ${plan.dest.name}.", "Keine Verspätungen: ${plan.minutes} Min. nach ${plan.dest.name}.")
        val title = "🚦 " + tr("Retraso en tu trayecto a ${plan.dest.name}", "Delay on your way to ${plan.dest.name}", "Verspätung auf dem Weg nach ${plan.dest.name}")
        val text = parts.joinToString("\n")
        showNotification(context, title, text)
        if (!test) p.edit().putBoolean(doneKey, true).apply()
        return text
    }
}
