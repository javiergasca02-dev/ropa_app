package com.example.ropatiempo

import android.content.Context
import kotlin.math.abs

// Tipos de prenda. "base" = capas que llevas puestas debajo; "outer" = las que se eligen según el día
enum class GarmentCategory(
    val label: String,
    val iconRes: Int,
    val outer: Boolean,
    val defaultWarmth: Int
) {
    CAMISETA("Camiseta", R.drawable.g_camiseta, false, 1),
    JERSEY("Jersey", R.drawable.g_jersey, false, 4),
    FORRO("Forro polar", R.drawable.g_forro, false, 5),
    SUDADERA("Sudadera", R.drawable.g_sudadera, false, 4),
    ABRIGO("Abrigo / chaqueta", R.drawable.g_abrigo, true, 7),
    PANTALON("Pantalón", R.drawable.g_pantalon, false, 3),
    CALZADO("Calzado", R.drawable.g_calzado, false, 3),
    PARAGUAS("Paraguas / chubasquero", R.drawable.g_paraguas, false, 0)
}

// Una prenda del armario. warmth: 1 (muy ligera) a 10 (muy abrigada)
data class Garment(
    val id: String,
    val name: String,
    val category: GarmentCategory,
    val color: Int,                 // ARGB
    val warmth: Int,
    val waterproof: Boolean = false
)

val GARMENT_COLORS: List<Pair<String, Int>> = listOf(
    "Blanco" to 0xFFF5F5F5.toInt(), "Negro" to 0xFF212121.toInt(), "Gris" to 0xFF9E9E9E.toInt(),
    "Azul marino" to 0xFF1A237E.toInt(), "Azul" to 0xFF1E88E5.toInt(), "Verde" to 0xFF2E7D32.toInt(),
    "Verde claro" to 0xFF9CCC65.toInt(), "Rojo" to 0xFFC62828.toInt(), "Naranja" to 0xFFEF6C00.toInt(),
    "Amarillo" to 0xFFF9A825.toInt(), "Marrón" to 0xFF6D4C41.toInt(), "Beige" to 0xFFD7B98E.toInt(),
    "Rosa" to 0xFFEC407A.toInt(), "Morado" to 0xFF7B1FA2.toInt(), "Vaquero" to 0xFF3F5F8A.toInt()
)

fun colorName(argb: Int): String = GARMENT_COLORS.firstOrNull { it.second == argb }?.first ?: ""

// ---------- Qué llevas puesto (cambia a diario, no son ajustes) ----------
class WearState(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("ropatiempo_wear", Context.MODE_PRIVATE)

    var wearing: Set<String>
        get() = prefs.getStringSet("wearing", emptySet()) ?: emptySet()
        set(v) { prefs.edit().putStringSet("wearing", v.toSet()).apply() }

    fun toggle(id: String): Set<String> {
        val now = wearing.toMutableSet()
        if (!now.add(id)) now.remove(id)
        wearing = now
        return now
    }
}

// ---------- Recomendación de abrigos ----------
const val COMFORT_FEEL = 21.0        // sensación a la que no hace falta nada más que camiseta
const val DEGREES_PER_WARMTH = 1.5   // cuántos grados "abriga" cada punto de abrigo

enum class Fit { IDEAL, TOO_WARM, TOO_COLD }

class CoatAdvice(val garment: Garment, val fit: Fit, val diff: Double)

class WearAdvice(
    val noCoatNeeded: Boolean,
    val coats: List<CoatAdvice>,
    val umbrella: Boolean,
    val rainShoes: List<Garment>
)

private fun needed(feel: Double) = (COMFORT_FEEL - feel).coerceAtLeast(0.0)
private fun insulation(g: Garment) = g.warmth * DEGREES_PER_WARMTH

// worn: lo que llevas puesto; minFeel/maxFeel: sensación más baja y más alta de las próximas horas
fun wearAdvice(
    wardrobe: List<Garment>, worn: Set<String>,
    minFeel: Double, maxFeel: Double, rainy: Boolean
): WearAdvice {
    val wornInsulation = wardrobe
        .filter { it.id in worn && it.category != GarmentCategory.CALZADO && it.category != GarmentCategory.PANTALON && it.category != GarmentCategory.PARAGUAS && !it.category.outer }
        .sumOf { insulation(it) }
    val needCold = needed(minFeel)
    val needWarm = needed(maxFeel)
    val avg = (needCold + needWarm) / 2
    val noCoat = needCold - wornInsulation <= 2.0

    val coats = wardrobe.filter { it.category.outer }.map { g ->
        val total = wornInsulation + insulation(g)
        val deficit = needCold - total      // > 0: pasas frío
        val excess = total - needWarm       // > 0: te sobra
        val fit = when {
            deficit > 2.0 -> Fit.TOO_COLD
            excess > 3.0 -> Fit.TOO_WARM
            else -> Fit.IDEAL
        }
        CoatAdvice(g, fit, total - avg)
    }.sortedWith(
        compareBy<CoatAdvice> { it.fit != Fit.IDEAL }
            .thenBy { if (rainy && !it.garment.waterproof) 1 else 0 }
            .thenBy { abs(it.diff) }
    )
    val shoes = if (rainy) wardrobe.filter { it.category == GarmentCategory.CALZADO && it.waterproof } else emptyList()
    val hasWaterproofCoat = rainy && coats.any { it.garment.waterproof && it.fit == Fit.IDEAL }
    return WearAdvice(noCoat, coats, rainy && !hasWaterproofCoat, shoes)
}

fun Fit.text(): String = when (this) {
    Fit.IDEAL -> "✔ adecuado"
    Fit.TOO_WARM -> "🔥 abriga de más"
    Fit.TOO_COLD -> "❄ se queda corto"
}
