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
import java.net.URLEncoder
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

// Una estación o parada cercana (datos de OpenStreetMap vía Overpass)
class Station(
    val name: String,
    val type: TransportType,
    val lines: Set<String>,
    val meters: Int
)

// Una opción directa: misma línea en una estación cercana al origen y otra cercana al destino
class TransitOption(val type: TransportType, val line: String, val up: Station, val down: Station)

private const val RADIUS_M = 1500

private fun distM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val dy = (lat2 - lat1) * 111_320.0
    val dx = (lon2 - lon1) * 111_320.0 * cos(Math.toRadians((lat1 + lat2) / 2))
    return sqrt(dx * dx + dy * dy)
}

private fun typeOf(tags: JSONObject): TransportType? {
    val network = (tags.optString("network") + " " + tags.optString("operator")).lowercase()
    return when {
        "ligero" in network || tags.optString("railway") == "tram_stop" -> TransportType.TRAM
        "metro" in network || tags.optString("station") == "subway" -> TransportType.METRO
        "cercan" in network || "renfe" in network || tags.optString("railway") in listOf("station", "halt") -> TransportType.CERCANIAS
        else -> null
    }
}

private fun linesOf(tags: JSONObject): Set<String> =
    listOf("line", "route_ref", "ref")
        .flatMap { tags.optString(it).split(';', ',') }
        .map { it.trim() }
        .filter { it.isNotEmpty() && it.length <= 6 }
        .toSet()

suspend fun nearbyStations(lat: Double, lon: Double): List<Station> = withContext(Dispatchers.IO) {
    val q = "[out:json][timeout:20];(" +
        "node(around:$RADIUS_M,$lat,$lon)[railway~\"^(station|halt|tram_stop)\$\"];" +
        ");out tags center 60;"
    val c = URL("https://overpass-api.de/api/interpreter?data=" + URLEncoder.encode(q, "UTF-8"))
        .openConnection() as HttpURLConnection
    val text = try {
        c.connectTimeout = 15000; c.readTimeout = 25000
        c.setRequestProperty("User-Agent", "RopaTiempo/1.0 (app personal)")
        c.inputStream.bufferedReader().use { it.readText() }
    } finally { c.disconnect() }
    val els = JSONObject(text).getJSONArray("elements")
    val out = mutableListOf<Station>()
    for (i in 0 until els.length()) {
        val e = els.getJSONObject(i)
        val tags = e.optJSONObject("tags") ?: continue
        val type = typeOf(tags) ?: continue
        val name = tags.optString("name")
        if (name.isBlank()) continue
        out += Station(name, type, linesOf(tags), distM(lat, lon, e.getDouble("lat"), e.getDouble("lon")).roundToInt())
    }
    out.sortedBy { it.meters }
}

fun transitOptions(from: List<Station>, to: List<Station>): List<TransitOption> {
    val res = mutableListOf<TransitOption>()
    for (a in from) for (b in to) {
        if (a.type != b.type || a.name == b.name) continue
        for (l in a.lines.intersect(b.lines)) res += TransitOption(a.type, l, a, b)
    }
    return res.distinctBy { it.type to it.line }.sortedBy { it.up.meters + it.down.meters }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransitScreen(data: AppData, update: (AppData) -> Unit, modifier: Modifier = Modifier) {
    var from by remember { mutableStateOf<Place?>(null) }
    var to by remember { mutableStateOf<Place?>(null) }
    var status by remember { mutableStateOf("") }
    var origin by remember { mutableStateOf<List<Station>>(emptyList()) }
    var dest by remember { mutableStateOf<List<Station>>(emptyList()) }
    var options by remember { mutableStateOf<List<TransitOption>>(emptyList()) }
    var added by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(
            "Elige dos de tus destinos y busco las estaciones de Metro, Cercanías y metro ligero cerca de cada uno " +
                "(radio de 1,5 km) y las líneas que los unen sin transbordo. Los transbordos no se calculan.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(8.dp))
        Text("Desde", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            data.places.forEach { p -> FilterChip(selected = from?.id == p.id, onClick = { from = p }, label = { Text(p.name) }) }
        }
        Text("Hasta", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            data.places.forEach { p -> FilterChip(selected = to?.id == p.id, onClick = { to = p }, label = { Text(p.name) }) }
        }
        Spacer(Modifier.height(8.dp))
        Button(
            enabled = from != null && to != null && from?.id != to?.id,
            onClick = {
                status = "Buscando estaciones…"; added = ""
                scope.launch {
                    runCatching {
                        origin = nearbyStations(from!!.lat, from!!.lon)
                        dest = nearbyStations(to!!.lat, to!!.lon)
                        options = transitOptions(origin, dest)
                    }.onSuccess { status = "" }.onFailure { status = "Error: ${it.message}" }
                }
            }
        ) { Text("Buscar") }
        if (status.isNotEmpty()) Text(status)

        if (options.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text("Opciones sin transbordo", style = MaterialTheme.typography.titleMedium)
            options.forEach { o ->
                Text("${o.type.emoji} ${o.type.label} ${o.line}: sube en ${o.up.name} (${o.up.meters} m), baja en ${o.down.name} (${o.down.meters} m)")
                TextButton(onClick = {
                    val route = Route(
                        UUID.randomUUID().toString(), "${from!!.name} → ${to!!.name} (${o.type.label} ${o.line})",
                        from!!.id, to!!.id, listOf(Transport(UUID.randomUUID().toString(), o.type, o.line))
                    )
                    update(data.copy(routes = data.routes + route))
                    added = "Ruta añadida: ${route.name}"
                }) { Text("Añadir a mis rutas") }
            }
        } else if (origin.isNotEmpty() || dest.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text("No hay una línea directa entre las estaciones cercanas (o OpenStreetMap no indica sus líneas).")
        }
        if (added.isNotEmpty()) Text(added, style = MaterialTheme.typography.bodyMedium)

        if (origin.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text("Cerca de ${from?.name}", style = MaterialTheme.typography.titleMedium)
            origin.take(8).forEach { Text("${it.type.emoji} ${it.name} · ${it.meters} m" + if (it.lines.isNotEmpty()) " · ${it.lines.joinToString(", ")}" else "", style = MaterialTheme.typography.bodySmall) }
        }
        if (dest.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Cerca de ${to?.name}", style = MaterialTheme.typography.titleMedium)
            dest.take(8).forEach { Text("${it.type.emoji} ${it.name} · ${it.meters} m" + if (it.lines.isNotEmpty()) " · ${it.lines.joinToString(", ")}" else "", style = MaterialTheme.typography.bodySmall) }
        }
    }
}
