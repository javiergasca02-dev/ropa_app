package com.example.ropatiempo

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
    val trip: PlannedTrip,
    val eta: AutoRouteResult?,
    val etaError: String?,
    val incidents: List<String>,
    val rain: List<TripCheck>,
    val arrivalWeather: HourForecast?
)

// Próximo destino: hora estimada de llegada en coche, incidencias y lluvia del trayecto
@Composable
fun TripScreen(data: AppData, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var info by remember { mutableStateOf<TripInfo?>(null) }
    var loading by remember { mutableStateOf(true) }
    var reload by remember { mutableStateOf(0) }

    LaunchedEffect(data, reload) {
        loading = true
        val now = LocalDateTime.now()
        val trip = plannedTrips(data, now, now.plusHours(48)).firstOrNull()
        info = if (trip == null) null else {
            var err: String? = null
            val eta = runCatching { osrmRoute(trip.from.lat, trip.from.lon, trip.to.lat, trip.to.lon) }
                .onFailure { err = it.message }.getOrNull()
            val incidents = runCatching {
                incidentLines(data, now, trip.time.plusHours(1))
            }.getOrDefault(emptyList())
            val rain = runCatching { tripChecks(data, trip.time.minusMinutes(1), trip.time.plusMinutes(1)) }
                .getOrDefault(emptyList())
            val w = runCatching { weatherFor(trip.to).next24h }.getOrNull()
                ?.firstOrNull { it.hour == trip.time.plusMinutes((eta?.durationMin ?: 0.0).toLong()).hour &&
                    it.dateTime.toLocalDate() == trip.time.toLocalDate() }
            TripInfo(trip, eta, err, incidents, rain, w)
        }
        loading = false
    }

    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        val i = info
        when {
            loading -> Text("Calculando el próximo trayecto…")
            i == null -> Text("No hay ningún cambio de destino en las próximas 48 horas según tu horario.")
            else -> {
                val t = i.trip
                val day = if (t.time.toLocalDate() == LocalDateTime.now().toLocalDate()) "hoy"
                else t.time.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("es-ES"))
                Text("${t.from.name} → ${t.to.name}", style = MaterialTheme.typography.titleLarge)
                Text("Salida prevista: $day a las ${t.time.format(hhmm)}")
                Spacer(Modifier.height(12.dp))

                Text("🚗 En coche", style = MaterialTheme.typography.titleMedium)
                if (i.eta != null) {
                    val mins = i.eta.durationMin.roundToInt()
                    Text("${i.eta.distanceKm.roundToInt()} km · unos $mins min sin tráfico")
                    Text("Si sales ahora llegas sobre las ${LocalDateTime.now().plusMinutes(mins.toLong()).format(hhmm)}")
                    if (t.time.isAfter(LocalDateTime.now()))
                        Text("Saliendo a las ${t.time.format(hhmm)} llegas sobre las ${t.time.plusMinutes(mins.toLong()).format(hhmm)}")
                    if (i.eta.roads.isNotEmpty()) Text("Carreteras: ${i.eta.roads.joinToString(", ")}")
                    Text(
                        "El tiempo es sin tráfico: añade margen en horas punta.",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else Text("No se pudo calcular el recorrido${i.etaError?.let { ": $it" } ?: ""}")

                Spacer(Modifier.height(12.dp))
                Text("Tiempo en el destino", style = MaterialTheme.typography.titleMedium)
                i.arrivalWeather?.let {
                    Text("${weatherEmoji(it.weatherCode, false)} ${it.temperature.roundToInt()}° (sensación ${it.feelsLike.roundToInt()}°), lluvia ${it.rainProbability}%")
                } ?: Text("Sin datos del tiempo para la hora de llegada")
                i.rain.forEach { Text(it.describeTrip(), style = MaterialTheme.typography.bodySmall) }

                Spacer(Modifier.height(12.dp))
                Text("Incidencias", style = MaterialTheme.typography.titleMedium)
                if (i.incidents.isEmpty()) Text("Sin trayectos con incidencias que comprobar (añade rutas con carreteras o líneas).")
                i.incidents.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }

                Spacer(Modifier.height(16.dp))
                Button(onClick = {
                    val uri = Uri.parse("google.navigation:q=${t.to.lat},${t.to.lon}&mode=d")
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                }) { Text("Abrir navegación") }
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = { reload++ }) { Text("Actualizar") }
    }
}
