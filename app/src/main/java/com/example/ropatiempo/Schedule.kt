package com.example.ropatiempo

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

val WEEKDAYS = setOf(
    DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
    DayOfWeek.THURSDAY, DayOfWeek.FRIDAY
)
val WEEKEND = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

val DAY_LETTERS = mapOf(
    DayOfWeek.MONDAY to "L", DayOfWeek.TUESDAY to "M", DayOfWeek.WEDNESDAY to "X",
    DayOfWeek.THURSDAY to "J", DayOfWeek.FRIDAY to "V",
    DayOfWeek.SATURDAY to "S", DayOfWeek.SUNDAY to "D"
)

// Texto corto para los días: "L-V", "S-D", "L X V"...
fun daysLabel(days: Set<DayOfWeek>): String = when (days) {
    DayOfWeek.values().toSet() -> "Todos los días"
    WEEKDAYS -> "L-V"
    WEEKEND -> "S-D"
    else -> DayOfWeek.values().filter { it in days }
        .joinToString(" ") { DAY_LETTERS.getValue(it) }
}

fun timeLabel(hour: Int, minute: Int = 0) = "$hour:${minute.toString().padStart(2, '0')}"

@Composable
fun ScheduleScreen(data: AppData, onChange: (AppData) -> Unit, modifier: Modifier = Modifier) {
    var addingBlock by remember { mutableStateOf(false) }
    var editingBlock by remember { mutableStateOf<ScheduleBlock?>(null) }
    var addingTemp by remember { mutableStateOf(false) }
    var editingTemp by remember { mutableStateOf<TemporaryChange?>(null) }

    fun placeName(id: String) = data.places.firstOrNull { it.id == id }?.name ?: "?"
    val nowPlace = placeAt(data, LocalDate.now(), LocalTime.now().hour).name

    LazyColumn(modifier.padding(horizontal = 16.dp)) {
        item {
            Column {
                Text("Ahora mismo, según tu horario, estás en: $nowPlace")
                Spacer(Modifier.height(20.dp))
                Text("Mi horario habitual", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text("Fuera de estos tramos estás en ${placeName(data.defaultPlaceId)} (tu casa o residencia habitual).")
                Spacer(Modifier.height(8.dp))
            }
        }
        items(data.blocks) { b ->
            SectionCard {
                Text(
                    "${daysLabel(b.days)}  ·  ${fmtTime(b.fromHour * 60 + b.fromMinute)} – ${fmtTime(b.toHour * 60)}",
                    style = MaterialTheme.typography.titleMedium
                )
                Text("${placeName(b.placeId)}  ·  ${(b.occasion ?: defaultOccasion(b.kind)).let { "${it.emoji} ${it.label}" }}")
                Row {
                    TextButton(onClick = { editingBlock = b }) { Text("Editar") }
                    TextButton(onClick = {
                        onChange(data.copy(blocks = data.blocks.filter { it.id != b.id }))
                    }) { Text("Borrar") }
                }
            }
        }
        item {
            Column {
                Button(onClick = { addingBlock = true }, modifier = Modifier.fillMaxWidth()) { Text("+ " + tr("Añadir tramo", "Add period", "Zeitraum hinzufügen")) }
                Spacer(Modifier.height(28.dp))
                Text("Viajes puntuales", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text("Para cuando pasas unos días en otro sitio. Al acabar las fechas, vuelves solo a tu horario habitual.")
                Spacer(Modifier.height(8.dp))
            }
        }
        items(data.temporaryChanges) { t ->
            SectionCard {
                Text(
                    formatRange(t.startDate, t.endDate),
                    style = MaterialTheme.typography.titleMedium
                )
                Text("${placeName(t.placeId)}  ·  ${hoursLabel(t.fromHour, t.toHour)}")
                Row {
                    TextButton(onClick = { editingTemp = t }) { Text("Editar") }
                    TextButton(onClick = {
                        onChange(data.copy(temporaryChanges = data.temporaryChanges.filter { it.id != t.id }))
                    }) { Text("Borrar") }
                }
            }
        }
        item {
            Button(onClick = { addingTemp = true }, modifier = Modifier.fillMaxWidth()) { Text("+ " + tr("Añadir viaje puntual", "Add one-off trip", "Einmalige Reise hinzufügen")) }
        }
    }

    // Ventanas de edición
    if (addingBlock) {
        BlockDialog(
            initial = null,
            places = data.places,
            onSave = {
                onChange(data.copy(blocks = data.blocks + it))
                addingBlock = false
            },
            onDismiss = { addingBlock = false }
        )
    }
    editingBlock?.let { old ->
        BlockDialog(
            initial = old,
            places = data.places,
            onSave = { new ->
                onChange(data.copy(blocks = data.blocks.map { b -> if (b.id == old.id) new else b }))
                editingBlock = null
            },
            onDismiss = { editingBlock = null }
        )
    }
    if (addingTemp) {
        TemporaryDialog(
            initial = null,
            places = data.places,
            onSave = {
                onChange(data.copy(temporaryChanges = data.temporaryChanges + it))
                addingTemp = false
            },
            onDismiss = { addingTemp = false }
        )
    }
    editingTemp?.let { old ->
        TemporaryDialog(
            initial = old,
            places = data.places,
            onSave = { new ->
                onChange(data.copy(temporaryChanges = data.temporaryChanges.map { t -> if (t.id == old.id) new else t }))
                editingTemp = null
            },
            onDismiss = { editingTemp = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaysSelector(selected: Set<DayOfWeek>, onChange: (Set<DayOfWeek>) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        DayOfWeek.values().forEach { d ->
            FilterChip(
                selected = d in selected,
                onClick = { onChange(if (d in selected) selected - d else selected + d) },
                label = { Text(DAY_LETTERS.getValue(d)) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockDialog(
    initial: ScheduleBlock?,
    places: List<Place>,
    onSave: (ScheduleBlock) -> Unit,
    onDismiss: () -> Unit
) {
    var days by remember { mutableStateOf(initial?.days ?: WEEKDAYS) }
    var fromMin by remember { mutableStateOf((initial?.fromHour ?: 7) * 60 + (initial?.fromMinute ?: 0)) }
    var to by remember { mutableStateOf(initial?.toHour ?: 16) }
    val from = fromMin / 60
    var placeId by remember { mutableStateOf(initial?.placeId ?: places.first().id) }
    var occasion by remember { mutableStateOf(initial?.let { it.occasion ?: defaultOccasion(it.kind) } ?: Occasion.PASEO) }
    val valid = days.isNotEmpty() && fromMin < to * 60

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nuevo tramo" else "Editar tramo") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Días")
                DaysSelector(days) { days = it }
                TimeField(tr("Tienes que estar a las", "You have to be there at", "Du musst da sein um"), fromMin, { fromMin = it }, range = 0..(23 * 60 + 30))
                TimeField(tr("Te vas a las", "You leave at", "Du gehst um"), to * 60, { to = it / 60 }, range = 60..24 * 60, hourOnly = true)
                Text("Lugar")
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    places.forEach { p ->
                        FilterChip(
                            selected = p.id == placeId,
                            onClick = { placeId = p.id },
                            label = { Text(p.name) }
                        )
                    }
                }
                Text(tr("Qué vas a hacer (decide la ropa)", "What you will be doing (decides the clothes)", "Was du machst (bestimmt die Kleidung)"))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Occasion.values().filter { it != Occasion.NAVIDAD && it != Occasion.CASA }.forEach { k ->
                        FilterChip(
                            selected = k == occasion,
                            onClick = { occasion = k },
                            label = { Text("${k.emoji} ${k.label}") }
                        )
                    }
                }
                if (!valid) {
                    Text(
                        "Elige al menos un día y que la salida sea posterior a la llegada.",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                onSave(
                    ScheduleBlock(
                        initial?.id ?: UUID.randomUUID().toString(),
                        days, fromMin / 60, to, placeId, null, null,
                        initial?.outRouteId, initial?.backRouteId, occasion.kind, fromMin % 60, occasion
                    )
                )
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
