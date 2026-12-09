package com.example.ropatiempo

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import com.example.ropatiempo.LText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.util.zip.ZipInputStream
import kotlin.math.roundToInt

// Retrasos de Cercanías Madrid con datos abiertos de Renfe (licencia CC BY 4.0: se cita en pantalla)
private const val RT_TRIPS = "https://gtfsrt.renfe.com/trip_updates.json"
private const val STATIC_ZIP = "https://ssl.renfe.com/ftransit/Fichero_CER_FOMENTO/fomento_transit.zip"

// Los viajes de Madrid empiezan por "10" (p. ej. 1033L75527C2)
private const val MADRID_PREFIX = "10"
private const val TABLE_MAX_AGE_DAYS = 30L
private const val PREFS = "ropatiempo_cercanias"

private val LINE_RX = Regex("[A-Z]{1,2}\\d{1,2}[a-z]?$")
private val NUMBER_RX = Regex("^\\d{4}[A-Z](\\d+)")

// "1033L75527C2" -> "C2" (con variante: "C4a")
private fun lineOfTrip(id: String): String? = LINE_RX.find(id)?.value

// "1033L75527C2" -> 75527
private fun numberOfTrip(id: String): Int? = NUMBER_RX.find(id)?.groupValues?.get(1)?.toIntOrNull()

private fun parityKey(line: String, number: Int) = "$line:${if (number % 2 == 0) "par" else "impar"}"

// "Madrid-Chamartín-Clara Campoamor" -> "Chamartín"
private fun shortStation(name: String): String = name
    .removePrefix("Madrid-")
    .replace("-Clara Campoamor", "")
    .replace(" Cercanías", "")
    .trim()

private fun normalizeLine(s: String) = s.uppercase().replace(Regex("[\\s-]+"), "")

// "C4a" y "C4b" cuentan como línea "C4"; "C10" no cuenta como "C1"
private fun trainMatches(trainLine: String, base: String) =
    trainLine == base ||
            (trainLine.length == base.length + 1 && trainLine.startsWith(base) && trainLine.last().isLowerCase())

private class TrainDelay(val tripId: String, val delaySec: Int?, val relationship: String)

// Primera y última parada de un viaje en el horario
private class TripEnds(var firstSeq: Int, var firstStop: String, var lastSeq: Int, var lastStop: String)

private fun httpGetText(url: String): String {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 10_000
    c.readTimeout = 30_000
    c.setRequestProperty("User-Agent", "RopaTiempo")
    try {
        if (c.responseCode != 200) error("Renfe respondió ${c.responseCode}")
        return c.inputStream.bufferedReader().use { it.readText() }
    } finally {
        c.disconnect()
    }
}

private fun parseDelays(json: String): List<TrainDelay> {
    val arr = JSONObject(json).optJSONArray("entity") ?: return emptyList()
    val list = mutableListOf<TrainDelay>()
    for (i in 0 until arr.length()) {
        val tu = arr.optJSONObject(i)?.optJSONObject("tripUpdate") ?: continue
        val trip = tu.optJSONObject("trip") ?: continue
        val tripId = trip.optString("tripId")
        if (!tripId.startsWith(MADRID_PREFIX)) continue
        val st = tu.optJSONArray("stopTimeUpdate")?.optJSONObject(0)
        val arrival = st?.optJSONObject("arrival")
        val delay = when {
            arrival != null && arrival.has("delay") -> arrival.optInt("delay")
            tu.has("delay") -> tu.optInt("delay")
            else -> null
        }
        list += TrainDelay(tripId, delay, trip.optString("scheduleRelationship"))
    }
    return list
}

private var rtCache: Pair<Long, List<TrainDelay>>? = null

// Retrasos de los trenes de Madrid (se reutilizan 30 segundos)
private suspend fun madridDelays(): List<TrainDelay> = withContext(Dispatchers.IO) {
    rtCache?.let { if (System.currentTimeMillis() - it.first < 30_000) return@withContext it.second }
    val list = parseDelays(httpGetText(RT_TRIPS))
    rtCache = System.currentTimeMillis() to list
    list
}

private fun medianMin(secs: List<Int>): Int {
    if (secs.isEmpty()) return 0
    val s = secs.sorted()
    val m = if (s.size % 2 == 1) s[s.size / 2].toDouble() else (s[s.size / 2 - 1] + s[s.size / 2]) / 2.0
    return (m / 60.0).roundToInt()
}

// ---------- Tabla de sentidos: línea + paridad del número del tren -> estación final ----------

private fun csvSplit(line: String): List<String> {
    val out = mutableListOf<String>()
    val sb = StringBuilder()
    var quoted = false
    for (c in line) {
        when {
            c == '"' -> quoted = !quoted
            c == ',' && !quoted -> { out.add(sb.toString()); sb.clear() }
            else -> sb.append(c)
        }
    }
    out.add(sb.toString())
    return out
}

class StopPt(val name: String, val lat: Double, val lon: Double)

// Paradas de un tren representativo de cada línea y paridad, en orden (para saber hacia dónde vas)
private var builtSeqs: Map<String, List<StopPt>> = emptyMap()

// Descarga el horario de Renfe (16 MB) y deduce hacia dónde va cada línea según la paridad del tren
private fun buildDirectionTable(): Map<String, String> {
    val c = URL(STATIC_ZIP).openConnection() as HttpURLConnection
    c.connectTimeout = 15_000
    c.readTimeout = 60_000
    c.setRequestProperty("User-Agent", "RopaTiempo")
    try {
        if (c.responseCode != 200) error("Renfe respondió ${c.responseCode}")
        val stopNames = mutableMapOf<String, String>()
        val stopCoords = mutableMapOf<String, Pair<Double, Double>>()
        val tripStops = mutableMapOf<String, MutableList<Pair<Int, String>>>()
        val ends = mutableMapOf<String, TripEnds>()
        ZipInputStream(BufferedInputStream(c.inputStream)).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                val name = e.name
                if (name == "stops.txt" || name == "stop_times.txt") {
                    val br = BufferedReader(InputStreamReader(zip, Charsets.UTF_8), 1 shl 16)
                    val header = csvSplit(br.readLine().orEmpty().removePrefix("\uFEFF")).map { it.trim() }
                    val iTrip = header.indexOf("trip_id")
                    val iStop = header.indexOf("stop_id")
                    val iSeq = header.indexOf("stop_sequence")
                    val iName = header.indexOf("stop_name")
                    val iLat = header.indexOf("stop_lat")
                    val iLon = header.indexOf("stop_lon")
                    while (true) {
                        val line = br.readLine() ?: break
                        if (name == "stops.txt") {
                            val row = csvSplit(line)
                            val sid = row.getOrElse(iStop) { "" }.trim()
                            stopNames[sid] = row.getOrElse(iName) { "" }.trim()
                            val la = row.getOrElse(iLat) { "" }.trim().toDoubleOrNull()
                            val lo = row.getOrElse(iLon) { "" }.trim().toDoubleOrNull()
                            if (la != null && lo != null) stopCoords[sid] = la to lo
                        } else {
                            if (iTrip == 0 &&
                                !(line.startsWith(MADRID_PREFIX) || line.startsWith("\"" + MADRID_PREFIX))
                            ) continue
                            val row = csvSplit(line)
                            val id = row.getOrElse(iTrip) { "" }
                            if (!id.startsWith(MADRID_PREFIX)) continue
                            val seq = row.getOrElse(iSeq) { "" }.trim().toIntOrNull() ?: continue
                            val stop = row.getOrElse(iStop) { "" }.trim()
                            tripStops.getOrPut(id) { mutableListOf() }.add(seq to stop)
                            val en = ends[id]
                            if (en == null) {
                                ends[id] = TripEnds(seq, stop, seq, stop)
                            } else {
                                if (seq < en.firstSeq) { en.firstSeq = seq; en.firstStop = stop }
                                if (seq > en.lastSeq) { en.lastSeq = seq; en.lastStop = stop }
                            }
                        }
                    }
                }
                e = zip.nextEntry
            }
        }
        val groups = mutableMapOf<String, MutableList<String>>()
        for ((id, en) in ends) {
            val line = lineOfTrip(id) ?: continue
            val n = numberOfTrip(id) ?: continue
            groups.getOrPut(parityKey(line, n)) { mutableListOf() }.add(en.lastStop)
        }
        val tops = groups.mapValues { (_, stops) -> stops.groupingBy { it }.eachCount().maxByOrNull { it.value }!!.key }
        val seqs = mutableMapOf<String, List<StopPt>>()
        for ((key, top) in tops) {
            val rep = ends.entries.filter { (id, en) ->
                en.lastStop == top && lineOfTrip(id)?.let { l -> numberOfTrip(id)?.let { n -> parityKey(l, n) == key } } == true
            }.maxByOrNull { tripStops[it.key]?.size ?: 0 }?.key ?: continue
            seqs[key] = tripStops[rep].orEmpty().sortedBy { it.first }.mapNotNull { (_, sid) ->
                stopCoords[sid]?.let { StopPt(shortStation(stopNames[sid] ?: sid), it.first, it.second) }
            }
        }
        builtSeqs = seqs
        return tops.mapValues { (_, top) -> shortStation(stopNames[top] ?: top) }
    } finally {
        c.disconnect()
    }
}

private fun mapToJson(m: Map<String, String>) = JSONObject(m).toString()

private fun jsonToMap(s: String): Map<String, String> {
    val o = JSONObject(s)
    return o.keys().asSequence().associateWith { o.getString(it) }
}

// La tabla guardada en el móvil, aunque sea antigua (null si todavía no hay)
fun cachedDirections(context: Context): Map<String, String>? =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("table", null)
        ?.let { runCatching { jsonToMap(it) }.getOrNull() }
        ?.takeIf { it.isNotEmpty() }

private fun seqsToJson(m: Map<String, List<StopPt>>): String {
    val o = JSONObject()
    for ((k, v) in m) o.put(k, org.json.JSONArray().also { a -> v.forEach { a.put(org.json.JSONArray().put(it.name).put(it.lat).put(it.lon)) } })
    return o.toString()
}

fun cachedSequences(context: Context): Map<String, List<StopPt>> =
    runCatching {
        val o = JSONObject(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("seqs", "{}") ?: "{}")
        o.keys().asSequence().associateWith { k ->
            val a = o.getJSONArray(k)
            (0 until a.length()).map { i -> a.getJSONArray(i).let { StopPt(it.getString(0), it.getDouble(1), it.getDouble(2)) } }
        }
    }.getOrDefault(emptyMap())

// Sentidos (cabeceras) en los que vas de un sitio a otro con una línea; vacío si no se sabe
fun wantedHeadsigns(context: Context, table: Map<String, String>?, line: String, from: Place, to: Place): Set<String> {
    if (table == null) return emptySet()
    val seqs = cachedSequences(context)
    val base = normalizeLine(line)
    fun nearest(seq: List<StopPt>, p: Place): Pair<Int, Double> {
        val i = seq.indices.minByOrNull { k -> (seq[k].lat - p.lat).let { a -> a * a } + (seq[k].lon - p.lon).let { b -> b * b } } ?: return -1 to 1e9
        val dLat = (seq[i].lat - p.lat) * 111.0
        val dLon = (seq[i].lon - p.lon) * 85.0
        return i to Math.sqrt(dLat * dLat + dLon * dLon)
    }
    val out = mutableSetOf<String>()
    for ((key, seq) in seqs) {
        val keyLine = key.substringBefore(':')
        if (!trainMatches(keyLine, base) || seq.size < 2) continue
        val (a, da) = nearest(seq, from)
        val (b, db) = nearest(seq, to)
        if (a < 0 || b < 0 || da > 4.0 || db > 4.0 || a == b) continue
        if (b > a) table[key]?.let { out += it }
    }
    return out
}

// Para cada línea de Cercanías de tus trayectos, hacia dónde vas (solo se muestran esos sentidos)
fun cercaniasWanted(context: Context, data: AppData, from: LocalDateTime, to: LocalDateTime): Map<String, Set<String>> {
    val table = cachedDirections(context)
    val res = mutableMapOf<String, MutableSet<String>>()
    for (trip in plannedTrips(data, from, to)) {
        trip.route?.legs?.filter { it.type == TransportType.CERCANIAS }?.forEach { leg ->
            leg.line.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.forEach { l ->
                res.getOrPut(normalizeLine(l)) { mutableSetOf() } += wantedHeadsigns(context, table, l, trip.from, trip.to)
            }
        }
    }
    return res
}

private fun directionsAreStale(context: Context): Boolean {
    if (context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("seqs", null) == null) return true
    val built = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("built", 0L)
    return System.currentTimeMillis() - built > TABLE_MAX_AGE_DAYS * 86_400_000L
}

// La tabla de sentidos: la guardada si es reciente; si no, se descarga de nuevo (~1 minuto)
suspend fun cercaniasDirections(context: Context, force: Boolean = false): Map<String, String> =
    withContext(Dispatchers.IO) {
        val saved = cachedDirections(context)
        if (!force && saved != null && !directionsAreStale(context)) return@withContext saved
        try {
            val table = buildDirectionTable()
            if (table.isNotEmpty()) {
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString("table", mapToJson(table))
                    .putString("seqs", seqsToJson(builtSeqs))
                    .putLong("built", System.currentTimeMillis())
                    .apply()
            }
            table
        } catch (e: Exception) {
            saved ?: throw e
        }
    }

// ---------- Retrasos por línea y sentido ----------

class DirectionDelay(
    val headsign: String,   // estación final ("" si no se conoce el sentido)
    val trains: Int,        // trenes circulando ahora
    val medianMin: Int,
    val maxMin: Int,
    val cancelled: Int
)

class LineDelays(val line: String, val directions: List<DirectionDelay>)

// userLines = null: todas las líneas de Madrid que circulan ahora
suspend fun cercaniasDelays(table: Map<String, String>?, userLines: List<String>?, wanted: Map<String, Set<String>> = emptyMap()): List<LineDelays> {
    val all = madridDelays()
    val bases = userLines?.map { normalizeLine(it) }?.filter { it.isNotEmpty() }?.distinct()
        ?: all.mapNotNull { lineOfTrip(it.tripId)?.trimEnd { ch -> ch.isLowerCase() } }.distinct().sorted()

    return bases.map { base ->
        val trains = all.filter { t -> lineOfTrip(t.tripId)?.let { trainMatches(it, base) } == true }
        val byDirection = trains.groupBy { t ->
            val line = lineOfTrip(t.tripId)
            val n = numberOfTrip(t.tripId)
            if (table == null || line == null || n == null) "" else table[parityKey(line, n)].orEmpty()
        }
        val directions = byDirection.map { (headsign, list) ->
            val running = list.filter { it.relationship != "CANCELED" }
            val d = running.mapNotNull { it.delaySec }
            DirectionDelay(
                headsign,
                running.size,
                medianMin(d).coerceAtLeast(0),
                ((d.maxOrNull() ?: 0) / 60).coerceAtLeast(0),
                list.size - running.size
            )
        }.sortedByDescending { it.trains }
        // Solo tu sentido, si se sabe
        val mine = wanted[base].orEmpty()
        LineDelays(base, if (mine.isEmpty()) directions else directions.filter { it.headsign.isBlank() || it.headsign in mine })
    }
}

fun DirectionDelay.text(line: String): String {
    val dest = if (headsign.isBlank()) "" else " hacia $headsign"
    val state = when {
        trains == 0 -> "sin trenes circulando ahora"
        medianMin <= 2 -> "✅ puntual ($trains trenes)"
        medianMin <= 5 -> "🟡 +$medianMin min (máx $maxMin) · $trains trenes"
        else -> "⚠ +$medianMin min (máx $maxMin) · $trains trenes"
    }
    val cancelledText = if (cancelled > 0) " · ${if (cancelled == 1) "1 cancelado" else "$cancelled cancelados"}" else ""
    return "🚆 $line$dest: $state$cancelledText"
}

// ---------- Pantalla principal ----------

@Composable
fun CercaniasStatusSection(data: AppData, start: LocalDateTime) {
    val context = LocalContext.current
    val lines = remember(data) {
        relevantTransports(data, start, start.plusHours(24))
            .filter { it.type == TransportType.CERCANIAS }
            .flatMap { t -> t.line.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() } }
            .distinct()
    }
    var result by remember { mutableStateOf<Result<List<LineDelays>>?>(null) }
    var preparing by remember { mutableStateOf(false) }

    LaunchedEffect(lines) {
        if (lines.isEmpty()) return@LaunchedEffect
        result = null
        val cached = cachedDirections(context)
        preparing = cached == null
        val table = cached ?: runCatching { cercaniasDirections(context) }.getOrNull()
        preparing = false
        result = runCatching { cercaniasDelays(table, lines, cercaniasWanted(context, data, start, start.plusHours(24))) }
        // Si la tabla guardada es antigua, se renueva sin hacer esperar
        if (cached != null && directionsAreStale(context)) {
            runCatching { cercaniasDirections(context) }
        }
    }

    if (lines.isNotEmpty()) {
        Column {
            Spacer(Modifier.height(8.dp))
            Text("Retrasos de Cercanías (tiempo real)", style = MaterialTheme.typography.titleMedium)
            val r = result
            when {
                preparing -> Text(
                    "Preparando los sentidos de Cercanías (solo la primera vez, descarga unos 16 MB)…",
                    style = MaterialTheme.typography.bodySmall
                )
                r == null -> Text("Comprobando…", style = MaterialTheme.typography.bodySmall)
                r.isFailure -> Text(
                    "No se pudieron leer los retrasos (${r.exceptionOrNull()?.message})",
                    style = MaterialTheme.typography.bodySmall
                )
                else -> r.getOrThrow().forEach { ld ->
                    if (ld.directions.isEmpty()) {
                        Text("🚆 ${ld.line}: sin trenes circulando ahora")
                    } else {
                        ld.directions.take(4).forEach { Text(it.text(ld.line)) }
                    }
                }
            }
            Text("Datos: Renfe (CC BY 4.0)", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** Botones de prueba para Ajustes avanzados */
@Composable
fun CercaniasCheck() {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var out by remember { mutableStateOf("") }
    Column {
        Button(onClick = {
            scope.launch {
                out = "Descargando el horario de Renfe (~1 minuto)…"
                out = try {
                    val t = cercaniasDirections(context, force = true)
                    "Sentidos guardados: ${t.size}\n" +
                            t.entries.sortedBy { it.key }.joinToString("\n") { "${it.key} → ${it.value}" }
                } catch (e: Exception) {
                    "Error: ${e.message}"
                }
            }
        }) { Text("Actualizar sentidos de Cercanías") }
        Button(onClick = {
            scope.launch {
                out = "Descargando…"
                out = try {
                    cercaniasDelays(cachedDirections(context), null).joinToString("\n") { ld ->
                        if (ld.directions.isEmpty()) "🚆 ${ld.line}: sin trenes"
                        else ld.directions.joinToString("\n") { it.text(ld.line) }
                    }.ifBlank { "No hay trenes de Madrid circulando ahora" }
                } catch (e: Exception) {
                    "Error: ${e.message}"
                }
            }
        }) { Text("Probar retrasos de Cercanías") }
        Text(out, style = MaterialTheme.typography.bodySmall)
    }
}

// ---------- Para la notificación ----------

// Contexto de la app, disponible también cuando suena la alarma sin abrir la pantalla
var ropaContext: Context? = null

class RopaApp : android.app.Application() {
    override fun onCreate() {
        super.onCreate()
        ropaContext = applicationContext
    }
}

// Líneas cortas para la notificación: avisa de retrasos y, si todo va bien, dice una sola vez que va puntual
suspend fun cercaniasNotificationLines(userLines: List<String>, wanted: Map<String, Set<String>> = emptyMap()): List<String> {
    val table = ropaContext?.let { cachedDirections(it) }
    val out = mutableListOf<String>()
    val punctual = mutableListOf<String>()
    for (ld in cercaniasDelays(table, userLines, wanted)) {
        val running = ld.directions.filter { it.trains > 0 || it.cancelled > 0 }
        if (running.isEmpty()) continue   // sin trenes circulando: no hay nada que decir
        var notable = false
        for (d in running) {
            val dest = if (d.headsign.isBlank()) "" else " hacia ${d.headsign}"
            val cancelledText = when (d.cancelled) {
                0 -> ""
                1 -> " · 1 cancelado"
                else -> " · ${d.cancelled} cancelados"
            }
            when {
                d.medianMin >= 6 || d.cancelled > 0 -> {
                    out += "⚠ ${ld.line}$dest: +${d.medianMin} min (${d.trains} trenes)$cancelledText"
                    notable = true
                }
                d.medianMin >= 3 -> {
                    out += "🟡 ${ld.line}$dest: +${d.medianMin} min (${d.trains} trenes)"
                    notable = true
                }
            }
        }
        if (!notable) punctual += ld.line
    }
    if (punctual.isNotEmpty()) out += "🚆 Cercanías puntual (${punctual.joinToString(", ")})"
    return out
}
