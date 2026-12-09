package com.example.ropatiempo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import com.example.ropatiempo.LText as Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import android.app.Activity
import androidx.compose.ui.platform.LocalContext

// Ajuste numérico con saltos pequeños y, opcionalmente, grandes: −10 −1 [valor] +1 +10
@Composable
fun NumberSetting(
    title: String,
    value: Int,
    range: IntRange,
    smallStep: Int = 1,
    bigStep: Int? = null,
    format: (Int) -> String = { it.toString() },
    onChange: (Int) -> Unit
) {
    fun change(delta: Int) {
        if (range.isEmpty()) return
        onChange((value + delta).coerceIn(range.first, range.last))
    }
    val compact = PaddingValues(horizontal = 8.dp)

    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(title)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (bigStep != null) {
                TextButton(
                    enabled = value > range.first,
                    onClick = { change(-bigStep) },
                    contentPadding = compact
                ) { Text("−$bigStep") }
            }
            TextButton(
                enabled = value > range.first,
                onClick = { change(-smallStep) },
                contentPadding = compact
            ) { Text("−$smallStep") }
            Text(
                format(value),
                modifier = Modifier.width(72.dp),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium
            )
            TextButton(
                enabled = value < range.last,
                onClick = { change(smallStep) },
                contentPadding = compact
            ) { Text("+$smallStep") }
            if (bigStep != null) {
                TextButton(
                    enabled = value < range.last,
                    onClick = { change(bigStep) },
                    contentPadding = compact
                ) { Text("+$bigStep") }
            }
        }
    }
}

// Una hora que se puede dejar sin definir
@Composable
fun OptionalHourSetting(title: String, value: Int?, default: Int, onChange: (Int?) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title + if (value == null) ": sin definir" else "", Modifier.weight(1f))
        androidx.compose.material3.Switch(checked = value != null, onCheckedChange = { onChange(if (it) default else null) })
    }
    if (value != null) NumberSetting(title = "   Hora", value = value, range = 3..12, format = { "$it:00" }) { onChange(it) }
}

@Composable
fun ClothingScreen(data: AppData, onChange: (AppData) -> Unit, modifier: Modifier = Modifier) {
    val c = data.clothing
    val coat = c.coatBelow.roundToInt()
    val hoodie = c.hoodieBelow.roundToInt()
    fun update(new: ClothingSettings) = onChange(data.copy(clothing = new))

    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Se usa la sensación térmica, no la temperatura del termómetro.")
        Spacer(Modifier.height(16.dp))

        NumberSetting(
            title = "Abrigo si baja de",
            value = coat,
            range = -10..(hoodie - 1),
            bigStep = 5,
            format = { "$it°" }
        ) { update(c.copy(coatBelow = it.toDouble())) }

        NumberSetting(
            title = "Sudadera si baja de",
            value = hoodie,
            range = (coat + 1)..35,
            bigStep = 5,
            format = { "$it°" }
        ) { update(c.copy(hoodieBelow = it.toDouble())) }

        NumberSetting(
            title = "Paraguas si la probabilidad de lluvia llega al",
            value = c.rainAbove,
            range = 1..100,
            bigStep = 10,
            format = { "$it%" }
        ) { update(c.copy(rainAbove = it)) }

        NumberSetting(
            title = "Entre semana, recomendar ropa hasta las",
            value = c.weekdayEndHour,
            range = 12..24,
            format = { "$it:00" }
        ) { update(c.copy(weekdayEndHour = it)) }

        NumberSetting(
            title = "Fines de semana, recomendar ropa hasta las",
            value = c.dayEndHour,
            range = 12..24,
            format = { "$it:00" }
        ) { update(c.copy(dayEndHour = it)) }

        NumberSetting(
            title = "El muñeco se pone el pijama a partir de las",
            value = c.pajamaHour,
            range = 17..24,
            format = { "$it:00" }
        ) { update(c.copy(pajamaHour = it)) }

        val sens = Sensitivity.get(androidx.compose.ui.platform.LocalContext.current)
        val ctxS = androidx.compose.ui.platform.LocalContext.current
        var sensRefresh by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(0) }
        Text("Sensibilidad personal: " + (if (sens == 0.0) "ninguna" else "%+.0f° (se corrige la sensación térmica)".format(sens)) + if (sensRefresh < 0) "" else "")
        TextButton(onClick = { Sensitivity.reset(ctxS); sensRefresh++ }) { Text("Restablecer sensibilidad") }

        OptionalHourSetting("Hora de despertarse entre semana", c.wakeWeekdayHour, 6) { update(c.copy(wakeWeekdayHour = it)) }
        OptionalHourSetting("Hora de despertarse en fin de semana", c.wakeWeekendHour, 9) { update(c.copy(wakeWeekendHour = it)) }
        Text(
            "Si no hay alarma antes de esa hora (o antes de salir al primer sitio del horario), el widget te avisa. " +
                "Sin definir, el fin de semana no avisa.",
            style = MaterialTheme.typography.bodySmall
        )

        Spacer(Modifier.height(16.dp))
        Text(
            "Resultado: abrigo si la sensación baja de $coat°, sudadera si baja de $hoodie°, " +
                    "y camiseta con $hoodie° o más. Paraguas con una probabilidad de lluvia del " +
                    "${c.rainAbove}% o más.",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = { update(ClothingSettings()) }) { Text("Restablecer valores") }
    }
}

@Composable
fun AlertsScreen(
    data: AppData,
    onChange: (AppData) -> Unit,
    modifier: Modifier = Modifier,
    tick: Int = 0
) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(
            "Cada mañana, a la hora de tu alarma, recibirás una notificación con la ropa que llevar " +
                    "y los avisos de tu trayecto."
        )
        Spacer(Modifier.height(12.dp))
        if (data.notify.source == WakeSource.FIXED) {
            Text("Ahora mismo el aviso sale a horas fijas, no con la alarma de tu reloj.")
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                onChange(data.copy(notify = data.notify.copy(source = WakeSource.CLOCK)))
            }) { Text("Usar el aviso automático con mi alarma") }
        } else {
            Text("Modo automático: el aviso se activa con la primera alarma del día de tu reloj.")
        }
        Spacer(Modifier.height(16.dp))
        AutoNotificationSection(data, tick)
    }
}

@Composable
fun AdvancedScreen(
    data: AppData,
    onChange: (AppData) -> Unit,
    onOpen: (Screen) -> Unit,
    modifier: Modifier = Modifier,
    tick: Int = 0
) {
    val c = data.clothing
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Origen del aviso", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        NotifySettingsSection(data, onChange)
        ConfigRow("Horas de despertar fijas", "Solo se usan si eliges «Horas fijas»") {
            onOpen(Screen.ADVANCED_WAKE)
        }

        HorizontalDivider()
        Spacer(Modifier.height(16.dp))
        Text("Lluvia en los trayectos", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        NumberSetting(
            title = "Margen de lluvia en trayectos al aire libre",
            value = c.tripMarginMinutes,
            range = 10..120,
            smallStep = 5,
            bigStep = 15,
            format = { "±$it min" }
        ) { onChange(data.copy(clothing = c.copy(tripMarginMinutes = it))) }

        Spacer(Modifier.height(16.dp))
        HorizontalDivider()
        Spacer(Modifier.height(16.dp))
        Text("Pruebas", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        NotificationTest(data)
        Spacer(Modifier.height(16.dp))
        ClockAlarmInfo()
        Spacer(Modifier.height(16.dp))
        AlarmDiagnostics()
        Spacer(Modifier.height(16.dp))
        LanguageSwitcher()
        Spacer(Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(Modifier.height(16.dp))
        val context = LocalContext.current
        Button(onClick = {
            Onboarding.setDone(context, false)
            (context as? Activity)?.recreate()
        }) { Text("Repetir el asistente de bienvenida") }
    }
}