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
    val placeId: String
)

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
    val leadMinutes: Int = 0                   // minutos de adelanto sobre la alarma
)

// Todo lo que la app guarda
data class AppData(
    val places: List<Place>,
    val defaultPlaceId: String,
    val blocks: List<ScheduleBlock>,
    val wakeUps: List<WakeUp>,
    val temporaryChanges: List<TemporaryChange>,
    val clothing: ClothingSettings,
    val notify: NotifySettings = NotifySettings()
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
