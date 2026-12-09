package com.example.ropatiempo

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.updateAll
import java.time.LocalDateTime
import java.util.UUID
import kotlinx.coroutines.launch

// Icono de una prenda: silueta de la categoría teñida con el color de la prenda
@Composable
fun GarmentIcon(g: Garment, size: Dp = 40.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(8.dp)).background(Color(0x33808080)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painterResource(g.category.iconRes), g.name,
            Modifier.size(size * 0.85f),
            colorFilter = ColorFilter.tint(Color(g.color))
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun WardrobeScreen(data: AppData, update: (AppData) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<Garment?>(null) }
    var adding by remember { mutableStateOf(false) }
    var worn by remember { mutableStateOf(WearState(context).wearing) }
    var weather by remember { mutableStateOf<List<HourForecast>?>(null) }

    LaunchedEffect(data.places) {
        val now = LocalDateTime.now()
        val place = placeAt(data, now.toLocalDate(), now.hour)
        weather = runCatching { weatherFor(place).next24h }.getOrNull()
            ?.filter { !it.dateTime.isBefore(now.withMinute(0)) && it.dateTime.isBefore(now.plusHours(12)) }
    }

    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(
            "Añade lo que tienes y cuánto abriga (1 = muy ligera, 10 = muy abrigada). " +
                "Marca lo que llevas puesto y te diré qué abrigo ponerte.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(12.dp))

        // ---- Hoy llevo ----
        val base = data.wardrobe.filter { !it.category.outer }
        Text("Hoy llevo puesto", style = MaterialTheme.typography.titleMedium)
        if (base.isEmpty()) Text("Aún no has añadido prendas.", style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            base.forEach { g ->
                val on = g.id in worn
                Row(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .border(2.dp, if (on) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(10.dp))
                        .clickable {
                            worn = WearState(context).toggle(g.id)
                            scope.launch { WearWidget().updateAll(context) }
                        }
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GarmentIcon(g, 32.dp)
                    Spacer(Modifier.size(6.dp))
                    Text(g.name, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // ---- Recomendación ----
        Spacer(Modifier.height(16.dp))
        Text("Abrigos recomendados ahora", style = MaterialTheme.typography.titleMedium)
        val w = weather
        if (w.isNullOrEmpty()) {
            Text("Cargando el tiempo…", style = MaterialTheme.typography.bodySmall)
        } else {
            val minF = w.minOf { it.feelsLike }
            val maxF = w.maxOf { it.feelsLike }
            val rain = w.maxOf { it.rainProbability }
            Text(
                "Próximas 12 h: sensación ${minF.toInt()}° a ${maxF.toInt()}° · lluvia $rain%",
                style = MaterialTheme.typography.bodySmall
            )
            val adv = wearAdvice(data.wardrobe, worn, minF, maxF, rain >= data.clothing.rainAbove)
            if (adv.noCoatNeeded) Text("Con lo que llevas puesto no necesitas abrigo.")
            adv.coats.forEach { c ->
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    GarmentIcon(c.garment, 36.dp)
                    Spacer(Modifier.size(8.dp))
                    Text("${c.garment.name}  ${c.fit.text()}" + if (c.garment.waterproof) "  ☔" else "")
                }
            }
            if (adv.coats.isEmpty()) Text("Añade abrigos a tu armario para recibir recomendaciones.", style = MaterialTheme.typography.bodySmall)
            if (adv.umbrella) Text("☂️ Lleva paraguas o chubasquero.")
            adv.rainShoes.forEach { Text("👟 Calzado para lluvia: ${it.name}") }
        }

        // ---- Armario ----
        Spacer(Modifier.height(16.dp))
        HorizontalDivider()
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Mi armario", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Button(onClick = { adding = true }) { Text("+ Añadir prenda") }
        }
        GarmentCategory.values().forEach { cat ->
            val items = data.wardrobe.filter { it.category == cat }.sortedByDescending { it.warmth }
            if (items.isEmpty()) return@forEach
            Spacer(Modifier.height(8.dp))
            Text(cat.label + if (cat.outer) " (de más a menos abrigada)" else "", style = MaterialTheme.typography.titleSmall)
            items.forEach { g ->
                Row(
                    Modifier.fillMaxWidth().clickable { editing = g }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GarmentIcon(g, 36.dp)
                    Spacer(Modifier.size(8.dp))
                    Column {
                        Text(g.name)
                        Text(
                            "Abrigo ${g.warmth}/10" + if (g.waterproof) " · impermeable" else "",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        // ---- Widget ----
        Spacer(Modifier.height(16.dp))
        HorizontalDivider()
        Spacer(Modifier.height(8.dp))
        Text("Widget", style = MaterialTheme.typography.titleMedium)
        Text(
            "Muestra lo que llevas puesto y los abrigos recomendados en la pantalla de inicio.",
            style = MaterialTheme.typography.bodySmall
        )
        Button(onClick = {
            val mgr = context.getSystemService(AppWidgetManager::class.java)
            if (Build.VERSION.SDK_INT >= 26 && mgr.isRequestPinAppWidgetSupported) {
                mgr.requestPinAppWidget(ComponentName(context, WearWidgetReceiver::class.java), null, null)
            }
        }) { Text("Añadir widget a la pantalla de inicio") }
        Text(
            "Si no aparece el cuadro, mantén pulsada la pantalla de inicio > Widgets > RopaTiempo.",
            style = MaterialTheme.typography.bodySmall
        )
    }

    if (adding || editing != null) {
        GarmentDialog(
            initial = editing,
            onSave = { g ->
                val list = if (editing != null) data.wardrobe.map { if (it.id == g.id) g else it }
                else data.wardrobe + g
                update(data.copy(wardrobe = list))
                scope.launch { WearWidget().updateAll(context) }
                adding = false; editing = null
            },
            onDelete = editing?.let { e ->
                {
                    update(data.copy(wardrobe = data.wardrobe.filter { it.id != e.id }))
                    WearState(context).wearing = WearState(context).wearing - e.id
                    worn = WearState(context).wearing
                    scope.launch { WearWidget().updateAll(context) }
                    editing = null
                }
            },
            onDismiss = { adding = false; editing = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun GarmentDialog(
    initial: Garment?,
    onSave: (Garment) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var cat by remember { mutableStateOf(initial?.category ?: GarmentCategory.JERSEY) }
    var color by remember { mutableStateOf(initial?.color ?: GARMENT_COLORS[4].second) }
    var warmth by remember { mutableStateOf(initial?.warmth ?: cat.defaultWarmth) }
    var waterproof by remember { mutableStateOf(initial?.waterproof ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Añadir prenda" else "Editar prenda") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Nombre (p. ej. Forro verde fino)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Text("Tipo", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GarmentCategory.values().forEach { c ->
                        FilterChip(
                            selected = cat == c,
                            onClick = { if (initial == null && warmth == cat.defaultWarmth) warmth = c.defaultWarmth; cat = c },
                            label = { Text(c.label) }
                        )
                    }
                }
                Text("Color", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GARMENT_COLORS.forEach { (n, c) ->
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(Color(c))
                                .border(if (c == color) 3.dp else 1.dp,
                                    if (c == color) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                                .clickable { color = c }
                        )
                    }
                }
                Text("Color elegido: ${colorName(color)}", style = MaterialTheme.typography.bodySmall)
                if (cat != GarmentCategory.PARAGUAS) {
                    Text("Cuánto abriga: $warmth / 10", style = MaterialTheme.typography.labelLarge)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { warmth = (warmth - 1).coerceAtLeast(1) }) { Text("−") }
                        Text("$warmth")
                        TextButton(onClick = { warmth = (warmth + 1).coerceAtMost(10) }) { Text("+") }
                    }
                }
                if (cat == GarmentCategory.ABRIGO || cat == GarmentCategory.CALZADO || cat == GarmentCategory.PARAGUAS) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = waterproof, onCheckedChange = { waterproof = it })
                        Text("Impermeable / para la lluvia")
                    }
                }
                onDelete?.let { TextButton(onClick = it) { Text("🗑 Eliminar prenda") } }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(Garment(initial?.id ?: UUID.randomUUID().toString(), name.trim(), cat, color, warmth,
                        waterproof || cat == GarmentCategory.PARAGUAS))
                }
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
