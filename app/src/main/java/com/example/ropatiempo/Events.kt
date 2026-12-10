package com.example.ropatiempo

import android.content.Context
import android.util.Xml
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser

// Eventos que pueden cambiar tu día en los sitios a los que vas: calles cortadas por carreras, manifestaciones,
// mercadillos, luces de Navidad... Fuentes: incidencias de tráfico y agenda de actividades del Ayuntamiento de Madrid
// (datos abiertos). Solo cubren la ciudad de Madrid: en otros municipios no se consulta nada.
class EventsReport(val lines: List<String>, val checked: Boolean)

private const val INCIDENTS_URL = "https://informo.madrid.es/informo/tmadrid/incid_aytomadrid.xml"
private const val AGENDA_URL = "https://datos.madrid.es/egob/catalogo/300107-0-agenda-actividades-eventos.json"
private const val EVENT_RADIUS_KM = 1.2
private val KEYWORDS = Regex(
    "manifestaci|concentraci|carrera|marcha|mercadillo|mercado|cabalgata|bel[eé]n|navid|alumbrado|luces|desfile|marat[oó]n|romer[ií]a|feria|evento|corte",
    RegexOption.IGNORE_CASE
)

private class RawEvent(val title: String, val lat: Double, val lon: Double, val start: LocalDateTime?, val end: LocalDateTime?, val kind: String)

fun inMadridCity(p: Place) = p.lat in 40.33..40.64 && p.lon in -3.89..-3.52

private fun km(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(bLat - aLat); val dLon = Math.toRadians(bLon - aLon)
    val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(aLat)) * cos(Math.toRadians(bLat)) * sin(dLon / 2).pow(2)
    return 2 * r * asin(sqrt(h))
}

private fun download(url: String): String {
    val c = URL(url).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", "RopaTiempo (https://github.com/javiergasca02-dev/ropa_app)")
        return c.inputStream.bufferedReader().use { it.readText() }
    } finally { c.disconnect() }
}

private fun parseDate(s: String?): LocalDateTime? {
    if (s.isNullOrBlank() || s.equals("NaN", true)) return null
    return runCatching { OffsetDateTime.parse(s).toLocalDateTime() }.getOrNull()
        ?: runCatching { LocalDateTime.parse(s.take(19).replace(' ', 'T')) }.getOrNull()
        ?: runCatching { LocalDate.parse(s.take(10)).atStartOfDay() }.getOrNull()
}

// Incidencias de tráfico de Madrid (XML): nos quedamos con eventos y manifestaciones, y con cortes
private fun incidentEvents(): List<RawEvent> {
    val parser = Xml.newPullParser()
    parser.setInput(download(INCIDENTS_URL).reader())
    val out = mutableListOf<RawEvent>()
    var cur: MutableMap<String, String>? = null
    var tag = ""
    var type = parser.eventType
    while (type != XmlPullParser.END_DOCUMENT) {
        when (type) {
            XmlPullParser.START_TAG -> { tag = parser.name; if (tag == "incidencia") cur = mutableMapOf() }
            XmlPullParser.TEXT -> cur?.let { m -> if (tag != "incidencia" && parser.text.isNotBlank()) m[tag] = (m[tag] ?: "") + parser.text.trim() }
            XmlPullParser.END_TAG -> if (parser.name == "incidencia") {
                cur?.let { m ->
                    val desc = m["descripcion"].orEmpty()
                    val tipo = m["tipoincid"]
                    val active = m["incid_estado"].let { it == null || it == "1" }
                    val lat = m["latitud"]?.toDoubleOrNull(); val lon = m["longitud"]?.toDoubleOrNull()
                    if (active && lat != null && lon != null && !lat.isNaN() && !lon.isNaN() &&
                        (tipo == "4" || (tipo != "1" && tipo != "2" && tipo != "10" && KEYWORDS.containsMatchIn(desc)) ||
                            (tipo == "1" && Regex("corte|cortad", RegexOption.IGNORE_CASE).containsMatchIn(desc) && KEYWORDS.containsMatchIn(desc)))
                    ) out += RawEvent(desc, lat, lon, parseDate(m["fh_inicio"]), parseDate(m["fh_final"]), m["nom_tipo_incidencia"] ?: "Evento")
                }
                cur = null
            }
        }
        type = parser.next()
    }
    return out
}

// Agenda municipal (JSON-LD): solo lo que suena a evento en la calle
private fun agendaEvents(): List<RawEvent> {
    val root = JSONObject(download(AGENDA_URL))
    val g = root.optJSONArray("@graph") ?: return emptyList()
    val out = mutableListOf<RawEvent>()
    for (i in 0 until g.length()) {
        val o = g.optJSONObject(i) ?: continue
        val title = o.optString("title")
        if (title.isBlank() || !KEYWORDS.containsMatchIn(title)) continue
        val loc = o.optJSONObject("location") ?: continue
        val lat = loc.optDouble("latitude", Double.NaN); val lon = loc.optDouble("longitude", Double.NaN)
        if (lat.isNaN() || lon.isNaN()) continue
        out += RawEvent(title, lat, lon, parseDate(o.optString("dtstart")), parseDate(o.optString("dtend")), "Agenda")
    }
    return out
}

private val dayFmt get() = DateTimeFormatter.ofPattern("d MMM", L.locale())

private fun describe(e: RawEvent, place: Place, today: LocalDate): String {
    val title = e.title.replace(Regex("\\s+"), " ").take(90)
    val s = e.start?.toLocalDate(); val en = e.end?.toLocalDate()
    val span = when {
        s != null && s.isAfter(today) && en != null && en.isAfter(s) -> tr(" · del ${s.format(dayFmt)} al ${en.format(dayFmt)}", " · ${s.format(dayFmt)} to ${en.format(dayFmt)}", " · ${s.format(dayFmt)} bis ${en.format(dayFmt)}")
        s != null && s.isAfter(today) -> tr(" · desde el ${s.format(dayFmt)}", " · from ${s.format(dayFmt)}", " · ab ${s.format(dayFmt)}")
        en != null && en.isAfter(today) && en.year < today.year + 2 -> tr(" · hasta el ${en.format(dayFmt)}", " · until ${en.format(dayFmt)}", " · bis ${en.format(dayFmt)}")
        else -> ""
    }
    return "🎪 ${place.name}: $title$span"
}

// Eventos cerca de tus sitios entre ahora y el final de mañana. checked=false si no se pudo consultar ninguna fuente
suspend fun nearbyEvents(context: Context, places: List<Place>, now: LocalDateTime): EventsReport {
    val madrid = places.filter { inMadridCity(it) }.distinctBy { it.id }
    if (madrid.isEmpty()) return EventsReport(emptyList(), false)
    val prefs = context.getSharedPreferences("ropatiempo_events", Context.MODE_PRIVATE)
    val key = madrid.joinToString(",") { it.id } + "|" + now.toLocalDate()
    if (prefs.getString("key", "") == key && System.currentTimeMillis() - prefs.getLong("t", 0) < 3 * 3600_000L)
        return EventsReport((prefs.getString("lines", "") ?: "").split("\n").filter { it.isNotBlank() }, true)

    val from = now
    val to = now.toLocalDate().plusDays(2).atStartOfDay()
    val (a, b) = withContext(Dispatchers.IO) {
        coroutineScope {
            val x = async { runCatching { withTimeout(20_000) { incidentEvents() } }.getOrNull() }
            val y = async { runCatching { withTimeout(25_000) { agendaEvents() } }.getOrNull() }
            x.await() to y.await()
        }
    }
    if (a == null && b == null) return EventsReport(emptyList(), false)
    val all = (a.orEmpty() + b.orEmpty()).filter { e ->
        (e.start == null || e.start.isBefore(to)) && (e.end == null || e.end.isAfter(from))
    }
    val lines = madrid.flatMap { p ->
        all.filter { km(p.lat, p.lon, it.lat, it.lon) <= EVENT_RADIUS_KM }.map { describe(it, p, now.toLocalDate()) }
    }.distinct().take(3)
    prefs.edit().putString("key", key).putLong("t", System.currentTimeMillis()).putString("lines", lines.joinToString("\n")).apply()
    return EventsReport(lines, true)
}
