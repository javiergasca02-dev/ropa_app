package com.example.ropatiempo

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import com.example.ropatiempo.LText as Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

private val dateFormat get() = DateTimeFormatter.ofPattern("d MMM yyyy", L.locale())

fun formatRange(start: LocalDate, end: LocalDate): String =
    if (start == end) start.format(dateFormat)
    else "${start.format(dateFormat)} – ${end.format(dateFormat)}"

fun hoursLabel(from: Int, to: Int): String =
    if (from == 0 && to == 24) "todo el día" else "$from:00 – $to:00"

private fun millisToDate(ms: Long): LocalDate =
    Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()

private fun dateToMillis(d: LocalDate): Long =
    d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemporaryDialog(
    initial: TemporaryChange?,
    places: List<Place>,
    onSave: (TemporaryChange) -> Unit,
    onDismiss: () -> Unit
) {
    var start by remember { mutableStateOf(initial?.startDate ?: LocalDate.now()) }
    var end by remember { mutableStateOf(initial?.endDate ?: LocalDate.now().plusDays(6)) }
    var from by remember { mutableStateOf(initial?.fromHour ?: 0) }
    var to by remember { mutableStateOf(initial?.toHour ?: 24) }
    var placeId by remember { mutableStateOf(initial?.placeId ?: places.first().id) }
    var pickingDates by remember { mutableStateOf(false) }
    val valid = from < to && !end.isBefore(start)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nuevo cambio temporal" else "Editar cambio temporal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Fechas")
                Text(formatRange(start, end), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { pickingDates = true }) { Text("Elegir fechas") }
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
                Text("Horas: ${hoursLabel(from, to)}")
                TimeField(tr("Desde las", "From", "Von"), from * 60, { from = it / 60 }, range = 0..23 * 60, hourOnly = true)
                TimeField(tr("Hasta las", "Until", "Bis"), to * 60, { to = it / 60 }, range = 60..24 * 60, hourOnly = true)
                if (!valid) {
                    Text(
                        "«Hasta» debe ser posterior a «Desde», y la fecha final no puede ser anterior a la inicial.",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                onSave(
                    TemporaryChange(
                        initial?.id ?: UUID.randomUUID().toString(),
                        start, end, placeId, from, to
                    )
                )
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )

    if (pickingDates) {
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = dateToMillis(start),
            initialSelectedEndDateMillis = dateToMillis(end)
        )
        DatePickerDialog(
            onDismissRequest = { pickingDates = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedStartDateMillis != null,
                    onClick = {
                        val s = state.selectedStartDateMillis
                        val e = state.selectedEndDateMillis ?: s
                        if (s != null && e != null) {
                            start = millisToDate(s)
                            end = millisToDate(e)
                        }
                        pickingDates = false
                    }
                ) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { pickingDates = false }) { Text("Cancelar") } }
        ) {
            DateRangePicker(state = state, modifier = Modifier.height(500.dp))
        }
    }
}
