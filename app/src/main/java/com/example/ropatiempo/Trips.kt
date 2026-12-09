package com.example.ropatiempo

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

// Margen alrededor de la ida y de la vuelta en el que se mira la lluvia
const val TRIP_MARGIN_MINUTES = 30L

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
    val result = mutableListOf<TripCheck>()

    var date = from.toLocalDate()
    val lastDate = to.toLocalDate()
    while (!date.isAfter(lastDate)) {
        for (block in data.blocks) {
            if (date.dayOfWeek !in block.days) continue
            val transport = data.transports.firstOrNull { it.id == block.preferredId } ?: continue
            if (!transport.type.outdoor) continue
            val place = data.places.firstOrNull { it.id == block.placeId } ?: continue
            val backup = data.transports.firstOrNull { it.id == block.backupId }

            val midnight = date.atStartOfDay()
            val trips = listOf(
                Triple(false, midnight.plusHours(block.fromHour.toLong()), block.fromHour),
                Triple(true, midnight.plusHours(block.toHour.toLong()), block.toHour - 1)
            )
            for ((isReturn, t, hourAtPlace) in trips) {
                if (t.isBefore(from) || !t.isBefore(to)) continue
                // Si un cambio temporal sustituye este tramo, no aplica
                if (placeAt(data, date, hourAtPlace).id != block.placeId) continue

                val windowFrom = t.minusMinutes(TRIP_MARGIN_MINUTES)
                val windowTo = t.plusMinutes(TRIP_MARGIN_MINUTES)

                // Horas del pronóstico que tocan la ventana, en el destino y en el destino por defecto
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
        }
        date = date.plusDays(1)
    }
    return result.sortedBy { it.time.toString() }
}
