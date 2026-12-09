package com.example.ropatiempo

import android.content.Context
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
    CHALECO("Chaleco", Slot.UPPER, R.drawable.g_chaleco, false),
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

// Una prenda de tu armario: tipo + grosor (si procede) + color, con nombre opcional
data class Garment(
    val id: String,
    val kind: GarmentKind,
    val thickness: Thickness?,     // null si el tipo no tiene grosor
    val color: Int,                // ARGB
    val name: String = ""
) {
    val slot: Slot get() = kind.slot
    fun title(): String {
        if (name.isNotBlank()) return name
        val th = thickness?.let { " ${it.label}" } ?: ""
        val col = colorName(color).let { if (it.isBlank()) "" else " " + it.lowercase() }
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
    val i = when (t) { Thickness.FINO -> 0; Thickness.MEDIO -> 1; Thickness.GRUESO -> 2; null -> 1 }
    return when (kind) {
        GarmentKind.CAMISETA -> 0.0
        GarmentKind.POLO -> 1.0
        GarmentKind.CAMISA -> 2.0
        GarmentKind.CHALECO -> 2.0
        GarmentKind.JERSEY -> listOf(3.0, 5.0, 7.0)[i]
        GarmentKind.CUELLO_VUELTO -> listOf(3.5, 5.5, 7.5)[i]
        GarmentKind.FORRO -> listOf(4.0, 6.0, 8.0)[i]
        GarmentKind.SUDADERA -> listOf(3.0, 5.0, 6.5)[i]
        GarmentKind.ABRIGO -> listOf(5.0, 9.0, 13.0)[i]
        else -> 0.0
    }
}

// ---------- Reglas de qué se puede combinar ----------
fun allowedBase(place: PlaceKind): List<GarmentKind> =
    if (place == PlaceKind.TRABAJO) listOf(GarmentKind.POLO, GarmentKind.CAMISA)
    else listOf(GarmentKind.CAMISETA, GarmentKind.POLO, GarmentKind.CAMISA)

fun allowedUpper(base: GarmentKind?, place: PlaceKind): List<GarmentKind> {
    val all = when (base) {
        GarmentKind.CAMISETA -> listOf(GarmentKind.CHALECO, GarmentKind.FORRO, GarmentKind.SUDADERA)
        GarmentKind.POLO -> listOf(GarmentKind.CHALECO, GarmentKind.JERSEY, GarmentKind.CUELLO_VUELTO, GarmentKind.FORRO, GarmentKind.SUDADERA)
        GarmentKind.CAMISA -> listOf(GarmentKind.JERSEY, GarmentKind.FORRO)
        else -> listOf(GarmentKind.CHALECO, GarmentKind.JERSEY, GarmentKind.CUELLO_VUELTO, GarmentKind.FORRO, GarmentKind.SUDADERA)
    }
    return if (place == PlaceKind.TRABAJO) all.filter { it != GarmentKind.SUDADERA } else all
}

enum class Shorts { NO, OPTIONAL, YES }

fun shortsAdvice(ctx: DayContext, c: ClothingSettings): Shorts = when {
    ctx.place == PlaceKind.TRABAJO -> Shorts.NO
    ctx.maxRain >= c.rainAbove -> Shorts.NO
    ctx.maxFeel >= 24 -> Shorts.YES
    ctx.maxFeel >= 21 -> Shorts.OPTIONAL
    else -> Shorts.NO
}

fun allowedLegs(ctx: DayContext, c: ClothingSettings): List<GarmentKind> {
    val l = mutableListOf(GarmentKind.PANTALON)
    if (ctx.place != PlaceKind.TRABAJO) l += GarmentKind.CHANDAL
    if (shortsAdvice(ctx, c) != Shorts.NO) l += GarmentKind.CORTO
    return l
}

fun allowedShoes(ctx: DayContext): List<GarmentKind> {
    val l = mutableListOf(GarmentKind.ZAPATILLAS, GarmentKind.BOTAS)
    if (ctx.place != PlaceKind.TRABAJO && ctx.maxFeel >= 24) l += GarmentKind.SANDALIAS
    return l
}

// ---------- Contexto del día ----------
class DayContext(
    val place: PlaceKind,
    val minFeel: Double,
    val maxFeel: Double,
    val maxRain: Int,
    val firstRainTime: String?,
    val maxWind: Double
)

// Tipo de sitio que manda hoy (trabajo > ocio > deporte) entre las horas que quedan
fun dayPlaceKind(data: AppData, date: LocalDate, fromHour: Int): PlaceKind {
    val kinds = data.blocks.filter { date.dayOfWeek in it.days && it.toHour > fromHour }.map { it.kind }.toSet()
    return when {
        PlaceKind.TRABAJO in kinds -> PlaceKind.TRABAJO
        PlaceKind.CASUAL in kinds -> PlaceKind.CASUAL
        PlaceKind.DEPORTE in kinds -> PlaceKind.DEPORTE
        else -> PlaceKind.CASUAL
    }
}

// Tiempo desde ahora hasta la hora final del día (mínimo 6 h), en el sitio donde estés
suspend fun dayContext(data: AppData, now: LocalDateTime = LocalDateTime.now()): DayContext? {
    val place = placeAt(data, now.toLocalDate(), now.hour)
    val all = runCatching { weatherFor(place).next24h }.getOrNull() ?: return null
    val end = data.clothing.endHourFor(now.toLocalDate())
    val from = now.withMinute(0).withSecond(0).withNano(0)
    val to = maxOf(now.toLocalDate().atTime(minOf(end, 23), 0), from.plusHours(6))
    val h = all.filter { !it.dateTime.isBefore(from) && it.dateTime.isBefore(to) }
    if (h.isEmpty()) return null
    val rainy = h.filter { it.rainProbability >= data.clothing.rainAbove }
    return DayContext(
        dayPlaceKind(data, now.toLocalDate(), now.hour),
        h.minOf { it.feelsLike }, h.maxOf { it.feelsLike },
        h.maxOf { it.rainProbability }, rainy.firstOrNull()?.time, h.maxOf { it.windKmh }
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

    val opts = listOf<Thickness?>(null, Thickness.FINO, Thickness.MEDIO, Thickness.GRUESO).map { t ->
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

// ---------- Lo que llevas puesto ----------
class WearState(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("ropatiempo_outfit", Context.MODE_PRIVATE)

    fun get(slot: Slot): String? = prefs.getString("slot_${slot.name}", null)?.ifEmpty { null }
    fun set(slot: Slot, id: String?) { prefs.edit().putString("slot_${slot.name}", id ?: "").apply() }

    var step: Int
        get() = prefs.getInt("step", 0)
        set(v) { prefs.edit().putInt("step", v).apply() }

    fun outfit(data: AppData): Map<Slot, Garment?> =
        Slot.values().associateWith { s -> get(s)?.let { id -> data.wardrobe.firstOrNull { it.id == id } } }

    // Si se borra una prenda, se quita del atuendo
    fun forget(id: String) { Slot.values().forEach { if (get(it) == id) set(it, null) } }
}
