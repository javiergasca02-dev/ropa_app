package com.example.ropatiempo

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

// Recuerda si ya se hizo el asistente de bienvenida
object Onboarding {
    private fun prefs(c: Context) =
        c.applicationContext.getSharedPreferences("ropatiempo_onboarding", Context.MODE_PRIVATE)

    fun isDone(c: Context): Boolean = prefs(c).getBoolean("done", false)

    fun setDone(c: Context, done: Boolean) {
        prefs(c).edit().putBoolean("done", done).apply()
    }
}

private const val LAST_STEP = 8
private const val WORK_BLOCK_ID = "onboarding-work"

@Composable
fun OnboardingScreen(
    data: AppData,
    onChange: (AppData) -> Unit,
    tick: Int,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    var step by rememberSaveable { mutableStateOf(0) }

    Column(modifier.padding(24.dp)) {
        if (step in 1 until LAST_STEP) {
            Text("Paso $step de ${LAST_STEP - 1}", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            when (step) {
                0 -> WelcomeStep()
                1 -> NotificationsStep(tick)
                2 -> AlertModeStep(data, onChange, tick)
                3 -> HomeStep(data, onChange)
                4 -> FavoritesStep(data, onChange)
                5 -> ScheduleStep(data, onChange)
                6 -> RoutesStep(data, onChange)
                7 -> ClothingStep(data, onChange, onDone = { step++ })
                else -> DoneStep(data, tick, onContinue = onFinish)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (step in 1..LAST_STEP) {
                TextButton(onClick = { step-- }) { Text("Atrás") }
            }
            Spacer(Modifier.weight(1f))
            // En el paso de la ropa y en el final se avanza con sus propios botones
            if (step != 7 && step != LAST_STEP) {
                Button(onClick = { step++ }) { Text(if (step == 0) "Vamos allá" else "Siguiente") }
            }
        }
    }
}

@Composable
private fun StepTitle(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun WelcomeStep() {
    StepTitle("Bienvenido a RopaTiempo")
    Text(
        "Cada mañana, cuando suene tu alarma, te diremos qué ropa llevar según el tiempo " +
                "de los sitios donde vas a estar ese día.",
        style = MaterialTheme.typography.bodyLarge
    )
    Spacer(Modifier.height(12.dp))
    Text(
        "Vamos a dejarlo listo en unos pasos. Puedes cambiar todo después en Configuración.",
        style = MaterialTheme.typography.bodyLarge
    )
}

@Composable
private fun PermissionRow(
    title: String,
    why: String,
    granted: Boolean,
    buttonText: String,
    onClick: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(why)
        Spacer(Modifier.height(6.dp))
        if (granted) {
            Text("✓ Concedido", color = MaterialTheme.colorScheme.primary)
        } else {
            Button(onClick = onClick) { Text(buttonText) }
        }
    }
}

@Composable
private fun NotificationsStep(tick: Int) {
    val context = LocalContext.current
    var bump by remember { mutableStateOf(0) }
    val granted = remember(tick, bump) { hasNotificationPermission(context) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        bump++
    }

    StepTitle("Notificaciones")
    PermissionRow(
        title = "Permitir notificaciones",
        why = "Así podremos enseñarte cada mañana qué ropa llevar. Sin este permiso no podemos avisarte.",
        granted = granted,
        buttonText = "Permitir notificaciones"
    ) {
        if (Build.VERSION.SDK_INT >= 33) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

@Composable
private fun ModeOption(selected: Boolean, title: String, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(Modifier.padding(top = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text)
        }
    }
}

@Composable
private fun AlertModeStep(data: AppData, onChange: (AppData) -> Unit, tick: Int) {
    val context = LocalContext.current
    val canExact = remember(tick) { WakeScheduler.canScheduleExact(context) }
    val ignoringBattery = remember(tick) {
        context.getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(context.packageName)
    }
    val source = data.notify.source

    StepTitle("¿Cuándo quieres el aviso?")
    ModeOption(
        selected = source == WakeSource.CLOCK,
        title = "Con la alarma de mi reloj (recomendado)",
        text = "Te avisamos cuando suene la primera alarma del día. Si cambias la alarma, el aviso se adapta solo."
    ) { onChange(data.copy(notify = data.notify.copy(source = WakeSource.CLOCK))) }
    ModeOption(
        selected = source == WakeSource.FIXED,
        title = "A una hora fija",
        text = "Tú eliges a qué hora quieres recibirlo."
    ) { onChange(data.copy(notify = data.notify.copy(source = WakeSource.FIXED))) }

    if (source == WakeSource.FIXED) {
        val wd = data.wakeUps.firstOrNull { DayOfWeek.MONDAY in it.days } ?: WakeUp(WEEKDAYS, 7, 0)
        val we = data.wakeUps.firstOrNull { DayOfWeek.SATURDAY in it.days } ?: WakeUp(WEEKEND, 9, 0)
        fun save(a: WakeUp, b: WakeUp) = onChange(data.copy(wakeUps = listOf(a, b)))

        Spacer(Modifier.height(8.dp))
        Text("De lunes a viernes", style = MaterialTheme.typography.titleSmall)
        Stepper("Hora", wd.hour, 0..23, { save(wd.copy(hour = it), we) })
        Stepper("Minutos", wd.minute, 0..55, { save(wd.copy(minute = it), we) }, step = 5) {
            it.toString().padStart(2, '0')
        }
        Text("Sábado y domingo", style = MaterialTheme.typography.titleSmall)
        Stepper("Hora", we.hour, 0..23, { save(wd, we.copy(hour = it)) })
        Stepper("Minutos", we.minute, 0..55, { save(wd, we.copy(minute = it)) }, step = 5) {
            it.toString().padStart(2, '0')
        }
    }

    Spacer(Modifier.height(16.dp))
    PermissionRow(
        title = "Avisos a la hora exacta",
        why = "Para avisarte justo a tu hora, Android nos pide permiso para programar avisos exactos. " +
                "No tocamos tus alarmas: solo consultamos a qué hora suena la próxima.",
        granted = canExact,
        buttonText = "Dar permiso"
    ) {
        context.startActivity(
            Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}")
            )
        )
    }
    PermissionRow(
        title = "Ahorro de batería",
        why = "Evita que el móvil retrase el aviso de la mañana.",
        granted = ignoringBattery,
        buttonText = "Quitar restricción"
    ) {
        context.startActivity(
            Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}")
            )
        )
    }
}

@Composable
private fun HomeStep(data: AppData, onChange: (AppData) -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<PlaceResult>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val home = data.places.firstOrNull { it.id == data.defaultPlaceId }

    StepTitle("¿Dónde vives?")
    Text(
        "Es el sitio donde estás cuando tu horario no dice otra cosa. " +
                "Busca tu barrio o tu ciudad.",
        style = MaterialTheme.typography.bodyLarge
    )
    Spacer(Modifier.height(8.dp))
    home?.let { Text("Ahora: ${it.name}", style = MaterialTheme.typography.titleMedium) }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Buscar lugar") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.padding(4.dp))
        Button(
            enabled = query.trim().length >= 2,
            onClick = {
                scope.launch {
                    message = "Buscando…"
                    results = emptyList()
                    try {
                        results = searchPlaces(query)
                        message = if (results.isEmpty()) "No se ha encontrado ningún lugar" else null
                    } catch (e: Exception) {
                        message = "No se pudo buscar: ${e.message}"
                    }
                }
            }
        ) { Text("Buscar") }
    }
    message?.let { Text(it) }
    results.forEach { r ->
        TextButton(onClick = {
            val existing = data.places.firstOrNull {
                it.name == r.place.name && abs(it.lat - r.place.lat) < 0.05
            }
            val chosen = existing ?: r.place
            onChange(
                data.copy(
                    places = if (existing == null) data.places + r.place else data.places,
                    defaultPlaceId = chosen.id
                )
            )
            results = emptyList()
            query = ""
        }) { Text(r.description) }
    }
}

@Composable
private fun FavoritesStep(data: AppData, onChange: (AppData) -> Unit) {
    StepTitle("¿Cómo te mueves?")
    Text(
        "Marca los transportes que sueles usar y, si quieres, tus líneas. " +
                "Los usaremos para preparar tus rutas y avisarte de incidencias.",
        style = MaterialTheme.typography.bodyLarge
    )
    Spacer(Modifier.height(8.dp))
    FavoriteTransportsEditor(data.favorites) { onChange(data.copy(favorites = it)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleStep(data: AppData, onChange: (AppData) -> Unit) {
    val block = data.blocks.firstOrNull { it.id == WORK_BLOCK_ID }
    var goesOut by rememberSaveable { mutableStateOf(block != null) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<PlaceResult>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val work = block?.let { b -> data.places.firstOrNull { it.id == b.placeId } }

    fun setBlock(placeId: String, days: Set<DayOfWeek>, from: Int, to: Int, places: List<Place> = data.places) {
        onChange(
            data.copy(
                places = places,
                blocks = data.blocks.filter { it.id != WORK_BLOCK_ID } +
                        ScheduleBlock(WORK_BLOCK_ID, days, from, to, placeId, null, null)
            )
        )
    }

    StepTitle("Tu día a día")
    Text(
        "¿Pasas parte del día fuera de casa entre semana (trabajo, estudios…)? " +
                "Así sabremos qué tiempo te va a hacer en cada sitio.",
        style = MaterialTheme.typography.bodyLarge
    )
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (goesOut) {
            Button(onClick = {}, modifier = Modifier.weight(1f)) { Text("Voy a otro sitio") }
            OutlinedButton(
                onClick = {
                    goesOut = false
                    onChange(data.copy(blocks = data.blocks.filter { it.id != WORK_BLOCK_ID }))
                },
                modifier = Modifier.weight(1f)
            ) { Text("Estoy siempre en casa") }
        } else {
            OutlinedButton(onClick = { goesOut = true }, modifier = Modifier.weight(1f)) {
                Text("Voy a otro sitio")
            }
            Button(onClick = {}, modifier = Modifier.weight(1f)) { Text("Estoy siempre en casa") }
        }
    }

    if (!goesOut) return

    Spacer(Modifier.height(16.dp))
    Text("¿Dónde es?", style = MaterialTheme.typography.titleMedium)
    work?.let { Text("Ahora: ${it.name}", style = MaterialTheme.typography.bodyLarge) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Buscar lugar") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.padding(4.dp))
        Button(
            enabled = query.trim().length >= 2,
            onClick = {
                scope.launch {
                    message = "Buscando…"
                    results = emptyList()
                    try {
                        results = searchPlaces(query)
                        message = if (results.isEmpty()) "No se ha encontrado ningún lugar" else null
                    } catch (e: Exception) {
                        message = "No se pudo buscar: ${e.message}"
                    }
                }
            }
        ) { Text("Buscar") }
    }
    message?.let { Text(it) }
    results.forEach { r ->
        TextButton(onClick = {
            val existing = data.places.firstOrNull {
                it.name == r.place.name && abs(it.lat - r.place.lat) < 0.05
            }
            val chosen = existing ?: r.place
            setBlock(
                chosen.id,
                block?.days ?: WEEKDAYS,
                block?.fromHour ?: 9,
                block?.toHour ?: 18,
                if (existing == null) data.places + r.place else data.places
            )
            results = emptyList()
            query = ""
        }) { Text(r.description) }
    }

    if (block != null && work != null) {
        Spacer(Modifier.height(16.dp))
        Text("¿Qué días?", style = MaterialTheme.typography.titleMedium)
        val letters = mapOf(
            DayOfWeek.MONDAY to "L", DayOfWeek.TUESDAY to "M", DayOfWeek.WEDNESDAY to "X",
            DayOfWeek.THURSDAY to "J", DayOfWeek.FRIDAY to "V",
            DayOfWeek.SATURDAY to "S", DayOfWeek.SUNDAY to "D"
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            DayOfWeek.values().forEach { d ->
                FilterChip(
                    selected = d in block.days,
                    onClick = {
                        val next = if (d in block.days) block.days - d else block.days + d
                        if (next.isNotEmpty()) setBlock(work.id, next, block.fromHour, block.toHour)
                    },
                    label = { Text(letters.getValue(d)) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Stepper("Llegas a las", block.fromHour, 0..(block.toHour - 1), {
            setBlock(work.id, block.days, it, block.toHour)
        }) { "$it:00" }
        Stepper("Te vas a las", block.toHour, (block.fromHour + 1)..23, {
            setBlock(work.id, block.days, block.fromHour, it)
        }) { "$it:00" }
    }
}

@Composable
private fun RoutesStep(data: AppData, onChange: (AppData) -> Unit) {
    val block = data.blocks.firstOrNull { it.id == WORK_BLOCK_ID }
    val home = data.places.firstOrNull { it.id == data.defaultPlaceId }
    val work = block?.let { b -> data.places.firstOrNull { it.id == b.placeId } }
    var showDialog by remember { mutableStateOf(false) }

    StepTitle("Tus rutas")
    if (block == null || home == null || work == null || home.id == work.id) {
        Text(
            "Como no sales a otro sitio, no necesitas rutas. " +
                    "Si más adelante las quieres, las puedes crear en Configuración > Mis rutas.",
            style = MaterialTheme.typography.bodyLarge
        )
    } else {
        val out = routeFor(data, home.id, work.id)
        val back = routeFor(data, work.id, home.id)
        Text(
            "Cuéntanos cómo vas de ${home.name} a ${work.name}. Así avisaremos de lluvia e incidencias " +
                    "solo en tu recorrido, y no en todos los sitios.",
            style = MaterialTheme.typography.bodyLarge
        )
        Spacer(Modifier.height(12.dp))
        Text("Ida", style = MaterialTheme.typography.titleMedium)
        Text(
            out?.let { "✓ " + it.summary(data.places) } ?: "Todavía sin ruta",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(8.dp))
        Text("Vuelta", style = MaterialTheme.typography.titleMedium)
        Text(
            back?.let { "✓ " + it.summary(data.places) } ?: "Todavía sin ruta",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = { showDialog = true }, modifier = Modifier.fillMaxWidth()) {
            Text(if (out == null && back == null) "Crear mi ruta" else "Añadir otra ruta")
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Elige el transporte o calcula el recorrido en coche con las direcciones. " +
                    "Cuando termines la ida, marca «Añadir también la vuelta». " +
                    "Si prefieres, puedes saltarte este paso y hacerlo luego.",
            style = MaterialTheme.typography.bodySmall
        )
    }

    if (showDialog && home != null && work != null) {
        RouteDialog(
            initial = null,
            places = data.places,
            favorites = data.favorites,
            onSave = { new ->
                onChange(data.copy(routes = data.routes + new))
                showDialog = false
            },
            onDismiss = { showDialog = false },
            initialFrom = home.id,
            initialTo = work.id
        )
    }
}

@Composable
private fun ClothingStep(data: AppData, onChange: (AppData) -> Unit, onDone: () -> Unit) {
    var modifying by rememberSaveable { mutableStateOf(false) }
    val defaults = ClothingSettings()
    val c = data.clothing
    val coat = c.coatBelow.roundToInt()
    val hoodie = c.hoodieBelow.roundToInt()
    fun update(new: ClothingSettings) = onChange(data.copy(clothing = new))

    StepTitle("Qué ropa te recomendamos")
    Text(
        "Usamos la sensación térmica, no la temperatura del termómetro. Estos son los valores que usaremos:",
        style = MaterialTheme.typography.bodyLarge
    )
    Spacer(Modifier.height(8.dp))

    if (!modifying) {
        Text("🧥 Abrigo si baja de ${defaults.coatBelow.roundToInt()}°", style = MaterialTheme.typography.titleMedium)
        Text("👕 Sudadera si baja de ${defaults.hoodieBelow.roundToInt()}°", style = MaterialTheme.typography.titleMedium)
        Text("🎽 Camiseta con ${defaults.hoodieBelow.roundToInt()}° o más", style = MaterialTheme.typography.titleMedium)
        Text("☂ Paraguas con lluvia del ${defaults.rainAbove}% o más", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = {
                    update(
                        defaults.copy(
                            dayEndHour = c.dayEndHour,
                            tripMarginMinutes = c.tripMarginMinutes
                        )
                    )
                    onDone()
                },
                modifier = Modifier.weight(1f)
            ) { Text("Usar estos valores") }
            OutlinedButton(onClick = { modifying = true }, modifier = Modifier.weight(1f)) {
                Text("Modificar valores")
            }
        }
    } else {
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
        Spacer(Modifier.height(16.dp))
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Listo") }
    }
}

@Composable
private fun DoneStep(data: AppData, tick: Int, onContinue: () -> Unit) {
    val context = LocalContext.current
    val canExact = remember(tick) { WakeScheduler.canScheduleExact(context) }
    val notif = remember(tick) { hasNotificationPermission(context) }
    val allOk = canExact && notif
    val home = data.places.firstOrNull { it.id == data.defaultPlaceId }?.name ?: "?"
    val workBlock = data.blocks.firstOrNull { it.id == WORK_BLOCK_ID }
    val workName = workBlock?.let { b -> data.places.firstOrNull { it.id == b.placeId }?.name }

    StepTitle(if (allOk) "Todo está bien ajustado" else "Casi listo")

    @Composable
    fun Line(ok: Boolean, text: String) {
        Text(
            (if (ok) "✓ " else "✗ ") + text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
        )
    }

    Line(notif, if (notif) "Notificaciones permitidas" else "Faltan las notificaciones")
    Line(
        canExact,
        if (canExact) "Avisos a la hora exacta permitidos" else "Falta el permiso de avisos exactos"
    )
    Line(
        true,
        if (data.notify.source == WakeSource.CLOCK) "Aviso con la alarma de tu reloj"
        else "Aviso a una hora fija"
    )
    Line(true, "Tu casa habitual: $home")
    Line(
        true,
        if (workBlock != null && workName != null) "Tu horario: $workName, de ${workBlock.fromHour}:00 a ${workBlock.toHour}:00"
        else "Estás siempre en casa"
    )
    Line(true, "Recomendación de ropa configurada")
    Spacer(Modifier.height(16.dp))

    if (allOk) {
        Text(
            "No tienes que hacer nada más. Cada mañana recibirás el aviso con la ropa que llevar, " +
                    "aunque no abras la app. Solo entra si quieres cambiar algo.",
            style = MaterialTheme.typography.bodyLarge
        )
    } else {
        Text(
            "Sin los permisos que faltan no recibirás el aviso de la mañana. " +
                    "Puedes darlos más tarde en Configuración > Avisos.",
            color = MaterialTheme.colorScheme.error
        )
    }

    Spacer(Modifier.height(24.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(
            onClick = {
                Onboarding.setDone(context, true)
                (context as? Activity)?.finish()
            },
            modifier = Modifier.weight(1f)
        ) { Text("Cerrar la app") }
        Button(onClick = onContinue, modifier = Modifier.weight(1f)) { Text("Continuar") }
    }
}