package com.example.ropatiempo

import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class Place(val name: String, val lat: Double, val lon: Double, val id: String = name)

val GETAFE = Place("Getafe", 40.3083, -3.7329)
val PINAR_CHAMARTIN = Place("Pinar de Chamartín", 40.4730, -3.6650)

data class HourForecast(
    val dateTime: LocalDateTime,   // hora local del lugar
    val temperature: Double,
    val feelsLike: Double,
    val rainProbability: Int,
    val weatherCode: Int,          // código meteorológico estándar (OMM)
    val windKmh: Double = 0.0      // viento a 10 m
) {
    val hour: Int get() = dateTime.hour
    val time: String get() = "%02d:%02d".format(dateTime.hour, dateTime.minute)
}

private class RawForecast(val hours: List<HourForecast>, val utcOffsetSeconds: Int, val sunrise: List<LocalDateTime> = emptyList(), val sunset: List<LocalDateTime> = emptyList())

private fun baseUrl(place: Place) =
    "https://api.open-meteo.com/v1/forecast" +
            "?latitude=${place.lat}&longitude=${place.lon}" +
            "&hourly=temperature_2m,apparent_temperature,precipitation_probability,weather_code,wind_speed_10m" +
            "&daily=sunrise,sunset" +
            "&timezone=auto"

private fun download(url: String): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 10000
        connection.readTimeout = 10000
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

private fun parse(text: String): RawForecast {
    val root = JSONObject(text)
    val hourly = root.getJSONObject("hourly")
    val times = hourly.getJSONArray("time")
    val temps = hourly.getJSONArray("temperature_2m")
    val feels = hourly.getJSONArray("apparent_temperature")
    val rain = hourly.getJSONArray("precipitation_probability")
    val codes = hourly.getJSONArray("weather_code")
    val winds = hourly.optJSONArray("wind_speed_10m")
    val hours = List(times.length()) { i ->
        HourForecast(
            dateTime = LocalDateTime.parse(times.getString(i)),
            temperature = temps.getDouble(i),
            feelsLike = feels.getDouble(i),
            rainProbability = rain.optInt(i, 0),
            weatherCode = codes.optInt(i, 0),
            windKmh = winds?.optDouble(i, 0.0) ?: 0.0
        )
    }
    fun times(key: String): List<LocalDateTime> = runCatching {
        root.getJSONObject("daily").getJSONArray(key).let { a -> List(a.length()) { LocalDateTime.parse(a.getString(it)) } }
    }.getOrDefault(emptyList())
    return RawForecast(hours, root.optInt("utc_offset_seconds", 0), times("sunrise"), times("sunset"))
}

// El tiempo de un día entero (lo usan el plan y las notificaciones)
suspend fun fetchForecast(place: Place, date: LocalDate = LocalDate.now()): List<HourForecast> =
    withContext(Dispatchers.IO) {
        parse(download(baseUrl(place) + "&start_date=$date&end_date=$date")).hours
    }

// Las próximas 24 horas desde la hora actual, en la hora local del lugar
suspend fun fetchNext24h(place: Place): List<HourForecast> = withContext(Dispatchers.IO) {
    val raw = parse(download(baseUrl(place) + "&forecast_days=2"))
    val nowLocal = LocalDateTime.now(ZoneOffset.ofTotalSeconds(raw.utcOffsetSeconds))
        .withMinute(0).withSecond(0).withNano(0)
    raw.hours.filter { !it.dateTime.isBefore(nowLocal) }.take(24)
}
// Resumen del día para las filas de destinos
class DayNow(
    val current: HourForecast,   // la hora actual
    val dayMin: Double,          // mínima de todo el día de hoy
    val dayMax: Double,          // máxima de todo el día de hoy
    val rainLeft: Int            // mayor probabilidad de lluvia de lo que queda de hoy
)

class PlaceWeather(val next24h: List<HourForecast>, val now: DayNow, val all: List<HourForecast> = emptyList(),
                   val sunrise: List<LocalDateTime> = emptyList(), val sunset: List<LocalDateTime> = emptyList())

private suspend fun fetchPlaceWeather(place: Place): PlaceWeather = withContext(Dispatchers.IO) {
    val raw = parse(download(baseUrl(place) + "&forecast_days=2"))
    val nowLocal = LocalDateTime.now(ZoneOffset.ofTotalSeconds(raw.utcOffsetSeconds))
        .withMinute(0).withSecond(0).withNano(0)
    val next = raw.hours.filter { !it.dateTime.isBefore(nowLocal) }.take(24)
    val today = nowLocal.toLocalDate()
    val todayHours = raw.hours.filter { it.dateTime.toLocalDate() == today }
    val leftToday = todayHours.filter { !it.dateTime.isBefore(nowLocal) }
    PlaceWeather(
        next24h = next,
        now = DayNow(
            current = next.first(),
            dayMin = todayHours.minOf { it.temperature },
            dayMax = todayHours.maxOf { it.temperature },
            rainLeft = leftToday.maxOfOrNull { it.rainProbability } ?: 0
        ),
        all = raw.hours,
        sunrise = raw.sunrise,
        sunset = raw.sunset
    )
}

// Guarda el resultado unos minutos, para no descargar lo mismo al cambiar de pantalla
private val weatherCache = mutableMapOf<String, Pair<Long, PlaceWeather>>()

suspend fun weatherFor(place: Place, maxAgeMinutes: Long = 10): PlaceWeather {
    val key = "${place.lat},${place.lon}"
    weatherCache[key]?.let { (savedAt, weather) ->
        if (System.currentTimeMillis() - savedAt < maxAgeMinutes * 60_000) return weather
    }
    val weather = fetchPlaceWeather(place)
    weatherCache[key] = System.currentTimeMillis() to weather
    return weather
}