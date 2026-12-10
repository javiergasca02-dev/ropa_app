package com.example.ropatiempo

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import java.util.UUID
import kotlinx.coroutines.launch

// Icono de una prenda: silueta del tipo teñida con el color de la prenda
@Composable
fun GarmentIcon(g: Garment, size: Dp = 40.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(8.dp)).background(Color(0x33808080)),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painterResource(g.kind.iconRes), g.title(),
            Modifier.size(size * 0.85f),
            colorFilter = ColorFilter.tint(Color(g.color))
        )
    }
}

// Qué se está añadiendo o editando: tipo + grosor
private class Target(val kind: GarmentKind, val thickness: Thickness?)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WardrobeScreen(data: AppData, update: (AppData) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf<Target?>(null) }
    var editing by remember { mutableStateOf<Garment?>(null) }

    fun refreshWidget() { scope.launch { WearWidget().updateAll(context) } }

    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            "Pulsa ＋ en lo que tienes (fino o grueso). El color es opcional: sirve solo para distinguir prendas " +
                "(si dices «jersey azul» y es el único grueso, lo reconoce). Si no marcas nada, se usan todas sin color. " +
                "Tocando una prenda puedes ponerle nombre o borrarla.",
            style = MaterialTheme.typography.bodyMedium
        )

        Slot.values().forEach { slot ->
            Spacer(Modifier.height(16.dp))
            Text(slot.label, style = MaterialTheme.typography.titleLarge)
            GarmentKind.values().filter { it.slot == slot }.forEach { kind ->
                val rows: List<Thickness?> = kind.thicknesses()
                Spacer(Modifier.height(6.dp))
                Text(kind.label, style = MaterialTheme.typography.titleMedium)
                rows.forEach { th ->
                    val owned = data.wardrobe.filter { it.kind == kind && it.thickness == th }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (th != null) Text(th.label, Modifier.size(width = 56.dp, height = 20.dp), style = MaterialTheme.typography.bodySmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                            owned.forEach { g ->
                                Box(Modifier.clickable { editing = g }) { GarmentIcon(g, 36.dp) }
                            }
                            TextButton(onClick = { adding = Target(kind, th) }) { Text("＋") }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        HorizontalDivider()
        Spacer(Modifier.height(8.dp))
        Text("Widget", style = MaterialTheme.typography.titleMedium)
        Text(
            "Muestra un muñeco que vistes por pasos (pantalón y zapatos, camiseta, capa de arriba y abrigo) " +
                "con la recomendación del día, la lluvia y las incidencias de tus trayectos.",
            style = MaterialTheme.typography.bodySmall
        )
        Button(onClick = {
            val mgr = context.getSystemService(AppWidgetManager::class.java)
            if (mgr.isRequestPinAppWidgetSupported) {
                mgr.requestPinAppWidget(ComponentName(context, WearWidgetReceiver::class.java), null, null)
            }
        }) { Text("Añadir widget a la pantalla de inicio") }
        Text(
            "Si no aparece el cuadro, mantén pulsada la pantalla de inicio > Widgets > ¿Qué me pongo?.",
            style = MaterialTheme.typography.bodySmall
        )
    }

    adding?.let { t ->
        ColorsDialog(
            title = "Añadir ${t.kind.label.lowercase()}" + (t.thickness?.let { " ${it.label}" } ?: ""),
            alreadyOwned = data.wardrobe.filter { it.kind == t.kind && it.thickness == t.thickness }.map { it.color }.toSet(),
            onSave = { colors ->
                val new = colors.map { Garment(UUID.randomUUID().toString(), t.kind, t.thickness, it) }.filter { n ->
                    data.wardrobe.none { it.kind == n.kind && it.thickness == n.thickness && it.color == n.color }
                }
                update(data.copy(wardrobe = data.wardrobe + new))
                refreshWidget()
                adding = null
            },
            onDismiss = { adding = null }
        )
    }

    editing?.let { g ->
        var name by remember(g.id) { mutableStateOf(g.name) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(g.title()) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it },
                        label = { Text("Nombre (opcional)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = {
                        update(data.copy(wardrobe = data.wardrobe.filter { it.id != g.id }))
                        WearState(context).forget(g.id)
                        refreshWidget(); editing = null
                    }) { Text("🗑 Eliminar") }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    update(data.copy(wardrobe = data.wardrobe.map { if (it.id == g.id) it.copy(name = name.trim()) else it }))
                    refreshWidget(); editing = null
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancelar") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorsDialog(
    title: String,
    alreadyOwned: Set<Int>,
    onSave: (List<Int>) -> Unit,
    onDismiss: () -> Unit
) {
    var chosen by remember { mutableStateOf(setOf<Int>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (DEFAULT_COLOR !in alreadyOwned) {
                    Button(onClick = { onSave(listOf(DEFAULT_COLOR)) }) { Text("Añadir sin color") }
                }
                Text("O marca los colores que tienes (opcional):", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GARMENT_COLORS.filter { it.second !in alreadyOwned }.forEach { (_, c) ->
                        val on = c in chosen
                        Box(
                            Modifier.size(38.dp).clip(CircleShape).background(Color(c))
                                .border(if (on) 4.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                                .clickable { chosen = if (on) chosen - c else chosen + c }
                        )
                    }
                }
                Text(
                    chosen.joinToString(", ") { colorName(it) }.ifBlank { "Ninguno marcado" },
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(enabled = chosen.isNotEmpty(), onClick = { onSave(chosen.toList()) }) { Text("Añadir") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
