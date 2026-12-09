package com.example.ropatiempo

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

// Un periodo seguido en el mismo destino (to no se incluye)
data class Stop(val place: Place, val from: LocalDateTime, val to: LocalDateTime)

fun hourStart(now: LocalDateTime = LocalDateTime.now()): LocalDateTime =
    now.withMinute(0).withSecond(0).withNano(0)

// Dónde estás durante las próximas 24 horas según tu horario
fun upcomingStops(data: AppData, start: LocalDateTime = hourStart()): List<Stop> {
    val stops = mutableListOf<Stop>()
    for (i in 0 until 24) {
        val t = start.plusHours(i.toLong())
        val place = placeAt(data, t.toLocalDate(), t.hour)
        val last = stops.lastOrNull()
        if (last != null && last.place.id == place.id) {
            stops[stops.lastIndex] = last.copy(to = t.plusHours(1))
        } else {
            stops += Stop(place, t, t.plusHours(1))
        }
    }
    return stops
}

private fun hourLabel(dt: LocalDateTime, today: LocalDate): String {
    if (dt.hour == 0 && dt.toLocalDate() == today.plusDays(1)) return "24:00"
    val base = "${dt.hour}:00"
    return if (dt.toLocalDate() == today) base
    else "$base (${dt.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.forLanguageTag("es-ES"))})"
}

// Texto del periodo: "ahora–16:00", "7:00–24:00"...
fun Stop.label(start: LocalDateTime): String {
    val today = start.toLocalDate()
    val a = if (from == start) "ahora" else hourLabel(from, today)
    return "$a–${hourLabel(to, today)}"
}
