package com.example.ropatiempo

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

// Un resultado de búsqueda: el lugar y un texto para distinguir homónimos
data class PlaceResult(val place: Place, val description: String)

suspend fun searchPlaces(query: String): List<PlaceResult> = withContext(Dispatchers.IO) {
    val url = "https://geocoding-api.open-meteo.com/v1/search" +
        "?name=${URLEncoder.encode(query.trim(), "UTF-8")}&count=8&language=es&format=json"
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 10000
        connection.readTimeout = 10000
        val text = connection.inputStream.bufferedReader().use { it.readText() }
        val results = JSONObject(text).optJSONArray("results")
            ?: return@withContext emptyList()
        List(results.length()) { i ->
            val r = results.getJSONObject(i)
            val name = r.getString("name")
            val description = listOf(
                name, r.optString("admin2"), r.optString("admin1"), r.optString("country")
            ).filter { it.isNotBlank() }.distinct().joinToString(", ")
            PlaceResult(
                Place(name, r.getDouble("latitude"), r.getDouble("longitude"),
                    UUID.randomUUID().toString()),
                description
            )
        }
    } finally {
        connection.disconnect()
    }
}
