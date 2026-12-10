package com.example.ropatiempo

import android.Manifest
import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import com.example.ropatiempo.LText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

// Ajuste numérico con botones − y + redondos (el salto grande, si lo hay, sustituye al pequeño)
@Composable
fun NumberSetting(
    title: String,
    value: Int,
    range: IntRange,
    smallStep: Int = 1,
    bigStep: Int? = null,
    format: (Int) -> String = { it.toString() },
    onChange: (Int) -> Unit
) = ValueStepper(title, value, range, step = bigStep ?: smallStep, format = format, onChange = onChange)

@Composable
fun ClothingScreen(data: AppData, onChange: (AppData) -> Unit, modifier: Modifier = Modifier) {
    val c = data.clothing
    val coat = c.coatBelow.roundToInt()
    val hoodie = c.hoodieBelow.roundToInt()
    fun update(new: ClothingSettings) = onChange(data.copy(clothing = new))
    val ctx = LocalContext.current

    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        SectionCard(title = "🌡 " + tr("Qué ropa según el frío", "What to wear by temperature", "Kleidung nach Temperatur"),
            subtitle = tr("Se usa la sensación térmica mínima de las horas que estás fuera. De menos a más frío:", "The lowest feels-like temperature while you are out. From milder to colder:", "Es zählt die niedrigste gefühlte Temperatur. Von mild bis kalt:")) {
            val h = c.hoodieBelow.roundToInt(); val u = c.upperThickBelow; val co = coat; val ct = c.coatThickBelow; val bo = c.bothThickBelow
            ValueStepper("1️⃣ " + tr("Jersey/forro/sudadera fino si baja de", "Thin jumper/fleece/hoodie below", "Dünner Pulli unter"), h, (u + 1)..35, format = { "$it°" }) { update(c.copy(hoodieBelow = it.toDouble())) }
            ValueStepper("2️⃣ " + tr("Grueso si baja de", "Thick one below", "Dicker unter"), u, (co + 1)..(h - 1), format = { "$it°" }) { update(c.copy(upperThickBelow = it)) }
            ValueStepper("3️⃣ " + tr("+ Abrigo fino si baja de", "+ Thin coat below", "+ Dünner Mantel unter"), co, (ct + 1)..(u - 1), format = { "$it°" }) { update(c.copy(coatBelow = it.toDouble())) }
            ValueStepper("4️⃣ " + tr("Abrigo grueso (con capa fina) si baja de", "Thick coat (thin layer) below", "Dicker Mantel (dünne Schicht) unter"), ct, (bo + 1)..(co - 1), format = { "$it°" }) { update(c.copy(coatThickBelow = it)) }
            ValueStepper("5️⃣ " + tr("Todo grueso si baja de", "Everything thick below", "Alles dick unter"), bo, -15..(ct - 1), format = { "$it°" }) { update(c.copy(bothThickBelow = it)) }
            ValueStepper("☂ " + tr("Paraguas desde lluvia del", "Umbrella from rain chance", "Regenschirm ab Regenrisiko"), c.rainAbove, 1..100, step = 5, format = { "$it%" }) { update(c.copy(rainAbove = it)) }
            Hint(tr("Con abrigo siempre se lleva una capa debajo. Si no tienes esa prenda en «Mi armario», se usa la más parecida.",
                "A layer is always worn under a coat. If you do not own that garment in My wardrobe, the closest is used.",
                "Unter dem Mantel trägt man immer eine Schicht. Fehlt das Teil im Kleiderschrank, wird das ähnlichste genommen."))
        }
        SectionCard(title = "🕘 " + tr("Horas del día", "Times of day", "Tageszeiten")) {
            TimeField(tr("Entre semana, ropa hasta las", "Weekdays: clothing advice until", "Werktags Kleidungstipp bis"), c.weekdayEndHour * 60, { update(c.copy(weekdayEndHour = it / 60)) }, range = 12 * 60..24 * 60, hourOnly = true)
            TimeField(tr("Fines de semana, ropa hasta las", "Weekends: clothing advice until", "Am Wochenende bis"), c.dayEndHour * 60, { update(c.copy(dayEndHour = it / 60)) }, range = 12 * 60..24 * 60, hourOnly = true)
            TimeField("🛏 " + tr("El muñeco se pone el pijama a las", "The figure puts on pyjamas at", "Die Figur zieht den Schlafanzug an um"), c.pajamaHour * 60, { update(c.copy(pajamaHour = it / 60)) }, range = 17 * 60..24 * 60, hourOnly = true)
        }
        SectionCard(title = "⏰ " + tr("Despertarse", "Waking up", "Aufstehen"),
            subtitle = tr("Si no hay alarma antes de esa hora, el widget te avisa.", "If no alarm is set before that time, the widget warns you.", "Ist kein Wecker gestellt, warnt dich das Widget.")) {
            OptionalTimeField(tr("Hora de despertarse entre semana", "Weekday wake-up time", "Aufstehzeit werktags"), c.wakeWeekdayHour?.let { it * 60 }, 6 * 60, hourOnly = true) { update(c.copy(wakeWeekdayHour = it?.div(60))) }
            OptionalTimeField(tr("Hora de despertarse en fin de semana", "Weekend wake-up time", "Aufstehzeit am Wochenende"), c.wakeWeekendHour?.let { it * 60 }, 9 * 60, hourOnly = true,
                subtitle = tr("Sin definir, el fin de semana no avisa.", "If unset, no weekend warning.", "Ohne Angabe keine Warnung am Wochenende.")) { update(c.copy(wakeWeekendHour = it?.div(60))) }
        }
        val sens = Sensitivity.get(ctx)
        var sensRefresh by remember { mutableStateOf(0) }
        SectionCard(title = "🥶 " + tr("Sensibilidad personal", "Personal sensitivity", "Persönliche Empfindlichkeit")) {
            Text(if (sensRefresh < 0) "" else if (sens == 0.0) tr("Sin ajuste: la app todavía no ha aprendido nada de ti.", "No adjustment yet.", "Noch keine Anpassung.")
            else tr("Ajuste de %+.0f° sobre la sensación térmica (aprendido con «Pasé frío/calor»).".format(sens), "Adjustment of %+.0f° to the feels-like temperature.".format(sens), "Anpassung von %+.0f° an die gefühlte Temperatur.".format(sens)))
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { Sensitivity.reset(ctx); sensRefresh++ }) { Text(tr("Restablecer sensibilidad", "Reset sensitivity", "Zurücksetzen")) }
        }
        OutlinedButton(onClick = { update(ClothingSettings()) }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text(tr("Restablecer valores", "Reset values", "Werte zurücksetzen"))
        }
    }
}

// Avisos: solo retrasos imprevistos por la mañana
@Composable
fun AlertsScreen(data: AppData, onChange: (AppData) -> Unit, modifier: Modifier = Modifier, tick: Int = 0) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var perm by remember(tick) { mutableStateOf(hasNotificationPermission(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        perm = granted
        if (granted) onChange(data.copy(commute = data.commute.copy(delayAlerts = true)))
        else message = tr("Sin permiso de notificaciones no puedo avisarte. Puedes darlo en los ajustes del móvil.", "Without notification permission I cannot warn you. You can grant it in the phone settings.", "Ohne Benachrichtigungsrecht kann ich dich nicht warnen.")
    }
    fun setAlerts(on: Boolean) {
        if (on && !hasNotificationPermission(context) && Build.VERSION.SDK_INT >= 33) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else onChange(data.copy(commute = data.commute.copy(delayAlerts = on)))
    }

    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        SectionCard(title = "🚦 " + tr("Avisos de retraso", "Delay alerts", "Verspätungswarnungen"),
            subtitle = tr("El widget ya te lo cuenta todo. Esta notificación solo sale por la mañana, cuando tu trayecto de hoy es distinto del normal.",
                "The widget already shows everything. This notification only appears in the morning when today's trip differs from usual.",
                "Das Widget zeigt schon alles. Diese Benachrichtigung kommt nur morgens, wenn dein Weg heute ungewöhnlich ist.")) {
            SwitchRow(tr("Avisarme si hay un retraso", "Alert me about delays", "Bei Verspätung warnen"), data.commute.delayAlerts && perm, null) { setAlerts(it) }
            Hint(tr("Por ejemplo: «Hoy tardas 27 min en vez de los 13 habituales». También avisa si hay incidencias en tu ruta.",
                "For example: “Today it takes 27 min instead of the usual 13”. Also warns about incidents on your route.",
                "Zum Beispiel: „Heute 27 Min. statt der üblichen 13“. Warnt auch bei Störungen."))
            Spacer(Modifier.height(8.dp))
            Hint(tr("Se comprueba unos minutos antes de que suene tu alarma del reloj.", "Checked a few minutes before your clock alarm rings.", "Geprüft kurz vor deinem Wecker."))
        }
        SectionCard(title = tr("Probar", "Test", "Test")) {
            Button(onClick = {
                scope.launch {
                    if (!hasNotificationPermission(context)) { message = tr("Primero activa el aviso para dar el permiso.", "Turn the alert on first to grant permission.", "Schalte zuerst die Warnung ein."); return@launch }
                    message = tr("Calculando…", "Calculating…", "Berechne…")
                    message = DelayWatch.run(context, test = true) ?: tr("No hay trayecto próximo que comprobar.", "No upcoming trip to check.", "Keine nächste Fahrt.")
                }
            }) { Text(tr("Enviar aviso de prueba", "Send a test alert", "Testwarnung senden")) }
            message?.let { Spacer(Modifier.height(8.dp)); Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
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
    val context = LocalContext.current
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        SectionCard(title = "☔ " + tr("Lluvia en los trayectos", "Rain on trips", "Regen unterwegs")) {
            ValueStepper(tr("Margen alrededor de la salida", "Margin around departure", "Spielraum um die Abfahrt"), c.tripMarginMinutes, 10..120, step = 5, format = { "±$it min" }) {
                onChange(data.copy(clothing = c.copy(tripMarginMinutes = it)))
            }
        }
        SectionCard(title = "🌐 " + tr("Idioma", "Language", "Sprache")) { LanguageSwitcher() }
        SectionCard(title = "👋 " + tr("Asistente de bienvenida", "Welcome assistant", "Willkommensassistent")) {
            OutlinedButton(onClick = {
                Onboarding.setDone(context, false)
                (context as? Activity)?.recreate()
            }) { Text(tr("Repetir el asistente", "Repeat the assistant", "Assistent wiederholen")) }
        }
    }
}
