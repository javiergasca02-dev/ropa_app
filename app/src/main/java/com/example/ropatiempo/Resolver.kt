package com.example.ropatiempo

import java.time.LocalDate

// Dónde estás en una fecha y hora concretas.
// Prioridad: cambio temporal > tramo habitual > lugar por defecto.
fun placeAt(data: AppData, date: LocalDate, hour: Int): Place {
    val temp = data.temporaryChanges.firstOrNull {
        !date.isBefore(it.startDate) && !date.isAfter(it.endDate) &&
            hour >= it.fromHour && hour < it.toHour
    }
    val id = temp?.placeId
        ?: data.blocks.firstOrNull {
            date.dayOfWeek in it.days && hour >= it.fromHour && hour < it.toHour
        }?.placeId
        ?: data.defaultPlaceId
    return data.places.firstOrNull { it.id == id } ?: data.places.first()
}
