package com.example.ropatiempo

import android.text.Html
import android.text.style.URLSpan
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val CRTM_BASE = "https://www.crtm.es"
const val CRTM_PAGE = "$CRTM_BASE/informacion-actualizada"

// Cada servicio tiene su apartado en la página del Consorcio, con este título
enum class ServiceMode(val heading: String, val label: String) {
    METRO("Metro: Estado en tiempo real", "Metro"),
    METRO_LIGERO("Metro Ligero/Tranvía: Estado en tiempo real", "Metro ligero"),
    EMT("Autobuses EMT: Estado en tiempo real", "EMT"),
    INTERURBANOS("Autobuses Interurbanos: Estado en tiempo real", "autobuses interurbanos"),
    CERCANIAS("Cercanías: Estado en tiempo real", "Cercanías")
}

// De qué apartados se leen las incidencias de cada tipo de transporte
fun TransportType.serviceModes(): List<ServiceMode> = when (this) {
    TransportType.METRO -> listOf(ServiceMode.METRO)
    TransportType.CERCANIAS -> listOf(ServiceMode.CERCANIAS)
    TransportType.TRAM -> listOf(ServiceMode.METRO_LIGERO)
    TransportType.BUS -> listOf(ServiceMode.EMT, ServiceMode.INTERURBANOS)
    else -> emptyList()
}

data class Notice(val title: String, val url: String?)

class ModeStatus(
    val links: List<Notice>,   // avisos enlazados del apartado
    val lines: List<String>    // todas las líneas de texto del apartado
) {
    // El Consorcio dice expresamente que no hay incidencias (y no hay nada más en el apartado)
    val confirmedClear: Boolean
        get() = links.isEmpty() && lines.isNotEmpty() &&
                lines.all { it.lowercase().contains("no hay incidencias") }
}

class CrtmSnapshot(val fetchedAt: Long, val modes: Map<ServiceMode, ModeStatus>)

private fun absoluteUrl(url: String): String? = when {
    url.startsWith("http") -> url
    url.startsWith("/") -> CRTM_BASE + url
    else -> null   // enlaces internos (#...) y otros
}

// Convierte la página en apartados por servicio
fun parseCrtm(html: String): Map<ServiceMode, ModeStatus> {
    val cleaned = html
        .replace(Regex("(?is)<script.*?</script>"), " ")
        .replace(Regex("(?is)<style.*?</style>"), " ")
        .replace(Regex("(?is)<head.*?</head>"), " ")
    val spanned = Html.fromHtml(cleaned, Html.FROM_HTML_MODE_LEGACY)
    val plain = spanned.toString()
    val links = spanned.getSpans(0, spanned.length, URLSpan::class.java).map { span ->
        Triple(spanned.getSpanStart(span), spanned.getSpanEnd(span), span.url ?: "")
    }

    val found = ServiceMode.values()
        .mapNotNull { m -> plain.indexOf(m.heading).takeIf { it >= 0 }?.let { m to it } }
        .sortedBy { it.second }
    if (found.isEmpty()) return emptyMap()

    val lastStart = found.last().second
    val endOfPage = listOf("Vover a Avisos", "Volver a Avisos")
        .map { plain.indexOf(it, lastStart) }
        .filter { it >= 0 }
        .minOrNull() ?: plain.length

    val result = mutableMapOf<ServiceMode, ModeStatus>()
    found.forEachIndexed { k, (mode, start) ->
        val bodyStart = start + mode.heading.length
        val end = if (k + 1 < found.size) found[k + 1].second else endOfPage
        if (end <= bodyStart) return@forEachIndexed

        val text = plain.substring(bodyStart, end)
        val notices = links
            .filter { (s, e, _) -> s >= bodyStart && e <= end }
            .mapNotNull { (s, e, url) ->
                val title = plain.substring(s, e).trim()
                if (title.isBlank() || title.lowercase().startsWith("más información")) null
                else Notice(title, absoluteUrl(url))
            }
            .distinct()
        val lines = text.lines().map { it.trim() }.filter { it.length > 3 }
        result[mode] = ModeStatus(notices, lines)
    }
    return result
}

private suspend fun fetchCrtm(): Map<ServiceMode, ModeStatus> = withContext(Dispatchers.IO) {
    val connection = URL(CRTM_PAGE).openConnection() as HttpURLConnection
    val html = try {
        connection.connectTimeout = 10000
        connection.readTimeout = 10000
        connection.setRequestProperty("User-Agent", "RopaTiempo/1.0 (uso personal)")
        connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
    parseCrtm(html)
}

private var crtmCache: CrtmSnapshot? = null

// Estado actual del transporte público de Madrid (se guarda unos minutos)
suspend fun crtmSnapshot(maxAgeMinutes: Long = 5): CrtmSnapshot {
    crtmCache?.let {
        if (System.currentTimeMillis() - it.fetchedAt < maxAgeMinutes * 60_000) return it
    }
    val modes = fetchCrtm()
    if (modes.isEmpty()) throw IllegalStateException("No se reconoce el formato de la página del Consorcio")
    val snapshot = CrtmSnapshot(System.currentTimeMillis(), modes)
    crtmCache = snapshot
    return snapshot
}

// ---- Búsqueda de la línea del usuario en los avisos ----

private fun boundary(fragment: String) = Regex("(?<![a-z0-9:/.])$fragment(?![0-9:/])")

// Expresiones que reconocen la línea del transporte ("12" en Metro, "C-4" en Cercanías, "441" en autobús...)
fun lineRegexes(t: Transport): List<Regex> =
    t.line.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        .flatMap { lineRegexesFor(t.type, it) }

private fun lineRegexesFor(type: TransportType, line: String): List<Regex> {
    val raw = line.lowercase().replace(Regex("[\\s-]+"), "")
    if (raw.isEmpty()) return emptyList()
    val m = Regex("^([a-z]*)(\\d+)(.*)$").find(raw) ?: return listOf(boundary(Regex.escape(raw)))
    val (prefix, digits, suffix) = m.destructured
    val fragment = when (type) {
        TransportType.METRO -> "(?:l|l[ií]neas?)[\\s-]*$digits$suffix"
        TransportType.CERCANIAS -> "c[\\s-]*$digits$suffix"
        else -> (if (prefix.isNotEmpty()) "$prefix[\\s-]*" else "") + digits + suffix
    }
    return listOf(boundary(fragment))
}

// Se quitan fechas, horas y similares para que "24 de abril" no parezca la línea 24
private fun cleanForMatch(text: String): String = text.lowercase()
    .replace(Regex("\\d{1,2}\\s+de\\s+\\p{L}+"), " ")
    .replace(Regex("\\d{1,2}/\\d{1,2}(?:/\\d{2,4})?"), " ")
    .replace(Regex("\\d{1,2}[:.]\\d{2}\\s*h?"), " ")

fun mentions(text: String, regexes: List<Regex>): Boolean {
    val s = cleanForMatch(text)
    return regexes.any { it.containsMatchIn(s) }
}

class IncidentResult(
    val transport: Transport,
    val checked: Boolean,          // false: no se pudo consultar
    val clear: Boolean,            // el Consorcio confirma que no hay incidencias
    val relevant: List<Notice>,    // avisos que mencionan tu línea (o todos, si no indicaste línea)
    val others: List<Notice>       // otros avisos del mismo servicio
)

// null si ese tipo de transporte no se comprueba aquí (coche, moto, bici, a pie)
fun evaluateIncidents(t: Transport, snapshot: CrtmSnapshot?): IncidentResult? {
    val modes = t.type.serviceModes()
    if (modes.isEmpty()) return null

    val statuses = modes.map { snapshot?.modes?.get(it) }
    if (snapshot == null || statuses.any { it == null }) {
        return IncidentResult(t, false, false, emptyList(), emptyList())
    }
    val parts = statuses.filterNotNull()
    val clear = parts.all { it.confirmedClear }
    val allLinks = parts.flatMap { it.links }

    val regexes = lineRegexes(t)
    if (regexes.isEmpty()) return IncidentResult(t, true, clear, allLinks, emptyList())

    val fromLinks = allLinks.filter { mentions(it.title, regexes) }
    val fromText = parts
        .flatMap { it.lines }
        .filter { line -> mentions(line, regexes) && fromLinks.none { it.title == line } }
        .map { Notice(it.take(220), null) }

    return IncidentResult(
        t, true, clear,
        relevant = fromLinks + fromText,
        others = allLinks.filter { it !in fromLinks }
    )
}

// Transportes de los trayectos que caen en el periodo indicado (de la ruta, o los antiguos si no hay ruta)
fun relevantTransports(data: AppData, from: LocalDateTime, to: LocalDateTime): List<Transport> {
    val all = mutableListOf<Transport>()
    plannedTrips(data, from, to).forEach { trip ->
        val route = trip.route
        if (route != null) {
            all += route.legs
        } else {
            legacyTransport(data, trip)?.let { (main, backup) ->
                all += main
                backup?.let { all += it }
            }
        }
    }
    return all.distinctBy { it.type to it.line.trim().uppercase() }
}