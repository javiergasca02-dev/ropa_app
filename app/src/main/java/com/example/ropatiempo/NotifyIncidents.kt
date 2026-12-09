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
    return incidentReport(data, from, to).summaryLines()
}

// Resumen para la pantalla principal: vacío si no hay trayectos; si no hay nada grave, una línea que lo dice
fun IncidentReport.summaryLines(): List<String> {
    if (lines.isEmpty() && ok.isEmpty()) return emptyList()
    val hasProblem = lines.any { it.startsWith("⚠") || it.startsWith("❔") }
    return if (hasProblem) lines else listOf("✅ Sin incidencias en tus trayectos") + lines
}

// Una sección por tipo de transporte (🚆 Cercanías, 🚌 Bus, 🚗 Coche) con lo que se ha comprobado de verdad
class IncidentSection(val emoji: String, val title: String, val items: List<String>)

// Resultado para el widget: avisos (⚠ ❔ 🟡) y lo que se ha comprobado y está bien ("Cercanías sin incidencias")
class IncidentReport(val lines: List<String>, val ok: List<String>, val sections: List<IncidentSection> = emptyList())

suspend fun incidentReport(data: AppData, from: LocalDateTime, to: LocalDateTime): IncidentReport {
    val okParts = mutableListOf<String>()
    val hourStart = from.withMinute(0).withSecond(0).withNano(0)
    val transports = relevantTransports(data, hourStart, to)
        .filter { it.type.serviceModes().isNotEmpty() }
    val legs = roadLegs(data, hourStart).filter { it.time.isBefore(to) }
    val train = mutableListOf<String>()
    val bus = mutableListOf<String>()
    val metro = mutableListOf<String>()
    val car = mutableListOf<String>()
    fun sections(): List<IncidentSection> = listOfNotNull(
        IncidentSection("🚆", "Cercanías", train.distinct().ifEmpty { listOf("No hay rutas con Cercanías en tus trayectos") }),
        IncidentSection("🚌", "Bus", bus.distinct().ifEmpty { listOf("No hay rutas con autobús en tus trayectos") }),
        IncidentSection("🚗", "Coche", car.distinct().ifEmpty { listOf("No hay rutas en coche o moto en tus trayectos") }),
        if (metro.isNotEmpty()) IncidentSection("🚇", "Metro y tranvía", metro.distinct()) else null
    )
    if (transports.isEmpty() && legs.isEmpty()) return IncidentReport(emptyList(), emptyList(), sections())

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
        val bucket = when (t.type) { TransportType.CERCANIAS -> train; TransportType.BUS -> bus; else -> metro }
        when {
            !r.checked -> { lines += "❔ ${t.displayName()}: no se pudo comprobar"; bucket += "❔ ${t.displayName()}: no se pudo comprobar" }
            r.relevant.isNotEmpty() -> {
                val more = if (r.relevant.size > 1) " (+${r.relevant.size - 1} más)" else ""
                lines += "⚠ ${t.displayName()}: ${r.relevant.first().title.take(110)}$more"
                bucket += "⚠ ${t.displayName()}: ${r.relevant.first().title.take(110)}$more"
            }
            else -> { okParts += "${t.type.label} sin incidencias"; bucket += "✅ ${t.displayName()}: ningún aviso menciona tu línea" }
        }
    }

    // Si el servicio de la DGT no devuelve nada legible, se trata como no comprobado
    val roadSnap = roads?.getOrNull()?.takeIf { it.records.isNotEmpty() }
    legs.forEach { leg ->
        val trip = "${leg.from.name} → ${leg.to.name}"
        leg.roads.forEach { road ->
            if (roadSnap == null) {
                lines += "❔ $road ($trip): no se pudo comprobar"
                car += "❔ $road ($trip): no se pudo comprobar"
            } else {
                val hits = roadHits(roadSnap, leg, road)
                if (!hits.isNullOrEmpty()) {
                    val more = if (hits.size > 1) " (+${hits.size - 1} más)" else ""
                    lines += "⚠ $road ($trip): ${hits.first().summary()}$more"
                    car += "⚠ $road ($trip): ${hits.first().summary()}$more"
                } else car += "✅ $road ($trip): sin incidencias"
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
        val live = runCatching {
            withTimeout(INCIDENTS_TIMEOUT_MS) { retryOnce { cercaniasNotificationLines(cercaniasLines, ropaContext?.let { cercaniasWanted(it, data, hourStart, to) } ?: emptyMap()) } }
        }.getOrNull()
        if (live == null) train += "❔ Retrasos en tiempo real (Renfe): no se pudo comprobar"
        else {
            trainInfo += live
            if (live.isEmpty()) train += "Retrasos en tiempo real (Renfe): sin trenes que mostrar ahora"
            else train += live
        }
    }

    val trainProblems = trainInfo.filter { !it.startsWith("🚆") }
    return IncidentReport((lines + trainProblems).distinct(), okParts.distinct(), sections())
}

// Texto de la notificación: el del plan, con las incidencias antes de la línea final "Lleva: …"
suspend fun DayPlan.toNotificationText(data: AppData, from: LocalDateTime): String {
    val lines = toText().lines()
    val last = lines.last()
    val to = from.toLocalDate().plusDays(1).atStartOfDay()
    val commute = ropaContext?.let { c -> runCatching { commuteSummary(c, data, from)?.let { listOf(it.headline) + listOfNotNull(alarmAdvice(c, it, from)) } }.getOrNull() }.orEmpty()
    val extra = commute + runCatching { incidentLines(data, from, to) }.getOrDefault(emptyList())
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
