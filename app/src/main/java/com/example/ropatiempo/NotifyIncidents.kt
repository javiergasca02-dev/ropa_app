package com.example.ropatiempo

import java.time.LocalDateTime
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
// Tiempo máximo para consultar cada fuente de incidencias
private const val INCIDENTS_TIMEOUT_MS = 20_000L

// Incidencias de la DGT que caen en el tramo entre origen y destino, para una carretera
// (activas, y ordenadas: primero lo más grave y lo más reciente)
fun roadHits(snap: RoadSnapshot, leg: RoadLeg, road: String): List<RoadRecord>? {
    val rx = roadRegex(road) ?: return null
    return snap.records
        .filter { r -> rx.containsMatchIn(r.all) && r.isActive() && recordNearLeg(r, leg) }
        .sortedForDisplay()
}

// Líneas de incidencias para la notificación. Vacío si no hay trayectos que comprobar.
suspend fun incidentLines(data: AppData, from: LocalDateTime, to: LocalDateTime): List<String> {
    val r = incidentReport(data, from, to)
    if (r.lines.isEmpty() && r.ok.isEmpty()) return emptyList()
    val hasProblem = r.lines.any { it.startsWith("⚠") || it.startsWith("❔") }
    return if (hasProblem) r.lines else listOf("✅ Sin incidencias en tus trayectos") + r.lines
}

// Resultado para el widget: avisos (⚠ ❔ 🟡) y lo que se ha comprobado y está bien ("Cercanías sin incidencias")
class IncidentReport(val lines: List<String>, val ok: List<String>)

suspend fun incidentReport(data: AppData, from: LocalDateTime, to: LocalDateTime): IncidentReport {
    val okParts = mutableListOf<String>()
    val hourStart = from.withMinute(0).withSecond(0).withNano(0)
    val transports = relevantTransports(data, hourStart, to)
        .filter { it.type.serviceModes().isNotEmpty() }
    val legs = roadLegs(data, hourStart).filter { it.time.isBefore(to) }
    if (transports.isEmpty() && legs.isEmpty()) return IncidentReport(emptyList(), emptyList())

    val (crtm, roads) = coroutineScope {
        val c = async {
            if (transports.isEmpty()) null
            else runCatching { withTimeout(INCIDENTS_TIMEOUT_MS) { retryOnce { crtmSnapshot() } } }
        }
        val r = async {
            if (legs.isEmpty()) null
            else runCatching { withTimeout(INCIDENTS_TIMEOUT_MS) { retryOnce { roadSnapshot() } } }
        }
        c.await() to r.await()
    }

    val lines = mutableListOf<String>()

    val crtmSnap = crtm?.getOrNull()
    transports.forEach { t ->
        val r = evaluateIncidents(t, crtmSnap) ?: return@forEach
        when {
            !r.checked -> lines += "❔ ${t.displayName()}: no se pudo comprobar"
            r.relevant.isNotEmpty() -> {
                val more = if (r.relevant.size > 1) " (+${r.relevant.size - 1} más)" else ""
                lines += "⚠ ${t.displayName()}: ${r.relevant.first().title.take(110)}$more"
            }
            else -> okParts += "${t.type.label} sin incidencias"
        }
    }

    // Si el servicio de la DGT no devuelve nada legible, se trata como no comprobado
    val roadSnap = roads?.getOrNull()?.takeIf { it.records.isNotEmpty() }
    legs.forEach { leg ->
        val trip = "${leg.from.name} → ${leg.to.name}"
        leg.roads.forEach { road ->
            if (roadSnap == null) {
                lines += "❔ $road ($trip): no se pudo comprobar"
            } else {
                val hits = roadHits(roadSnap, leg, road)
                if (!hits.isNullOrEmpty()) {
                    val more = if (hits.size > 1) " (+${hits.size - 1} más)" else ""
                    lines += "⚠ $road ($trip): ${hits.first().summary()}$more"
                }
            }
        }
    }
    if (legs.isNotEmpty() && roadSnap != null &&
        legs.none { leg -> leg.roads.any { !roadHits(roadSnap, leg, it).isNullOrEmpty() } }) {
        okParts += "sin atascos ni accidentes previstos"
    }

    // Retrasos de Cercanías en tiempo real (si falla, simplemente no se añade nada)
    val cercaniasLines = transports
        .filter { it.type == TransportType.CERCANIAS }
        .flatMap { t -> t.line.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() } }
        .distinct()
    val trainInfo = mutableListOf<String>()
    if (cercaniasLines.isNotEmpty()) {
        runCatching {
            withTimeout(INCIDENTS_TIMEOUT_MS) { retryOnce { cercaniasNotificationLines(cercaniasLines, ropaContext?.let { cercaniasWanted(it, data, hourStart, to) } ?: emptyMap()) } }
        }.getOrNull()?.let { trainInfo += it }
    }

    val trainProblems = trainInfo.filter { !it.startsWith("🚆") }
    return IncidentReport((lines + trainProblems).distinct(), okParts.distinct())
}

// Texto de la notificación: el del plan, con las incidencias antes de la línea final "Lleva: …"
suspend fun DayPlan.toNotificationText(data: AppData, from: LocalDateTime): String {
    val lines = toText().lines()
    val last = lines.last()
    val to = from.toLocalDate().plusDays(1).atStartOfDay()
    val extra = runCatching { incidentLines(data, from, to) }.getOrDefault(emptyList())
    val lastLine = if (extra.any { it.startsWith("⚠") }) "$last · ⚠ hay incidencias" else last
    return (lines.dropLast(1) + extra + lastLine).joinToString("\n")
}
// Reintenta una vez tras una pausa corta si falla la red
suspend fun <T> retryOnce(block: suspend () -> T): T =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        delay(1500)
        block()
    }
