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
private val StepKey = ActionParameters.Key<Int>("step")
private val NextKey = ActionParameters.Key<Int>("next")

private const val INCIDENTS_TTL_MS = 20 * 60_000L

private class WState(
    val data: AppData,
    val outfit: Map<Slot, Garment?>,
    val step: Int,
    val ctx: DayContext?,
    val advice: CoatAdvice?,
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
    val outfit = wear.outfit(data)
    val now = LocalDateTime.now()
    val ctx = withTimeoutOrNull(12_000) { dayContext(data, now) }
    val advice = ctx?.let { coatAdvice(outfit[Slot.BASE], outfit[Slot.UPPER], it, data.clothing) }

    val lines = mutableListOf<String>()
    if (ctx != null) {
        if (ctx.maxRain >= data.clothing.rainAbove) lines += "☂️ Paraguas: lluvia ${ctx.maxRain}% desde las ${ctx.firstRainTime}"
        when (shortsAdvice(ctx, data.clothing)) {
            Shorts.YES -> lines += "🩳 Hoy se puede ir en pantalón corto"
            Shorts.OPTIONAL -> lines += "🩳 Pantalón corto opcional"
            Shorts.NO -> {}
        }
        if (advice?.layers == true) lines += "🧅 Mucha diferencia de temperatura: mejor en capas"
    }
    runCatching { tripChecks(data, now, now.plusHours(24)) }.getOrDefault(emptyList())
        .filter { it.risky }.take(2).forEach { lines += "🌧 " + it.describeTrip(now.toLocalDate()) }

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
    return WState(data, outfit, wear.step, ctx, advice, lines, now.format(DateTimeFormatter.ofPattern("HH:mm")))
}

class WearWidget : GlanceAppWidget() {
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

class SelectCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val slot = parameters[SlotKey]?.let { runCatching { Slot.valueOf(it) }.getOrNull() } ?: return
        val wear = WearState(context)
        wear.set(slot, parameters[IdKey]?.ifEmpty { null })
        parameters[NextKey]?.let { if (it >= 0) wear.step = it }
        WearWidget().update(context, glanceId)
    }
}

class StepCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WearState(context).step = parameters[StepKey] ?: 0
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

// El muñeco: pantalón y zapatos siempre, y encima base, capa y abrigo
@Composable
private fun Avatar(o: Map<Slot, Garment?>) {
    Box(GlanceModifier.size(84.dp, 150.dp)) {
        Box(GlanceModifier.fillMaxSize().padding(bottom = 4.dp), contentAlignment = Alignment.BottomCenter) {
            o[Slot.SHOES]?.let { Pic(it.kind.iconRes, tintOf(it)!!, 48) }
        }
        Box(GlanceModifier.fillMaxSize().padding(bottom = 22.dp), contentAlignment = Alignment.BottomCenter) {
            val legs = o[Slot.LEGS]
            if (legs != null) Pic(legs.kind.iconRes, tintOf(legs)!!, 62)
            else Pic(GarmentKind.PANTALON.iconRes, ColorProvider(Color(0x33FFFFFF)), 62)
        }
        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { Pic(R.drawable.g_head, SKIN, 34) }
        Box(GlanceModifier.fillMaxSize().padding(top = 28.dp), contentAlignment = Alignment.TopCenter) {
            val b = o[Slot.BASE]
            if (b != null) Pic(b.kind.iconRes, tintOf(b)!!, 62)
            else Pic(GarmentKind.CAMISETA.iconRes, ColorProvider(Color(0x33FFFFFF)), 62)
        }
        Box(GlanceModifier.fillMaxSize().padding(top = 26.dp), contentAlignment = Alignment.TopCenter) {
            o[Slot.UPPER]?.let { Pic(it.kind.iconRes, tintOf(it)!!, 68) }
        }
        Box(GlanceModifier.fillMaxSize().padding(top = 24.dp), contentAlignment = Alignment.TopCenter) {
            o[Slot.COAT]?.let { Pic(it.kind.iconRes, tintOf(it)!!, 74) }
        }
    }
}

private fun short(g: Garment): String = when (g.kind) {
    GarmentKind.PANTALON -> "Largo"
    GarmentKind.CORTO -> "Corto"
    GarmentKind.CHANDAL -> "Chándal"
    GarmentKind.ZAPATILLAS -> "Zapat."
    GarmentKind.BOTAS -> "Botas"
    GarmentKind.SANDALIAS -> "Sandal."
    GarmentKind.CUELLO_VUELTO -> "C.vuelto"
    GarmentKind.FORRO -> "Forro"
    else -> g.kind.label
} + (g.thickness?.let { " ${it.label.take(3)}." } ?: "")

@Composable
private fun Cell(g: Garment?, selected: Boolean, slot: Slot, next: Int, label: String? = null, icon: Int? = null) {
    Column(
        GlanceModifier.padding(2.dp).cornerRadius(10.dp)
            .background(if (selected) Color(0x77FFFFFF) else Color(0x1AFFFFFF))
            .clickable(actionRunCallback<SelectCallback>(actionParametersOf(SlotKey to slot.name, IdKey to (g?.id ?: ""), NextKey to next))),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (g != null) Pic(g.kind.iconRes, tintOf(g)!!, 30) else Pic(icon ?: R.drawable.g_camiseta, SOFT, 30)
        Text(label ?: short(g!!), style = ts(8))
    }
    Spacer(GlanceModifier.width(3.dp))
}

@Composable
private fun Grid(items: List<Garment>, slot: Slot, selectedId: String?, next: Int, perRow: Int = 4) {
    items.chunked(perRow).take(3).forEach { row ->
        Row(GlanceModifier.padding(vertical = 1.dp)) { row.forEach { Cell(it, it.id == selectedId, slot, next) } }
    }
}

private val STEP_NAMES = listOf("👖 Abajo", "👕 Base", "🧶 Capa", "🧥 Abrigo")

@Composable
private fun WidgetContent(st: WState) {
    val data = st.data
    val c = data.clothing
    val ctx = st.ctx ?: DayContext(PlaceKind.CASUAL, 15.0, 15.0, 0, null, 0.0)
    Column(GlanceModifier.fillMaxSize().background(Color(0xE61E2A32)).cornerRadius(20.dp).padding(10.dp)) {
        val head = if (st.ctx == null) "Sin datos del tiempo" else
            "🌡 ${st.ctx.minFeel.toInt()}° a ${st.ctx.maxFeel.toInt()}°  ☂ ${st.ctx.maxRain}%  ${ctx.place.emoji}"
        Row(GlanceModifier.fillMaxWidth().clickable(actionRunCallback<RefreshCallback>()), verticalAlignment = Alignment.CenterVertically) {
            Text(head, GlanceModifier.defaultWeight(), style = ts(14, true))
            Text("↻ ${st.time}", style = ts(10, c = SOFT))
        }
        Spacer(GlanceModifier.height(4.dp))

        if (data.wardrobe.isEmpty()) {
            Text("Abre la app > Configuración > Mi armario y marca tus prendas por tipo y color.", style = ts(12, c = SOFT))
            return@Column
        }

        // Pestañas de pasos
        Row(GlanceModifier.fillMaxWidth()) {
            STEP_NAMES.forEachIndexed { i, n ->
                Text(
                    n,
                    GlanceModifier.defaultWeight().padding(vertical = 3.dp).cornerRadius(8.dp)
                        .background(if (st.step == i) Color(0x66FFFFFF) else Color(0x14FFFFFF))
                        .clickable(actionRunCallback<StepCallback>(actionParametersOf(StepKey to i))),
                    style = ts(10, st.step == i)
                )
                Spacer(GlanceModifier.width(3.dp))
            }
        }
        Spacer(GlanceModifier.height(4.dp))

        Row(GlanceModifier.fillMaxWidth()) {
            Avatar(st.outfit)
            Spacer(GlanceModifier.width(6.dp))
            Column(GlanceModifier.defaultWeight()) {
                when (st.step) {
                    0 -> {
                        Text("Pantalón", style = ts(10, c = SOFT))
                        Grid(data.wardrobe.filter { it.kind in allowedLegs(ctx, c) }, Slot.LEGS, st.outfit[Slot.LEGS]?.id, -1)
                        Text("Calzado", style = ts(10, c = SOFT))
                        Grid(data.wardrobe.filter { it.kind in allowedShoes(ctx) }, Slot.SHOES, st.outfit[Slot.SHOES]?.id, -1)
                        if (data.wardrobe.none { it.slot == Slot.LEGS }) Text("Añade pantalones en Mi armario", style = ts(10, c = WARN))
                    }
                    1 -> {
                        Text(if (ctx.place == PlaceKind.TRABAJO) "Base (trabajo: polo o camisa)" else "Base", style = ts(10, c = SOFT))
                        Grid(data.wardrobe.filter { it.kind in allowedBase(ctx.place) }, Slot.BASE, st.outfit[Slot.BASE]?.id, 2)
                    }
                    2 -> {
                        Text("Capa de arriba", style = ts(10, c = SOFT))
                        Row(GlanceModifier.padding(vertical = 1.dp)) {
                            Cell(null, st.outfit[Slot.UPPER] == null, Slot.UPPER, 3, "Ninguna", R.drawable.g_chaleco)
                        }
                        val allowed = allowedUpper(st.outfit[Slot.BASE]?.kind, ctx.place)
                        Grid(data.wardrobe.filter { it.kind in allowed }.sortedBy { it.kind.ordinal * 10 + (it.thickness?.ordinal ?: 0) },
                            Slot.UPPER, st.outfit[Slot.UPPER]?.id, 3)
                    }
                    else -> CoatStep(st)
                }
            }
        }

        Spacer(GlanceModifier.height(4.dp))
        st.lines.take(6).forEach {
            Text(it, GlanceModifier.fillMaxWidth(), style = ts(10, c = if (it.startsWith("⚠") || it.startsWith("❔")) WARN else WHITE), maxLines = 2)
        }
        if (st.lines.isEmpty()) Text("✅ Nada que avisar", style = ts(10, c = GOOD))
    }
}

@Composable
private fun CoatStep(st: WState) {
    val adv = st.advice
    if (adv == null) { Text("Sin tiempo para recomendar", style = ts(11, c = WARN)); return }
    val coats = st.data.wardrobe.filter { it.kind == GarmentKind.ABRIGO }
    adv.options.forEach { opt ->
        val col = when (opt.fit) { Fit.IDEAL -> GOOD; else -> WARN }
        Row(GlanceModifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.width(62.dp)) {
                Text(opt.thickness?.label?.replaceFirstChar { it.uppercase() } ?: "Sin abrigo", style = ts(10, true))
                Text(opt.fit.text, style = ts(8, c = col), maxLines = 2)
            }
            if (opt.thickness == null) {
                Cell(null, st.outfit[Slot.COAT] == null, Slot.COAT, -1, "Ninguno", R.drawable.g_abrigo)
            } else {
                val mine = coats.filter { it.thickness == opt.thickness }
                if (mine.isEmpty()) Text("—", style = ts(10, c = SOFT))
                mine.take(3).forEach { Cell(it, it.id == st.outfit[Slot.COAT]?.id, Slot.COAT, -1, "") }
            }
        }
    }
    adv.between?.let { Text(it, style = ts(9, c = WARN), maxLines = 4) }
}
