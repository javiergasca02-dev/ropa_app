package com.example.ropatiempo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import com.example.ropatiempo.LText as Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// Buscador de rutas en transporte público (Metro, Cercanías, autobuses, tranvía) con Transitous:
// servicio gratuito y abierto (MOTIS) con los horarios oficiales. https://transitous.org

class TransitLeg(
    val mode: String,           // WALK, BUS, SUBWAY, TRAM, RAIL, SUBURBAN...
    val line: String,           // línea ("C-4", "L6", "34"), vacío si es a pie
    val headsign: String,
    val from: String,
    val to: String,
    val start: LocalDateTime,
    val end: LocalDateTime
) {
    val isWalk get() = mode == "WALK" || mode == "BIKE" || mode == "CAR"
    val minutes get() = java.time.Duration.between(start, end).toMinutes().toInt().coerceAtLeast(0)

    fun type(): TransportType = when {
        mode == "BUS" || mode == "COACH" -> TransportType.BUS
        mode == "SUBWAY" || mode == "METRO" -> TransportType.METRO
        mode == "TRAM" -> TransportType.TRAM
        else -> TransportType.CERCANIAS
    }
}

class TransitTrip(val start: LocalDateTime, val end: LocalDateTime, val transfers: Int, val legs: List<TransitLeg>) {
    val minutes get() = java.time.Duration.between(start, end).toMinutes().toInt()
}

private val TRANSITOUS = listOf("v5", "v4", "v3", "v1")
private const val UA = "RopaTiempo/1.0 (app personal de código abierto; https://github.com/javiergasca02-dev/ropa_app)"

private fun parseTime(s: String): LocalDateTime =
    OffsetDateTime.parse(s).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()

private fun parseLeg(o: JSONObject): TransitLeg {
    val line = listOf("displayName", "routeShortName", "tripShortName", "routeLongName")
        .map { o.optString(it) }.firstOrNull { it.isNotBlank() && it != "null" }.orEmpty()
    return TransitLeg(
        o.optString("mode"), line, o.optString("headsign").takeIf { it != "null" }.orEmpty(),
        o.getJSONObject("from").optString("name"), o.getJSONObject("to").optString("name"),
        parseTime(o.getString("startTime")), parseTime(o.getString("endTime"))
    )
}

private fun parseTrips(arr: JSONArray?): List<TransitTrip> {
    if (arr == null) return emptyList()
    val out = mutableListOf<TransitTrip>()
    for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val legsJson = o.getJSONArray("legs")
        val legs = (0 until legsJson.length()).map { parseLeg(legsJson.getJSONObject(it)) }
        out += TransitTrip(parseTime(o.getString("startTime")), parseTime(o.getString("endTime")), o.optInt("transfers", 0), legs)
    }
    return out
}

// Pide las mejores conexiones entre dos puntos para una hora de salida
suspend fun transitSearch(from: Place, to: Place, departure: LocalDateTime, arriveBy: Boolean = false, max: Int = 5): List<TransitTrip> = withContext(Dispatchers.IO) {
    val whenUtc = departure.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneOffset.UTC)
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'"))
    var last = "sin respuesta"
    for (v in TRANSITOUS) {
        val url = "https://api.transitous.org/api/$v/plan?fromPlace=${from.lat},${from.lon}&toPlace=${to.lat},${to.lon}" +
            "&time=$whenUtc&arriveBy=$arriveBy&numItineraries=${if (arriveBy) 10 else 5}&detailedTransfers=false"
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15000; c.readTimeout = 40000
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept", "application/json")
            if (c.responseCode == 404) { last = "versión $v no disponible"; continue }
            val body = (if (c.responseCode in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (c.responseCode !in 200..299) { last = "HTTP ${c.responseCode}: ${body.take(160)}"; if (c.responseCode in 400..499) break else continue }
            if (!body.trimStart().startsWith("{")) { last = "respuesta no válida: ${body.take(120)}"; continue }
            val json = JSONObject(body)
            val trips = parseTrips(json.optJSONArray("itineraries")) + parseTrips(json.optJSONArray("direct"))
            return@withContext trips
                .filter { it.legs.any { l -> !l.isWalk } }       // solo con transporte público
                .distinctBy { it.start to it.end }
                .let { l -> if (arriveBy) l.sortedByDescending { it.end } else l.sortedBy { it.end } }
                .take(max)
        } catch (e: Exception) {
            last = e.message ?: e.javaClass.simpleName
        } finally { c.disconnect() }
    }
    throw RuntimeException(last)
}

private val hhmm = DateTimeFormatter.ofPattern("HH:mm")

private fun emojiOf(l: TransitLeg) = if (l.isWalk) "🚶" else l.type().emoji

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransitScreen(data: AppData, update: (AppData) -> Unit, modifier: Modifier = Modifier) {
    var from by remember { mutableStateOf<Place?>(null) }
    var to by remember { mutableStateOf<Place?>(null) }
    var status by remember { mutableStateOf("") }
    var trips by remember { mutableStateOf<List<TransitTrip>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }
    var atHour by remember { mutableStateOf<Int?>(null) }     // null = ahora
    var added by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(
            tr(
                "Elige dos de tus destinos y busco las mejores conexiones en Metro, Cercanías, autobús y tranvía, con transbordos y horarios reales (Transitous).",
                "Choose two of your destinations and I will find the best connections by Metro, Cercanías, bus and tram, with transfers and real timetables (Transitous).",
                "Wähle zwei deiner Ziele, und ich suche die besten Verbindungen mit U-Bahn, Cercanías, Bus und Straßenbahn, mit Umstiegen und echten Fahrplänen (Transitous)."
            ),
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(8.dp))
        Text(tr("Desde", "From", "Von"), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            data.places.forEach { p -> FilterChip(selected = from?.id == p.id, onClick = { from = p }, label = { Text(p.name) }) }
        }
        Text(tr("Hasta", "To", "Nach"), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            data.places.forEach { p -> FilterChip(selected = to?.id == p.id, onClick = { to = p }, label = { Text(p.name) }) }
        }
        Text(tr("Salida", "Departure", "Abfahrt"), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = atHour == null, onClick = { atHour = null }, label = { Text(tr("Ahora", "Now", "Jetzt")) })
            FilterChip(
                selected = atHour != null,
                onClick = { if (atHour == null) atHour = (LocalDateTime.now().hour + 1) % 24 },
                label = { Text(tr("A una hora", "At a time", "Zu einer Zeit")) }
            )
        }
        atHour?.let { h ->
            NumberSetting(title = tr("Hora de salida (si ya pasó, será mañana)", "Departure time (tomorrow if already past)", "Abfahrtszeit (morgen, falls vorbei)"),
                value = h, range = 0..23, format = { "$it:00" }) { atHour = it }
        }
        Spacer(Modifier.height(8.dp))
        Button(
            enabled = from != null && to != null && from?.id != to?.id,
            onClick = {
                status = tr("Buscando conexiones…", "Searching connections…", "Suche Verbindungen…"); added = ""; trips = emptyList(); searched = false
                scope.launch {
                    val now = LocalDateTime.now()
                    val dep = atHour?.let { h ->
                        val t = LocalDate.now().atTime(h, 0)
                        if (t.isBefore(now)) t.plusDays(1) else t
                    } ?: now
                    runCatching { transitSearch(from!!, to!!, dep) }
                        .onSuccess { trips = it; searched = true; status = "" }
                        .onFailure { status = tr("No se pudo buscar: ", "Search failed: ", "Suche fehlgeschlagen: ") + (it.message ?: it.javaClass.simpleName) }
                }
            }
        ) { Text(tr("Buscar ruta", "Find route", "Route suchen")) }
        if (status.isNotEmpty()) Text(status)

        if (searched && trips.isEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(tr("No se han encontrado conexiones en transporte público para esa hora.", "No public transport connections found for that time.", "Keine Verbindungen im öffentlichen Verkehr für diese Zeit gefunden."))
        }
        trips.forEachIndexed { i, t ->
            Spacer(Modifier.height(14.dp))
            val transfersText = when (t.transfers) {
                0 -> tr("sin transbordos", "no transfers", "ohne Umstieg")
                1 -> tr("1 transbordo", "1 transfer", "1 Umstieg")
                else -> tr("${t.transfers} transbordos", "${t.transfers} transfers", "${t.transfers} Umstiege")
            }
            Text(
                (if (i == 0) "⭐ " else "") + "${t.start.format(hhmm)} → ${t.end.format(hhmm)} · ${t.minutes} min · $transfersText",
                style = MaterialTheme.typography.titleSmall
            )
            t.legs.forEach { l ->
                if (l.isWalk) {
                    if (l.minutes > 0) Text("🚶 ${l.minutes} min " + tr("a pie", "on foot", "zu Fuß"), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 8.dp))
                } else {
                    val head = if (l.headsign.isNotBlank()) " → ${l.headsign}" else ""
                    Text(
                        "${emojiOf(l)} ${l.line}$head\n   ${l.from} ${l.start.format(hhmm)}  →  ${l.to} ${l.end.format(hhmm)}",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
            val transit = t.legs.filter { !it.isWalk }
            TextButton(onClick = {
                val route = Route(
                    UUID.randomUUID().toString(),
                    "${from!!.name} → ${to!!.name} (" + transit.joinToString(" + ") { it.line.ifBlank { it.type().label } } + ")",
                    from!!.id, to!!.id,
                    transit.map { Transport(UUID.randomUUID().toString(), it.type(), it.line) }
                )
                update(data.copy(routes = data.routes + route))
                added = tr("Ruta añadida: ", "Route added: ", "Route hinzugefügt: ") + route.name
            }) { Text(tr("Añadir a mis rutas", "Add to my routes", "Zu meinen Routen hinzufügen")) }
        }
        if (added.isNotEmpty()) Text(added, style = MaterialTheme.typography.bodyMedium)
        if (trips.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(tr("Datos: Transitous (horarios oficiales abiertos).", "Data: Transitous (open official timetables).", "Daten: Transitous (offene offizielle Fahrpläne)."), style = MaterialTheme.typography.labelSmall)
        }
    }
}
