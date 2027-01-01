package com.example.ropatiempo

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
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
    val context = LocalContext.current
    val photo = remember(g.photo) { Photos.load(context, g.photo, 256) }
    if (photo != null) {
        Image(
            photo.asImageBitmap(), g.title(),
            Modifier.size(size).clip(RoundedCornerShape(8.dp)).background(Color.White)
                .border(if (g.reviewed) 0.dp else 2.dp, if (g.reviewed) Color.Transparent else Color(0xFFFFA000), RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Fit
        )
        return
    }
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

    // Fotos: se recortan sobre fondo blanco y se detecta el tipo y el color; luego se revisan
    var busy by remember { mutableStateOf(0) }
    var photoMsg by remember { mutableStateOf<String?>(null) }
    val latest = androidx.compose.runtime.rememberUpdatedState(data)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            busy = uris.size
            val made = mutableListOf<Garment>()
            uris.forEach { u ->
                Photos.addFromPhoto(context, u)?.let { g -> made += g; update(latest.value.copy(wardrobe = latest.value.wardrobe + g)) }
                busy -= 1
            }
            photoMsg = "${made.size} de ${uris.size} fotos añadidas. Revisa las marcadas en naranja: tipo, grosor, para qué sirve y si aguanta la lluvia."
            refreshWidget()
        }
    }

    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        SectionCard(title = "📷 " + tr("Añadir con fotos", "Add with photos", "Mit Fotos hinzufügen")) {
            Text(tr("Elige fotos de tus prendas (mejor una por foto, sobre un fondo liso). La app recorta la prenda, la pone sobre fondo blanco y adivina el tipo y el color.",
                "Pick photos of your clothes (best one per photo on a plain background). The app cuts the garment out, puts it on white and guesses type and colour.",
                "Wähle Fotos deiner Kleidung (am besten eines pro Foto, einfarbiger Hintergrund). Die App schneidet das Kleidungsstück aus."), style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            Button(enabled = busy == 0, onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Text(if (busy > 0) "Procesando… quedan $busy" else "📷 Elegir fotos")
            }
            photoMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            val pending = data.wardrobe.filter { !it.reviewed }
            if (pending.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("Por revisar (${pending.size}):", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    pending.forEach { g -> Box(Modifier.clickable { editing = g }) { GarmentIcon(g, 64.dp) } }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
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
        var photos by remember { mutableStateOf(WidgetStyle.photos(context)) }
        SwitchRow(tr("Ver mi ropa real en el widget", "Show my real clothes on the widget", "Meine echte Kleidung im Widget zeigen"), photos, tr("Si lo apagas, vuelve el muñeco dibujado", "Turn it off to bring back the cartoon figure", "Ausschalten, um die gezeichnete Figur zurückzuholen")) {
            photos = it; WidgetStyle.setPhotos(context, it); refreshWidget()
        }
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
        var kind by remember(g.id) { mutableStateOf(g.kind) }
        var th by remember(g.id) { mutableStateOf(g.thickness) }
        var uses by remember(g.id) { mutableStateOf(usesOf(g)) }
        var summer by remember(g.id) { mutableStateOf(g.summer) }
        var rain by remember(g.id) { mutableStateOf(g.waterproof) }
        var color by remember(g.id) { mutableStateOf(g.color) }
        var color2 by remember(g.id) { mutableStateOf(g.color2) }
        val photo = remember(g.photo) { Photos.load(context, g.photo, 640) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(g.title()) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    photo?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit) }
                    OutlinedTextField(
                        value = name, onValueChange = { name = it },
                        label = { Text("Nombre (opcional)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Tipo", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GarmentKind.values().forEach { k ->
                            FilterChip(selected = kind == k, onClick = {
                                kind = k; th = k.thicknesses().let { l -> if (th in l) th else l.first() }
                                if (!g.reviewed) uses = usesOf(g.copy(kind = k, formality = defaultFormality(k), uses = emptySet()))
                                rain = rain || k == GarmentKind.BOTAS
                            }, label = { Text(k.label) })
                        }
                    }
                    if (kind.hasThickness && kind.thicknesses().size > 1) {
                        Text("Grosor", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            kind.thicknesses().forEach { t -> FilterChip(selected = th == t, onClick = { th = t }, label = { Text(t?.label ?: "") }) }
                        }
                    }
                    Text("Sirve para", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Use.values().forEach { u ->
                            FilterChip(selected = u in uses, onClick = { uses = if (u in uses) uses - u else uses + u }, label = { Text("${u.emoji} ${T(u.label)}") })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Solo con calor (tela fina)", Modifier.weight(1f)); Switch(summer, { summer = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Aguanta la lluvia", Modifier.weight(1f)); Switch(rain, { rain = it })
                    }
                    Text("Color principal", style = MaterialTheme.typography.labelLarge)
                    ColorRow(color, { color = it ?: DEFAULT_COLOR }, allowNone = false)
                    Text("Color secundario (opcional)", style = MaterialTheme.typography.labelLarge)
                    ColorRow(color2, { color2 = it }, allowNone = true)
                    TextButton(onClick = {
                        update(data.copy(wardrobe = data.wardrobe.filter { it.id != g.id }))
                        WearState(context).forget(g.id)
                        Photos.delete(context, g.photo)
                        refreshWidget(); editing = null
                    }) { Text("🗑 Eliminar") }
                }
            },
            confirmButton = {
                TextButton(enabled = uses.isNotEmpty(), onClick = {
                    update(data.copy(wardrobe = data.wardrobe.map {
                        if (it.id == g.id) it.copy(name = name.trim(), kind = kind, thickness = th, uses = uses, summer = summer,
                            formality = when {
                                uses.any { u -> u == Use.TRABAJO || u == Use.CATERING || u == Use.EVENTO } -> Formality.TRABAJO
                                uses.any { u -> u == Use.MONTE || u == Use.GIMNASIO || u == Use.CORRER || u == Use.RUGBY } && Use.DIARIO !in uses -> Formality.DEPORTE
                                else -> Formality.CASUAL
                            },
                            waterproof = rain, color = color, color2 = color2, reviewed = true, edited = true) else it
                    }))
                    refreshWidget(); editing = null
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancelar") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorRow(selected: Int?, onPick: (Int?) -> Unit, allowNone: Boolean) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (allowNone) Box(
            Modifier.size(32.dp).clip(CircleShape).border(if (selected == null) 3.dp else 1.dp, if (selected == null) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                .clickable { onPick(null) }, contentAlignment = Alignment.Center
        ) { Text("–") }
        GARMENT_COLORS.forEach { (_, c) ->
            val on = c == selected
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(Color(c))
                    .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else Color.Gray, CircleShape)
                    .clickable { onPick(c) }
            )
        }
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
