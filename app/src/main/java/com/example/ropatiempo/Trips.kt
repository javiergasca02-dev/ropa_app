package com.example.ropatiempo

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

// Un trayecto (ida o vuelta) en un transporte al aire libre y lo que dice el tiempo
data class TripCheck(
    val place: Place,
    val isReturn: Boolean,        // false = ida, true = vuelta
    val time: LocalDateTime,
    val transport: Transport,
    val backup: Transport?,
    val windowFrom: LocalDateTime,
    val windowTo: LocalDateTime,
    val maxRain: Int?,            // null si no hay datos del tiempo
    val kind: String?,            // "lluvia", "nieve" o "tormenta" si el código meteorológico lo indica
    val risky: Boolean
)

private fun hm(t: LocalDateTime) = "${t.hour}:${t.minute.toString().padStart(2, '0')}"

fun TripCheck.describeTrip(today: LocalDate? = null): String {
    val day = if (today != null && time.toLocalDate() != today) {
        " (" + time.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.forLanguageTag("es-ES")) + ")"
    } else ""
    val what = if (isReturn) "Vuelta de ${place.name}" else "Ida a ${place.name}"
    val head = "$what ${hm(time)}$day en ${transport.displayName()}"
    val window = "entre ${hm(windowFrom)} y ${hm(windowTo)}"
    return when {
        maxRain == null -> "$head: sin datos del tiempo"
        risky -> "$head: ${kind ?: "lluvia"} $window (hasta el $maxRain%)." +
            (backup?.let { " Mejor ${it.displayName()}." } ?: " Lleva ropa de agua.")
        else -> "$head: sin lluvia prevista $window"
    }
}

// Comprueba los trayectos al aire libre cuya hora cae entre from (incluida) y to (excluida)
suspend fun tripChecks(data: AppData, from: LocalDateTime, to: LocalDateTime): List<TripCheck> {
    val defaultPlace = data.places.firstOrNull { it.id == data.defaultPlaceId }
    val margin = data.clothing.tripMarginMinutes.toLong()
    val result = mutableListOf<TripCheck>()
    for (trip in plannedTrips(data, from, to)) {
        val route = trip.route
        val transport: Transport
        val backup: Transport?
        if (route != null) {
            transport = route.legs.firstOrNull { it.type.outdoor } ?: continue
            backup = null
        } else {
            val legacy = legacyTransport(data, trip) ?: continue
            if (!legacy.first.type.outdoor) continue
            transport = legacy.first
            backup = legacy.second
        }
        val isReturn = trip.to.id == data.defaultPlaceId
        val place = if (isReturn) trip.from else trip.to
        val t = trip.time
        val windowFrom = t.minusMinutes(margin)
        val windowTo = t.plusMinutes(margin)

        val hours = listOfNotNull(place, defaultPlace)
            .distinctBy { it.id }
            .flatMap { p -> runCatching { weatherFor(p).next24h }.getOrDefault(emptyList()) }
            .filter { it.dateTime.isBefore(windowTo) && it.dateTime.plusHours(1).isAfter(windowFrom) }

        if (hours.isEmpty()) {
            result += TripCheck(place, isReturn, t, transport, backup, windowFrom, windowTo, null, null, false)
        } else {
            val maxRain = hours.maxOf { it.rainProbability }
            val codes = hours.map { it.weatherCode }
            val kind = when {
                codes.any { it in 95..99 } -> "tormenta"
                codes.any { it in 71..77 || it in 85..86 } -> "nieve"
                codes.any { it in 51..57 || it in 61..67 || it in 80..82 } -> "lluvia"
                else -> null
            }
            val risky = kind != null || maxRain >= data.clothing.rainAbove
            result += TripCheck(place, isReturn, t, transport, backup, windowFrom, windowTo, maxRain, kind, risky)
        }
    }
    return result.sortedBy { it.time }
}
