package com.example.ropatiempo

import android.util.Xml
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot

const val DGT_URL = "https://nap.dgt.es/datex2/v3/dgt/SituationPublication/datex2_v37.xml"

/** Distancia máxima (km) entre una incidencia y la línea recta origen-destino. */
const val CORRIDOR_KM = 5.0

data class RoadRecord(
    val kind: String,
    val comment: String,
    val all: String,
    val points: List<Pair<Double, Double>>, // (lat, lon) de la incidencia
    val fields: Map<String, List<String>> = emptyMap() // fechas, kilómetros, sentido y tipos
)

data class RoadSnapshot(
    val records: List<RoadRecord>,
    val sampleTags: List<String>,
    val fetchedAt: Long
)

private var cachedRoads: RoadSnapshot? = null

private val TIME_TAGS = setOf(
    "overallStartTime", "overallEndTime", "situationRecordCreationTime", "situationRecordVersionTime"
)

// Solo se guardan los campos que usamos: fechas, kilómetros, sentido y tipos
private fun keepTag(name: String): Boolean =
    name in TIME_TAGS ||
            name.endsWith("Type") ||
            name.contains("distanceAlong", true) ||
            name.contains("ilomet", true) ||
            name.contains("irection", true)

fun parseRoads(stream: java.io.InputStream): RoadSnapshot {
    val parser = Xml.newPullParser()
    parser.setInput(stream, null)
    val records = mutableListOf<RoadRecord>()
    var sampleTags = listOf<String>()
    var inRecord = false
    var kind = ""
    var all = StringBuilder()
    var comment = StringBuilder()
    var commentDepth = -1
    var depth = 0
    var curTag = ""
    var lastLat: Double? = null
    var points = mutableListOf<Pair<Double, Double>>()
    var fields = mutableMapOf<String, MutableList<String>>()
    val tags = linkedSetOf<String>()

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
            XmlPullParser.START_TAG -> {
                depth++
                val name = parser.name.substringAfter(':')
                curTag = name
                if (name == "situationRecord") {
                    inRecord = true
                    kind = ""
                    all = StringBuilder()
                    comment = StringBuilder()
                    commentDepth = -1
                    lastLat = null
                    points = mutableListOf()
                    fields = mutableMapOf()
                    tags.clear()
                    for (i in 0 until parser.attributeCount) {
                        if (parser.getAttributeName(i).endsWith("type")) {
                            kind = parser.getAttributeValue(i).substringAfter(':')
                        }
                    }
                } else if (inRecord) {
                    if (tags.size < 60) tags.add(name)
                    if (commentDepth < 0 && name.contains("omment", ignoreCase = true)) {
                        commentDepth = depth
                    }
                }
            }
            XmlPullParser.TEXT -> if (inRecord) {
                val t = parser.text.trim()
                if (t.isNotEmpty()) {
                    all.append(t).append(" | ")
                    if (commentDepth >= 0) comment.append(t).append(' ')
                    if (keepTag(curTag)) fields.getOrPut(curTag) { mutableListOf() }.add(t)
                    if (curTag == "latitude") lastLat = t.toDoubleOrNull()
                    if (curTag == "longitude") {
                        val lon = t.toDoubleOrNull()
                        val lat = lastLat
                        if (lat != null && lon != null) points.add(lat to lon)
                    }
                }
            }
            XmlPullParser.END_TAG -> {
                val name = parser.name.substringAfter(':')
                if (inRecord && depth == commentDepth) commentDepth = -1
                if (name == "situationRecord" && inRecord) {
                    records.add(
                        RoadRecord(kind, comment.toString().trim(), all.toString(), points.toList(), fields)
                    )
                    if (sampleTags.isEmpty()) sampleTags = tags.toList()
                    inRecord = false
                }
                depth--
            }
        }
        event = parser.next()
    }
    return RoadSnapshot(records, sampleTags, System.currentTimeMillis())
}

suspend fun roadSnapshot(maxAgeMinutes: Int = 3): RoadSnapshot = withContext(Dispatchers.IO) {
    cachedRoads?.let {
        if (System.currentTimeMillis() - it.fetchedAt < maxAgeMinutes * 60_000L) return@withContext it
    }
    val conn = URL(DGT_URL).openConnection() as HttpURLConnection
    conn.connectTimeout = 10_000
    conn.readTimeout = 40_000
    conn.setRequestProperty("User-Agent", "RopaTiempo")
    try {
        if (conn.responseCode != 200) error("DGT respondió ${conn.responseCode}")
        val snap = conn.inputStream.use { parseRoads(it) }
        cachedRoads = snap
        snap
    } finally {
        conn.disconnect()
    }
}

/** "A-4" -> acepta A-4, A4, A 4 (sin confundir con A-42 ni A-45) */
fun roadRegex(road: String): Regex? {
    val m = Regex("^([A-Za-z]{1,3})[\\s-]*(\\d{1,4})$").find(road.trim()) ?: return null
    val (letters, digits) = m.destructured
    return Regex("(?<![A-Za-z0-9])${letters}[\\s-]?${digits}(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
}

fun kindLabel(kind: String): String = when {
    kind.contains("Accident") -> "Accidente"
    kind.contains("AbnormalTraffic") -> "Retenciones"
    kind.contains("Works", true) -> "Obras"
    kind.contains("Closure", true) || kind.contains("Management") -> "Corte o restricción"
    kind.contains("Environment") || kind.contains("Weather") -> "Meteorología"
    kind.contains("Obstruction") -> "Obstáculo"
    kind.contains("Generic") -> "Incidencia"
    kind.isBlank() -> "Incidencia"
    else -> kind
}

// ---------- Detalles de cada incidencia: tipo, km, sentido y antigüedad ----------

private fun parseInstant(s: String): Instant? =
    runCatching { OffsetDateTime.parse(s).toInstant() }.getOrNull()
        ?: runCatching { LocalDateTime.parse(s).atZone(ZoneId.systemDefault()).toInstant() }.getOrNull()

private fun RoadRecord.time(tag: String): Instant? =
    fields[tag]?.firstNotNullOfOrNull { parseInstant(it) }

fun RoadRecord.startTime(): Instant? = time("overallStartTime") ?: time("situationRecordCreationTime")

fun RoadRecord.endTime(): Instant? = time("overallEndTime")

/** Descarta las ya terminadas y las que empiezan dentro de más de 24 horas. */
fun RoadRecord.isActive(now: Instant = Instant.now()): Boolean {
    val end = endTime()
    val start = startTime()
    return (end == null || end.isAfter(now)) &&
            (start == null || start.isBefore(now.plus(Duration.ofHours(24))))
}

/** Tipo de incidencia en español: "Accidente", "Obras · carriles estrechos"... */
fun RoadRecord.label(): String {
    val a = all
    val works = a.contains("roadworks", true) || kind.contains("Works", true)
    val management = when {
        a.contains("roadClosed", true) -> "carretera cortada"
        a.contains("laneClosures", true) -> "carriles cortados"
        a.contains("narrowLanes", true) -> "carriles estrechos"
        a.contains("contraflow", true) -> "circulación por el carril contrario"
        a.contains("singleAlternateLineTraffic", true) -> "tráfico alterno"
        a.contains("intermittentShortTermClosures", true) -> "cortes intermitentes"
        else -> null
    }
    val base = when {
        kind.contains("Accident") || a.contains("accident", true) -> "Accidente"
        kind.contains("AbnormalTraffic") -> when {
            a.contains("stationary", true) -> "Tráfico detenido"
            a.contains("queuing", true) -> "Cola"
            a.contains("slow", true) -> "Tráfico lento"
            a.contains("heavy", true) -> "Tráfico denso"
            else -> "Retenciones"
        }
        works -> "Obras"
        kind.contains("VehicleObstruction") -> "Vehículo detenido"
        kind.contains("GeneralObstruction") -> "Obstáculo en la vía"
        kind.contains("PoorEnvironment") -> when {
            a.contains("fog", true) -> "Niebla"
            a.contains("snow", true) -> "Nieve"
            a.contains("ice", true) || a.contains("frost", true) -> "Hielo"
            a.contains("rain", true) -> "Lluvia intensa"
            a.contains("wind", true) -> "Viento fuerte"
            else -> "Condiciones adversas"
        }
        kind.contains("NonWeatherRelatedRoadConditions") -> "Calzada en mal estado"
        kind.contains("SpeedManagement") -> "Velocidad limitada"
        kind.contains("GeneralInstruction") -> "Aviso a conductores"
        kind.contains("Management") -> "Restricción"
        else -> kindLabel(kind)
    }
    val useManagement = management != null && (works || kind.contains("Management"))
    return if (useManagement) "$base · $management" else base
}

fun RoadRecord.kmRange(): Pair<Double, Double>? {
    val values = fields
        .filterKeys { it.contains("distanceAlong", true) || it.contains("ilomet", true) }
        .flatMap { (key, list) ->
            list.mapNotNull { v ->
                v.replace(',', '.').toDoubleOrNull()?.let { x ->
                    if (key.contains("distanceAlong", true)) x / 1000.0 else x
                }
            }
        }
    if (values.isEmpty()) return null
    return values.minOrNull()!! to values.maxOrNull()!!
}

private fun kmFormat(x: Double): String =
    String.format(Locale.forLanguageTag("es"), "%.1f", x).removeSuffix(",0")

fun RoadRecord.kmText(): String? {
    val (a, b) = kmRange() ?: return null
    return if (b - a < 0.15) "km ${kmFormat(a)}" else "km ${kmFormat(a)}–${kmFormat(b)}"
}

fun RoadRecord.directionText(): String? {
    val values = fields.filterKeys { it.contains("irection", true) }.values.flatten().map { it.lowercase() }
    return when {
        values.any { it.contains("both") || it.contains("alldirections") } -> "ambos sentidos"
        values.any { it.contains("north") } -> "sentido norte"
        values.any { it.contains("south") } -> "sentido sur"
        values.any { it.contains("east") } -> "sentido este"
        values.any { it.contains("west") } -> "sentido oeste"
        values.any { it.contains("anticlockwise") || it.contains("counterclockwise") } -> "sentido antihorario"
        values.any { it.contains("clockwise") } -> "sentido horario"
        values.any { it == "aligned" } -> "sentido creciente"
        values.any { it == "opposite" } -> "sentido decreciente"
        else -> null
    }
}

fun RoadRecord.ageText(now: Instant = Instant.now()): String? {
    val start = startTime() ?: return null
    val mins = Duration.between(start, now).toMinutes()
    if (mins < 0) return null
    val day = 24L * 60
    return when {
        mins < 2 -> "hace un momento"
        mins < 60 -> "hace $mins min"
        mins < day -> "hace ${mins / 60} h"
        mins < 14 * day -> {
            val d = mins / day
            "desde hace $d ${if (d == 1L) "día" else "días"}"
        }
        mins < 60 * day -> "desde hace ${mins / (7 * day)} semanas"
        mins < 730 * day -> "desde hace ${mins / (30 * day)} meses"
        else -> "desde hace ${mins / (365 * day)} años"
    }
}

fun RoadRecord.startText(): String? = startTime()?.let {
    DateTimeFormatter.ofPattern("d/M/yyyy HH:mm").withZone(ZoneId.systemDefault()).format(it)
}

/** Línea resumen: "🆕 Accidente · km 15 · sentido sur · hace 25 min" */
fun RoadRecord.summary(): String {
    val km = kmText()
    val dir = directionText()
    val parts = mutableListOf(label())
    km?.let { parts += it }
    dir?.let { parts += it }
    ageText()?.let { parts += it }
    if (km == null && dir == null && comment.isNotBlank()) parts += comment.take(70)
    val fresh = startTime()?.let { Duration.between(it, Instant.now()).toMinutes() in 0..119 } == true
    return (if (fresh) "🆕 " else "") + parts.joinToString(" · ")
}

private fun RoadRecord.priority(): Int {
    val l = label()
    return when {
        l.startsWith("Accidente") -> 0
        l.contains("cortada") -> 1
        l.startsWith("Tráfico") || l.startsWith("Cola") || l.startsWith("Retenciones") -> 2
        l.startsWith("Obras") -> 3
        else -> 4
    }
}

/** Primero lo más grave y, a igualdad, lo más reciente. */
fun List<RoadRecord>.sortedForDisplay(): List<RoadRecord> =
    sortedWith(compareBy({ it.priority() }, { -(it.startTime()?.epochSecond ?: 0L) }))

// ---------- Geometría ----------

/** Distancia en km de un punto al segmento a-b (aproximación plana, válida para decenas de km). */
fun distanceToSegmentKm(
    lat: Double, lon: Double,
    aLat: Double, aLon: Double,
    bLat: Double, bLon: Double
): Double {
    val kx = 111.32 * cos(Math.toRadians((aLat + bLat) / 2))
    val ky = 110.57
    val px = (lon - aLon) * kx; val py = (lat - aLat) * ky
    val bx = (bLon - aLon) * kx; val by = (bLat - aLat) * ky
    val len2 = bx * bx + by * by
    val t = if (len2 == 0.0) 0.0 else ((px * bx + py * by) / len2).coerceIn(0.0, 1.0)
    return hypot(px - t * bx, py - t * by)
}

data class RoadLeg(
    val from: Place,
    val to: Place,
    val time: LocalDateTime,
    val transport: Transport,
    val roads: List<String>
)

/** Trayectos en coche/moto de las próximas 24 h, con sus carreteras. */
fun roadLegs(data: AppData, start: LocalDateTime = hourStart()): List<RoadLeg> {
    val result = mutableListOf<RoadLeg>()
    for (trip in plannedTrips(data, start, start.plusHours(24))) {
        val legs = trip.route?.legs ?: listOfNotNull(legacyTransport(data, trip)?.first)
        for (leg in legs) {
            if (leg.type != TransportType.COCHE && leg.type != TransportType.MOTO) continue
            val roads = leg.line.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
            if (roads.isEmpty()) continue
            result += RoadLeg(trip.from, trip.to, trip.time, leg, roads)
        }
    }
    return result
}

@Composable
private fun IncidentRow(r: RoadRecord) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 3.dp)) {
        Text("   • ${r.summary()}", style = MaterialTheme.typography.bodySmall)
        if (open) {
            Text(
                "       " + r.comment.ifBlank { "Sin descripción de la DGT." },
                style = MaterialTheme.typography.bodySmall
            )
            r.startText()?.let {
                Text("       Desde: $it", style = MaterialTheme.typography.bodySmall)
            }
        } else {
            Text("       Toca para ver más", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun RoadStatusSection(data: AppData, start: LocalDateTime = hourStart()) {
    val legs = roadLegs(data, start)
    if (legs.isEmpty()) return
    var snap by remember { mutableStateOf<RoadSnapshot?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(data) {
        loading = true
        error = null
        try {
            val s = roadSnapshot()
            if (s.records.isEmpty()) error = "el servicio de la DGT no devolvió incidencias legibles" else snap = s
        } catch (e: Exception) {
            error = e.message ?: "error de conexión"
        }
        loading = false
    }

    Column {
        Text("Carreteras en tu trayecto", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        when {
            loading -> Text("Comprobando carreteras…")
            error != null -> Text("No se pudo comprobar las carreteras ($error)")
            else -> legs.forEach { leg ->
                Text(
                    "${leg.transport.type.emoji} ${leg.from.name} → ${leg.to.name} " +
                            "(${leg.time.hour}:00) por ${leg.roads.joinToString(", ")}",
                    style = MaterialTheme.typography.titleSmall
                )
                leg.roads.forEach { road ->
                    val rx = roadRegex(road)
                    if (rx == null) {
                        Text("❔ $road: formato no reconocido (usa por ejemplo A-4)")
                    } else {
                        val sameRoad = snap!!.records.filter { rx.containsMatchIn(it.all) && it.isActive() }
                        val located = sameRoad.filter { it.points.isNotEmpty() }
                        val unlocated = sameRoad.size - located.size
                        val inRoute = located.filter { recordNearLeg(it, leg) }.sortedForDisplay()
                        if (inRoute.isEmpty()) {
                            Text("✅ $road: sin incidencias en el tramo")
                        } else {
                            Text("⚠️ $road: ${inRoute.size} incidencia(s) en el tramo")
                            inRoute.take(6).forEach { IncidentRow(it) }
                            if (inRoute.size > 6) {
                                Text("   (y ${inRoute.size - 6} más)", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (unlocated > 0) {
                            Text(
                                "   ($unlocated de $road sin coordenadas, no se pueden situar)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun valuesReport(s: RoadSnapshot): String {
    val byTag = mutableMapOf<String, MutableMap<String, Int>>()
    s.records.forEach { r ->
        r.fields.forEach { (tag, vals) ->
            if (tag.endsWith("Type") || tag.contains("irection")) {
                vals.forEach { v -> byTag.getOrPut(tag) { mutableMapOf() }.merge(v, 1, Int::plus) }
            }
        }
    }
    val values = byTag.entries.joinToString("\n") { (tag, m) ->
        tag + ": " + m.entries.sortedByDescending { it.value }.take(8)
            .joinToString { "${it.key} (${it.value})" }
    }
    val generic = s.records.filter { it.kind == "GenericSituationRecord" }.take(3).joinToString("\n") { r ->
        "• " + r.comment.take(90) + " | " +
                r.fields.filterKeys { it.endsWith("Type") }.values.flatten().joinToString("/")
    }
    return "Valores:\n$values\n\nGenéricas:\n$generic"
}

/** Botón de prueba para Avisos > Pruebas */
@Composable
fun RoadCheck() {
    val scope = rememberCoroutineScope()
    var out by remember { mutableStateOf("") }
    Column {
        Button(onClick = {
            scope.launch {
                out = "Descargando…"
                out = try {
                    val s = roadSnapshot(0)
                    val withCoords = s.records.count { it.points.isNotEmpty() }
                    val withKm = s.records.count { it.kmRange() != null }
                    val withStart = s.records.count { it.startTime() != null }
                    val withDir = s.records.count { it.directionText() != null }
                    val kinds = s.records.groupingBy { it.kind }.eachCount().entries
                        .joinToString { "${it.key}: ${it.value}" }
                    val sample = s.records.filter { it.kmRange() != null }.take(2).joinToString("\n\n") { r ->
                        r.summary() + "\n" + r.fields.entries
                            .joinToString("; ") { "${it.key}=${it.value.joinToString("/")}" }.take(400)
                    }
                    "Incidencias leídas: ${s.records.size} (con coordenadas: $withCoords)\n" +
                            "Con km: $withKm · con fecha de inicio: $withStart · con sentido: $withDir\n" +
                            "Tipos: $kinds\n" +
                            "Etiquetas del primer registro: ${s.sampleTags.joinToString()}\n\n" +
                            "Ejemplos:\n$sample\n\n" + valuesReport(s)
                } catch (e: Exception) {
                    "Error: ${e.message}"
                }
            }
        }) { Text("Probar DGT (carreteras)") }
        Text(out, style = MaterialTheme.typography.bodySmall)
    }
}

/** Distancia máxima (km) entre una incidencia y el trazado de la ruta. */
const val PATH_KM = 0.6

fun distanceToPathKm(lat: Double, lon: Double, path: List<Pair<Double, Double>>): Double =
    path.zipWithNext().minOf { (a, b) ->
        distanceToSegmentKm(lat, lon, a.first, a.second, b.first, b.second)
    }

// ¿Cae la incidencia en el tramo? Con trazado, cerca del trazado; sin él, en el pasillo recto origen-destino
fun recordNearLeg(r: RoadRecord, leg: RoadLeg): Boolean {
    val path = leg.transport.path
    return r.points.any { (la, lo) ->
        if (path.size >= 2) distanceToPathKm(la, lo, path) <= PATH_KM
        else distanceToSegmentKm(la, lo, leg.from.lat, leg.from.lon, leg.to.lat, leg.to.lon) <= CORRIDOR_KM
    }
}