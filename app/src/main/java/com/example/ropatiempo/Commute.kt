package com.example.ropatiempo

import android.content.Context
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import org.json.JSONObject

// Cómo llegar al destino a tiempo y cuándo hay que poner la alarma.
// Coche: ruta de OSRM. Transporte público: Transitous (llegar antes de la hora de entrada).

private const val TRAFFIC_BUFFER_MIN = 10   // margen fijo que se suma en coche (no hay datos de tráfico en tiempo real)

val hm = DateTimeFormatter.ofPattern("HH:mm")

class TransitOption(val signature: String, val trip: TransitTrip) {
    val minutes get() = trip.minutes
    val lines get() = trip.legs.filter { !it.isWalk }.joinToString(" + ") { it.line.ifBlank { it.type().label } }
}

class CommutePlan(
    val dest: Place,
    val home: Place,
    val mode: TravelMode,
    val start: LocalDateTime,        // hora a la que tienes que estar
    val arrive: LocalDateTime,       // hora objetivo de llegada (con margen)
    val leave: LocalDateTime,        // hora de salir de casa
    val wake: LocalDateTime,         // hora de poner la alarma
    val minutes: Int,                // duración del trayecto
    val prep: Int,
    val roads: List<String> = emptyList(),
    val distanceKm: Double = 0.0,
    val options: List<TransitOption> = emptyList(),
    val chosen: TransitOption? = null,
    val needsChoice: Boolean = false
) {
    fun detail(): String = when (mode) {
        TravelMode.CAR -> "${mode.emoji} " + tr("$minutes min sin tráfico", "$minutes min without traffic", "$minutes Min. ohne Verkehr") +
            (if (roads.isNotEmpty()) " · ${roads.joinToString(", ")}" else "")
        TravelMode.TRANSIT -> "${mode.emoji} $minutes min" + (chosen?.let { " · ${it.lines}" } ?: "")
        else -> mode.emoji
    }

    fun headline(): String = tr(
        "${detail()} · sal a las ${leave.format(hm)}, llegas a las ${(chosen?.trip?.end ?: leave.plusMinutes(minutes.toLong())).format(hm)} a ${dest.name}",
        "${detail()} · leave at ${leave.format(hm)}, arrive at ${(chosen?.trip?.end ?: leave.plusMinutes(minutes.toLong())).format(hm)} in ${dest.name}",
        "${detail()} · Abfahrt ${leave.format(hm)}, Ankunft ${(chosen?.trip?.end ?: leave.plusMinutes(minutes.toLong())).format(hm)} in ${dest.name}"
    )
}

sealed class CommuteResult {
    object None : CommuteResult()                                  // no hay salida próxima
    class NeedMode(val dest: Place, val start: LocalDateTime) : CommuteResult()
    class Plan(val plan: CommutePlan) : CommuteResult()
    class Failed(val dest: Place, val message: String) : CommuteResult()
}

// Tiempo extra para prepararte solo un día (si te levantas antes, desayunas con calma...)
object PrepOverride {
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("ropatiempo_commute", Context.MODE_PRIVATE)
    fun get(c: Context?, date: LocalDate): Int? = c?.let { p(it).getInt("prep|$date", -1).takeIf { v -> v >= 0 } }
    fun set(c: Context, date: LocalDate, minutes: Int?) {
        p(c).edit().apply { if (minutes == null) remove("prep|$date") else putInt("prep|$date", minutes) }.apply()
    }
}

// La próxima salida de casa hacia un destino que no es casa
fun nextDeparture(data: AppData, now: LocalDateTime): Pair<Place, LocalDateTime>? {
    val home = homePlace(data)
    for (d in 0L..1L) {
        val date = now.toLocalDate().plusDays(d)
        for (b in blocksOn(data, date)) {
            val dest = placeAt(data, date, b.fromHour)
            val start = date.atTime(b.fromHour, b.fromMinute)
            if (dest.id != home.id && start.isAfter(now)) return dest to start
        }
    }
    return null
}

suspend fun computeCommute(context: Context?, data: AppData, now: LocalDateTime): CommuteResult {
    val (dest, start) = nextDeparture(data, now) ?: return CommuteResult.None
    val home = homePlace(data)
    val mode = data.commute.modes[dest.id]?.let { runCatching { TravelMode.valueOf(it) }.getOrNull() }
        ?: return CommuteResult.NeedMode(dest, start)
    val prep = PrepOverride.get(context, start.toLocalDate()) ?: data.commute.prepMinutes
    val arrive = start.minusMinutes(data.commute.marginMinutes.toLong())
    return try {
        when (mode) {
            TravelMode.CAR -> {
                val r = osrmRoute(home.lat, home.lon, dest.lat, dest.lon)
                val minutes = ceil(r.durationMin).toInt()
                val leave = arrive.minusMinutes((minutes + TRAFFIC_BUFFER_MIN).toLong())
                CommuteResult.Plan(CommutePlan(dest, home, mode, start, arrive, leave, leave.minusMinutes(prep.toLong()),
                    minutes, prep, roads = r.roads, distanceKm = r.distanceKm))
            }
            TravelMode.TRANSIT -> {
                val trips = transitSearch(home, dest, arrive, arriveBy = true, max = 10)
                    .filter { !it.end.isAfter(arrive) }
                // Una opción por combinación de líneas: la que sale más tarde (menos espera)
                val groups = trips.groupBy { t -> t.legs.filter { !it.isWalk }.joinToString(">") { it.line.ifBlank { it.mode } } }
                    .map { (sig, l) -> TransitOption(sig, l.maxByOrNull { it.start }!!) }
                    .sortedBy { it.minutes }
                if (groups.isEmpty()) return CommuteResult.Failed(dest, tr("No hay conexiones que lleguen a tiempo.", "No connection arrives in time.", "Keine Verbindung kommt rechtzeitig an."))
                val saved = data.commute.choices[dest.id]?.let { sig -> groups.firstOrNull { it.signature == sig } }
                val similar = groups.size >= 2 && groups[1].minutes - groups[0].minutes <= 10
                val chosen = saved ?: groups.first()
                CommuteResult.Plan(CommutePlan(dest, home, mode, start, arrive, chosen.trip.start,
                    chosen.trip.start.minusMinutes(prep.toLong()), chosen.minutes, prep,
                    options = groups, chosen = chosen, needsChoice = saved == null && similar))
            }
            TravelMode.OTHER -> CommuteResult.Failed(dest, tr("Para ir a pie, en bici o en moto no calculo la hora de salida.", "I do not calculate the departure time for walking, cycling or motorbike.", "Für zu Fuß, Rad oder Motorrad berechne ich keine Abfahrtszeit."))
        }
    } catch (e: Exception) {
        CommuteResult.Failed(dest, e.message ?: e.javaClass.simpleName)
    }
}

// Rutas automáticas (ida y vuelta) para que las incidencias y la lluvia usen el trayecto calculado
fun withAutoRoutes(data: AppData, plan: CommutePlan): AppData {
    val legs: List<Transport> = when (plan.mode) {
        TravelMode.CAR -> listOf(Transport("auto-${plan.dest.id}-0", TransportType.COCHE, plan.roads.joinToString(", ")))
        TravelMode.TRANSIT -> plan.chosen?.trip?.legs.orEmpty().filter { !it.isWalk }.mapIndexed { i, l ->
            Transport("auto-${plan.dest.id}-$i", l.type(), l.line)
        }
        else -> emptyList()
    }
    if (legs.isEmpty()) return data
    val out = Route("auto-${plan.dest.id}", "${plan.home.name} → ${plan.dest.name}", plan.home.id, plan.dest.id, legs)
    val back = Route("auto-back-${plan.dest.id}", "${plan.dest.name} → ${plan.home.name}", plan.dest.id, plan.home.id,
        legs.reversed().mapIndexed { i, t -> t.copy(id = "auto-back-${plan.dest.id}-$i") })
    val kept = data.routes.filter { it.id != out.id && it.id != back.id }
    val routes = listOf(out, back) + kept
    return if (routes == data.routes) data else data.copy(routes = routes)
}

// Resumen para el widget y la notificación (se guarda unas horas para no repetir las consultas)
class CommuteSummary(val headline: String, val short: String, val leave: LocalDateTime, val wake: LocalDateTime, val needsChoice: Boolean)

fun CommutePlan.summary(): CommuteSummary {
    val end = (chosen?.trip?.end ?: leave.plusMinutes(minutes.toLong())).format(hm)
    val short = tr(
        "${mode.emoji} Sal a las ${leave.format(hm)} · llegas ${end} · alarma ${wake.format(hm)}",
        "${mode.emoji} Leave ${leave.format(hm)} · arrive $end · alarm ${wake.format(hm)}",
        "${mode.emoji} Abfahrt ${leave.format(hm)} · Ankunft $end · Wecker ${wake.format(hm)}"
    )
    return CommuteSummary(headline(), short, leave, wake, needsChoice)
}

private fun summaryToJson(s: CommuteSummary, key: String) = JSONObject()
    .put("key", key).put("t", System.currentTimeMillis()).put("h", s.headline).put("s", s.short)
    .put("leave", s.leave.toString()).put("wake", s.wake.toString()).put("choice", s.needsChoice).toString()

private fun summaryFromJson(text: String, key: String): CommuteSummary? = runCatching {
    val o = JSONObject(text)
    if (o.getString("key") != key || System.currentTimeMillis() - o.getLong("t") > 3 * 3_600_000L) return null
    CommuteSummary(o.getString("h"), o.getString("s"), LocalDateTime.parse(o.getString("leave")), LocalDateTime.parse(o.getString("wake")), o.getBoolean("choice"))
}.getOrNull()

// Para el widget: usa el resumen guardado o lo calcula (y deja guardadas las rutas automáticas)
suspend fun commuteSummary(context: Context, data: AppData, now: LocalDateTime, force: Boolean = false): CommuteSummary? {
    val dep = nextDeparture(data, now) ?: return null
    val mode = data.commute.modes[dep.first.id] ?: return null
    val prep = PrepOverride.get(context, dep.second.toLocalDate()) ?: data.commute.prepMinutes
    val key = "${dep.second}|${dep.first.id}|$mode|$prep|${data.commute.marginMinutes}|${data.commute.choices[dep.first.id]}"
    val prefs = context.getSharedPreferences("ropatiempo_commute", Context.MODE_PRIVATE)
    if (!force) prefs.getString("summary", null)?.let { t -> summaryFromJson(t, key)?.let { return it } }
    val r = computeCommute(context, data, now)
    if (r is CommuteResult.Plan) {
        val updated = withAutoRoutes(data, r.plan)
        if (updated != data) AppStorage(context).save(updated)
        val s = r.plan.summary()
        prefs.edit().putString("summary", summaryToJson(s, key)).apply()
        return s
    }
    return null
}

// Aviso de alarma: ninguna, o más tarde de lo necesario para salir a tiempo
fun alarmAdvice(context: Context, s: CommuteSummary, now: LocalDateTime): String? {
    if (!s.wake.isAfter(now) || s.wake.isAfter(now.plusHours(20))) return null
    val alarm = context.getSystemService(android.app.AlarmManager::class.java).nextAlarmClock
        ?.let { LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(it.triggerTime), java.time.ZoneId.systemDefault()) }
    val wake = s.wake.format(hm); val leave = s.leave.format(hm)
    return when {
        alarm == null -> tr("⏰ No tienes alarma: pon una a las $wake para salir a las $leave",
            "⏰ No alarm set: set one for $wake to leave at $leave", "⏰ Kein Wecker gestellt: stelle einen auf $wake, um um $leave loszugehen")
        alarm.isAfter(s.wake.plusMinutes(1)) -> tr("⏰ Tu alarma (${alarm.format(hm)}) llega tarde: pon una a las $wake para salir a las $leave",
            "⏰ Your alarm (${alarm.format(hm)}) is too late: set one for $wake to leave at $leave", "⏰ Dein Wecker (${alarm.format(hm)}) klingelt zu spät: stelle einen auf $wake, um um $leave loszugehen")
        else -> null
    }
}
