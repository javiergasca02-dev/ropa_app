package com.example.ropatiempo

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.LocalContext
import androidx.glance.layout.ContentScale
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
    val time: String,
    val ext: WExt = WExt(),
    val sleepy: Boolean = false,
    val alarmLine: String? = null,
    val alarmSet: Boolean = false,
    val occasion: Occasion = Occasion.PASEO,
    val photo: android.graphics.Bitmap? = null,   // el conjunto montado con tus prendas (null: se dibuja el muñeco)
    val backdrop: android.graphics.Bitmap? = null // el escenario de la ocasión
)

// Extras: tiempo ahora y mañana, amanecer y atardecer, fase del día para el fondo y eventos cercanos
private class WExt(
    val nowCode: Int? = null,
    val nowTemp: Double? = null,
    val tomorrowCode: Int? = null,
    val sunrise: LocalDateTime? = null,
    val sunset: LocalDateTime? = null,
    val phase: Int = 1,
    val events: List<String> = emptyList()
)

private val PHASES = listOf("MORNING", "DAY", "SUNSET", "NIGHT")

private fun phaseOf(now: LocalDateTime, sunrise: LocalDateTime?, sunset: LocalDateTime?): Int {
    val sr = sunrise?.takeIf { it.toLocalDate() == now.toLocalDate() } ?: now.toLocalDate().atTime(8, 0)
    val ss = sunset?.takeIf { it.toLocalDate() == now.toLocalDate() } ?: now.toLocalDate().atTime(18, 0)
    return when {
        now.isBefore(sr.minusMinutes(40)) || now.isAfter(ss.plusMinutes(50)) -> 3
        now.isBefore(sr.plusHours(3)) -> 0
        now.isAfter(ss.minusHours(2)) -> 2
        else -> 1
    }
}

private fun bgOf(phase: Int) = when (phase) {
    0 -> R.drawable.bg_manana
    2 -> R.drawable.bg_tarde
    3 -> R.drawable.bg_noche
    else -> R.drawable.bg_dia
}

private fun severity(code: Int) = when (code) {
    in 95..99 -> 7; in 71..77, in 85..86 -> 6; in 61..67, in 80..82 -> 5; in 51..57 -> 4; 45, 48 -> 3; 3 -> 2; 2 -> 1; else -> 0
}

private fun weatherWord(code: Int) = when (code) {
    0, 1 -> tr("Despejado", "Clear", "Klar")
    2 -> tr("Poco nuboso", "Partly cloudy", "Teils bewölkt")
    45, 48 -> tr("Niebla", "Fog", "Nebel")
    in 51..57 -> tr("Llovizna", "Drizzle", "Nieselregen")
    in 61..67, in 80..82 -> tr("Lluvia", "Rain", "Regen")
    in 71..77, in 85..86 -> tr("Nieve", "Snow", "Schnee")
    in 95..99 -> tr("Tormenta", "Thunderstorm", "Gewitter")
    else -> tr("Nublado", "Cloudy", "Bewölkt")
}

private fun blockHeadline(data: AppData, block: ScheduleBlock, date: java.time.LocalDate): String {
    val place = placeAt(data, date, block.fromHour).name
    return headlineFor(occasionOf(block, date, data.wardrobe.any { it.kind == GarmentKind.AMERICANA }), place, block)
}

private fun headlineFor(o: Occasion, place: String, block: ScheduleBlock) =
    "${o.emoji} ${o.label} · $place, " + tr("de ${block.fromHour} a ${block.toHour} h", "${block.fromHour} to ${block.toHour}", "von ${block.fromHour} bis ${block.toHour} Uhr")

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
    Photos.loadPairs(context)
    val today = todayLook(context, data, now)
    val plan = today.plan
    val night = plan.mode == WearMode.NIGHT
    val out = plan.mode == WearMode.OUT
    val outdoor = !night   // fuera de casa o por la calle de tu zona
    val ctx = today.ctx
    val outfit = today.outfit
    var missingLine: String? = null
    if (outdoor && ctx != null && !today.manual) {
        val layers = Recommender.layers(plan.occasion, ctx, data.clothing)
        val wear = WearState(context)
        if (layers.upper != null && outfit[Slot.UPPER] == null && !wear.upperManual && !plan.occasion.suit && plan.occasion != Occasion.CATERING && !plan.occasion.sport)
            missingLine = "🧶 " + tr("Con este frío toca jersey, forro o sudadera, pero no tienes ninguno: añádelo en Mi armario", "A jumper, fleece or hoodie is due, but you own none: add one in My wardrobe", "Pulli, Fleece oder Hoodie wäre dran, aber du hast keinen: im Kleiderschrank ergänzen")
        else if (layers.coat != null && outfit[Slot.COAT] == null && !wear.coatManual)
            missingLine = "🧥 " + tr("Toca abrigo, pero no tienes ninguno en Mi armario", "A coat is due, but you own none in My wardrobe", "Ein Mantel wäre dran, aber du hast keinen im Kleiderschrank")
    }
    val combo: Pair<String?, String?> = null to null

    val lines = mutableListOf<String>()
    if (commute != null) {
        alarmAdvice(context, commute, now)?.let { lines += it }
        if (commute.needsChoice) lines += "🔀 " + tr("Hay rutas parecidas: elige una en ☰ > Próximo trayecto", "Similar routes: choose one in ☰ > Next trip", "Ähnliche Routen: wähle eine unter ☰ > Nächste Fahrt")
    } else wakeReminder(context, data, now)?.let { lines += it }
    if (ctx != null && outdoor) {
        if (ctx.maxRain >= data.clothing.rainAbove) {
            val rainHour = ctx.firstRainTime?.substringBefore(':')?.toIntOrNull()
            val back = plan.block?.let { rainHour != null && rainHour >= it.toHour } == true
            lines += (if (back) "☂️ Paraguas para la vuelta" else "☂️ Paraguas") + ": lluvia ${ctx.maxRain}% desde las ${ctx.firstRainTime}"
        }
    }
    if (ctx != null && out) {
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
    missingLine?.let { lines += it }
    if (plan.bag.isNotEmpty()) lines += "🎒 " + tr("En la mochila, la ropa de", "In your bag, clothes for", "In der Tasche, Kleidung für") + " ${plan.bag.joinToString(", ") { it.label.lowercase() }}"
    lines += incidents.lines

    // Dormir: con la tele apagada si ya pasan de las 23 h o faltan menos de 8 h para la alarma
    val nextAlarm = runCatching {
        context.getSystemService(android.app.AlarmManager::class.java).nextAlarmClock
            ?.let { LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(it.triggerTime), java.time.ZoneId.systemDefault()) }
    }.getOrNull()
    val sleepy = night && (now.hour >= 23 || now.hour < 6 ||
        (nextAlarm != null && java.time.Duration.between(now, nextAlarm).toMinutes() in 0..479))
    val wakeSuggest = commute?.wake?.takeIf { it.isAfter(now) && it.isBefore(now.plusHours(20)) }
    val alarmLine = if (nextAlarm == null)
        "⏰ " + tr("Pon la alarma antes de dormir", "Set your alarm before bed", "Stelle den Wecker vor dem Schlafen") +
            (wakeSuggest?.let { " (" + tr("a las", "for", "auf") + " ${it.format(hm)})" } ?: "")
    else "✅ " + tr("Alarma puesta a las", "Alarm set for", "Wecker gestellt auf") + " ${nextAlarm.format(hm)}"
    val headline = when (plan.mode) {
        WearMode.OUT -> plan.block?.let { headlineFor(plan.occasion, placeAt(data, now.toLocalDate(), it.fromHour).name, it) } ?: "🔀 ${today.occasion.emoji} ${today.occasion.label}"
        WearMode.HOME -> (if (now.hour >= 13) "🍺 " else "🚶 ") + tr("Por tu zona", "Around your neighbourhood", "In deiner Gegend")
        WearMode.NIGHT -> if (sleepy) "😴 " + tr("Hora de dormir", "Time to sleep", "Zeit zum Schlafen") else "📺 " + tr("Noche en casa", "Evening at home", "Abend zu Hause")
    }
    val tomorrowDate = now.toLocalDate().plusDays(1)
    val tomorrowHead = blocksOn(data, tomorrowDate).firstOrNull()?.let { blockHeadline(data, it, tomorrowDate) } ?: "🏠 Mañana en casa"
    val tomorrow = withTimeoutOrNull(12_000) { tomorrowText(data, now) }
    val tomorrowOutfit = if (night) withTimeoutOrNull(12_000) { runCatching { tomorrowOutfitText(data, now, context) }.getOrNull() } else null
    // Tiempo ahora y mañana, sol y eventos
    val tomorrowBlocks = blocksOn(data, tomorrowDate)
    val tomorrowPlace = if (tomorrowBlocks.isEmpty()) homePlace(data) else placeAt(data, tomorrowDate, tomorrowBlocks.first().fromHour)
    val pw = withTimeoutOrNull(12_000) { runCatching { weatherFor(plan.place) }.getOrNull() }
    val afterSunset = pw?.sunset?.getOrNull(0)?.let { now.isAfter(it) } == true
    val di = if (afterSunset) 1 else 0
    val sunrise = pw?.sunrise?.getOrNull(di)
    val sunset = pw?.sunset?.getOrNull(di)
    val eventReport = withTimeoutOrNull(45_000) {
        runCatching { nearbyEvents(context, listOf(plan.place, tomorrowPlace, homePlace(data)), now) }.getOrNull()
    }
    val ext = WExt(
        nowCode = pw?.now?.current?.weatherCode, nowTemp = pw?.now?.current?.feelsLike,
        sunrise = sunrise, sunset = sunset,
        phase = phaseOf(now, pw?.sunrise?.getOrNull(0), pw?.sunset?.getOrNull(0)),
        events = eventReport?.lines.orEmpty()
    )
    val okAll = incidents.ok + (if (eventReport != null && eventReport.checked && eventReport.lines.isEmpty()) listOf(tr("sin eventos en tus sitios", "no events at your places", "keine Veranstaltungen an deinen Orten")) else emptyList())
    val photo = if (night || !WidgetStyle.photos(context)) null else runCatching { OutfitImage.small(context, outfit, today.tucked, 430) }.getOrNull()
    val backdrop = if (photo == null) null else OutfitImage.scene(context, today.occasion, 2)
    return WState(data, plan, outfit, ctx, combo, lines, okAll, headline, tomorrowHead, tomorrow, tomorrowOutfit, Sensitivity.get(context), commute?.short,
        now.format(DateTimeFormatter.ofPattern("HH:mm")), ext, sleepy, alarmLine, nextAlarm != null, today.occasion, photo, backdrop)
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
        val o = (if (wear.hasOverride(java.time.LocalDate.now())) wear.occasion else null) ?: wearPlan(data, LocalDateTime.now()).occasion
        val ctx = wear.lastContext(o.kind)
        val outfit = wear.outfit(data)
        // Las camisas, camisetas y polos que aún no han tenido tiempo de lavarse no salen (si no queda otra, sí)
        val mem = wear.memory(java.time.LocalDate.now())
        val all = Recommender.candidates(data, slot, o, ctx, java.time.LocalDate.now()).let { l -> l.filter { !mem.dirty(it) }.ifEmpty { l } }
        val options: List<Garment?> = when (slot) {
            Slot.UPPER -> listOf<Garment?>(null) + all.sortedBy { it.kind.ordinal * 10 + (it.thickness?.ordinal ?: 0) }
            Slot.COAT -> listOf<Garment?>(null) + all.sortedBy { it.thickness?.ordinal ?: 0 }
            Slot.BASE -> all.filter { b -> Recommender.goesOver(b, outfit[Slot.UPPER]) }.sortedBy { it.kind.ordinal }
            else -> all
        }
        if (options.isNotEmpty()) {
            val cur = options.indexOfFirst { it?.id == wear.get(slot) }
            wear.set(slot, options[(cur + 1) % options.size]?.id)
            if (slot == Slot.COAT) wear.coatManual = true
            if (slot == Slot.UPPER) {
                wear.upperManual = true
                // Si lo de debajo no pega con la capa nueva (camisa con sudadera, por ejemplo), se cambia también
                val u = wear.outfit(data)[Slot.UPPER]; val b = outfit[Slot.BASE]
                if (b == null || !Recommender.goesOver(b, u) || (u == null && b.id.startsWith("def-"))) {
                    val bases = Recommender.candidates(data, Slot.BASE, o, ctx, java.time.LocalDate.now()).sortedBy { mem.dirty(it) }
                    wear.set(Slot.BASE, (bases.firstOrNull { Recommender.goesOver(it, u) } ?: genericWardrobe().firstOrNull { it.slot == Slot.BASE && Recommender.goesOver(it, u) })?.id)
                }
            }
            wear.relog()
        }
        WearWidget().update(context, glanceId)
    }
}

// Otro conjunto distinto para la misma ocasión
class AnotherCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Photos.loadPairs(context)
        runCatching { todayLook(context, AppStorage(context).load(), LocalDateTime.now(), another = true) }
        WearWidget().update(context, glanceId)
    }
}

// Cómo se ve el conjunto en el widget: con tus prendas reales o con el muñeco
object WidgetStyle {
    private fun p(c: Context) = c.getSharedPreferences("ropatiempo_widget", Context.MODE_PRIVATE)
    fun photos(c: Context) = p(c).getBoolean("photos", true)
    fun setPhotos(c: Context, v: Boolean) { p(c).edit().putBoolean("photos", v).apply() }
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

// Escala del texto del widget (un poco mayor cuanto más ancho es)
private var TS = 1.12f

private fun ts(size: Int, bold: Boolean = false, c: ColorProvider = WHITE) =
    TextStyle(color = c, fontSize = (size * TS).sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)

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

@Composable
private fun PicRawWH(res: Int, w: Int, h: Int) {
    Image(ImageProvider(res), null, GlanceModifier.size(w.dp, h.dp))
}

// Colores fijos de cada prenda: combinan entre sí y se distingue el jersey fino (ajustado, celeste) del grueso (redondo, ladrillo)
private val WHITE_TOP = ColorProvider(Color(0xFFF4F4F4))
private val POLO_TOP = ColorProvider(Color(0xFFFFFFFF))
private val CAMISA_TOP = ColorProvider(Color(0xFFBBD7F0))
private val CUELLO_TOP = ColorProvider(Color(0xFFE6D8B8))
private val FORRO_FINO = ColorProvider(Color(0xFF9CCB9F))
private val FORRO_GRUESO = ColorProvider(Color(0xFF2F5F34))
private val SUDADERA_FINO = ColorProvider(Color(0xFFC3CCD6))
private val SUDADERA_GRUESA = ColorProvider(Color(0xFF4F5B68))
private val ORANGE = ColorProvider(Color(0xFFFFA040))
private val SKYBLUE = ColorProvider(Color(0xFF8CC8FF))

private fun baseTint(g: Garment) = when (g.kind) {
    GarmentKind.POLO -> POLO_TOP
    GarmentKind.CAMISA -> CAMISA_TOP
    else -> WHITE_TOP
}

private fun upperRaw(g: Garment): Int? = when (g.kind) {
    GarmentKind.JERSEY -> if (g.thickness == Thickness.GRUESO) R.drawable.g_jersey_grueso else R.drawable.g_jersey_fino
    else -> null
}

private fun upperTint(g: Garment): ColorProvider {
    val grueso = g.thickness == Thickness.GRUESO
    return when (g.kind) {
        GarmentKind.CUELLO_VUELTO -> CUELLO_TOP
        GarmentKind.FORRO -> if (grueso) FORRO_GRUESO else FORRO_FINO
        else -> if (grueso) SUDADERA_GRUESA else SUDADERA_FINO
    }
}

// Las prendas gruesas se dibujan bastante más grandes y redondas que las finas (un poco exagerado a propósito)
private fun upperSize(g: Garment, k: Float) = sc(if (g.thickness == Thickness.GRUESO) 78 else 60, k)

private fun legsRes(g: Garment?) = when (g?.kind) {
    GarmentKind.CHANDAL -> R.drawable.g_chandal_av
    GarmentKind.CORTO -> R.drawable.g_cargo_corto
    else -> R.drawable.g_cargo
}

// El abrigo se cuelga al lado del muñeco, nunca puesto, para ver el jersey: grueso negro con capucha, fino azul sin capucha
private fun coatRes(g: Garment) = if (g.thickness == Thickness.GRUESO) R.drawable.g_abrigo_grueso else R.drawable.g_abrigo_fino

// Cabeza con pelo marrón, orejas y cuello
@Composable
private fun Head(k: Float, face: Int, cap: Boolean = false, mark: Int? = null, hat: Boolean = false) {
    Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { Pic(R.drawable.g_head, SKIN, sc(48, k)) }
    Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { PicRaw(R.drawable.g_pelo, sc(48, k)) }
    if (cap) Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { PicRaw(R.drawable.g_gorro, sc(48, k)) }
    if (hat) Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { PicRaw(R.drawable.g_casco, sc(48, k)) }
    Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { PicRaw(face, sc(48, k)) }
    if (mark != null) Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { PicRaw(mark, sc(48, k)) }
}

// Zapatos marrones: el izquierdo mira a la izquierda y el derecho a la derecha
@Composable
private fun Shoes(k: Float) {
    Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Row {
            PicRawWH(R.drawable.g_zapato_izq, sc(18, k), sc(9, k))
            PicRawWH(R.drawable.g_zapato_der, sc(18, k), sc(9, k))
        }
    }
}

// Escenas del muñeco: trabajando en el radar (portátil y casco), por la calle con una cerveza, o solo
private enum class Scene { NONE, WORK, BEER }

// El muñeco: pantalón cargo, zapatos, camiseta/jersey; el abrigo cuelga aparte, a su derecha. k = escala (1 = 84x132 dp)
@Composable
private fun Avatar(o: Map<Slot, Garment?>, k: Float, mark: Int? = null, scene: Scene = Scene.NONE) {
    Box(GlanceModifier.size(sc(84, k).dp, sc(132, k).dp)) {
        Shoes(k)
        Box(GlanceModifier.fillMaxSize().padding(top = sc(70, k).dp), contentAlignment = Alignment.TopCenter) {
            PicRaw(legsRes(o[Slot.LEGS]), sc(60, k))
        }
        Box(GlanceModifier.fillMaxSize().padding(top = sc(22, k).dp), contentAlignment = Alignment.TopCenter) {
            o[Slot.BASE]?.let { Pic(it.kind.iconRes, baseTint(it), sc(60, k)) }
        }
        Box(GlanceModifier.fillMaxSize().padding(top = sc(20, k).dp), contentAlignment = Alignment.TopCenter) {
            o[Slot.UPPER]?.let { u ->
                val raw = upperRaw(u)
                if (raw != null) PicRaw(raw, upperSize(u, k)) else Pic(u.kind.iconRes, upperTint(u), upperSize(u, k))
            }
        }
        Head(k, R.drawable.g_cara, mark = mark, hat = scene == Scene.WORK)
        if (scene == Scene.WORK) Box(GlanceModifier.fillMaxSize().padding(top = sc(72, k).dp), contentAlignment = Alignment.TopStart) {
            PicRaw(R.drawable.g_portatil, sc(40, k))
        }
        if (scene == Scene.BEER) Box(GlanceModifier.fillMaxSize().padding(top = sc(62, k).dp), contentAlignment = Alignment.TopEnd) {
            PicRaw(R.drawable.g_cerveza, sc(34, k))
        }
    }
}

// El muñeco en pijama a rayas, con gorrito y un osito de peluche
@Composable
private fun AvatarNight(k: Float) {
    Box(GlanceModifier.size(sc(84, k).dp, sc(132, k).dp)) {
        Box(GlanceModifier.fillMaxSize().padding(top = sc(70, k).dp), contentAlignment = Alignment.TopCenter) { PicRaw(R.drawable.g_pijama_legs, sc(60, k)) }
        Box(GlanceModifier.fillMaxSize().padding(top = sc(20, k).dp), contentAlignment = Alignment.TopCenter) { PicRaw(R.drawable.g_pijama_top, sc(66, k)) }
        Head(k, R.drawable.g_cara, cap = true)
        Box(GlanceModifier.fillMaxSize().padding(top = sc(76, k).dp), contentAlignment = Alignment.TopEnd) { PicRaw(R.drawable.g_osito, sc(30, k)) }
    }
}

// La prenda con los mismos colores que lleva el muñeco
@Composable
private fun GarmentPic(g: Garment, size: Int) {
    val ctx = LocalContext.current
    val photo = Photos.load(ctx, g.photo, 192)
    if (photo != null) {
        Image(ImageProvider(photo), null, GlanceModifier.size(size.dp).cornerRadius(8.dp))
        return
    }
    when (g.slot) {
        Slot.BASE -> Pic(g.kind.iconRes, baseTint(g), size)
        Slot.UPPER -> upperRaw(g)?.let { PicRaw(it, size) } ?: Pic(g.kind.iconRes, upperTint(g), size)
        Slot.COAT -> PicRaw(coatRes(g), size)
        Slot.LEGS -> PicRaw(legsRes(g), size)
        else -> Pic(g.kind.iconRes, tintOf(g)!!, size)
    }
}

private fun short(g: Garment): String = garmentName(g.kind, g.thickness, capital = true)

// Una prenda del resumen, con los colores del muñeco y su grosor bien visible; al tocarla pasa a la siguiente opción
@Composable
private fun SummaryItem(g: Garment?, slot: Slot, modifier: GlanceModifier, iconSize: Int) {
    Column(
        modifier.fillMaxHeight().cornerRadius(12.dp).background(Color(0x1FFFFFFF))
            .clickable(actionRunCallback<NextCallback>(actionParametersOf(SlotKey to slot.name))),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (g != null) {
            GarmentPic(g, iconSize)
            Text(garmentName(g.kind, null, capital = true), style = ts(10, true), maxLines = 1)
            g.thickness?.takeIf { it != Thickness.MEDIO }?.let { th ->
                Text(T(th.label).uppercase(), style = ts(11, true, if (th == Thickness.GRUESO) ORANGE else SKYBLUE), maxLines = 1)
            }
        } else {
            Text("–", style = ts(16, true, SOFT))
            Text(
                when (slot) {
                    Slot.COAT -> tr("Sin abrigo", "No coat", "Kein Mantel")
                    Slot.UPPER -> tr("Sin capa", "No layer", "Keine Schicht")
                    else -> tr("Sin base", "No base", "Keine Basis")
                },
                style = ts(10, c = SOFT), maxLines = 1
            )
        }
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

// Al tocar el widget se abre la app en la pantalla que corresponde (ropatiempo://open/<destino>)
private fun openIntent(context: Context, target: String) =
    Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setData(Uri.parse("ropatiempo://open/$target"))

@Composable
private fun WidgetContent(st: WState) {
    val size = LocalSize.current
    val context = LocalContext.current
    val ctx = st.ctx
    val mode = st.plan.mode
    val ext = st.ext
    val night = mode == WearMode.NIGHT
    val darkSky = ext.phase == 3
    val feelBar = mode == WearMode.HOME
    fun open(target: String) = actionStartActivity(openIntent(context, target))
    val H = size.height - 16.dp
    val innerW = size.width.value - 16f - 12f
    val todayLabel = when { night -> tr("Esta noche", "Tonight", "Heute Nacht"); mode == WearMode.OUT -> tr("Hoy", "Today", "Heute"); else -> tr("Ahora", "Now", "Jetzt") }
    val feelTxt = if (ctx == null || night) "" else "  🌡 ${ctx.minFeel.toInt()}°" + tr(" a ", " to ", " bis ") + "${ctx.maxFeel.toInt()}°  ☂ ${ctx.maxRain}%"
    val todayTxt = "$todayLabel: ${st.headline}$feelTxt"
    val tomorrowTxt = tr("Mañana", "Tomorrow", "Morgen") + ": ${st.tomorrowHead}  ${st.tomorrow.orEmpty()}"
    val sensTxt = if (st.sens != 0.0) "🎚 Ajuste personal: ${"%+.0f".format(java.util.Locale.US, -st.sens)}° a la sensación" else null
    val maxLines = if (st.commute != null) 3 else 4
    val bLines = st.lines.take(maxLines)
    val okTxt = if (st.ok.isEmpty()) "Sin trayectos que comprobar" else st.ok.joinToString(" · ").replaceFirstChar { it.uppercase() }
    val evs = ext.events.take(3)
    // Cuántas líneas ocupa un texto a un tamaño dado (los emojis ocupan más)
    fun nl(t: String, sp: Float, w: Float = innerW): Int {
        val perLine = (w / (sp * 0.6f)).coerceAtLeast(8f)
        return kotlin.math.ceil(T(t).length / perLine).toInt().coerceAtLeast(1)
    }
    // Si no cabe, se reduce el texto hasta que el muñeco conserve un mínimo de alto
    var scale = (1.12f * (size.width.value / 330f).coerceIn(0.95f, 1.15f))
    var topH = 0.dp; var bottomH = 0.dp; var avatarH = 0.dp
    val summaryH = maxOf(H * 0.15f, 58.dp)
    val barH = H * 0.11f
    for (step in 0..6) {
        val f = scale
        fun h(t: String, sp: Float) = (nl(t, sp * f) * sp * f * 1.3f)
        val top = h(todayTxt, 11f) + h(tomorrowTxt, 11f) + (sensTxt?.let { h(it, 9f) } ?: 0f) + 8f
        val bot = (st.commute?.let { h(it, 11f) } ?: 0f) +
            (if (bLines.isEmpty()) h("✅ Nada que avisar", 12f) + h(okTxt, 9f) else bLines.sumOf { h(it, 9f).toDouble() }.toFloat()) +
            evs.sumOf { h(it, 9f).toDouble() }.toFloat() + h("🌅 00:00 · 🌇 00:00", 9f) + 14f
        topH = top.dp; bottomH = bot.dp
        avatarH = H - topH - summaryH - (if (feelBar) barH else 0.dp) - bottomH - 20.dp
        if (avatarH.value >= 80f || step == 6) break
        scale *= 0.92f
    }
    TS = scale
    val k = minOf(avatarH.value / 132f, (size.width.value - 16f - 2 * 62f) / 84f).coerceIn(0.5f, 2.4f)
    val sideW = ((size.width.value - 16f - 84f * k) / 2f).coerceAtLeast(40f)
    val icon = (summaryH.value - 30f).toInt().coerceIn(26, 54)
    val mark = when {
        ctx != null && ctx.minFeel <= 5 -> R.drawable.g_marcas_frio
        ctx != null && ctx.maxFeel >= 28 -> R.drawable.g_marcas_calor
        else -> null
    }
    val work = mode == WearMode.OUT && st.plan.kind == PlaceKind.TRABAJO
    val scene = when {
        work -> Scene.WORK
        mode == WearMode.HOME && LocalDateTime.now().hour >= 13 -> Scene.BEER
        else -> Scene.NONE
    }
    val nowEmoji = ext.nowCode?.let { weatherEmoji(it, darkSky) } ?: "🌡️"
    val scrim = Color(0x55000000)
    val coat = st.outfit[Slot.COAT]
    val coatW = minOf(sideW - 6f, 56f * k).coerceAtLeast(34f).toInt()

    Column(GlanceModifier.fillMaxSize().background(ImageProvider(bgOf(ext.phase))).padding(8.dp)) {
        // 1. Dos líneas, a todo el ancho: hoy (abre la app) y mañana (abre el trayecto de mañana)
        Column(GlanceModifier.fillMaxWidth().height(topH + 6.dp).background(scrim).cornerRadius(12.dp).padding(horizontal = 6.dp, vertical = 3.dp)) {
            Text(todayTxt, GlanceModifier.fillMaxWidth().clickable(open("MAIN")), style = ts(11, true))
            Text(tomorrowTxt, GlanceModifier.fillMaxWidth().clickable(open("TRIP_TOMORROW")), style = ts(11, true))
            sensTxt?.let { Text(it, style = ts(9, true, WARN)) }
        }
        // 2. El muñeco; a su derecha el sol (tiempo de ahora) y encima del abrigo que lleva, o la tele por la noche
        Box(GlanceModifier.fillMaxWidth().height(avatarH)) {
            val photo = st.photo
            if (photo != null) st.backdrop?.let { Image(ImageProvider(it), null, GlanceModifier.fillMaxSize().cornerRadius(16.dp), contentScale = ContentScale.Crop) }
            else if (mode == WearMode.HOME) Image(ImageProvider(R.drawable.g_parque), null, GlanceModifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Row(GlanceModifier.fillMaxSize().clickable(open("MAIN")), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!night) ext.nowTemp?.let {
                        Column(GlanceModifier.background(if (photo != null) Color(0x77000000) else Color.Transparent).cornerRadius(12.dp).padding(horizontal = 6.dp, vertical = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${it.toInt()}°", style = ts(22, true), maxLines = 1)
                            Text(tr("ahora", "now", "jetzt"), style = ts(10, c = SOFT), maxLines = 1)
                        }
                    }
                    if (!night) {
                        Spacer(GlanceModifier.height(6.dp))
                        Box(GlanceModifier.background(Color(0x99000000)).cornerRadius(14.dp).padding(horizontal = 8.dp, vertical = 6.dp).clickable(actionRunCallback<AnotherCallback>()), contentAlignment = Alignment.Center) {
                            Text("🔄 " + tr("Otro", "Other", "Neu"), style = ts(11, true), maxLines = 1)
                        }
                    }
                }
                if (night) AvatarNight(k)
                else if (photo != null) Image(ImageProvider(photo), st.occasion.label, GlanceModifier.width((84f * k).coerceAtLeast(avatarH.value * 0.42f).dp).height(avatarH), contentScale = ContentScale.Fit)
                else Avatar(st.outfit, k, mark, scene)
                Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (night) {
                        PicRaw(if (st.sleepy) R.drawable.g_tele_off else R.drawable.g_tele_on, minOf(sideW - 4f, 64f * k).coerceAtLeast(34f).toInt())
                    } else {
                        Text(nowEmoji, style = ts(36), maxLines = 1)
                        val coatPhoto = if (photo != null && coat != null && coat.kind != GarmentKind.AMERICANA) Photos.load(context, coat.photo, 192) else null
                        if (coatPhoto != null) Image(ImageProvider(coatPhoto), coat?.title(), GlanceModifier.size(coatW.dp).cornerRadius(10.dp))
                        else if (coat?.kind != GarmentKind.AMERICANA || photo == null) PicRaw(if (coat != null) coatRes(coat) else R.drawable.g_abrigo_no, coatW)
                    }
                }
            }
        }
        Spacer(GlanceModifier.height(4.dp))
        // 3. Resumen de lo que lleva, con los colores del muñeco
        if (night) {
            Row(GlanceModifier.fillMaxWidth().height(summaryH), verticalAlignment = Alignment.CenterVertically) {
                PicRaw(R.drawable.g_pijama_top, icon); Text(" ", style = ts(12))
                PicRaw(R.drawable.g_gorro, icon); Text(" ", style = ts(12))
                PicRaw(R.drawable.g_osito, icon)
                Spacer(GlanceModifier.width(8.dp))
                Column(GlanceModifier.defaultWeight()) {
                    if (st.sleepy) {
                        Text("😴 " + tr("Hora de dormir", "Time to sleep", "Zeit zum Schlafen"), style = ts(12, true))
                        st.alarmLine?.let {
                            Text(it, GlanceModifier.fillMaxWidth().clickable(actionStartActivity(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS))),
                                style = ts(11, true, if (st.alarmSet) GOOD else WARN))
                        }
                    } else Text("Pijama a rayas, gorrito y osito", style = ts(11, true))
                    st.tomorrowOutfit?.let { Text("👕 Mañana: $it", style = ts(10)) }
                }
            }
        } else {
            Row(GlanceModifier.fillMaxWidth().height(summaryH), verticalAlignment = Alignment.CenterVertically) {
                SummaryItem(st.outfit[Slot.BASE], Slot.BASE, GlanceModifier.defaultWeight(), icon)
                Text(" + ", style = ts(14, true))
                SummaryItem(st.outfit[Slot.UPPER], Slot.UPPER, GlanceModifier.defaultWeight(), icon)
                Text(" + ", style = ts(14, true))
                SummaryItem(st.outfit[Slot.COAT], Slot.COAT, GlanceModifier.defaultWeight(), icon)
            }
        }
        if (feelBar) {
            Spacer(GlanceModifier.height(4.dp))
            Row(GlanceModifier.fillMaxWidth().height(barH)) {
                FeelButton("🥶 Pasé frío", "1", GlanceModifier.defaultWeight())
                Spacer(GlanceModifier.width(6.dp))
                FeelButton("🥵 Pasé calor", "-1", GlanceModifier.defaultWeight())
            }
        }
        Spacer(GlanceModifier.height(4.dp))
        // 4. Abajo: salida y alarma (abre el trayecto), avisos y eventos (abren las incidencias), amanecer / atardecer y recarga
        Column(GlanceModifier.fillMaxWidth().defaultWeight().background(scrim).cornerRadius(12.dp).padding(6.dp)) {
            st.commute?.let { Text(it, GlanceModifier.fillMaxWidth().clickable(open("TRIP")), style = ts(11, true)) }
            if (bLines.isEmpty()) {
                Text("✅ Nada que avisar", GlanceModifier.fillMaxWidth().clickable(open("MAIN_INCIDENTS")), style = ts(12, true, GOOD))
                Text(okTxt, GlanceModifier.fillMaxWidth().clickable(open("MAIN_INCIDENTS")), style = ts(9, c = SOFT))
            } else {
                bLines.forEach {
                    val alarm = it.startsWith("⏰")
                    Text(it, GlanceModifier.fillMaxWidth().clickable(open(if (alarm) "TRIP" else "MAIN_INCIDENTS")),
                        style = ts(9, c = if (it.startsWith("⚠") || it.startsWith("❔") || alarm) WARN else WHITE))
                }
            }
            evs.forEach { Text(it, GlanceModifier.fillMaxWidth().clickable(open("MAIN_INCIDENTS")), style = ts(9, c = WHITE)) }
            Row(GlanceModifier.fillMaxWidth()) {
                if (ext.sunrise != null && ext.sunset != null) Text(
                    "🌅 ${ext.sunrise.format(hm)} · 🌇 ${ext.sunset.format(hm)}",
                    GlanceModifier.defaultWeight(), style = ts(9, c = SOFT), maxLines = 1
                ) else Spacer(GlanceModifier.defaultWeight())
                Text("↻ ${st.time}", GlanceModifier.clickable(actionRunCallback<RefreshCallback>()), style = ts(10, true, SOFT), maxLines = 1)
            }
        }
    }
}
