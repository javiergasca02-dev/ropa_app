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
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.glance.appwidget.updateAll

// Text de Glance que traduce solo
@Composable
private fun Text(text: String, modifier: GlanceModifier = GlanceModifier, style: TextStyle = TextStyle(), maxLines: Int = Int.MAX_VALUE) {
    androidx.glance.text.Text(T(text), modifier, style, maxLines)
}

private val SlotKey = ActionParameters.Key<String>("slot")
private val IdKey = ActionParameters.Key<String>("id")

private const val INCIDENTS_TTL_MS = 20 * 60_000L

private class WState(
    val data: AppData,
    val plan: WearPlan,
    val outfit: Map<Slot, Garment?>,
    val ctx: DayContext?,
    val combo: Pair<String?, String?>,
    val lines: List<String>,
    val ok: List<String>,
    val headline: String,
    val tomorrowHead: String,
    val tomorrow: String?,
    val tomorrowOutfit: String?,
    val sens: Double,
    val commute: String?,
    val time: String
)

private fun blockHeadline(data: AppData, block: ScheduleBlock, date: java.time.LocalDate): String {
    val place = placeAt(data, date, block.fromHour).name
    val kind = when (block.kind) { PlaceKind.TRABAJO -> "Trabajo"; PlaceKind.DEPORTE -> "Monte"; else -> "Ocio" }
    return "${block.kind.emoji} ${T(kind)} $place, " + tr("de ${block.fromHour} a ${block.toHour} h", "${block.fromHour} to ${block.toHour}", "von ${block.fromHour} bis ${block.toHour} Uhr")
}

private fun cachedIncidents(context: Context): Pair<Long, IncidentReport> {
    val p = context.getSharedPreferences("ropatiempo_widget", Context.MODE_PRIVATE)
    fun get(k: String) = (p.getString(k, "") ?: "").split("\n").filter { it.isNotBlank() }
    return p.getLong("incTime2", 0L) to IncidentReport(get("incLines2"), get("incOk2"))
}

private fun saveIncidents(context: Context, r: IncidentReport) {
    context.getSharedPreferences("ropatiempo_widget", Context.MODE_PRIVATE).edit()
        .putLong("incTime2", System.currentTimeMillis())
        .putString("incLines2", r.lines.joinToString("\n")).putString("incOk2", r.ok.joinToString("\n")).apply()
}

private suspend fun loadState(context: Context, refresh: Boolean): WState {
    val now = LocalDateTime.now()
    // Cómo llegar y cuándo poner la alarma (deja guardadas las rutas automáticas, por eso se carga el resto después)
    val commute = withTimeoutOrNull(25_000) { runCatching { commuteSummary(context, AppStorage(context).load(), now, refresh) }.getOrNull() }
    val data = AppStorage(context).load()
    val wear = WearState(context)
    val plan = wearPlan(data, now)
    val night = plan.mode == WearMode.NIGHT
    val out = plan.mode == WearMode.OUT
    val ctx = if (night) null else withTimeoutOrNull(12_000) { planContext(data, plan) }
    if (ctx != null) wear.ensureDefaults(data, ctx, plan)

    var outfit = wear.outfit(data)
    val w = effectiveWardrobe(data)
    var advice = if (out) ctx?.let { coatAdvice(outfit[Slot.BASE], outfit[Slot.UPPER], it, data.clothing) } else null
    // El abrigo se ajusta solo a lo que llevas, salvo que lo hayas elegido tú
    if (advice != null && !wear.coatManual) {
        val t = bestCoat(advice)
        wear.set(Slot.COAT, t?.let { th -> w.firstOrNull { it.kind == GarmentKind.ABRIGO && it.thickness == th }?.id })
        outfit = wear.outfit(data)
    }
    val coatThicknesses = w.filter { it.kind == GarmentKind.ABRIGO }.mapNotNull { it.thickness }.distinct()
    val allowed = allowedUpper(outfit[Slot.BASE]?.kind, plan.kind)
    val combo = if (out && ctx != null) comboAdvice(outfit[Slot.BASE], w.filter { g -> g.kind in allowed }, coatThicknesses, ctx) else (null to null)

    val lines = mutableListOf<String>()
    if (commute != null) {
        alarmAdvice(context, commute, now)?.let { lines += it }
        if (commute.needsChoice) lines += "🔀 " + tr("Hay rutas parecidas: elige una en ☰ > Próximo trayecto", "Similar routes: choose one in ☰ > Next trip", "Ähnliche Routen: wähle eine unter ☰ > Nächste Fahrt")
    } else wakeReminder(context, data, now)?.let { lines += it }
    if (ctx != null && out) {
        if (ctx.maxRain >= data.clothing.rainAbove) {
            val rainHour = ctx.firstRainTime?.substringBefore(':')?.toIntOrNull()
            val back = plan.block?.let { rainHour != null && rainHour >= it.toHour } == true
            lines += (if (back) "☂️ Paraguas para la vuelta" else "☂️ Paraguas") + ": lluvia ${ctx.maxRain}% desde las ${ctx.firstRainTime}"
        }
        if (ctx.lastFeel <= ctx.firstFeel - 4 && ctx.lastFeel < data.clothing.hoodieBelow)
            lines += "🧥 A la vuelta (${ctx.lastTime}) hará más frío: ${ctx.lastFeel.toInt()}° de sensación, ve con abrigo"
        else if (ctx.lastFeel >= ctx.firstFeel + 5)
            lines += "☀️ A la vuelta (${ctx.lastTime}) hará más calor: ${ctx.lastFeel.toInt()}°, ve en capas"
    }
    runCatching { tripChecks(data, now, now.plusHours(24)) }.getOrDefault(emptyList())
        .filter { it.risky }.take(1).forEach { lines += "🌧 " + it.describeTrip(now.toLocalDate()) }

    val (t, cached) = cachedIncidents(context)
    val incidents = if (!refresh && System.currentTimeMillis() - t < INCIDENTS_TTL_MS) cached
    else {
        val fresh = withTimeoutOrNull(30_000) {
            runCatching { incidentReport(data, now, now.toLocalDate().plusDays(1).atStartOfDay()) }.getOrNull()
        }
        if (fresh != null) saveIncidents(context, fresh)
        fresh ?: cached
    }
    lines += incidents.lines

    val headline = when (plan.mode) {
        WearMode.OUT -> plan.block?.let { blockHeadline(data, it, now.toLocalDate()) } ?: "💼 Hoy"
        WearMode.HOME -> "🏠 En casa"
        WearMode.NIGHT -> "😴 A dormir"
    }
    val tomorrowDate = now.toLocalDate().plusDays(1)
    val tomorrowHead = blocksOn(data, tomorrowDate).firstOrNull()?.let { blockHeadline(data, it, tomorrowDate) } ?: "🏠 Mañana en casa"
    val tomorrow = withTimeoutOrNull(12_000) { tomorrowText(data, now) }
    val tomorrowOutfit = if (night) withTimeoutOrNull(12_000) { runCatching { tomorrowOutfitText(data, now) }.getOrNull() } else null
    return WState(data, plan, outfit, ctx, combo, lines, incidents.ok, headline, tomorrowHead, tomorrow, tomorrowOutfit, Sensitivity.get(context), commute?.short,
        now.format(DateTimeFormatter.ofPattern("HH:mm")))
}

class WearWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Al refrescar por completo (alarma o toque en la cabecera) se vuelven a consultar las incidencias
        L.load(context)
        val full = WidgetFlags.forceRefresh
        WidgetFlags.forceRefresh = false
        val st = loadState(context, full)
        WidgetTick.schedule(context, st.data)
        provideContent { WidgetContent(st) }
    }
}

// Programa una actualización justo cuando cambia el momento del día (sin necesitar permiso de alarmas exactas)
object WidgetTick {
    fun schedule(context: Context, data: AppData) {
        val at = nextTransition(data, LocalDateTime.now()).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pi = android.app.PendingIntent.getBroadcast(
            context, 7101, android.content.Intent(context, WidgetTickReceiver::class.java),
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            context.getSystemService(android.app.AlarmManager::class.java)
                .setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, at, pi)
        }
    }
}

class WidgetTickReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: android.content.Intent) {
        val pending = goAsync()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
            try {
                WidgetFlags.forceRefresh = true
                WearWidget().updateAll(context)
            } finally {
                pending.finish()
            }
        }
    }
}

object WidgetFlags { @Volatile var forceRefresh = false }

class WearWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WearWidget()
}

// Pasar a la siguiente opción de la capa de arriba, la base o el abrigo (ninguna → fino → grueso …)
class NextCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val slot = parameters[SlotKey]?.let { runCatching { Slot.valueOf(it) }.getOrNull() } ?: return
        val data = AppStorage(context).load()
        val wear = WearState(context)
        val w = effectiveWardrobe(data)
        val plan = wearPlan(data, LocalDateTime.now())
        val outfit = wear.outfit(data)
        val options: List<Garment?> = when (slot) {
            Slot.UPPER -> {
                val allowed = allowedUpper(outfit[Slot.BASE]?.kind, plan.kind)
                listOf<Garment?>(null) + w.filter { it.kind in allowed }.sortedBy { it.kind.ordinal * 10 + (it.thickness?.ordinal ?: 0) }
            }
            Slot.COAT -> listOf<Garment?>(null) + w.filter { it.kind == GarmentKind.ABRIGO }.sortedBy { it.thickness?.ordinal ?: 0 }
            Slot.BASE -> w.filter { it.kind in allowedBase(plan.kind) }.sortedBy { it.kind.ordinal }
            else -> emptyList()
        }
        if (options.isNotEmpty()) {
            val cur = options.indexOfFirst { it?.id == wear.get(slot) }
            wear.set(slot, options[(cur + 1) % options.size]?.id)
            if (slot == Slot.COAT) wear.coatManual = true
        }
        WearWidget().update(context, glanceId)
    }
}

// "Hoy pasé frío / calor": corrige la sensación térmica de ahí en adelante
class FeelCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val d = parameters[IdKey]?.toDoubleOrNull() ?: return
        Sensitivity.add(context, d)
        WearState(context).resetKey()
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
private val DARK = ColorProvider(Color(0xFF3E2A1E))

private fun ts(size: Int, bold: Boolean = false, c: ColorProvider = WHITE) =
    TextStyle(color = c, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)

@Composable
private fun Pic(res: Int, tint: ColorProvider, size: Int) {
    Image(ImageProvider(res), null, GlanceModifier.size(size.dp), colorFilter = ColorFilter.tint(tint))
}

// Dibujo con sus propios colores (pijama, gorro, osito)
@Composable
private fun PicRaw(res: Int, size: Int) {
    Image(ImageProvider(res), null, GlanceModifier.size(size.dp))
}

private fun tintOf(g: Garment?) = g?.let { ColorProvider(Color(it.color)) }
private fun sc(v: Int, k: Float) = (v * k).toInt().coerceAtLeast(1)

// El muñeco: pantalón y zapatos siempre, y encima base, capa y abrigo. k = escala (1 = 84x132 dp)
@Composable
private fun Avatar(o: Map<Slot, Garment?>, k: Float, face: Int = R.drawable.g_cara) {
    Box(GlanceModifier.size(sc(84, k).dp, sc(132, k).dp)) {
        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            o[Slot.SHOES]?.let { Pic(it.kind.iconRes, tintOf(it)!!, sc(44, k)) }
        }
        Box(GlanceModifier.fillMaxSize().padding(bottom = sc(16, k).dp), contentAlignment = Alignment.BottomCenter) {
            val legs = o[Slot.LEGS]
            if (legs != null) Pic(legs.kind.iconRes, tintOf(legs)!!, sc(58, k))
        }
        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { Pic(R.drawable.g_head, SKIN, sc(34, k)) }
        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { PicRaw(face, sc(34, k)) }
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

// El muñeco en pijama a rayas, con gorrito y un osito de peluche
@Composable
private fun AvatarNight(k: Float) {
    Box(GlanceModifier.size(sc(84, k).dp, sc(132, k).dp)) {
        Box(GlanceModifier.fillMaxSize().padding(bottom = sc(8, k).dp), contentAlignment = Alignment.BottomCenter) { PicRaw(R.drawable.g_pijama_legs, sc(66, k)) }
        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { Pic(R.drawable.g_head, SKIN, sc(34, k)) }
        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { PicRaw(R.drawable.g_gorro, sc(34, k)) }
        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { PicRaw(R.drawable.g_cara, sc(34, k)) }
        Box(GlanceModifier.fillMaxSize().padding(top = sc(10, k).dp), contentAlignment = Alignment.TopCenter) { PicRaw(R.drawable.g_pijama_top, sc(66, k)) }
        Box(GlanceModifier.fillMaxSize().padding(top = sc(58, k).dp), contentAlignment = Alignment.TopEnd) { PicRaw(R.drawable.g_osito, sc(30, k)) }
    }
}

private fun short(g: Garment): String = garmentName(g.kind, g.thickness, capital = true)

// Una prenda del dibujo de hoy; al tocarla pasa a la siguiente opción
@Composable
private fun OutfitIcon(g: Garment?, slot: Slot, size: Int) {
    val mod = GlanceModifier.size(size.dp).cornerRadius(10.dp).background(Color(0x1AFFFFFF))
        .clickable(actionRunCallback<NextCallback>(actionParametersOf(SlotKey to slot.name)))
    Box(mod, contentAlignment = Alignment.Center) {
        if (g != null) Pic(g.kind.iconRes, tintOf(g)!!, size - 4)
        else Text("–", style = ts(14, c = SOFT))
    }
}

@Composable
private fun FeelButton(label: String, delta: String, modifier: GlanceModifier) {
    Box(
        modifier.fillMaxHeight().cornerRadius(16.dp).background(Color(0x33FFFFFF))
            .clickable(actionRunCallback<FeelCallback>(actionParametersOf(IdKey to delta))),
        contentAlignment = Alignment.Center
    ) { Text(label, style = ts(15, true), maxLines = 1) }
}

@Composable
private fun WidgetContent(st: WState) {
    val size = LocalSize.current
    val ctx = st.ctx
    val mode = st.plan.mode
    // El muñeco ocupa el alto del widget salvo la franja de avisos (20 %)
    val feelBar = mode != WearMode.OUT
    val barH = size.height * 0.20f
    val mainH = size.height * 0.78f - 16.dp - (if (feelBar) barH else 0.dp)
    val k = minOf(mainH.value / 132f, size.width.value * 0.50f / 84f).coerceIn(0.6f, 2.4f)
    val rightW = size.width.value - 16f - 84f * k - 8f
    val icon = ((rightW - 20f) / 3f).toInt().coerceIn(26, 46)

    val base = st.outfit[Slot.BASE]
    val upper = st.outfit[Slot.UPPER]
    val coat = st.outfit[Slot.COAT]
    val worn = listOfNotNull(base, upper, coat).joinToString(" + ") { short(it) }
    val weatherLabel = if (mode == WearMode.OUT) "Hoy" else "Resto de hoy"

    Column(GlanceModifier.fillMaxSize().background(Color(0xE61E2A32)).cornerRadius(20.dp).padding(8.dp)) {
        Row(GlanceModifier.fillMaxWidth().height(mainH)) {
            val face = when {
                ctx != null && ctx.minFeel <= 5 -> R.drawable.g_cara_frio
                ctx != null && ctx.maxFeel >= 28 -> R.drawable.g_cara_calor
                else -> R.drawable.g_cara
            }
            if (mode == WearMode.NIGHT) AvatarNight(k) else Avatar(st.outfit, k, face)
            Spacer(GlanceModifier.width(8.dp))
            Column(GlanceModifier.defaultWeight().fillMaxHeight()) {
                Column(GlanceModifier.fillMaxWidth().clickable(actionRunCallback<RefreshCallback>())) {
                    Text(st.headline, style = ts(12, true), maxLines = 2)
                    if (mode != WearMode.NIGHT) Text(
                        if (ctx == null) "Sin datos del tiempo" else "$weatherLabel: 🌡 ${ctx.minFeel.toInt()}°" + tr(" a ", " to ", " bis ") + "${ctx.maxFeel.toInt()}°  ☂ ${ctx.maxRain}%",
                        style = ts(10, c = SOFT), maxLines = 2
                    )
                    if (st.sens != 0.0) Text("🎚 Ajuste personal: ${"%+.0f".format(java.util.Locale.US, -st.sens)}° a la sensación", style = ts(10, true, WARN), maxLines = 2)
                    Text("Mañana: " + (if (mode == WearMode.NIGHT) st.tomorrowHead else ""), style = ts(10, true, c = SOFT), maxLines = 2)
                    st.tomorrow?.let { Text(it, style = ts(10, c = SOFT), maxLines = 2) }
                    Text("↻ ${st.time}", style = ts(8, c = SOFT))
                }
                Spacer(GlanceModifier.defaultWeight())
                if (mode == WearMode.NIGHT) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PicRaw(R.drawable.g_pijama_top, icon); Text(" ", style = ts(12))
                        PicRaw(R.drawable.g_gorro, icon); Text(" ", style = ts(12))
                        PicRaw(R.drawable.g_osito, icon)
                    }
                    Spacer(GlanceModifier.height(3.dp))
                    Text("Pijama a rayas, gorrito y osito", style = ts(10, true), maxLines = 2)
                    st.tomorrowOutfit?.let { Text("👕 Mañana: $it", style = ts(9, c = SOFT), maxLines = 3) }
                } else {
                    // Ropa de hoy en dibujo
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutfitIcon(base, Slot.BASE, icon)
                        Text(" + ", style = ts(12, true))
                        OutfitIcon(upper, Slot.UPPER, icon)
                        if (mode == WearMode.OUT) {
                            Text(" + ", style = ts(12, true))
                            OutfitIcon(coat, Slot.COAT, icon)
                        }
                    }
                    Spacer(GlanceModifier.height(3.dp))
                    Text(
                        when {
                            worn.isEmpty() -> "Añade prendas en Mi armario"
                            mode == WearMode.HOME -> "En casa, cómodo: $worn"
                            else -> worn
                        },
                        style = ts(10, true), maxLines = 3
                    )
                    st.combo.second?.let { Text("o: $it", style = ts(8, c = SOFT), maxLines = 2) }
                }
                Spacer(GlanceModifier.defaultWeight())
            }
        }
        if (feelBar) {
            // Botones grandes (20 % del alto, todo el ancho entre los dos) justo encima de los avisos
            Row(GlanceModifier.fillMaxWidth().height(barH)) {
                FeelButton("🥶 Pasé frío", "1", GlanceModifier.defaultWeight())
                Spacer(GlanceModifier.width(6.dp))
                FeelButton("🥵 Pasé calor", "-1", GlanceModifier.defaultWeight())
            }
        }
        Spacer(GlanceModifier.height(4.dp))
        // Abajo: avisos
        Column(GlanceModifier.fillMaxWidth().defaultWeight()) {
            st.commute?.let { Text(it, style = ts(10, true), maxLines = 1) }
            if (st.lines.isEmpty()) {
                Text("✅ Nada que avisar", style = ts(14, true, GOOD), maxLines = 1)
                Text(
                    if (st.ok.isEmpty()) "Sin trayectos que comprobar" else st.ok.joinToString(" · ").replaceFirstChar { it.uppercase() },
                    style = ts(9, c = SOFT), maxLines = 2
                )
            } else {
                st.lines.take(if (st.commute != null) 2 else 3).forEach {
                    Text(it, GlanceModifier.fillMaxWidth(), style = ts(9, c = if (it.startsWith("⚠") || it.startsWith("❔") || it.startsWith("⏰")) WARN else WHITE), maxLines = 2)
                }
            }
        }
    }
}
