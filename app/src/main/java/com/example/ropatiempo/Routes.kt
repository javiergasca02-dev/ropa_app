package com.example.ropatiempo

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.example.ropatiempo.LText as Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.UUID
import java.time.LocalDateTime

fun TransportType.lineHint(): String = when (this) {
    TransportType.COCHE, TransportType.MOTO -> "Carreteras (p. ej. M-30, A-4)"
    else -> "Línea (opcional, p. ej. C-4, 12, 441)"
}

fun Route.summary(places: List<Place>): String {
    val a = places.firstOrNull { it.id == fromPlaceId }?.name ?: "?"
    val b = places.firstOrNull { it.id == toPlaceId }?.name ?: "?"
    val legsText = legs.joinToString(" → ") { it.displayName() }
    val withPath = if (legs.any { it.path.size >= 2 }) " · con trazado" else ""
    return "$a → $b: $legsText$withPath"
}

// La ruta que toca para ir de un lugar a otro (la primera que coincida)
fun routeFor(data: AppData, fromPlaceId: String, toPlaceId: String): Route? =
    data.routes.firstOrNull { it.fromPlaceId == fromPlaceId && it.toPlaceId == toPlaceId }

@Composable
fun RoutesScreen(data: AppData, onChange: (AppData) -> Unit, modifier: Modifier = Modifier) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Route?>(null) }

    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(
            "Una ruta es un trayecto concreto: de dónde a dónde, y por qué carreteras o líneas vas. " +
                    "Cuando te toque ir de un destino a otro, la app usará la ruta con ese origen y destino."
        )
        Spacer(Modifier.height(16.dp))

        Text("Mis rutas", style = MaterialTheme.typography.titleLarge)
        if (data.routes.isEmpty()) Text("Todavía no has creado ninguna.")
        data.routes.forEach { r ->
            val repeated = data.routes.count { it.fromPlaceId == r.fromPlaceId && it.toPlaceId == r.toPlaceId } > 1
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(r.name, style = MaterialTheme.typography.titleMedium)
                Text(r.summary(data.places), style = MaterialTheme.typography.bodySmall)
                if (repeated) {
                    Text(
                        "Hay más de una ruta con el mismo origen y destino: se usará la primera de la lista.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Row {
                    TextButton(onClick = { editing = r }) { Text("Editar") }
                    TextButton(onClick = {
                        onChange(data.copy(routes = data.routes.filter { it.id != r.id }))
                    }) { Text("Borrar") }
                }
            }
        }
        Button(onClick = { adding = true }, enabled = data.places.size >= 2) { Text("Añadir ruta") }
        if (data.places.size < 2) Text("Necesitas al menos dos destinos guardados.")
    }

    if (adding) {
        RouteDialog(
            initial = null,
            places = data.places,
            favorites = data.favorites,
            onSave = { new ->
                onChange(data.copy(routes = data.routes + new))
                adding = false
            },
            onDismiss = { adding = false }
        )
    }
    editing?.let { old ->
        RouteDialog(
            initial = old,
            places = data.places,
            favorites = data.favorites,
            onSave = { list ->
                onChange(data.copy(routes = data.routes.map { r -> if (r.id == old.id) list.first() else r }))
                editing = null
            },
            onDismiss = { editing = null }
        )
    }
}

// Estado editable de una ruta dentro del diálogo
private class RouteForm(name: String, from: String, to: String, legs: List<Transport>) {
    var name by mutableStateOf(name)
    var from by mutableStateOf(from)
    var to by mutableStateOf(to)
    val legs = mutableStateListOf<Transport>().also { it.addAll(legs) }
}

// Tramos al revés; en carreteras y líneas también se invierte el orden de la lista
private fun reversedLegs(legs: List<Transport>): List<Transport> = legs.reversed().map { t ->
    val line = t.line.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        .reversed().joinToString(", ")
    t.copy(id = UUID.randomUUID().toString(), line = line, path = t.path.reversed())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RouteFormFields(form: RouteForm, places: List<Place>, favorites: List<Transport>) {
    var showAuto by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = form.name,
            onValueChange = { form.name = it },
            label = { Text("Nombre (opcional)") },
            singleLine = true
        )
        Text("Origen")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            places.forEach { p ->
                FilterChip(selected = p.id == form.from, onClick = { form.from = p.id }, label = { Text(p.name) })
            }
        }
        Text("Destino")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            places.forEach { p ->
                FilterChip(selected = p.id == form.to, onClick = { form.to = p.id }, label = { Text(p.name) })
            }
        }
        if (form.from == form.to) {
            Text("Origen y destino deben ser distintos", color = MaterialTheme.colorScheme.error)
        }

        Text("Tramos, en orden", style = MaterialTheme.typography.titleSmall)
        form.legs.forEachIndexed { i, leg ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Tramo ${i + 1}")
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TransportType.values().forEach { t ->
                        FilterChip(
                            selected = t == leg.type,
                            onClick = {
                                form.legs[i] = leg.copy(
                                    type = t,
                                    line = if (t.hasLine) leg.line else "",
                                    path = if (t == TransportType.COCHE || t == TransportType.MOTO) leg.path else emptyList()
                                )
                            },
                            label = { Text("${t.emoji} ${t.label}") }
                        )
                    }
                }
                if (leg.type.hasLine) {
                    OutlinedTextField(
                        value = leg.line,
                        onValueChange = { form.legs[i] = leg.copy(line = it) },
                        label = { Text(leg.type.lineHint()) },
                        singleLine = true
                    )
                }
                TextButton(onClick = { form.legs.removeAt(i) }) { Text("Quitar tramo ${i + 1}") }
            }
        }
        Button(onClick = {
            form.legs.add(Transport(UUID.randomUUID().toString(), TransportType.COCHE, ""))
        }) { Text("+ Añadir tramo a mano") }
        if (favorites.isNotEmpty()) {
            Text("Añadir un tramo de tus favoritos", style = MaterialTheme.typography.titleSmall)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                favorites.forEach { f ->
                    val byAddress = f.type == TransportType.COCHE || f.type == TransportType.MOTO
                    FilterChip(
                        selected = false,
                        onClick = {
                            if (byAddress) showAuto = true
                            else form.legs.add(f.copy(id = UUID.randomUUID().toString()))
                        },
                        label = {
                            Text(if (byAddress) "${f.displayName()} · calcular ruta" else f.displayName())
                        }
                    )
                }
            }
        }
        Button(onClick = { showAuto = true }) { Text("+ Calcular recorrido en coche/moto") }
        if (showAuto) {
            AutoRouteDialog(
                initialOrigin = places.firstOrNull { it.id == form.from }?.name ?: "",
                initialDest = places.firstOrNull { it.id == form.to }?.name ?: "",
                onResult = { type, roads, path ->
                    form.legs.add(Transport(UUID.randomUUID().toString(), type, roads.joinToString(", "), path))
                    showAuto = false
                },
                onDismiss = { showAuto = false }
            )
        }
    }
}

@Composable
fun RouteDialog(
    initial: Route?,
    places: List<Place>,
    favorites: List<Transport>,
    onSave: (List<Route>) -> Unit,
    onDismiss: () -> Unit,
    initialFrom: String? = null,
    initialTo: String? = null
) {
    val isNew = initial == null
    val first = remember {
        RouteForm(
            initial?.name ?: "",
            initial?.fromPlaceId ?: initialFrom ?: places.first().id,
            initial?.toPlaceId ?: initialTo ?: places.last().id,
            initial?.legs ?: emptyList()
        )
    }
    val back = remember { RouteForm("", first.to, first.from, emptyList()) }
    var withReturn by remember { mutableStateOf(false) }

    fun fillBack() {
        back.name = ""
        back.from = first.to
        back.to = first.from
        back.legs.clear()
        back.legs.addAll(reversedLegs(first.legs))
    }
    fun placeName(id: String) = places.firstOrNull { it.id == id }?.name ?: "?"
    fun valid(f: RouteForm) = f.legs.isNotEmpty() && f.from != f.to
    fun toRoute(f: RouteForm, id: String?) = Route(
        id ?: UUID.randomUUID().toString(),
        f.name.trim().ifBlank { "${placeName(f.from)} → ${placeName(f.to)}" },
        f.from,
        f.to,
        f.legs.map { it.copy(line = it.line.trim()) }
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Nueva ruta" else "Editar ruta") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isNew && withReturn) Text("Ida", style = MaterialTheme.typography.titleMedium)
                RouteFormFields(first, places, favorites)

                if (isNew) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = withReturn,
                            onCheckedChange = {
                                withReturn = it
                                if (it) fillBack()
                            }
                        )
                        Text("Añadir también la vuelta")
                    }
                    if (withReturn) {
                        Text("Vuelta", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Se ha rellenado con la ida al revés. Puedes cambiarla antes de guardar.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        TextButton(onClick = { fillBack() }) { Text("Volver a rellenar con la ida invertida") }
                        RouteFormFields(back, places, favorites)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid(first) && (!(isNew && withReturn) || valid(back)),
                onClick = {
                    val list = mutableListOf(toRoute(first, initial?.id))
                    if (isNew && withReturn) list += toRoute(back, null)
                    onSave(list)
                }
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

// Un cambio de destino (ida o vuelta) y la ruta que le toca, si la has definido
data class PlannedTrip(val from: Place, val to: Place, val time: LocalDateTime, val route: Route?)

// Cambios de destino entre from (incluido) y to (excluido), según tu horario y cambios temporales
fun plannedTrips(data: AppData, from: LocalDateTime, to: LocalDateTime): List<PlannedTrip> {
    val result = mutableListOf<PlannedTrip>()
    var t = from.withMinute(0).withSecond(0).withNano(0)
    val before = t.minusHours(1)
    var prev = placeAt(data, before.toLocalDate(), before.hour)
    while (t.isBefore(to)) {
        val cur = placeAt(data, t.toLocalDate(), t.hour)
        if (cur.id != prev.id && !t.isBefore(from)) {
            result += PlannedTrip(prev, cur, t, routeFor(data, prev.id, cur.id))
        }
        prev = cur
        t = t.plusHours(1)
    }
    return result
}

// Para trayectos sin ruta: el transporte preferido (y de respaldo) que tuviera el tramo del horario
fun legacyTransport(data: AppData, trip: PlannedTrip): Pair<Transport, Transport?>? {
    val date = trip.time.toLocalDate()
    val block = data.blocks.firstOrNull {
        (it.placeId == trip.from.id || it.placeId == trip.to.id) && date.dayOfWeek in it.days
    } ?: return null
    val main = data.transports.firstOrNull { it.id == block.preferredId } ?: return null
    return main to data.transports.firstOrNull { it.id == block.backupId }
}

@Composable
fun MissingRoutesNotice(data: AppData, start: LocalDateTime = hourStart()) {
    val missing = plannedTrips(data, start, start.plusHours(24))
        .filter { it.route == null && legacyTransport(data, it) == null }
    if (missing.isEmpty()) return
    Column {
        Text("Trayectos sin ruta", style = MaterialTheme.typography.titleMedium)
        missing.forEach {
            Text(
                "• ${it.from.name} → ${it.to.name} (${it.time.hour}:00): no hay ruta definida",
                style = MaterialTheme.typography.bodySmall
            )
        }
        Text(
            "Añádela en Configuración > Mis rutas para comprobar lluvia e incidencias.",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(12.dp))
    }
}