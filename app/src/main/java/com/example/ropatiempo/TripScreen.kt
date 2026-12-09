package com.example.ropatiempo

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import com.example.ropatiempo.LText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private val hhmm = DateTimeFormatter.ofPattern("HH:mm")

private class TripInfo(
    val result: CommuteResult,
    val incidents: List<String>,
    val rain: List<TripCheck>,
    val arrivalWeather: HourForecast?
)

// Próximo trayecto: la app calcula cuándo salir y cuándo poner la alarma según cómo vayas
@Composable
fun TripScreen(data: AppData, update: (AppData) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var info by remember { mutableStateOf<TripInfo?>(null) }
    var loading by remember { mutableStateOf(true) }
    var reload by remember { mutableStateOf(0) }

    LaunchedEffect(data.commute, data.places, data.blocks, reload) {
        loading = true
        val now = LocalDateTime.now()
        val r = runCatching { computeCommute(context, data, now) }
            .getOrElse { CommuteResult.Failed(data.places.firstOrNull() ?: return@getOrElse CommuteResult.None, it.message ?: "error") }
        var incidents = emptyList<String>()
        var rain = emptyList<TripCheck>()
        var w: HourForecast? = null
        if (r is CommuteResult.Plan) {
            val p = r.plan
            val withRoutes = withAutoRoutes(data, p)
            if (withRoutes.routes != data.routes) update(withRoutes)
            runCatching { commuteSummary(context, withRoutes, now, true) }
            incidents = runCatching { incidentLines(withRoutes, now, p.start.plusHours(1)) }.getOrDefault(emptyList())
            rain = runCatching { tripChecks(withRoutes, p.leave.minusMinutes(1), p.start.plusMinutes(1)) }.getOrDefault(emptyList())
            w = runCatching { weatherFor(p.dest).next24h }.getOrNull()
                ?.firstOrNull { it.hour == p.arrive.hour && it.dateTime.toLocalDate() == p.arrive.toLocalDate() }
        }
        info = TripInfo(r, incidents, rain, w)
        loading = false
    }

    fun setMode(dest: Place, m: TravelMode) =
        update(data.copy(commute = data.commute.copy(modes = data.commute.modes + (dest.id to m.name))))

    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        val i = info
        when {
            loading || i == null -> Text("Calculando el próximo trayecto…")
            else -> when (val r = i.result) {
                is CommuteResult.None -> Text("No hay ningún cambio de destino en las próximas 48 horas según tu horario.")
                is CommuteResult.NeedMode -> {
                    Text("¿Cómo vas a ${r.dest.name}?", style = MaterialTheme.typography.titleLarge)
                    TravelMode.values().forEach { m -> OutlinedButton(onClick = { setMode(r.dest, m) }) { Text("${m.emoji} ${m.label}") } }
                }
                is CommuteResult.Failed -> {
                    Text(r.dest.name, style = MaterialTheme.typography.titleLarge)
                    Text(r.message)
                    ModeChips(data, r.dest, ::setMode)
                }
                is CommuteResult.Plan -> {
                    val p = r.plan
                    val day = if (p.start.toLocalDate() == LocalDateTime.now().toLocalDate()) "hoy"
                    else p.start.dayOfWeek.getDisplayName(TextStyle.FULL, L.locale())
                    Text("${p.home.name} → ${p.dest.name}", style = MaterialTheme.typography.titleLarge)
                    Text("Tienes que estar $day a las ${p.start.format(hhmm)} (llegada con ${data.commute.marginMinutes} min de margen: ${p.arrive.format(hhmm)})")
                    ModeChips(data, p.dest, ::setMode)
                    Spacer(Modifier.height(8.dp))
                    Text("🚪 Sal de casa a las ${p.leave.format(hhmm)}", style = MaterialTheme.typography.titleMedium)
                    Text("⏰ Pon la alarma a las ${p.wake.format(hhmm)} (${p.prep} min para prepararte)", style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Preparación solo ese día:")
                        TextButton(onClick = { PrepOverride.set(context, p.start.toLocalDate(), (p.prep - 5).coerceAtLeast(0)); reload++ }) { Text("−5") }
                        Text("${p.prep} min")
                        TextButton(onClick = { PrepOverride.set(context, p.start.toLocalDate(), p.prep + 5); reload++ }) { Text("+5") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Preparación habitual:")
                        TextButton(onClick = { update(data.copy(commute = data.commute.copy(prepMinutes = (data.commute.prepMinutes - 5).coerceAtLeast(0)))) }) { Text("−5") }
                        Text("${data.commute.prepMinutes} min")
                        TextButton(onClick = { update(data.copy(commute = data.commute.copy(prepMinutes = data.commute.prepMinutes + 5))) }) { Text("+5") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Margen de llegada:")
                        TextButton(onClick = { update(data.copy(commute = data.commute.copy(marginMinutes = (data.commute.marginMinutes - 5).coerceAtLeast(0)))) }) { Text("−5") }
                        Text("${data.commute.marginMinutes} min")
                        TextButton(onClick = { update(data.copy(commute = data.commute.copy(marginMinutes = data.commute.marginMinutes + 5))) }) { Text("+5") }
                    }
                    Spacer(Modifier.height(12.dp))
                    when (p.mode) {
                        TravelMode.CAR -> {
                            Text("🚗 En coche", style = MaterialTheme.typography.titleMedium)
                            Text("${p.distanceKm.roundToInt()} km · ${p.minutes} min sin tráfico (+10 min de colchón por tráfico)")
                            if (p.roads.isNotEmpty()) Text("Carreteras: ${p.roads.joinToString(", ")}")
                            Text("No hay datos de tráfico en directo: el colchón es fijo. Las incidencias de la DGT salen abajo.", style = MaterialTheme.typography.bodySmall)
                        }
                        TravelMode.TRANSIT -> {
                            Text("🚇 Transporte público", style = MaterialTheme.typography.titleMedium)
                            if (p.needsChoice) Text("🔀 Hay rutas parecidas. Elige una; si no, uso la más rápida.", style = MaterialTheme.typography.bodyMedium)
                            p.options.forEach { o ->
                                val sel = o.signature == p.chosen?.signature
                                FilterChip(
                                    selected = sel,
                                    onClick = { update(data.copy(commute = data.commute.copy(choices = data.commute.choices + (p.dest.id to o.signature)))) },
                                    label = { Text("${o.trip.start.format(hhmm)}–${o.trip.end.format(hhmm)} · ${o.minutes} min · ${o.lines}") }
                                )
                            }
                            p.chosen?.trip?.legs?.forEach { l ->
                                Text(if (l.isWalk) "🚶 ${l.from} → ${l.to} (${l.minutes} min)"
                                else "${l.type().emoji} ${l.line.ifBlank { l.type().label }} ${l.from} → ${l.to} · ${l.start.format(hhmm)}–${l.end.format(hhmm)}",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        else -> {}
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Tiempo en el destino", style = MaterialTheme.typography.titleMedium)
                    i.arrivalWeather?.let {
                        Text("${weatherEmoji(it.weatherCode, false)} ${it.temperature.roundToInt()}° (sensación ${it.feelsLike.roundToInt()}°), lluvia ${it.rainProbability}%")
                    } ?: Text("Sin datos del tiempo para la hora de llegada")
                    i.rain.forEach { Text(it.describeTrip(), style = MaterialTheme.typography.bodySmall) }
                    Spacer(Modifier.height(12.dp))
                    Text("Incidencias", style = MaterialTheme.typography.titleMedium)
                    if (i.incidents.isEmpty()) Text("Sin incidencias en el trayecto.")
                    i.incidents.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    if (p.mode == TravelMode.CAR) {
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = {
                            val uri = Uri.parse("google.navigation:q=${p.dest.lat},${p.dest.lon}&mode=d")
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                        }) { Text("Abrir navegación") }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = { reload++ }) { Text("Actualizar") }
    }
}

@Composable
private fun ModeChips(data: AppData, dest: Place, set: (Place, TravelMode) -> Unit) {
    val cur = data.commute.modes[dest.id]
    Row {
        TravelMode.values().forEach { m ->
            FilterChip(selected = cur == m.name, onClick = { set(dest, m) }, label = { Text("${m.emoji} ${m.label}") })
            Spacer(Modifier.width(6.dp))
        }
    }
}
