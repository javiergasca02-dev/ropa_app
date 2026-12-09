package com.example.ropatiempo

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// Un resultado de búsqueda: el lugar y un texto para distinguir homónimos
data class PlaceResult(val place: Place, val description: String)

private fun httpGet(url: String, userAgent: String = "RopaTiempo/1.0 (app personal)"): String {
    val c = URL(url).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 10000
        c.readTimeout = 15000
        c.setRequestProperty("User-Agent", userAgent)
        c.setRequestProperty("Accept-Language", "es")
        return c.inputStream.bufferedReader().use { it.readText() }
    } finally {
        c.disconnect()
    }
}

// Ciudades y pueblos (Open-Meteo)
suspend fun searchCities(query: String): List<PlaceResult> = withContext(Dispatchers.IO) {
    val url = "https://geocoding-api.open-meteo.com/v1/search" +
        "?name=${URLEncoder.encode(query.trim(), "UTF-8")}&count=8&language=es&format=json"
    val results = JSONObject(httpGet(url)).optJSONArray("results") ?: return@withContext emptyList()
    List(results.length()) { i ->
        val r = results.getJSONObject(i)
        val name = r.getString("name")
        val description = listOf(
            name, r.optString("admin2"), r.optString("admin1"), r.optString("country")
        ).filter { it.isNotBlank() }.distinct().joinToString(", ")
        PlaceResult(
            Place(name, r.getDouble("latitude"), r.getDouble("longitude"), UUID.randomUUID().toString()),
            description
        )
    }
}

// Calles, plazas y direcciones (Nominatim / OpenStreetMap; máximo 1 petición por segundo)
suspend fun searchAddresses(query: String): List<PlaceResult> = withContext(Dispatchers.IO) {
    val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=6&accept-language=es" +
        "&countrycodes=es&q=${URLEncoder.encode(query.trim(), "UTF-8")}"
    val arr = JSONArray(httpGet(url))
    List(arr.length()) { i ->
        val r = arr.getJSONObject(i)
        val full = r.optString("display_name")
        val short = r.optString("name").ifBlank { full.substringBefore(",") }
        PlaceResult(
            Place(short, r.getString("lat").toDouble(), r.getString("lon").toDouble(),
                UUID.randomUUID().toString()),
            full
        )
    }
}

// Búsqueda combinada: ciudades primero y después calles y plazas
suspend fun searchPlaces(query: String): List<PlaceResult> {
    val cities = runCatching { searchCities(query) }.getOrDefault(emptyList())
    val streets = runCatching { searchAddresses(query) }.getOrDefault(emptyList())
    return (cities + streets).distinctBy { "%.3f,%.3f".format(it.place.lat, it.place.lon) }
}
