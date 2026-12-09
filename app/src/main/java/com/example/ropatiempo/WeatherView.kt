package com.example.ropatiempo

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

enum class DayPart(val label: String, val from: Int, val to: Int, val night: Boolean) {
    MADRUGADA("Madrugada", 0, 6, true),
    MANANA("Mañana", 6, 12, false),
    TARDE("Tarde", 12, 19, false),
    NOCHE("Noche", 19, 24, true)
}

fun partOf(hour: Int): DayPart = DayPart.values().first { hour >= it.from && hour < it.to }

// De peor a mejor tiempo: sirve para elegir el emoticono que representa un rango
private fun severity(code: Int): Int = when (code) {
    in 95..99 -> 9
    in 71..77, in 85..86 -> 8
    in 61..67, in 80..82 -> 7
    in 51..57 -> 6
    45, 48 -> 5
    3 -> 4
    2 -> 3
    1 -> 2
    else -> 1
}

fun weatherEmoji(code: Int, night: Boolean): String = when (code) {
    0, 1 -> if (night) "🌙" else "☀️"
    2 -> if (night) "☁️" else "⛅"
    3 -> "☁️"
    45, 48 -> "🌫️"
    in 51..57 -> "🌦️"
    in 61..67, in 80..82 -> "🌧️"
    in 71..77, in 85..86 -> "❄️"
    in 95..99 -> "⛈️"
    else -> "☁️"
}

// Un tramo de horas seguidas dentro del mismo rango del día
data class Segment(
    val part: DayPart,
    val date: LocalDate,
    val hours: List<HourForecast>,
    val isTomorrow: Boolean
) {
    val fromHour: Int get() = hours.first().hour
    val toHour: Int get() = hours.last().hour + 1
    val minTemp: Double get() = hours.minOf { it.temperature }
    val maxTemp: Double get() = hours.maxOf { it.temperature }
    val minFeel: Double get() = hours.minOf { it.feelsLike }
    val maxFeel: Double get() = hours.maxOf { it.feelsLike }
    val maxRain: Int get() = hours.maxOf { it.rainProbability }
    val dominantCode: Int
        get() = hours.maxByOrNull { severity(it.weatherCode) }?.weatherCode ?: 0

    fun precipitationText(): String? {
        val codes = hours.map { it.weatherCode }
        val type = when {
            codes.any { it in 95..99 } -> "tormenta"
            codes.any { it in 71..77 || it in 85..86 } -> "nieve"
            codes.any { it in 51..57 || it in 61..67 || it in 80..82 } -> "lluvia"
            else -> null
        }
        return when {
            type != null -> "$type, probabilidad hasta el $maxRain%"
            maxRain >= 30 -> "posible lluvia ($maxRain%)"
            else -> null
        }
    }
}

// Agrupa las horas en rangos del día, respetando el cambio de día
fun segmentsOf(hours: List<HourForecast>): List<Segment> {
    if (hours.isEmpty()) return emptyList()
    val today = hours.first().dateTime.toLocalDate()
    val groups = mutableListOf<MutableList<HourForecast>>()
    for (h in hours) {
        val last = groups.lastOrNull()
        if (last != null &&
            last.first().dateTime.toLocalDate() == h.dateTime.toLocalDate() &&
            partOf(last.first().hour) == partOf(h.hour)
        ) {
            last += h
        } else {
            groups += mutableListOf(h)
        }
    }
    return groups.map { g ->
        val date = g.first().dateTime.toLocalDate()
        Segment(partOf(g.first().hour), date, g, date != today)
    }
}

private fun rangeText(min: Double, max: Double): String {
    val a = min.roundToInt()
    val b = max.roundToInt()
    return if (a == b) "$a°" else "$a°–$b°"
}

@Composable
fun SegmentCard(seg: Segment) {
    var expanded by remember { mutableStateOf(false) }
    val dayMark = if (seg.isTomorrow) {
        " (" + seg.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.forLanguageTag("es-ES")) + ")"
    } else ""

    Column(
        Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(weatherEmoji(seg.dominantCode, seg.part.night), fontSize = 30.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${seg.part.label}$dayMark · ${seg.fromHour}–${seg.toHour}h",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    "${rangeText(seg.minTemp, seg.maxTemp)}  ·  sensación ${rangeText(seg.minFeel, seg.maxFeel)}"
                )
                seg.precipitationText()?.let { Text(it) }
            }
            Text(if (expanded) "▾" else "▸", fontSize = 20.sp)
        }
        if (expanded) {
            Spacer(Modifier.padding(top = 4.dp))
            seg.hours.forEach { h ->
                Text(
                    "${h.time}  ${weatherEmoji(h.weatherCode, partOf(h.hour).night)}  " +
                        "${h.temperature.roundToInt()}° (sens. ${h.feelsLike.roundToInt()}°)  ·  lluvia ${h.rainProbability}%",
                    modifier = Modifier.padding(start = 42.dp, top = 2.dp)
                )
            }
        }
    }
}
