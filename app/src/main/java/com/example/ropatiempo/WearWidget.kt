package com.example.ropatiempo

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.LocalSize
import androidx.glance.appwidget.SizeMode
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.withTimeoutOrNull

private val SlotKey = ActionParameters.Key<String>("slot")
private val IdKey = ActionParameters.Key<String>("id")

private const val INCIDENTS_TTL_MS = 20 * 60_000L

private class WState(
    val data: AppData,
    val outfit: Map<Slot, Garment?>,
    val ctx: DayContext?,
    val advice: CoatAdvice?,
    val combo: Pair<String?, String?>,
    val lines: List<String>,
    val time: String
)

private fun cachedIncidents(context: Context): Pair<Long, List<String>> {
    val p = context.getSharedPreferences("ropatiempo_widget", Context.MODE_PRIVATE)
    return p.getLong("incTime", 0L) to (p.getString("incLines", "") ?: "").split("\n").filter { it.isNotBlank() }
}

private fun saveIncidents(context: Context, lines: List<String>) {
    context.getSharedPreferences("ropatiempo_widget", Context.MODE_PRIVATE).edit()
        .putLong("incTime", System.currentTimeMillis()).putString("incLines", lines.joinToString("\n")).apply()
}

private suspend fun loadState(context: Context, refresh: Boolean): WState {
    val data = AppStorage(context).load()
    val wear = WearState(context)
    val now = LocalDateTime.now()
    val ctx = withTimeoutOrNull(12_000) { dayContext(data, now) }
    if (ctx != null) wear.ensureDefaults(data, ctx)

    var outfit = wear.outfit(data)
    val w = effectiveWardrobe(data)
    var advice = ctx?.let { coatAdvice(outfit[Slot.BASE], outfit[Slot.UPPER], it, data.clothing) }
    // El abrigo se ajusta solo a lo que llevas, salvo que lo hayas elegido tú
    if (advice != null && !wear.coatManual) {
        val t = bestCoat(advice)
        wear.set(Slot.COAT, t?.let { th -> w.firstOrNull { it.kind == GarmentKind.ABRIGO && it.thickness == th }?.id })
        outfit = wear.outfit(data)
    }
    val coatThicknesses = w.filter { it.kind == GarmentKind.ABRIGO }.mapNotNull { it.thickness }.distinct()
    val allowed = allowedUpper(outfit[Slot.BASE]?.kind, ctx?.place ?: PlaceKind.CASUAL)
    val combo = ctx?.let { comboAdvice(outfit[Slot.BASE], w.filter { g -> g.kind in allowed }, coatThicknesses, it) } ?: (null to null)

    val lines = mutableListOf<String>()
    if (ctx != null) {
        if (ctx.maxRain >= data.clothing.rainAbove) lines += "☂️ Paraguas: lluvia ${ctx.maxRain}% desde las ${ctx.firstRainTime}"
        if (advice?.layers == true) lines += "🧅 Mucha diferencia de temperatura: mejor en capas"
    }
    runCatching { tripChecks(data, now, now.plusHours(24)) }.getOrDefault(emptyList())
        .filter { it.risky }.take(1).forEach { lines += "🌧 " + it.describeTrip(now.toLocalDate()) }

    val (t, cached) = cachedIncidents(context)
    val incidents = if (!refresh && System.currentTimeMillis() - t < INCIDENTS_TTL_MS) cached
    else {
        val fresh = withTimeoutOrNull(30_000) {
            runCatching { incidentLines(data, now, now.toLocalDate().plusDays(1).atStartOfDay()) }.getOrNull()
        }
        if (fresh != null) saveIncidents(context, fresh)
        fresh ?: cached
    }
    lines += incidents
    return WState(data, outfit, ctx, advice, combo, lines, now.format(DateTimeFormatter.ofPattern("HH:mm")))
}

class WearWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Al refrescar por completo (alarma o toque en la cabecera) se vuelven a consultar las incidencias
        val full = WidgetFlags.forceRefresh
        WidgetFlags.forceRefresh = false
        val st = loadState(context, full)
        provideContent { WidgetContent(st) }
    }
}

object WidgetFlags { @Volatile var forceRefresh = false }

class WearWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WearWidget()
}

// Elegir una prenda (capa de arriba o abrigo); id vacío = ninguna
class SelectCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val slot = parameters[SlotKey]?.let { runCatching { Slot.valueOf(it) }.getOrNull() } ?: return
        val wear = WearState(context)
        val id = parameters[IdKey]?.ifEmpty { null }
        // Tocar la prenda que ya llevas la quita
        wear.set(slot, if (wear.get(slot) == id) null else id)
        wear.coatManual = slot == Slot.COAT
        WearWidget().update(context, glanceId)
    }
}

// Cambiar la base, el pantalón o el calzado por la siguiente opción disponible
class CycleCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val slot = parameters[SlotKey]?.let { runCatching { Slot.valueOf(it) }.getOrNull() } ?: return
        val data = AppStorage(context).load()
        val wear = WearState(context)
        val now = LocalDateTime.now()
        val place = dayPlaceKind(data, now.toLocalDate(), now.hour)
        val kinds = when (slot) {
            Slot.BASE -> allowedBase(place)
            Slot.LEGS -> if (place == PlaceKind.TRABAJO) listOf(GarmentKind.PANTALON) else listOf(GarmentKind.PANTALON, GarmentKind.CHANDAL, GarmentKind.CORTO)
            Slot.SHOES -> listOf(GarmentKind.ZAPATILLAS, GarmentKind.BOTAS, GarmentKind.SANDALIAS)
            else -> emptyList()
        }
        val options = effectiveWardrobe(data).filter { it.kind in kinds }
        if (options.isNotEmpty()) {
            val cur = options.indexOfFirst { it.id == wear.get(slot) }
            wear.set(slot, options[(cur + 1) % options.size].id)
            if (slot == Slot.BASE) wear.coatManual = false
        }
        WearWidget().update(context, glanceId)
    }
}

class RefreshCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetFlags.forceRefresh = true
        WearWidget().update(context, glanceId)
    }
}

// ---------- Aspecto ----------
private val WHITE = ColorProvider(Color.White)
private val SOFT = ColorProvider(Color(0xFFB0BEC5))
private val GOOD = ColorProvider(Color(0xFF81C784))
private val WARN = ColorProvider(Color(0xFFFFB74D))
private val SKIN = ColorProvider(Color(0xFFFFCC99))

private fun ts(size: Int, bold: Boolean = false, c: ColorProvider = WHITE) =
    TextStyle(color = c, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)

@Composable
private fun Pic(res: Int, tint: ColorProvider, size: Int) {
    Image(ImageProvider(res), null, GlanceModifier.size(size.dp), colorFilter = ColorFilter.tint(tint))
}

private fun tintOf(g: Garment?) = g?.let { ColorProvider(Color(it.color)) }
private fun sc(v: Int, k: Float) = (v * k).toInt().coerceAtLeast(1)

// El muñeco: pantalón y zapatos siempre, y encima base, capa y abrigo. k = escala (1 = 84x132 dp)
@Composable
private fun Avatar(o: Map<Slot, Garment?>, k: Float) {
    Box(GlanceModifier.size(sc(84, k).dp, sc(132, k).dp)) {
        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            o[Slot.SHOES]?.let { Pic(it.kind.iconRes, tintOf(it)!!, sc(44, k)) }
        }
        Box(GlanceModifier.fillMaxSize().padding(bottom = sc(16, k).dp), contentAlignment = Alignment.BottomCenter) {
            val legs = o[Slot.LEGS]
            if (legs != null) Pic(legs.kind.iconRes, tintOf(legs)!!, sc(58, k))
        }
        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { Pic(R.drawable.g_head, SKIN, sc(34, k)) }
        Box(GlanceModifier.fillMaxSize().padding(top = sc(10, k).dp), contentAlignment = Alignment.TopCenter) {
            o[Slot.BASE]?.let { Pic(it.kind.iconRes, tintOf(it)!!, sc(62, k)) }
        }
        Box(GlanceModifier.fillMaxSize().padding(top = sc(8, k).dp), contentAlignment = Alignment.TopCenter) {
            o[Slot.UPPER]?.let { Pic(it.kind.iconRes, tintOf(it)!!, sc(68, k)) }
        }
        Box(GlanceModifier.fillMaxSize().padding(top = sc(6, k).dp), contentAlignment = Alignment.TopCenter) {
            o[Slot.COAT]?.let { Pic(it.kind.iconRes, tintOf(it)!!, sc(74, k)) }
        }
    }
}

private fun short(g: Garment): String = when (g.kind) {
    GarmentKind.CUELLO_VUELTO -> "C. vuelto"
    GarmentKind.FORRO -> "Forro"
    else -> g.kind.label
} + (g.thickness?.takeIf { g.kind != GarmentKind.CUELLO_VUELTO }?.let { " ${it.label}" } ?: "")

@Composable
private fun UpperCell(g: Garment, selected: Boolean) {
    Row(
        GlanceModifier.fillMaxWidth().padding(2.dp).cornerRadius(10.dp)
            .background(if (selected) Color(0x77FFFFFF) else Color(0x1AFFFFFF))
            .clickable(actionRunCallback<SelectCallback>(actionParametersOf(SlotKey to Slot.UPPER.name, IdKey to g.id))),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Pic(g.kind.iconRes, tintOf(g)!!, 24)
        Spacer(GlanceModifier.width(4.dp))
        Text(short(g), style = ts(10, selected), maxLines = 1)
    }
    Spacer(GlanceModifier.height(2.dp))
}

@Composable
private fun MiniButton(g: Garment?, slot: Slot) {
    Box(
        GlanceModifier.padding(3.dp).cornerRadius(8.dp).background(Color(0x22FFFFFF))
            .clickable(actionRunCallback<CycleCallback>(actionParametersOf(SlotKey to slot.name))),
        contentAlignment = Alignment.Center
    ) { if (g != null) Pic(g.kind.iconRes, tintOf(g)!!, 22) }
    Spacer(GlanceModifier.width(4.dp))
}

@Composable
private fun WidgetContent(st: WState) {
    val data = st.data
    val size = LocalSize.current
    val ctx = st.ctx ?: DayContext(PlaceKind.CASUAL, 15.0, 15.0, 0, null, 0.0)
    val w = effectiveWardrobe(data)
    // El muñeco ocupa el alto del widget salvo un 20 % para las incidencias
    val mainH = size.height * 0.80f - 16.dp
    val k = (mainH.value / 132f).coerceIn(0.6f, 2.2f)
    val avatarW = (84 * k).coerceAtMost(size.width.value * 0.40f)

    Column(GlanceModifier.fillMaxSize().background(Color(0xE61E2A32)).cornerRadius(20.dp).padding(8.dp)) {
        Row(GlanceModifier.fillMaxWidth().height(mainH)) {
            // Izquierda: tiempo y capas de arriba
            Column(GlanceModifier.defaultWeight().fillMaxHeight()) {
                val head = if (st.ctx == null) "Sin datos del tiempo" else "🌡 ${st.ctx.minFeel.toInt()}° a ${st.ctx.maxFeel.toInt()}°  ☂ ${st.ctx.maxRain}%"
                Text(head, GlanceModifier.fillMaxWidth().clickable(actionRunCallback<RefreshCallback>()), style = ts(12, true), maxLines = 1)
                Text("↻ ${st.time} ${ctx.place.emoji}", style = ts(9, c = SOFT))
                Spacer(GlanceModifier.height(4.dp))
                Text("Capa de arriba", style = ts(9, c = SOFT))
                val allowed = allowedUpper(st.outfit[Slot.BASE]?.kind, ctx.place)
                val uppers = w.filter { it.kind in allowed }
                    .sortedBy { it.kind.ordinal * 10 + (it.thickness?.ordinal ?: 0) }
                if (uppers.isEmpty()) Text("Añade prendas en Mi armario", style = ts(9, c = WARN))
                uppers.take(8).forEach { UpperCell(it, it.id == st.outfit[Slot.UPPER]?.id) }
                Spacer(GlanceModifier.defaultWeight())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MiniButton(st.outfit[Slot.BASE], Slot.BASE)
                    MiniButton(st.outfit[Slot.LEGS], Slot.LEGS)
                    MiniButton(st.outfit[Slot.SHOES], Slot.SHOES)
                }
            }
            Spacer(GlanceModifier.width(4.dp))
            Avatar(st.outfit, (avatarW / 84f).coerceAtMost(k))
            Spacer(GlanceModifier.width(4.dp))
            // Derecha: abrigo recomendado y combinaciones
            Column(GlanceModifier.defaultWeight().fillMaxHeight()) {
                Text("Abrigo", style = ts(9, c = SOFT))
                CoatColumn(st, w)
            }
        }
        Spacer(GlanceModifier.height(4.dp))
        // Abajo (20 %): incidencias y avisos
        Column(GlanceModifier.fillMaxWidth().defaultWeight()) {
            st.lines.take(4).forEach {
                Text(it, GlanceModifier.fillMaxWidth(), style = ts(9, c = if (it.startsWith("⚠") || it.startsWith("❔")) WARN else WHITE), maxLines = 1)
            }
            if (st.lines.isEmpty()) Text("✅ Nada que avisar", style = ts(9, c = GOOD))
        }
    }
}

@Composable
private fun CoatColumn(st: WState, w: List<Garment>) {
    val adv = st.advice
    if (adv == null) { Text("Sin tiempo para recomendar", style = ts(10, c = WARN)); return }
    val coats = w.filter { it.kind == GarmentKind.ABRIGO }
    adv.options.forEach { opt ->
        val col = if (opt.fit == Fit.IDEAL) GOOD else WARN
        val mine = if (opt.thickness == null) null else coats.firstOrNull { it.thickness == opt.thickness }
        val selected = if (opt.thickness == null) st.outfit[Slot.COAT] == null else st.outfit[Slot.COAT]?.thickness == opt.thickness
        val enabled = opt.thickness == null || mine != null
        Row(
            GlanceModifier.fillMaxWidth().padding(2.dp).cornerRadius(10.dp)
                .background(if (selected) Color(0x77FFFFFF) else Color(0x1AFFFFFF))
                .clickable(actionRunCallback<SelectCallback>(actionParametersOf(SlotKey to Slot.COAT.name, IdKey to (mine?.id ?: "")))),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (mine != null) Pic(mine.kind.iconRes, tintOf(mine)!!, 24) else Spacer(GlanceModifier.width(24.dp))
            Spacer(GlanceModifier.width(3.dp))
            Column {
                Text(if (opt.thickness == null) "Sin abrigo" else "Abrigo ${opt.thickness.label}", style = ts(10, selected), maxLines = 1)
                Text(if (enabled) opt.fit.text else "no lo tienes", style = ts(8, c = if (enabled) col else SOFT), maxLines = 1)
            }
        }
        Spacer(GlanceModifier.height(2.dp))
    }
    st.combo.first?.let {
        Text("💡 $it" + (st.combo.second?.let { a -> "  ·  o: $a" } ?: ""), style = ts(9, c = SOFT), maxLines = 4)
    }
    adv.between?.let { Text(it, style = ts(8, c = WARN), maxLines = 3) }
}
