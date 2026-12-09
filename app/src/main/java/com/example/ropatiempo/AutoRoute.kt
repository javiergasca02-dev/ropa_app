package com.example.ropatiempo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.roundToInt

// Resultado de calcular un recorrido por carretera
class AutoRouteResult(
    val roads: List<String>,                       // carreteras con nombre (M-30, A-4…) en orden
    val path: List<Pair<Double, Double>>,          // trazado (lat, lon)
    val distanceKm: Double,
    val durationMin: Double                        // tiempo estimado sin tráfico
)

private const val OSRM = "https://router.project-osrm.org/route/v1/driving"
private const val MAX_PATH_POINTS = 400
private const val MIN_ROAD_KM = 0.8

// Decodifica una polilínea de Google con la precisión indicada (OSRM usa 5 o 6 decimales)
fun decodePolyline(s: String, precision: Int = 6): List<Pair<Double, Double>> {
    val factor = Math.pow(10.0, precision.toDouble())
    val out = mutableListOf<Pair<Double, Double>>()
    var index = 0; var lat = 0; var lon = 0
    while (index < s.length) {
        var result = 0; var shift = 0; var b: Int
        do { b = s[index++].code - 63; result = result or ((b and 0x1f) shl shift); shift += 5 } while (b >= 0x20)
        lat += if (result and 1 != 0) (result shr 1).inv() else result shr 1
        result = 0; shift = 0
        do { b = s[index++].code - 63; result = result or ((b and 0x1f) shl shift); shift += 5 } while (b >= 0x20)
        lon += if (result and 1 != 0) (result shr 1).inv() else result shr 1
        out += lat / factor to lon / factor
    }
    return out
}

private fun thin(path: List<Pair<Double, Double>>): List<Pair<Double, Double>> {
    if (path.size <= MAX_PATH_POINTS) return path
    val step = path.size.toDouble() / MAX_PATH_POINTS
    val res = (0 until MAX_PATH_POINTS).map { path[(it * step).toInt()] }.toMutableList()
    if (res.last() != path.last()) res += path.last()
    return res
}

private fun normalizeRoad(ref: String) = ref.trim().uppercase().replace(" ", "-").replace("--", "-")

suspend fun osrmRoute(
    fromLat: Double, fromLon: Double, toLat: Double, toLon: Double
): AutoRouteResult = withContext(Dispatchers.IO) {
    val url = "$OSRM/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=polyline6&steps=true"
        .format(java.util.Locale.US, fromLon, fromLat, toLon, toLat)
    val c = URL(url).openConnection() as HttpURLConnection
    val text = try {
        c.connectTimeout = 15000
        c.readTimeout = 20000
        c.setRequestProperty("User-Agent", "RopaTiempo/1.0 (app personal)")
        c.inputStream.bufferedReader().use { it.readText() }
    } finally {
        c.disconnect()
    }
    val json = JSONObject(text)
    val route = json.getJSONArray("routes").getJSONObject(0)
    val steps = route.getJSONArray("legs").getJSONObject(0).getJSONArray("steps")

    // Kilómetros acumulados por carretera, conservando el orden de aparición
    val km = linkedMapOf<String, Double>()
    for (i in 0 until steps.length()) {
        val st = steps.getJSONObject(i)
        val ref = st.optString("ref", "")
        if (ref.isBlank()) continue
        val d = st.optDouble("distance", 0.0) / 1000.0
        ref.split(';').map { normalizeRoad(it) }.filter { it.isNotEmpty() }.forEach {
            km[it] = (km[it] ?: 0.0) + d
        }
    }
    AutoRouteResult(
        roads = km.filter { it.value >= MIN_ROAD_KM }.keys.toList(),
        path = thin(decodePolyline(route.getString("geometry"), 6)),
        distanceKm = route.getDouble("distance") / 1000.0,
        durationMin = route.getDouble("duration") / 60.0
    )
}

@Composable
private fun PlacePicker(label: String, initial: String, onPicked: (PlaceResult?) -> Unit) {
    var query by remember { mutableStateOf(initial) }
    var results by remember { mutableStateOf<List<PlaceResult>>(emptyList()) }
    var picked by remember { mutableStateOf<PlaceResult?>(null) }
    var status by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    Column {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it; picked = null; onPicked(null) },
            label = { Text(label) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row {
            TextButton(onClick = {
                status = "Buscando…"
                scope.launch {
                    results = runCatching { searchPlaces(query) }.getOrDefault(emptyList())
                    status = if (results.isEmpty()) "Sin resultados" else ""
                }
            }) { Text("Buscar") }
        }
        if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall)
        picked?.let { Text("✔ ${it.description}", style = MaterialTheme.typography.bodySmall) }
        if (picked == null) {
            results.forEach { r ->
                TextButton(onClick = { picked = r; onPicked(r); results = emptyList() }) {
                    Text(r.description, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoRouteDialog(
    initialOrigin: String,
    initialDest: String,
    onResult: (TransportType, List<String>, List<Pair<Double, Double>>) -> Unit,
    onDismiss: () -> Unit
) {
    var origin by remember { mutableStateOf<PlaceResult?>(null) }
    var dest by remember { mutableStateOf<PlaceResult?>(null) }
    var type by remember { mutableStateOf(TransportType.COCHE) }
    var result by remember { mutableStateOf<AutoRouteResult?>(null) }
    var status by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Calcular recorrido") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlacePicker("Origen (calle, plaza o ciudad)", initialOrigin) { origin = it; result = null }
                PlacePicker("Destino (calle, plaza o ciudad)", initialDest) { dest = it; result = null }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(TransportType.COCHE, TransportType.MOTO).forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t },
                            label = { Text("${t.emoji} ${t.label}") })
                    }
                }
                Button(
                    enabled = origin != null && dest != null,
                    onClick = {
                        status = "Calculando…"
                        scope.launch {
                            val o = origin!!.place; val d = dest!!.place
                            runCatching { osrmRoute(o.lat, o.lon, d.lat, d.lon) }
                                .onSuccess { result = it; status = "" }
                                .onFailure { status = "Error: ${it.message}" }
                        }
                    }
                ) { Text("Calcular") }
                if (status.isNotEmpty()) Text(status)
                result?.let {
                    Text(
                        "${it.distanceKm.roundToInt()} km · unos ${it.durationMin.roundToInt()} min sin tráfico\n" +
                            "Carreteras: ${it.roads.joinToString(", ").ifBlank { "(sin nombre)" }}"
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = result != null,
                onClick = { result?.let { onResult(type, it.roads, it.path) } }
            ) { Text("Usar este recorrido") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

// Prueba del servicio de rutas (Puerta del Sol → Getafe)
@Composable
fun RouteApiCheck() {
    var out by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    Column {
        Button(onClick = {
            out = "Calculando…"
            scope.launch {
                out = try {
                    val r = osrmRoute(40.4169, -3.7035, 40.3083, -3.7329)
                    "OK: ${r.distanceKm.roundToInt()} km, ${r.durationMin.roundToInt()} min, " +
                        "${r.path.size} puntos, carreteras: ${r.roads.joinToString(", ")}"
                } catch (e: Exception) {
                    "Error: ${e.message}"
                }
            }
        }) { Text("Probar cálculo de rutas") }
        Text(out, style = MaterialTheme.typography.bodySmall)
    }
}
