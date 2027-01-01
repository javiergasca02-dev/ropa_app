package com.example.ropatiempo

import android.content.Context
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.abs

// ---------- Tipos ----------
enum class Slot(val label: String) { BASE("Base"), UPPER("Capa"), COAT("Abrigo"), LEGS("Pantalón"), SHOES("Calzado") }

enum class Thickness(val label: String) { FINO("fino"), MEDIO("medio"), GRUESO("grueso") }

enum class GarmentKind(
    val label: String,
    val slot: Slot,
    val iconRes: Int,
    val hasThickness: Boolean
) {
    CAMISETA("Camiseta", Slot.BASE, R.drawable.g_camiseta, false),
    POLO("Polo", Slot.BASE, R.drawable.g_polo, false),
    CAMISA("Camisa", Slot.BASE, R.drawable.g_camisa, false),
    JERSEY("Jersey", Slot.UPPER, R.drawable.g_jersey, true),
    CUELLO_VUELTO("Cuello vuelto", Slot.UPPER, R.drawable.g_cuello, true),
    FORRO("Forro polar", Slot.UPPER, R.drawable.g_forro, true),
    SUDADERA("Sudadera", Slot.UPPER, R.drawable.g_sudadera, true),
    CHALECO("Chaleco", Slot.UPPER, R.drawable.g_forro, false),
    ABRIGO("Abrigo", Slot.COAT, R.drawable.g_abrigo, true),
    AMERICANA("Americana", Slot.COAT, R.drawable.g_abrigo, false),
    PANTALON("Pantalón largo", Slot.LEGS, R.drawable.g_pantalon, false),
    CHANDAL("Chándal", Slot.LEGS, R.drawable.g_chandal, false),
    CORTO("Pantalón corto", Slot.LEGS, R.drawable.g_corto, false),
    ZAPATILLAS("Zapatillas", Slot.SHOES, R.drawable.g_calzado, false),
    ZAPATOS("Zapatos", Slot.SHOES, R.drawable.g_calzado, false),
    BOTAS("Botas / impermeable", Slot.SHOES, R.drawable.g_botas, false),
    SANDALIAS("Sandalias", Slot.SHOES, R.drawable.g_sandalias, false)
}

// Grosores disponibles de cada tipo: fino o grueso (el cuello vuelto solo existe en medio)
fun GarmentKind.thicknesses(): List<Thickness?> = when {
    this == GarmentKind.CUELLO_VUELTO -> listOf(Thickness.MEDIO)
    hasThickness -> listOf(Thickness.FINO, Thickness.GRUESO)
    else -> listOf(null)
}

const val DEFAULT_COLOR = 0xFFB0BEC5.toInt()   // color neutro: el color es un extra opcional

// Para qué ocasión sirve una prenda: el deporte nunca sale en un trabajo
enum class Formality(val label: String, val emoji: String) {
    DEPORTE("Deporte", "🏃"), CASUAL("Casual", "👟"), TRABAJO("Trabajo", "💼")
}

// Ocasiones en las que se recomienda una prenda (una prenda puede tener varias)
enum class Use(val label: String, val emoji: String) {
    DIARIO("Día a día", "🙂"), TRABAJO("Trabajo", "💼"), TRABAJO_A_VECES("Trabajo, a veces", "🗓"),
    CATERING("Catering", "🍽"), EVENTO("Eventos", "🎉"), MONTE("Monte / deporte", "🥾"), PLAYA("Playa", "🏖"),
    GIMNASIO("Gimnasio", "🏋️"), CORRER("Correr", "🏃"), RUGBY("Rugby", "🏉"), CASA("En casa", "🏠"),
    FINDE("Solo fin de semana", "📅"), TRAJE("Solo con traje", "🤵")
}

fun defaultFormality(kind: GarmentKind) = when (kind) {
    GarmentKind.CAMISA, GarmentKind.CUELLO_VUELTO -> Formality.TRABAJO
    GarmentKind.POLO, GarmentKind.JERSEY, GarmentKind.AMERICANA, GarmentKind.ZAPATOS -> Formality.TRABAJO
    GarmentKind.CHANDAL, GarmentKind.FORRO -> Formality.DEPORTE
    else -> Formality.CASUAL
}

// Una prenda de tu armario: tipo + grosor (si procede) + color, con nombre y foto opcionales
data class Garment(
    val id: String,
    val kind: GarmentKind,
    val thickness: Thickness?,     // null si el tipo no tiene grosor
    val color: Int = DEFAULT_COLOR, // ARGB
    val name: String = "",
    val photo: String? = null,      // archivo de la foto recortada sobre fondo blanco
    val formality: Formality = defaultFormality(kind),
    val color2: Int? = null,        // color secundario (rayas, estampado, suela...)
    val waterproof: Boolean = false, // aguanta la lluvia (botas, impermeable)
    val reviewed: Boolean = true,    // false: detectada de una foto y aún sin revisar
    val uses: Set<Use> = emptySet(), // vacío: se deduce de la formalidad
    val summer: Boolean = false,     // tela fina: solo con calor
    val photo2: String? = null,      // foto con las mangas dobladas, para cuando no se lleva nada encima
    val note: String = "",           // detalle a tener en cuenta al llevarla
    val under: GarmentKind? = null,  // capa: qué va debajo (camisa a la vista o camiseta escondida)
    val warm: Boolean = false,       // de las más abrigadas (parka forrada, camiseta térmica)
    val hood: Boolean = false,       // con capucha
    val level: Int = -1,             // lo arreglada que es, de 0 (deporte) a 4 (traje); -1: según el tipo
    val edited: Boolean = false      // la has retocado tú: el catálogo ya no la cambia
) {
    val slot: Slot get() = kind.slot
    fun title(): String {
        if (name.isNotBlank()) return name
        val th = thickness?.let { " ${it.label}" } ?: ""
        val col = if (color == DEFAULT_COLOR) "" else colorName(color).let { if (it.isBlank()) "" else " " + it.lowercase() }
        return kind.label + th + col
    }
}

val GARMENT_COLORS: List<Pair<String, Int>> = listOf(
    "Blanco" to 0xFFF5F5F5.toInt(), "Negro" to 0xFF212121.toInt(), "Gris" to 0xFF9E9E9E.toInt(),
    "Azul marino" to 0xFF1A237E.toInt(), "Azul" to 0xFF1E88E5.toInt(), "Verde" to 0xFF2E7D32.toInt(),
    "Verde claro" to 0xFF9CCC65.toInt(), "Rojo" to 0xFFC62828.toInt(), "Naranja" to 0xFFEF6C00.toInt(),
    "Amarillo" to 0xFFF9A825.toInt(), "Marrón" to 0xFF6D4C41.toInt(), "Beige" to 0xFFD7B98E.toInt(),
    "Rosa" to 0xFFEC407A.toInt(), "Morado" to 0xFF7B1FA2.toInt(), "Vaquero" to 0xFF3F5F8A.toInt()
)

fun colorName(argb: Int): String = GARMENT_COLORS.firstOrNull { it.second == argb }?.first ?: ""

// Cuánto aísla cada prenda (en grados de sensación que "compensa")
fun insulation(kind: GarmentKind, t: Thickness?): Double {
    val grueso = t == Thickness.GRUESO
    return when (kind) {
        GarmentKind.CAMISETA -> 0.0
        GarmentKind.POLO -> 1.0
        GarmentKind.CAMISA -> 2.0
        GarmentKind.JERSEY -> if (grueso) 7.0 else 3.5
        GarmentKind.CUELLO_VUELTO -> 5.5
        GarmentKind.FORRO -> if (grueso) 8.0 else 4.5
        GarmentKind.SUDADERA -> if (grueso) 6.5 else 3.5
        GarmentKind.CHALECO -> 4.0
        GarmentKind.AMERICANA -> 4.0
        GarmentKind.ABRIGO -> if (grueso) 12.0 else 6.0
        else -> 0.0
    }
}

// Si no has marcado nada, se usan todas las prendas sin color; las bases, pantalones y calzado
// que no hayas marcado también se completan con genéricas para que el muñeco siempre vista
fun effectiveWardrobe(data: AppData): List<Garment> {
    fun generic(kind: GarmentKind, th: Thickness?) =
        Garment("def-${kind.name}-${th?.name ?: "x"}", kind, th)
    val all = GarmentKind.values().flatMap { k -> k.thicknesses().map { generic(k, it) } }
    if (data.wardrobe.isEmpty()) return all
    val owned = data.wardrobe
    val fill = listOf(Slot.BASE, Slot.LEGS, Slot.SHOES).filter { s -> owned.none { it.slot == s } }
    return owned + all.filter { it.slot in fill }
}

// ---------- Reglas de qué se puede combinar ----------

// Las ocasiones de una prenda; si no se han marcado, según sea de deporte, casual o de trabajo
fun usesOf(g: Garment): Set<Use> = g.uses.ifEmpty {
    when (g.formality) {
        Formality.DEPORTE -> setOf(Use.DIARIO, Use.MONTE, Use.PLAYA, Use.GIMNASIO, Use.CORRER, Use.RUGBY, Use.CASA)
        Formality.CASUAL -> setOf(Use.DIARIO, Use.TRABAJO, Use.MONTE, Use.PLAYA, Use.CASA)
        Formality.TRABAJO -> setOf(Use.DIARIO, Use.TRABAJO, Use.EVENTO, Use.PLAYA)
    }
}

const val SUMMER_FEEL = 20.0   // sensación máxima a partir de la cual salen las prendas de verano

// Prendas genéricas (sin foto) para completar lo que falte
fun genericWardrobe(): List<Garment> =
    GarmentKind.values().flatMap { k -> k.thicknesses().map { Garment("def-${k.name}-${it?.name ?: "x"}", k, it) } }

enum class Shorts { NO, OPTIONAL, YES }

fun shortsAdvice(ctx: DayContext, c: ClothingSettings): Shorts = when {
    ctx.place.formal -> Shorts.NO
    ctx.maxRain >= c.rainAbove -> Shorts.NO
    ctx.maxFeel >= 24 -> Shorts.YES
    ctx.maxFeel >= 21 -> Shorts.OPTIONAL
    else -> Shorts.NO
}

// ---------- Contexto del día ----------
// ---------- Qué toca ahora: salir, estar en casa o dormir ----------
enum class WearMode { OUT, HOME, NIGHT }

// block: el tramo del horario al que vas (solo en OUT)
class WearPlan(
    val mode: WearMode,
    val place: Place,
    val kind: PlaceKind,
    val from: LocalDateTime,
    val to: LocalDateTime,
    val block: ScheduleBlock?,
    val key: String,
    val occasion: Occasion = Occasion.PASEO,
    val stops: List<StopAt> = emptyList(),      // todos los sitios del plan: manda el más frío
    val bag: List<Occasion> = emptyList()       // deporte que cae dentro: esa ropa va en la mochila
)

fun ClothingSettings.wakeHourFor(date: LocalDate): Int? =
    if (date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY) wakeWeekendHour else wakeWeekdayHour

fun blocksOn(data: AppData, date: LocalDate): List<ScheduleBlock> =
    data.blocks.filter { date.dayOfWeek in it.days }.sortedBy { it.fromHour }

fun homePlace(data: AppData): Place =
    data.places.firstOrNull { it.id == data.defaultPlaceId } ?: data.places.first()

// Hasta qué hora se muestra el pijama por la mañana: la hora de despertarse si se ha definido;
// si no, dos horas antes de salir; sin horario, las 8.
fun pajamaEndHour(data: AppData, date: LocalDate): Int =
    data.clothing.wakeHourFor(date) ?: blocksOn(data, date).firstOrNull()?.let { (it.fromHour - 2).coerceAtLeast(0) } ?: 8

// La próxima alarma del reloj si suena ese día
fun alarmTimeOn(context: Context?, date: LocalDate): LocalDateTime? =
    context?.getSystemService(android.app.AlarmManager::class.java)?.nextAlarmClock
        ?.let { LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(it.triggerTime), java.time.ZoneId.systemDefault()) }
        ?.takeIf { it.toLocalDate() == date }

// Cuándo cambia lo que muestra el widget (pijama, salir, volver a casa...)
fun nextTransition(data: AppData, now: LocalDateTime): LocalDateTime {
    val cands = mutableListOf<LocalDateTime>()
    for (d in 0L..1L) {
        val date = now.toLocalDate().plusDays(d)
        cands += date.atTime(minOf(data.clothing.pajamaHour, 23), 0)
        val alarm = if (data.clothing.wakeHourFor(date) == null) alarmTimeOn(ropaContext, date) else null
        cands += alarm ?: date.atTime(pajamaEndHour(data, date), 0)
        blocksOn(data, date).forEach {
            cands += date.atTime(maxOf(it.fromHour - 2, 0), 0)
            cands += date.atTime(minOf(it.toHour, 23), 0)
        }
    }
    return (cands.filter { it.isAfter(now) }.minOrNull() ?: now.plusMinutes(30)).plusMinutes(1)
}

fun wearPlan(data: AppData, now: LocalDateTime): WearPlan {
    val date = now.toLocalDate()
    val hour = now.hour
    val hourStart = now.withMinute(0).withSecond(0).withNano(0)
    val home = homePlace(data)
    val pj = data.clothing.pajamaHour
    // Por la mañana el pijama se quita a la hora de despertarse definida; si no, con tu primera alarma del reloj
    val alarm = if (data.clothing.wakeHourFor(date) == null) alarmTimeOn(ropaContext, date) else null
    val sleeping = if (alarm != null) now.isBefore(alarm) else hour < pajamaEndHour(data, date)
    // Cambio de planes: lo que has elegido a mano manda hasta que acabe el día
    val wear = ropaContext?.let { WearState(it) }
    val chosen = if (wear?.hasOverride(date) == true && !sleeping) wear.override(date, data)?.first else null
    if (chosen != null)
        return WearPlan(WearMode.OUT, placeAt(data, date, hour), chosen.kind, hourStart, hourStart.plusHours(4), null, "ov|$date", chosen)
    val item = currentItem(dayItems(data, date), now)
    val going = item != null && !now.isBefore(item.from.minusHours(2))
    // Con una cena o un plan de noche no toca el pijama todavía
    if (sleeping || (hour >= pj && !going))
        return WearPlan(WearMode.NIGHT, home, PlaceKind.CASUAL, hourStart, hourStart.plusHours(1), null, "$date|NIGHT")
    // Se sale dos horas antes del primer plan que queda; hasta entonces y entre planes, en casa.
    // La ropa se decide para todo el plan (también lo que ya ha pasado), así no cambia a mitad de la jornada
    if (item != null && going)
        return WearPlan(WearMode.OUT, item.stops.firstOrNull { now.isBefore(it.to.minusHours(1)) }?.place ?: item.stops.first().place, item.occasion.kind,
            item.from, maxOf(item.to, item.from.plusHours(3)), item.block, "$date|OUT|${item.from.hour}|${item.block.id}", item.occasion, item.stops, item.bag)
    val to = maxOf(date.atTime(minOf(pj, 23), 0), hourStart.plusHours(3))
    val festive = Occasions.isHoliday(date) && data.wardrobe.any { it.kind == GarmentKind.AMERICANA }
    val o = if (festive) Occasion.NAVIDAD else Occasion.PASEO
    return WearPlan(WearMode.HOME, home, o.kind, hourStart, to, null, "$date|HOME", o)
}

class DayContext(
    val place: PlaceKind,
    val minFeel: Double,
    val maxFeel: Double,
    val maxRain: Int,
    val firstRainTime: String?,
    val maxWind: Double,
    val firstFeel: Double = 0.0,   // sensación al empezar
    val lastFeel: Double = 0.0,    // sensación al final (la vuelta)
    val lastTime: String = ""
)

fun dayContextOf(h: List<HourForecast>, kind: PlaceKind, rainAbove: Int): DayContext? {
    if (h.isEmpty()) return null
    val rainy = h.filter { it.rainProbability >= rainAbove }
    return DayContext(kind, h.minOf { it.feelsLike }, h.maxOf { it.feelsLike },
        h.maxOf { it.rainProbability }, rainy.firstOrNull()?.time, h.maxOf { it.windKmh },
        h.first().feelsLike, h.last().feelsLike, h.last().time)
}

// Tiempo en los sitios y las horas del plan (se queda con lo más frío y lo más lluvioso de todos)
suspend fun planContext(data: AppData, plan: WearPlan): DayContext? {
    val stops = plan.stops.ifEmpty { listOf(StopAt(plan.place, plan.from, plan.to)) }
    val h = stops.flatMap { st ->
        val all = runCatching { weatherFor(st.place).all }.getOrNull() ?: return null
        all.filter { !it.dateTime.isBefore(st.from) && it.dateTime.isBefore(st.to) }.ifEmpty { all.filter { !it.dateTime.isBefore(st.from) }.take(3) }
    }
    return contextOf(data, h, plan.kind)
}

// Tu sensibilidad personal (frío/calor) corrige la sensación térmica
fun contextOf(data: AppData, hours: List<HourForecast>, kind: PlaceKind): DayContext? {
    val sens = Sensitivity.get(ropaContext)
    return dayContextOf(if (sens == 0.0) hours else hours.map { it.copy(feelsLike = it.feelsLike - sens) }, kind, data.clothing.rainAbove)
}

// "Hoy pasé frío / calor": se guarda cuánto corregir la sensación térmica (entre -6° y +6°)
object Sensitivity {
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("ropatiempo_outfit", Context.MODE_PRIVATE)
    fun get(c: Context?): Double = c?.let { p(it).getFloat("sens", 0f).toDouble() } ?: 0.0
    fun add(c: Context, d: Double) {
        p(c).edit().putFloat("sens", (get(c) + d).coerceIn(-6.0, 6.0).toFloat()).apply()
    }
    fun reset(c: Context) { p(c).edit().putFloat("sens", 0f).apply() }
}

// El conjunto de mañana, con la misma recomendación que se usará mañana
suspend fun tomorrowOutfitText(data: AppData, now: LocalDateTime, context: Context?): String? {
    val date = now.toLocalDate().plusDays(1)
    val wear = context?.let { WearState(it) }
    wear?.override(date)?.let { (_, l) -> return l.joinToString(" + ") { g -> g.title() }.ifBlank { null } }
    val item = dayItems(data, date).firstOrNull() ?: return null
    val plan = WearPlan(WearMode.OUT, item.stops.first().place, item.occasion.kind, item.from, item.to, item.block, "", item.occasion, item.stops, item.bag)
    val ctx = planContext(data, plan) ?: return null
    val look = Recommender.pick(data, item.occasion, ctx, date, date.toEpochDay().toInt(), wear?.memory(date) ?: Memory()) ?: return null
    return listOfNotNull(look.upper, look.base?.takeIf { look.upper == null || it.kind != GarmentKind.CAMISETA }, look.legs, look.coat).joinToString(" + ") { it.title() }.ifBlank { null }
}

// Resumen del tiempo de mañana en el primer sitio al que vas (o en casa)
suspend fun tomorrowText(data: AppData, now: LocalDateTime): String? {
    val date = now.toLocalDate().plusDays(1)
    val bs = blocksOn(data, date)
    val place = if (bs.isEmpty()) homePlace(data) else placeAt(data, date, bs.first().fromHour)
    val from = bs.firstOrNull()?.fromHour ?: 9
    val to = bs.maxOfOrNull { it.toHour } ?: 21
    val all = runCatching { weatherFor(place).all }.getOrNull() ?: return null
    val h = all.filter { it.dateTime.toLocalDate() == date && it.hour in from until maxOf(to, from + 1) }
    if (h.isEmpty()) return null
    return "🌡 ${h.minOf { it.feelsLike }.toInt()}°" + tr(" a ", " to ", " bis ") + "${h.maxOf { it.feelsLike }.toInt()}°  ☂ ${h.maxOf { it.rainProbability }}%  (${place.name})"
}

// Aviso si falta la alarma para despertarse antes de salir (o de la hora de despertarse definida)
fun wakeReminder(context: Context, data: AppData, now: LocalDateTime): String? {
    val date = when {
        now.hour <= 4 -> now.toLocalDate()
        now.hour >= 12 -> now.toLocalDate().plusDays(1)
        else -> return null
    }
    val wake = data.clothing.wakeHourFor(date) ?: blocksOn(data, date).firstOrNull()?.fromHour ?: return null
    val deadline = date.atTime(wake, 0)
    if (!deadline.isAfter(now) || deadline.isAfter(now.plusHours(20))) return null
    val next = context.getSystemService(android.app.AlarmManager::class.java).nextAlarmClock
        ?.let { LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(it.triggerTime), java.time.ZoneId.systemDefault()) }
    if (next != null && !next.isAfter(deadline)) return null
    val today = date == now.toLocalDate()
    return tr(
        "⏰ No tienes alarma para despertarte ${if (today) "hoy" else "mañana"} (antes de las $wake:00)",
        "⏰ No alarm set to wake you ${if (today) "today" else "tomorrow"} (before $wake:00)",
        "⏰ Kein Wecker gestellt für ${if (today) "heute" else "morgen"} (vor $wake:00 Uhr)"
    )
}

// ---------- Recomendación de abrigo ----------
const val COMFORT_FEEL = 21.0
private const val STILL_EXTRA = 3.0   // estar parado o a la sombra equivale a unos 3° menos

enum class Fit(val text: String) {
    IDEAL("✔ idóneo"), TOO_WARM("🔥 abrigas de más"), TOO_COLD("❄ abrigas de menos")
}

// thickness == null: sin abrigo
class CoatOption(val thickness: Thickness?, val fit: Fit, val note: String?) {
    val label: String get() = thickness?.let { "Abrigo ${it.label}" } ?: "Sin abrigo"
}

class CoatAdvice(val options: List<CoatOption>, val between: String?, val layers: Boolean, val umbrella: Boolean)

private fun needed(feel: Double) = (COMFORT_FEEL - feel).coerceAtLeast(0.0)

fun coatAdvice(base: Garment?, upper: Garment?, ctx: DayContext, c: ClothingSettings): CoatAdvice {
    val worn = (base?.let { insulation(it.kind, it.thickness) } ?: 0.0) +
        (upper?.let { insulation(it.kind, it.thickness) } ?: 0.0)
    val needMove = needed(ctx.minFeel)
    val needStill = needMove + STILL_EXTRA
    val needWarm = needed(ctx.maxFeel)
    val windy = ctx.maxWind >= 25

    val opts = listOf<Thickness?>(null, Thickness.FINO, Thickness.GRUESO).map { t ->
        val total = worn + (t?.let { insulation(GarmentKind.ABRIGO, it) } ?: 0.0)
        val fit = when {
            needMove - total > 2.0 -> Fit.TOO_COLD
            total - needWarm > 3.0 -> Fit.TOO_WARM
            else -> Fit.IDEAL
        }
        val stillShort = fit == Fit.IDEAL && needStill - total > 2.0
        val note = if (stillShort)
            "vale en movimiento; parado, a la sombra" + (if (windy) " o con este viento" else "") + " te quedas corto"
        else null
        CoatOption(t, fit, note) to (total - needMove)
    }
    // Entre dos opciones consecutivas: la menor vale andando y se queda corta parado
    var between: String? = null
    for (i in 0 until opts.size - 1) {
        val a = opts[i].first; val b = opts[i + 1].first
        if (a.fit == Fit.IDEAL && a.note != null && b.fit != Fit.TOO_COLD) {
            between = "Estás entre «${a.label.lowercase()}» y «${b.label.lowercase()}»: la primera si andas o te da el sol; " +
                "la segunda si vas a estar parado, a la sombra" + (if (windy) " o con viento" else "")
            break
        }
        if (a.fit == Fit.TOO_COLD && b.fit == Fit.TOO_WARM && abs(opts[i].second) <= 4.5) {
            between = "Estás justo entre «${a.label.lowercase()}» y «${b.label.lowercase()}»: " +
                "la segunda si no quieres pasar frío, la primera si prefieres ir fresco"
            break
        }
    }
    return CoatAdvice(
        opts.map { it.first }, between,
        ctx.maxFeel - ctx.minFeel >= 8,
        ctx.maxRain >= c.rainAbove
    )
}

// El mejor abrigo para lo que ya llevas: idóneo, que no se quede corto parado y el más fino posible
fun bestCoat(adv: CoatAdvice): Thickness? {
    val ideal = adv.options.filter { it.fit == Fit.IDEAL }
    return (ideal.firstOrNull { it.note == null } ?: ideal.firstOrNull()
        ?: adv.options.firstOrNull { it.fit == Fit.TOO_WARM } ?: adv.options.last()).thickness
}

// ---------- Combinaciones capa de arriba + abrigo ----------
class Combo(val upper: Garment?, val coat: Thickness?, val fit: Fit, val stillShort: Boolean, val score: Double)

// Nombre de una prenda en el idioma elegido ("jersey grueso", "thick jumper", "Pullover (dick)")
fun garmentName(kind: GarmentKind, th: Thickness?, capital: Boolean = false): String {
    val t = th?.takeIf { kind != GarmentKind.CUELLO_VUELTO }
    val name = when (L.current) {
        Lang.ES -> kind.label.lowercase() + (t?.let { " ${it.label}" } ?: "")
        Lang.EN -> (t?.let { T(it.label) + " " } ?: "") + T(kind.label).lowercase()
        Lang.DE -> T(kind.label) + (t?.let { " (${T(it.label)})" } ?: "")
    }
    return if (capital) name.replaceFirstChar { it.uppercase() } else name
}

private fun comboText(c: Combo): String {
    val u = c.upper?.let { garmentName(it.kind, it.thickness) } ?: "sin capa"
    val k = c.coat?.let { garmentName(GarmentKind.ABRIGO, it) } ?: "sin abrigo"
    return "$u + $k"
}

// Varias combinaciones válidas; la de fuera abriga menos que las de dentro (mejor jersey grueso que abrigo grueso)
fun comboAdvice(base: Garment?, uppers: List<Garment>, coatThicknesses: List<Thickness>, ctx: DayContext): Pair<String?, String?> {
    val needMove = needed(ctx.minFeel)
    val needStill = needMove + STILL_EXTRA
    val needWarm = needed(ctx.maxFeel)
    val baseIns = base?.let { insulation(it.kind, it.thickness) } ?: 0.0
    val combos = mutableListOf<Combo>()
    for (u in listOf<Garment?>(null) + uppers) for (t in listOf<Thickness?>(null) + coatThicknesses) {
        if (t != null && u == null && uppers.isNotEmpty()) continue // con abrigo siempre se lleva jersey, forro o sudadera debajo
        val total = baseIns + (u?.let { insulation(it.kind, it.thickness) } ?: 0.0) +
            (t?.let { insulation(GarmentKind.ABRIGO, it) } ?: 0.0)
        val fit = when {
            needMove - total > 2.0 -> Fit.TOO_COLD
            total - needWarm > 3.0 -> Fit.TOO_WARM
            else -> Fit.IDEAL
        }
        val coatIns = t?.let { insulation(GarmentKind.ABRIGO, it) } ?: 0.0
        val target = (needMove + needWarm) / 2
        combos += Combo(u, t, fit, needStill - total > 2.0, coatIns * 10 + abs(total - target))
    }
    val ok = combos.filter { it.fit == Fit.IDEAL }.sortedWith(compareBy<Combo> { it.stillShort }.thenBy { it.score })
    if (ok.isEmpty()) return null to null
    val best = ok.first()
    val alt = ok.firstOrNull { it.upper?.id != best.upper?.id && it.coat != best.coat }
    return comboText(best) to alt?.let { comboText(it) }
}

fun recommendedUpper(base: Garment?, uppers: List<Garment>, coatThicknesses: List<Thickness>, ctx: DayContext): Garment? {
    val needMove = needed(ctx.minFeel)
    val needWarm = needed(ctx.maxFeel)
    val baseIns = base?.let { insulation(it.kind, it.thickness) } ?: 0.0
    var best: Pair<Garment?, Double>? = null
    for (u in listOf<Garment?>(null) + uppers) for (t in listOf<Thickness?>(null) + coatThicknesses) {
        if (t != null && u == null && uppers.isNotEmpty()) continue
        val total = baseIns + (u?.let { insulation(it.kind, it.thickness) } ?: 0.0) +
            (t?.let { insulation(GarmentKind.ABRIGO, it) } ?: 0.0)
        val fitOk = needMove - total <= 2.0 && total - needWarm <= 3.0
        if (!fitOk) continue
        val coatIns = t?.let { insulation(GarmentKind.ABRIGO, it) } ?: 0.0
        val sc = coatIns * 10 + abs(total - (needMove + needWarm) / 2)
        if (best == null || sc < best.second) best = u to sc
    }
    return best?.first
}

// ---------- Escalera de capas por temperatura ----------
class Layers(val upper: Thickness?, val coat: Thickness?)

// Según la sensación mínima: nada → capa fina → capa gruesa → capa fina + abrigo fino → capa fina + abrigo grueso → todo grueso
fun layersFor(feel: Double, c: ClothingSettings): Layers = when {
    feel >= c.hoodieBelow -> Layers(null, null)
    feel >= c.upperThickBelow -> Layers(Thickness.FINO, null)
    feel >= c.coatBelow -> Layers(Thickness.GRUESO, null)
    feel >= c.coatThickBelow -> Layers(Thickness.FINO, Thickness.FINO)
    feel >= c.bothThickBelow -> Layers(Thickness.FINO, Thickness.GRUESO)
    else -> Layers(Thickness.GRUESO, Thickness.GRUESO)
}

// ---------- Lo que llevas puesto ----------
class WearState(context: Context) {
    private val ctxApp = context.applicationContext
    private val prefs = ctxApp
        .getSharedPreferences("ropatiempo_outfit", Context.MODE_PRIVATE)

    fun get(slot: Slot): String? = prefs.getString("slot_${slot.name}", null)?.ifEmpty { null }
    fun set(slot: Slot, id: String?) { prefs.edit().putString("slot_${slot.name}", id ?: "").apply() }

    // Para recalcular el atuendo en cuanto cambie algo (p. ej. la sensibilidad)
    fun resetKey() { prefs.edit().remove("key").apply() }

    var upperManual: Boolean
        get() = prefs.getBoolean("upperManual", false)
        set(v) { prefs.edit().putBoolean("upperManual", v).apply() }

    var coatManual: Boolean
        get() = prefs.getBoolean("coatManual", false)
        set(v) { prefs.edit().putBoolean("coatManual", v).apply() }

    private fun find(data: AppData, id: String): Garment? =
        data.wardrobe.firstOrNull { it.id == id } ?: genericWardrobe().firstOrNull { it.id == id }

    val tucked: Boolean get() = prefs.getBoolean("tucked", false)
    val occasion: Occasion? get() = runCatching { Occasion.valueOf(prefs.getString("occasion", "") ?: "") }.getOrNull()

    fun outfit(data: AppData): Map<Slot, Garment?> {
        val o = Slot.values().associateWith { s -> get(s)?.let { find(data, it) } }
        // Con jersey encima o la camisa por dentro, mangas estiradas; si no, dobladas
        val base = o[Slot.BASE]
        return if (base?.photo2 != null && o[Slot.UPPER] == null && !tucked) o + (Slot.BASE to base.copy(photo = base.photo2)) else o
    }

    // Si se borra una prenda, se quita del atuendo
    fun forget(id: String) { Slot.values().forEach { if (get(it) == id) set(it, null) } }

    fun wear(l: Look) {
        l.slots().forEach { (s, g) -> set(s, g?.id) }
        prefs.edit().putBoolean("tucked", l.tucked).putString("occasion", l.occasion.name).apply()
        coatManual = false
        upperManual = false
    }

    // ---------- Cambio de planes: un conjunto elegido a mano para un día ----------
    fun setOverride(date: LocalDate, l: Look) {
        prefs.edit().putString("ovDate", date.toString()).putString("ovOcc", l.occasion.name).putBoolean("ovTucked", l.tucked)
            .putString("ovIds", l.slots().entries.joinToString(";") { "${it.key.name}=${it.value?.id ?: ""}" }).apply()
        if (date == LocalDate.now()) { wear(l); log(date, "ov", LocalDateTime.now(), l.all) }
    }
    fun clearOverride() {
        val day = prefs.getString("ovDate", "") ?: ""
        saveLines(lines().filter { !(it.date.toString() == day && it.tag == "ov") })   // al final no te lo pones: no cuenta para el lavado
        prefs.edit().remove("ovDate").remove("ovOcc").remove("ovIds").remove("key").apply()
    }
    fun hasOverride(date: LocalDate) = prefs.getString("ovDate", "") == date.toString()

    fun override(date: LocalDate, data: AppData = AppStorage(ctxApp).load()): Pair<Occasion, List<Garment>>? {
        if (!hasOverride(date)) return null
        val o = runCatching { Occasion.valueOf(prefs.getString("ovOcc", "") ?: "") }.getOrNull() ?: return null
        val l = (prefs.getString("ovIds", "") ?: "").split(";").mapNotNull { p -> find(data, p.substringAfter("=", "")) }
        return if (l.isEmpty()) null else o to l
    }
    private fun applyOverride(data: AppData, date: LocalDate): Boolean {
        val (o, l) = override(date, data) ?: return false
        if (prefs.getString("key", "") != "ov|$date") {
            Slot.values().forEach { s -> set(s, l.firstOrNull { it.slot == s }?.id) }
            prefs.edit().putBoolean("tucked", prefs.getBoolean("ovTucked", false)).putString("occasion", o.name).putString("key", "ov|$date").apply()
            log(date, "ov", LocalDateTime.now(), l)
            upperManual = false; coatManual = false
        }
        return true
    }

    // ---------- Lo que te has puesto estos días, para no repetir ----------
    // Una línea por conjunto: fecha#ocasión#inicio:prendas ("ov" = cambio de planes)
    private class Line(val date: LocalDate, val tag: String, val start: Long, val ids: List<String>) {
        override fun toString() = "$date#$tag#$start:${ids.joinToString(",")}"
    }
    private fun lines(): List<Line> = (prefs.getString("worn", "") ?: "").split("\n").mapNotNull { t ->
        val h = t.substringBefore(":").split("#")
        val d = runCatching { LocalDate.parse(h[0]) }.getOrNull() ?: return@mapNotNull null
        Line(d, h.getOrElse(1) { "" }, h.getOrNull(2)?.toLongOrNull() ?: 0L, t.substringAfter(":").split(",").filter { it.isNotBlank() })
    }
    private fun saveLines(l: List<Line>) { prefs.edit().putString("worn", l.takeLast(120).joinToString("\n")).apply() }
    private fun minutes(t: LocalDateTime) = t.toLocalDate().toEpochDay() * 1440 + t.hour * 60 + t.minute

    // Sustituye lo de hoy que no llegaste a ponerte: la misma ocasión, o un plan que aún no había empezado
    private fun log(date: LocalDate, tag: String, start: LocalDateTime, l: List<Garment>) {
        val now = minutes(LocalDateTime.now())
        saveLines(lines().filter { !(it.date == date && (it.tag == tag || it.start > now)) } + Line(date, tag, minutes(start), l.map { it.id }))
    }

    // Has cambiado una prenda tocándola en el widget: se apunta la que llevas de verdad
    fun relog() {
        val all = lines(); val last = all.lastOrNull { it.date == LocalDate.now() } ?: return
        saveLines(all.map { if (it === last) Line(it.date, it.tag, it.start, Slot.values().mapNotNull { s -> get(s) }) else it })
    }

    fun worn(date: LocalDate): Map<String, Int> {
        val m = HashMap<String, Int>()
        lines().forEach { l ->
            val ago = (date.toEpochDay() - l.date.toEpochDay()).toInt()
            if (ago in 1 until WASH_DAYS) l.ids.forEach { id -> m[id] = minOf(m[id] ?: 99, ago) }
        }
        // Lo que has reservado para otro día tampoco se gasta antes
        runCatching { LocalDate.parse(prefs.getString("ovDate", "") ?: "") }.getOrNull()?.let { d ->
            if (d.isAfter(date)) (prefs.getString("ovIds", "") ?: "").split(";").filter { it.startsWith(Slot.BASE.name + "=") }.forEach { m[it.substringAfter("=")] = 1 }
        }
        return m
    }

    // ---------- Mes de prueba: se va rotando para probar conjuntos; después mandan los favoritos ----------
    private fun trialStart(): LocalDate = runCatching { LocalDate.parse(prefs.getString("trialStart", "") ?: "") }.getOrNull()
        ?: LocalDate.now().also { prefs.edit().putString("trialStart", it.toString()).apply() }
    fun trialLeft(date: LocalDate = LocalDate.now()): Int = (TRIAL_DAYS - (date.toEpochDay() - trialStart().toEpochDay()).toInt()).coerceIn(0, TRIAL_DAYS)
    fun endTrial() { prefs.edit().putString("trialStart", LocalDate.now().minusDays(TRIAL_DAYS.toLong()).toString()).apply() }
    fun restartTrial() { prefs.edit().putString("trialStart", LocalDate.now().toString()).apply() }

    fun memory(date: LocalDate): Memory {
        val start = trialStart()
        val past = lines().filter { it.date.isBefore(date) && !it.date.isBefore(start) }
        val looks = past.mapNotNull { l ->
            val o = runCatching { Occasion.valueOf(l.tag) }.getOrNull() ?: return@mapNotNull null
            fun of(s: Slot) = l.ids.firstOrNull { id -> slotOf(id) == s } ?: ""
            listOf(o.name, of(Slot.BASE).takeIf { !it.startsWith("def-") } ?: "", of(Slot.UPPER), of(Slot.LEGS)).joinToString("|")
        }.toSet()
        return Memory(worn(date), Favorites(ctxApp).map(), trialLeft(date) > 0, past.flatMap { it.ids }.groupingBy { it }.eachCount(), looks)
    }
    private val slots: Map<String, Slot> by lazy { (AppStorage(ctxApp).load().wardrobe + genericWardrobe()).associate { it.id to it.slot } }
    private fun slotOf(id: String) = slots[id]

    // Elige el conjunto del plan una sola vez; después solo lo rehace si cambia el plan o si el pronóstico empeora (más frío o lluvia)
    fun ensure(data: AppData, ctx: DayContext, plan: WearPlan, another: Boolean = false) {
        val today = LocalDate.now()
        prefs.edit().putFloat("feelMin", ctx.minFeel.toFloat()).putFloat("feelMax", ctx.maxFeel.toFloat()).putInt("rainMax", ctx.maxRain).apply()
        if (!another && applyOverride(data, today)) return
        val key = plan.key + "|" + plan.occasion.name + "|v6"
        val lay = Recommender.layers(plan.occasion, ctx, data.clothing)
        val cold = (lay.upper?.let { it.ordinal + 1 } ?: 0) + (lay.coat?.let { 4 * (it.ordinal + 1) } ?: 0)
        val rain = ctx.maxRain >= data.clothing.rainAbove
        val same = prefs.getString("key", "") == key
        if (!another && same && cold <= prefs.getInt("cold", 0) && (!rain || prefs.getBoolean("rain", false))) return
        if (!another && same && (upperManual || coatManual)) return
        var turn = if (same || another) prefs.getInt("turn", 0) else 0
        if (another) turn++
        val shown = if (another) Slot.values().mapNotNull { get(it) }.associateWith { 1 } else emptyMap()
        // De vuelta en casa sigues con lo que llevabas, sin gastar otra camisa
        val worn = if (plan.mode != WearMode.HOME) emptySet() else lines().filter { l -> l.date == today && runCatching { Occasion.valueOf(l.tag) }.getOrNull()?.sport != true }.flatMap { it.ids }.toSet()
        val keep = if (another) emptySet() else if (same) listOfNotNull(get(Slot.BASE), get(Slot.LEGS), get(Slot.SHOES)).toSet() else worn
        val l = Recommender.pick(data, plan.occasion, ctx, today, today.toEpochDay().toInt() + turn * 977, memory(today), shown, keep = keep) ?: return
        wear(l)
        // En casa también cuenta, salvo el rato de antes de salir
        val soon = dayItems(data, today).any { it.from.isAfter(LocalDateTime.now()) && it.from.isBefore(LocalDateTime.now().plusHours(4)) }
        if (plan.mode == WearMode.OUT || (plan.mode == WearMode.HOME && !soon)) log(today, plan.occasion.name, plan.from, l.all)
        prefs.edit().putString("key", key).putInt("cold", cold).putBoolean("rain", rain).putInt("turn", turn).apply()
    }

    // El tiempo con el que se eligió (para los toques del widget, que no consultan el pronóstico)
    fun lastContext(kind: PlaceKind) = DayContext(kind, prefs.getFloat("feelMin", 12f).toDouble(), prefs.getFloat("feelMax", 18f).toDouble(), prefs.getInt("rainMax", 0), null, 0.0)
}

const val TRIAL_DAYS = 30

// ---------- Conjuntos favoritos ----------
class Favorites(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("ropatiempo_favs", Context.MODE_PRIVATE)
    // Cada línea: ocasión|base|encima|pantalón|calzado|por dentro
    private fun lines() = (prefs.getString("list", "") ?: "").split("\n").filter { it.count { c -> c == '|' } == 5 }
    private fun id(line: String) = line.split("|").take(4).joinToString("|")

    fun map(): Map<String, String> = lines().associate { id(it) to it.split("|")[4] }
    fun has(l: Look) = l.favId in map()
    fun toggle(l: Look): Boolean {
        val add = !has(l)
        val rest = lines().filter { id(it) != l.favId }
        prefs.edit().putString("list", (if (add) listOf("${l.favId}|${l.shoes?.id ?: ""}|${if (l.tucked) 1 else 0}") + rest else rest).joinToString("\n")).apply()
        return add
    }
    // Los que se pueden montar con lo que hay ahora en el armario
    fun looks(data: AppData): List<Look> = lines().mapNotNull { t ->
        val p = t.split("|")
        val o = runCatching { Occasion.valueOf(p[0]) }.getOrNull() ?: return@mapNotNull null
        fun g(i: Int) = data.wardrobe.firstOrNull { it.id == p[i] } ?: genericWardrobe().firstOrNull { it.id == p[i] }
        if ((1..3).any { p[it].isNotEmpty() && g(it) == null }) null else Look(o, g(1), g(2), null, g(3), g(4), p[5] == "1")
    }
}

// Lo que toca llevar ahora: lo calculan igual el widget y la pantalla de hoy
class TodayLook(val plan: WearPlan, val occasion: Occasion, val ctx: DayContext?, val outfit: Map<Slot, Garment?>, val tucked: Boolean, val manual: Boolean) {
    fun look() = Look(occasion, outfit[Slot.BASE], outfit[Slot.UPPER], outfit[Slot.COAT], outfit[Slot.LEGS], outfit[Slot.SHOES], tucked)
}

suspend fun todayLook(context: Context, data: AppData, now: LocalDateTime, another: Boolean = false): TodayLook {
    val wear = WearState(context)
    val plan = wearPlan(data, now)
    val ctx = if (plan.mode == WearMode.NIGHT) null else kotlinx.coroutines.withTimeoutOrNull(12_000) { planContext(data, plan) }
    val today = now.toLocalDate()
    // Con un cambio de planes puesto, «Otro» da otro conjunto para esa misma ocasión
    val planned = if (another && wear.hasOverride(today)) wear.occasion else null
    if (planned != null && ctx != null) {
        val c = DayContext(planned.kind, ctx.minFeel, ctx.maxFeel, ctx.maxRain, ctx.firstRainTime, ctx.maxWind, ctx.firstFeel, ctx.lastFeel, ctx.lastTime)
        val cur = wear.outfit(data).values.filterNotNull()
        val seed = (System.currentTimeMillis() / 1000).toInt()
        val current = Look(planned, wear.outfit(data)[Slot.BASE], wear.outfit(data)[Slot.UPPER], null, wear.outfit(data)[Slot.LEGS], wear.outfit(data)[Slot.SHOES], wear.tucked).key
        (Recommender.pick(data, planned, c, today, seed, wear.memory(today), cur.associate { it.id to 2 }, setOf(current)))?.let { wear.clearOverride(); wear.setOverride(today, it) }
    }
    if (ctx != null) wear.ensure(data, ctx, plan, another && planned == null)
    val manual = wear.hasOverride(now.toLocalDate())
    val occ = if (manual) wear.occasion ?: plan.occasion else plan.occasion
    return TodayLook(plan, occ, ctx, wear.outfit(data), wear.tucked, manual)
}
