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
    ABRIGO("Abrigo", Slot.COAT, R.drawable.g_abrigo, true),
    PANTALON("Pantalón largo", Slot.LEGS, R.drawable.g_pantalon, false),
    CHANDAL("Chándal", Slot.LEGS, R.drawable.g_chandal, false),
    CORTO("Pantalón corto", Slot.LEGS, R.drawable.g_corto, false),
    ZAPATILLAS("Zapatillas", Slot.SHOES, R.drawable.g_calzado, false),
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
    CATERING("Catering", "🍽"), EVENTO("Eventos", "🎉"), MONTE("Monte / deporte", "🥾"), PLAYA("Playa", "🏖")
}

fun defaultFormality(kind: GarmentKind) = when (kind) {
    GarmentKind.CAMISA, GarmentKind.CUELLO_VUELTO -> Formality.TRABAJO
    GarmentKind.POLO, GarmentKind.JERSEY -> Formality.TRABAJO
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
    val reviewed: Boolean = true     // false: detectada de una foto y aún sin revisar
    val uses: Set<Use> = emptySet(), // vacío: se deduce de la formalidad
    val summer: Boolean = false,     // tela fina: solo con calor
    val photo2: String? = null,      // foto con las mangas dobladas, para cuando no se lleva nada encima
    val note: String = ""            // detalle a tener en cuenta al llevarla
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
        Formality.DEPORTE -> setOf(Use.DIARIO, Use.MONTE, Use.PLAYA)
        Formality.CASUAL -> setOf(Use.DIARIO, Use.TRABAJO, Use.MONTE, Use.PLAYA)
        Formality.TRABAJO -> setOf(Use.DIARIO, Use.TRABAJO, Use.EVENTO, Use.PLAYA)
    }
}

// ¿Toca esta prenda en este sitio? Lo de "a veces" en el trabajo sale más o menos uno de cada diez días
fun useOk(g: Garment, place: PlaceKind, date: LocalDate = LocalDate.now()): Boolean {
    val u = usesOf(g)
    return when (place) {
        PlaceKind.TRABAJO -> Use.TRABAJO in u || (Use.TRABAJO_A_VECES in u && date.dayOfYear % 10 == 0)
        PlaceKind.DEPORTE -> Use.MONTE in u
        PlaceKind.CATERING -> Use.CATERING in u
        PlaceKind.EVENTO -> Use.EVENTO in u
        PlaceKind.PLAYA -> Use.PLAYA in u
        PlaceKind.CASUAL -> Use.DIARIO in u
    }
}

const val SUMMER_FEEL = 20.0   // sensación máxima a partir de la cual salen las prendas de verano

// Prendas genéricas (sin foto) para completar lo que falte
fun genericWardrobe(): List<Garment> =
    GarmentKind.values().flatMap { k -> k.thicknesses().map { Garment("def-${k.name}-${it?.name ?: "x"}", k, it) } }

// Tu ropa apropiada para el sitio y el tiempo. Si en una categoría no queda nada, se usa la que no tenga
// ocasiones marcadas y, si tampoco hay, una genérica: así el conjunto nunca sale incompleto
fun wardrobeFor(data: AppData, place: PlaceKind, maxFeel: Double?, date: LocalDate = LocalDate.now()): List<Garment> {
    val all = effectiveWardrobe(data)
    val season = all.filter { !it.summer || maxFeel == null || maxFeel >= SUMMER_FEEL }
    return Slot.values().flatMap { s ->
        val kinds = when (s) { Slot.BASE -> allowedBase(place); else -> null }
        val own = season.filter { it.slot == s && (kinds == null || it.kind in kinds) }
        own.filter { useOk(it, place, date) }
            .ifEmpty { own.filter { it.uses.isEmpty() && (it.formality != Formality.DEPORTE || !place.formal) } }
            .ifEmpty { if (s == Slot.UPPER || s == Slot.COAT) emptyList() else genericWardrobe().filter { it.slot == s && (kinds == null || it.kind in kinds) } }
    }
}

private fun hsv(c: Int): FloatArray { val o = FloatArray(3); android.graphics.Color.colorToHSV(c, o); return o }
private fun isNeutral(c: Int): Boolean { val h = hsv(c); return h[1] < 0.22f || h[2] < 0.22f || (h[0] in 195f..235f && h[2] < 0.55f) }

// Cómo combinan dos colores (0 = chocan, 1 = combinan seguro): neutros (blanco, negro, gris, beige, marino, vaquero) con todo
fun colorHarmony(a: Int, b: Int): Double {
    val na = isNeutral(a); val nb = isNeutral(b)
    if (na && nb) return 1.0
    if (na || nb) return 0.85
    val d = abs(hsv(a)[0] - hsv(b)[0]).let { if (it > 180f) 360f - it else it }
    return when { d < 25f -> 0.7; d in 150f..180f -> 0.55; else -> 0.1 }
}

// Puntuación de una prenda frente a lo que ya se lleva puesto (más alto = mejor) y la ocasión
fun styleScore(g: Garment, others: List<Garment>, place: PlaceKind): Double {
    val h = if (others.isEmpty()) 1.0 else others.map { colorHarmony(g.color, it.color) }.average()
    val f = if (place == PlaceKind.TRABAJO && (g.formality == Formality.TRABAJO || Use.TRABAJO in g.uses)) 0.3 else 0.0
    return h + f
}
fun allowedBase(place: PlaceKind): List<GarmentKind> =
    if (place == PlaceKind.TRABAJO) listOf(GarmentKind.POLO, GarmentKind.CAMISA)
    else if (place.formal) listOf(GarmentKind.CAMISA)
    else if (place == PlaceKind.DEPORTE) listOf(GarmentKind.CAMISETA, GarmentKind.POLO)
    else listOf(GarmentKind.CAMISETA, GarmentKind.POLO, GarmentKind.CAMISA)

fun allowedUpper(base: GarmentKind?, place: PlaceKind): List<GarmentKind> {
    val all = when (base) {
        GarmentKind.CAMISETA -> listOf(GarmentKind.FORRO, GarmentKind.SUDADERA)
        GarmentKind.POLO -> listOf(GarmentKind.JERSEY, GarmentKind.CUELLO_VUELTO, GarmentKind.FORRO, GarmentKind.SUDADERA)
        GarmentKind.CAMISA -> listOf(GarmentKind.JERSEY, GarmentKind.FORRO)
        else -> listOf(GarmentKind.JERSEY, GarmentKind.CUELLO_VUELTO, GarmentKind.FORRO, GarmentKind.SUDADERA)
    }
    return when {
        place == PlaceKind.TRABAJO -> all.filter { it != GarmentKind.SUDADERA }
        place.formal -> all.filter { it != GarmentKind.SUDADERA && it != GarmentKind.FORRO }
        else -> all
    }
}

enum class Shorts { NO, OPTIONAL, YES }

fun shortsAdvice(ctx: DayContext, c: ClothingSettings): Shorts = when {
    ctx.place.formal -> Shorts.NO
    ctx.maxRain >= c.rainAbove -> Shorts.NO
    ctx.maxFeel >= 24 -> Shorts.YES
    ctx.maxFeel >= 21 -> Shorts.OPTIONAL
    else -> Shorts.NO
}

fun allowedLegs(ctx: DayContext, c: ClothingSettings): List<GarmentKind> {
    val l = mutableListOf(GarmentKind.PANTALON)
    if (!ctx.place.formal) l += GarmentKind.CHANDAL
    if (shortsAdvice(ctx, c) != Shorts.NO) l += GarmentKind.CORTO
    return l
}

fun allowedShoes(ctx: DayContext): List<GarmentKind> {
    val l = mutableListOf(GarmentKind.ZAPATILLAS, GarmentKind.BOTAS)
    if (!ctx.place.formal && ctx.maxFeel >= 24) l += GarmentKind.SANDALIAS
    return l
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
    val key: String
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
    if (hour >= pj || sleeping)
        return WearPlan(WearMode.NIGHT, home, PlaceKind.CASUAL, hourStart, hourStart.plusHours(1), null, "$date|NIGHT")
    // Se sale dos horas antes del primer tramo que queda; hasta entonces y entre tramos, en casa
    val block = blocksOn(data, date).firstOrNull { it.toHour > hour }
    if (block != null && hour >= block.fromHour - 2) {
        val from = maxOf(hourStart, date.atTime(block.fromHour, 0))
        // La ventana llega una hora más allá del final del tramo: es la vuelta a casa
        val to = maxOf(date.atTime(minOf(block.toHour + 1, 23), 0), from.plusHours(3))
        return WearPlan(WearMode.OUT, placeAt(data, date, block.fromHour), block.kind, from, to, block, "$date|OUT|${block.id}")
    }
    val to = maxOf(date.atTime(minOf(pj, 23), 0), hourStart.plusHours(3))
    return WearPlan(WearMode.HOME, home, PlaceKind.CASUAL, hourStart, to, null, "$date|HOME")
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

// Tiempo en el sitio y las horas del plan
suspend fun planContext(data: AppData, plan: WearPlan): DayContext? {
    val all = runCatching { weatherFor(plan.place).all }.getOrNull() ?: return null
    var h = all.filter { !it.dateTime.isBefore(plan.from) && it.dateTime.isBefore(plan.to) }
    if (h.isEmpty()) h = all.filter { !it.dateTime.isBefore(plan.from) }.take(3)
    // Tu sensibilidad personal (frío/calor) corrige la sensación térmica
    val sens = Sensitivity.get(ropaContext)
    if (sens != 0.0) h = h.map { it.copy(feelsLike = it.feelsLike - sens) }
    return dayContextOf(h, plan.kind, data.clothing.rainAbove)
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

// Parte de arriba del día: va rotando entre los tipos que tienes (camisa, polo, camiseta)
fun defaultBaseKind(w: List<Garment>, kind: PlaceKind, date: LocalDate): GarmentKind {
    val own = w.filter { it.slot == Slot.BASE && !it.id.startsWith("def-") }
    val kinds = allowedBase(kind).filter { k -> own.any { it.kind == k } }
        .ifEmpty { allowedBase(kind).filter { k -> w.any { it.kind == k } } }
    return if (kinds.isEmpty()) GarmentKind.CAMISETA else kinds[date.dayOfYear % kinds.size]
}

// La ropa de mañana (para dejarla preparada por la noche), con el tiempo del primer sitio al que vas
suspend fun tomorrowOutfitText(data: AppData, now: LocalDateTime): String? {
    val date = now.toLocalDate().plusDays(1)
    val b = blocksOn(data, date).firstOrNull() ?: return null
    val place = placeAt(data, date, b.fromHour)
    val from = date.atTime(b.fromHour, 0)
    val plan = WearPlan(WearMode.OUT, place, b.kind, from, maxOf(date.atTime(minOf(b.toHour + 1, 23), 0), from.plusHours(3)), b, "")
    val ctx = planContext(data, plan) ?: return null
    val w = wardrobeFor(data, b.kind, ctx.maxFeel, date)
    val baseKind = defaultBaseKind(w, b.kind, date)
    val base = w.firstOrNull { it.kind == baseKind } ?: w.firstOrNull { it.kind in allowedBase(b.kind) }
    val layers = layersFor(ctx.minFeel, data.clothing)
    val up = pickUpper(w, base?.kind, b.kind, layers.upper)
    val co = pickCoat(w, layers.coat)
    return listOfNotNull(base, up, co).joinToString(" + ") { garmentName(it.kind, it.thickness) }.ifBlank { null }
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

// Capa de arriba del grosor pedido; si no la tienes de ese grosor, la más parecida
fun pickUpper(w: List<Garment>, base: GarmentKind?, place: PlaceKind, th: Thickness?, score: (Garment) -> Double = { 0.0 }): Garment? {
    if (th == null) return null
    val allowed = allowedUpper(base, place)
    val order = listOf(GarmentKind.JERSEY, GarmentKind.SUDADERA, GarmentKind.FORRO, GarmentKind.CUELLO_VUELTO).filter { it in allowed }
    val cands = order.flatMap { k -> w.filter { it.kind == k } }
    // Del grosor pedido, la que mejor combine con lo demás
    return cands.filter { it.thickness == th }.maxByOrNull(score)
        ?: cands.filter { it.kind != GarmentKind.CUELLO_VUELTO }.maxByOrNull(score) ?: cands.firstOrNull()
}

fun pickCoat(w: List<Garment>, th: Thickness?, score: (Garment) -> Double = { 0.0 }): Garment? {
    if (th == null) return null
    val l = w.filter { it.kind == GarmentKind.ABRIGO }
    return l.filter { it.thickness == th }.maxByOrNull(score) ?: l.maxByOrNull(score)
}

// ---------- Lo que llevas puesto ----------
class WearState(context: Context) {
    private val prefs = context.applicationContext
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

    fun outfit(data: AppData): Map<Slot, Garment?> {
        val w = effectiveWardrobe(data) + genericWardrobe()
        val o = Slot.values().associateWith { s -> get(s)?.let { id -> w.firstOrNull { it.id == id } } }
        // Con jersey o sudadera encima, mangas largas; sola o solo con abrigo, mangas dobladas
        val base = o[Slot.BASE]
        return if (base?.photo2 != null && o[Slot.UPPER] == null) o + (Slot.BASE to base.copy(photo = base.photo2)) else o
    }

    // Si se borra una prenda, se quita del atuendo
    fun forget(id: String) { Slot.values().forEach { if (get(it) == id) set(it, null) } }

    // Cada día se monta el muñeco solo: base según el sitio, pantalón y zapatos, y la mejor combinación
    // Se monta solo cada vez que cambia el plan (otro día, otro tramo, de salir a casa...)
    fun ensureDefaults(data: AppData, ctx: DayContext, plan: WearPlan) {
        if (prefs.getString("key", "") == plan.key + "|v4") return
        val today = LocalDate.now()
        // Solo prendas apropiadas para el sitio (sin ropa de deporte en el trabajo)
        val w = wardrobeFor(data, ctx.place, ctx.maxFeel, today)
        val baseKind = defaultBaseKind(w, ctx.place, today)
        val legsKind = if (shortsAdvice(ctx, data.clothing) == Shorts.YES) GarmentKind.CORTO else GarmentKind.PANTALON
        val rainy = ctx.maxRain >= data.clothing.rainAbove
        val shoesKind = if (rainy && w.any { it.kind == GarmentKind.BOTAS }) GarmentKind.BOTAS else GarmentKind.ZAPATILLAS
        // Se elige por orden: pantalón, zapatos, base, capa y abrigo, cada uno combinando con lo ya elegido
        fun best(kinds: List<GarmentKind>, with: List<Garment>, rotate: Boolean = false): Garment? {
            val kind = kinds.firstOrNull { k -> w.any { it.kind == k } } ?: return null
            val c = w.filter { it.kind == kind }
            val top = c.maxOf { styleScore(it, with, ctx.place) + (if (rainy && it.waterproof) 0.4 else 0.0) }
            val bestOnes = c.filter { styleScore(it, with, ctx.place) + (if (rainy && it.waterproof) 0.4 else 0.0) >= top - (if (rotate) 0.2 else 0.05) }
            return if (rotate) bestOnes[today.dayOfYear % bestOnes.size] else bestOnes.first()
        }
        val legs = best(listOf(legsKind) + (if (ctx.place == PlaceKind.DEPORTE) listOf(GarmentKind.CHANDAL) else emptyList()) + GarmentKind.PANTALON, emptyList(), true)
        val shoes = best(listOf(shoesKind, GarmentKind.ZAPATILLAS), listOfNotNull(legs))
        val base = best(listOf(baseKind) + allowedBase(ctx.place), listOfNotNull(legs, shoes), true)
        set(Slot.LEGS, legs?.id)
        set(Slot.SHOES, shoes?.id)
        set(Slot.BASE, base?.id)

        val layers = layersFor(ctx.minFeel, data.clothing)
        val upper = pickUpper(w, base?.kind, ctx.place, layers.upper) { styleScore(it, listOfNotNull(base, legs), ctx.place) }
        set(Slot.UPPER, upper?.id)
        set(Slot.COAT, pickCoat(w, layers.coat) { styleScore(it, listOfNotNull(upper ?: base, legs), ctx.place) + (if (rainy && it.waterproof) 0.4 else 0.0) }?.id)
        coatManual = false
        upperManual = false
        prefs.edit().putString("key", plan.key + "|v4").apply()
    }
}
