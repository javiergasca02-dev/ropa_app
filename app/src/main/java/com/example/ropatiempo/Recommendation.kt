package com.example.ropatiempo

enum class Layer(val label: String) {
    CAMISETA("Camiseta"),
    SUDADERA("Sudadera"),
    ABRIGO("Abrigo")
}

data class Advice(
    val layer: Layer,
    val minFeel: Double,
    val maxFeel: Double,
    val needsUmbrella: Boolean,
    val maxRain: Int,
    val firstRainTime: String?
)

fun layerFor(feel: Double, c: ClothingSettings): Layer = when {
    feel < c.coatBelow -> Layer.ABRIGO
    feel < c.hoodieBelow -> Layer.SUDADERA
    else -> Layer.CAMISETA
}

// Consejo para las horas [fromHour, toHour) de un día a partir del pronóstico
fun adviceFor(hours: List<HourForecast>, fromHour: Int, toHour: Int, c: ClothingSettings): Advice? {
    val slice = hours.filter { it.hour in fromHour until toHour }
    if (slice.isEmpty()) return null
    val minFeel = slice.minOf { it.feelsLike }
    val maxFeel = slice.maxOf { it.feelsLike }
    val rainy = slice.filter { it.rainProbability >= c.rainAbove }
    return Advice(
        layer = layerFor(minFeel, c),
        minFeel = minFeel,
        maxFeel = maxFeel,
        needsUmbrella = rainy.isNotEmpty(),
        maxRain = slice.maxOf { it.rainProbability },
        firstRainTime = rainy.firstOrNull()?.time
    )
}
