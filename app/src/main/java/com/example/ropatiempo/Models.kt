package com.example.ropatiempo

import java.time.DayOfWeek
import java.time.LocalDate

// Un tramo del horario: qué días, de qué hora a qué hora, y dónde estás.
// El tramo cubre desde fromHour hasta toHour sin incluir esta última (7 a 16 = de 7:00 a 15:59).
data class ScheduleBlock(
    val id: String,
    val days: Set<DayOfWeek>,
    val fromHour: Int,
    val toHour: Int,
    val placeId: String,
    val preferredId: String? = null,   // (antiguo) transporte preferido del tramo
    val backupId: String? = null,      // (antiguo) transporte de respaldo
    val outRouteId: String? = null,    // ruta de ida
    val backRouteId: String? = null,   // ruta de vuelta
    val kind: PlaceKind = PlaceKind.CASUAL,  // tipo de sitio: condiciona la ropa recomendada
    val fromMinute: Int = 0,                 // minutos de la hora de llegada (8:30 → fromHour 8, fromMinute 30)
    val occasion: Occasion? = null           // qué vas a hacer; si falta, se deduce del tipo de sitio
)

// Tipo de sitio al que vas (decide qué ropa es adecuada)
enum class PlaceKind(val label: String, val emoji: String) {
    TRABAJO("Trabajo / estudio", "💼"),
    CASUAL("Ocio / otros", "🙂"),
    DEPORTE("Monte / deporte", "🥾"),
    CATERING("Catering", "🍽"),
    EVENTO("Evento / salida formal", "🎉"),
    PLAYA("Playa", "🏖")
}

// Sitios donde hay que ir arreglado: sin deporte, sudaderas ni pantalón corto
val PlaceKind.formal: Boolean get() = this == PlaceKind.TRABAJO || this == PlaceKind.CATERING || this == PlaceKind.EVENTO

// A qué hora te despiertas según el día
data class WakeUp(
    val days: Set<DayOfWeek>,
    val hour: Int,
    val minute: Int
)

// Un cambio temporal (por ejemplo, una semana en Valencia). Vuelve solo al horario normal al acabar.
data class TemporaryChange(
    val id: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val placeId: String,
    val fromHour: Int,
    val toHour: Int
)

enum class WakeSource { CLOCK, FIXED }

data class NotifySettings(
    val source: WakeSource = WakeSource.CLOCK, // de dónde sale la hora de despertar
    val windowStartHour: Int = 5,              // franja en la que se avisa: desde...
    val windowEndHour: Int = 12,               // ...hasta (sin incluir)
    val leadMinutes: Int = 0,                  // minutos de adelanto sobre la alarma
    val enabled: Boolean = false               // notificación activada (de momento manda el widget)
)

// Todo lo que la app guarda
data class AppData(
    val places: List<Place>,
    val defaultPlaceId: String,
    val blocks: List<ScheduleBlock>,
    val wakeUps: List<WakeUp>,
    val temporaryChanges: List<TemporaryChange>,
    val clothing: ClothingSettings,
    val notify: NotifySettings = NotifySettings(),
    val transports: List<Transport> = emptyList(),   // (antiguo) transportes sueltos
    val routes: List<Route> = emptyList(),
    val favorites: List<Transport> = emptyList(),    // transportes y líneas que sueles usar
    val wardrobe: List<Garment> = emptyList(),       // Mi armario
    val commute: CommuteSettings = CommuteSettings()
)

// Cómo vas a cada destino y cuánto tiempo necesitas para prepararte
enum class TravelMode(val emoji: String, val label: String) {
    CAR("🚗", "Coche"), TRANSIT("🚇", "Transporte público"), OTHER("🚶", "A pie / bici / moto")
}

data class CommuteSettings(
    val modes: Map<String, String> = emptyMap(),      // destino → TravelMode
    val choices: Map<String, String> = emptyMap(),    // destino → ruta de transporte público elegida
    val prepMinutes: Int = 30,                        // desde que suena la alarma hasta que sales de casa
    val marginMinutes: Int = 10,                      // llegar con este margen antes de la hora
    val delayAlerts: Boolean = false                  // avisar por la mañana si hay un retraso imprevisto
)

fun ClothingSettings.endHourFor(date: LocalDate): Int =
    if (date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY) dayEndHour else weekdayEndHour

// Una ruta de un lugar a otro, formada por uno o varios tramos de transporte
data class Route(
    val id: String,
    val name: String,
    val fromPlaceId: String,
    val toPlaceId: String,
    val legs: List<Transport>
)

data class ClothingSettings(
    val coatBelow: Double = 8.0,
    val hoodieBelow: Double = 16.0,
    val rainAbove: Int = 40,
    val dayEndHour: Int = 22,          // fin de semana: hasta qué hora se recomienda ropa
    val weekdayEndHour: Int = 21,      // entre semana (cuando ya estás en casa no hace falta)
    val tripMarginMinutes: Int = 30,
    val wakeWeekdayHour: Int? = null,  // hora de despertarse entre semana (sin definir por defecto)
    val wakeWeekendHour: Int? = null,  // hora de despertarse en fin de semana (sin definir por defecto)
    val pajamaHour: Int = 20,          // a partir de esta hora el muñeco se pone el pijama
    // Escalera de capas según la sensación mínima: fina → gruesa → abrigo fino → abrigo grueso → todo grueso
    val upperThickBelow: Int = 12,     // por debajo: jersey/forro/sudadera grueso
    val coatThickBelow: Int = 4,       // por debajo: capa fina + abrigo grueso
    val bothThickBelow: Int = 0        // por debajo: capa gruesa + abrigo grueso
)

// Valores iniciales la primera vez que se abre la app
fun defaultData(): AppData {
    val weekdays = setOf(
        DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY, DayOfWeek.FRIDAY
    )
    val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
    return AppData(
        places = listOf(GETAFE, PINAR_CHAMARTIN),
        defaultPlaceId = PINAR_CHAMARTIN.id,
        blocks = listOf(
            ScheduleBlock("tramo-1", weekdays, 7, 16, GETAFE.id)
        ),
        wakeUps = listOf(
            WakeUp(weekdays, 6, 0),
            WakeUp(weekend, 11, 0)
        ),
        temporaryChanges = emptyList(),
        clothing = ClothingSettings()
    )
}
