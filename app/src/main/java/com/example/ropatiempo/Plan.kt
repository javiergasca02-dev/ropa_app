package com.example.ropatiempo

import java.time.LocalDate
import kotlin.math.roundToInt

data class SegmentAdvice(
    val place: Place,
    val fromHour: Int,
    val toHour: Int,
    val advice: Advice
)

data class DayPlan(
    val segments: List<SegmentAdvice>,
    val layer: Layer,
    val umbrella: Boolean,
    val suggestLayers: Boolean,
    val trips: List<TripCheck> = emptyList()
)

suspend fun planDay(data: AppData, date: LocalDate, startHourOverride: Int? = null): DayPlan? {
    val dayEnd = data.clothing.endHourFor(date)
    val wake = data.wakeUps.firstOrNull { date.dayOfWeek in it.days }
    val startHour = startHourOverride ?: wake?.hour ?: 7
    if (startHour >= dayEnd) return null

    // Agrupa las horas seguidas que pasas en el mismo lugar
    val chunks = mutableListOf<Triple<Place, Int, Int>>()
    var h = startHour
    while (h < dayEnd) {
        val place = placeAt(data, date, h)
        var end = h + 1
        while (end < dayEnd && placeAt(data, date, end).id == place.id) end++
        chunks += Triple(place, h, end)
        h = end
    }

    // Se descarga el tiempo una sola vez por lugar
    val forecasts = mutableMapOf<String, List<HourForecast>>()
    val segments = chunks.mapNotNull { (place, from, to) ->
        val hours = forecasts.getOrPut(place.id) { fetchForecast(place, date) }
        adviceFor(hours, from, to, data.clothing)?.let { SegmentAdvice(place, from, to, it) }
    }
    if (segments.isEmpty()) return null

    val layer = segments.maxOf { it.advice.layer }
    val umbrella = segments.any { it.advice.needsUmbrella }
    val minFeel = segments.minOf { it.advice.minFeel }
    val maxFeel = segments.maxOf { it.advice.maxFeel }

    // Trayectos al aire libre (moto, bici, a pie) de lo que queda de ese día
    val trips = tripChecks(data, date.atTime(startHour, 0), date.plusDays(1).atStartOfDay())

    return DayPlan(
        segments, layer, umbrella,
        layer != Layer.CAMISETA && maxFeel - minFeel >= 8,
        trips
    )
}

fun describe(a: Advice): String {
    var text = "${a.layer.label}, sensación ${a.minFeel.roundToInt()}° a ${a.maxFeel.roundToInt()}°"
    if (a.needsUmbrella) text += ", paraguas (lluvia del ${a.maxRain}% desde las ${a.firstRainTime})"
    return text
}

// includeTrips = false cuando los trayectos se enseñan aparte (pantalla principal)
fun DayPlan.toText(includeTrips: Boolean = true): String {
    val lines = segments
        .map { "${it.place.name} ${it.fromHour}-${it.toHour}h: ${describe(it.advice)}" }
        .toMutableList()
    if (includeTrips) {
        trips.filter { it.risky }.forEach { lines += it.describeTrip() }
    }
    var last = "Lleva: ${layer.label}"
    if (umbrella) last += " + paraguas"
    if (suggestLayers) last += " (mejor en capas, hay mucha diferencia de temperatura)"
    return (lines + last).joinToString("\n")
}

// Resumen para la pantalla principal: dónde estás a cada hora, temperatura, lluvia y qué llevar
fun DayPlan.toSummary(): String {
    val lines = segments.map { s ->
        val a = s.advice
        val rain = if (a.needsUmbrella) "🌧 ${a.maxRain}% desde las ${a.firstRainTime}" else "sin lluvia"
        "📍 De ${s.fromHour} a ${s.toHour} h en ${s.place.name}: " +
                "${a.minFeel.roundToInt()}° a ${a.maxFeel.roundToInt()}° de sensación, $rain → ${a.layer.label}"
    }
    var last = "👕 Lleva: ${layer.label}"
    if (umbrella) last += " + paraguas ☂️"
    if (suggestLayers) last += " (mejor en capas, hay mucha diferencia de temperatura)"
    return (lines + last).joinToString("\n")
}
