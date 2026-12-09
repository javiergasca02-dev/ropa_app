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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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

// Servidores públicos de Overpass: si uno está saturado o da timeout, se prueba el siguiente
private val OVERPASS_URLS = listOf(
    "https://overpass-api.de/api/interpreter",
    "https://overpass.kumi.systems/api/interpreter",
    "https://overpass.private.coffee/api/interpreter"
)

private fun overpass(query: String): String {
    var last: Exception? = null
    for (attempt in 0 until 2) for (url in OVERPASS_URLS) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 10000
            c.readTimeout = 40000
            c.setRequestProperty("User-Agent", "RopaTiempo/1.0 (app personal)")
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.outputStream.use { it.write(("data=" + URLEncoder.encode(query, "UTF-8")).toByteArray()) }
            if (c.responseCode != 200) throw RuntimeException("${URL(url).host} respondió ${c.responseCode}")
            val text = c.inputStream.bufferedReader().use { it.readText() }
            // Si no es JSON, es una página de error (XML/HTML): se enseña su texto para saber qué pasa
            if (!text.trimStart().startsWith("{")) {
                val msg = text.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim().take(160)
                throw RuntimeException("${URL(url).host}: $msg")
            }
            // Overpass devuelve 200 con un "remark" cuando se queda sin tiempo o memoria
            if (text.contains("\"remark\"") && text.contains("runtime error")) throw RuntimeException("${URL(url).host}: consulta demasiado pesada")
            return text
        } catch (e: Exception) {
            last = e
        } finally { c.disconnect() }
    }
    throw RuntimeException("No se pudo consultar OpenStreetMap (${last?.message ?: "sin respuesta"}). Prueba en unos minutos.")
}

private val stationCache = mutableMapOf<String, List<Station>>()

// Estaciones cercanas y las líneas de las rutas (relaciones de OpenStreetMap) que pasan por ellas
suspend fun nearbyStations(lat: Double, lon: Double): List<Station> = withContext(Dispatchers.IO) {
    val key = "%.4f,%.4f".format(java.util.Locale.US, lat, lon)
    stationCache[key]?.let { return@withContext it }
    val around = "node(around:$RADIUS_M,$lat,$lon)[railway~\"^(station|halt|tram_stop)\$\"]"
    val els = JSONObject(overpass("[out:json][timeout:25];$around;out body 80;")).getJSONArray("elements")
    // Las líneas de las rutas son un extra: si esa consulta falla, se usan solo las etiquetas de las estaciones
    val relEls = runCatching {
        JSONObject(overpass("[out:json][timeout:25];$around->.n;rel(bn.n)[type=route][route~\"^(train|subway|light_rail|tram)\$\"];out tags 200;"))
            .getJSONArray("elements")
    }.getOrNull()
    val nodes = mutableListOf<Triple<JSONObject, Double, Double>>()
    val relLines = mutableMapOf<TransportType, MutableSet<String>>()
    val all = mutableListOf<JSONObject>()
    for (i in 0 until els.length()) all += els.getJSONObject(i)
    if (relEls != null) for (i in 0 until relEls.length()) all += relEls.getJSONObject(i)
    for (e in all) {
        val tags = e.optJSONObject("tags") ?: continue
        if (e.optString("type") == "relation") {
            val route = tags.optString("route")
            val ref = tags.optString("ref").trim()
            if (ref.isEmpty() || ref.length > 6) continue
            val net = (tags.optString("network") + " " + tags.optString("operator")).lowercase()
            val type = when (route) {
                "subway" -> TransportType.METRO
                "light_rail", "tram" -> TransportType.TRAM
                "train" -> if ("cercan" in net || "renfe" in net || Regex("^C-?\\d+[a-z]?\$", RegexOption.IGNORE_CASE).matches(ref)) TransportType.CERCANIAS else null
                else -> null
            } ?: continue
            relLines.getOrPut(type) { mutableSetOf() } += ref
        } else if (e.has("lat")) nodes += Triple(tags, e.getDouble("lat"), e.getDouble("lon"))
    }
    val out = mutableListOf<Station>()
    for ((tags, la, lo) in nodes) {
        val type = typeOf(tags) ?: continue
        val name = tags.optString("name")
        if (name.isBlank()) continue
        out += Station(name, type, linesOf(tags) + relLines[type].orEmpty(), distM(lat, lon, la, lo).roundToInt())
    }
    val res = out.sortedBy { it.meters }.distinctBy { it.name to it.type }
    if (res.isNotEmpty()) stationCache[key] = res
    res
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
                        coroutineScope {
                        val a = async { nearbyStations(from!!.lat, from!!.lon) }
                        val b = async { nearbyStations(to!!.lat, to!!.lon) }
                        origin = a.await()
                        dest = b.await()
                        options = transitOptions(origin, dest)
                        }
                    }.onSuccess { status = "" }.onFailure { status = "Error: ${it.message ?: it.javaClass.simpleName}" }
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
