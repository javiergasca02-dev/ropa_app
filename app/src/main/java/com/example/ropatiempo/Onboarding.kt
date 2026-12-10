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
import com.example.ropatiempo.LText as Text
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

private const val LAST_STEP = 6
private const val CLOTHING_STEP = 5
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
                1 -> HomeStep(data, onChange)
                2 -> FavoritesStep(data, onChange)
                3 -> ScheduleStep(data, onChange)
                4 -> CommuteStep(data, onChange)
                5 -> ClothingStep(data, onChange, onDone = { step++ })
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
            if (step != CLOTHING_STEP && step != LAST_STEP) {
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
        "Te diremos qué ropa llevar según el tiempo de los sitios donde vas a estar, " +
                "a qué hora salir de casa y cuándo poner la alarma. Todo lo verás en el widget.",
        style = MaterialTheme.typography.bodyLarge
    )
    Spacer(Modifier.height(12.dp))
    Text(
        "Vamos a dejarlo listo en unos pasos. Puedes cambiar todo después en Configuración.",
        style = MaterialTheme.typography.bodyLarge
    )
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

    fun setBlock(placeId: String, days: Set<DayOfWeek>, fromMin: Int, to: Int, places: List<Place> = data.places) {
        onChange(
            data.copy(
                places = places,
                blocks = data.blocks.filter { it.id != WORK_BLOCK_ID } +
                        ScheduleBlock(WORK_BLOCK_ID, days, fromMin / 60, to, placeId, null, null, null, null, PlaceKind.TRABAJO, fromMin % 60)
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
                (block?.let { it.fromHour * 60 + it.fromMinute }) ?: (9 * 60),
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
                        if (next.isNotEmpty()) setBlock(work.id, next, block.fromHour * 60 + block.fromMinute, block.toHour)
                    },
                    label = { Text(letters.getValue(d)) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        TimeField(tr("Tienes que estar a las", "You have to be there at", "Du musst da sein um"), block.fromHour * 60 + block.fromMinute,
            { setBlock(work.id, block.days, it, block.toHour) }, range = 0..(block.toHour * 60 - 30).coerceAtLeast(0))
        TimeField(tr("Te vas a las", "You leave at", "Du gehst um"), block.toHour * 60,
            { setBlock(work.id, block.days, block.fromHour * 60 + block.fromMinute, it / 60) },
            range = (block.fromHour * 60 + 60)..24 * 60, hourOnly = true)
    }
}

@Composable
private fun CommuteStep(data: AppData, onChange: (AppData) -> Unit) {
    val block = data.blocks.firstOrNull { it.id == WORK_BLOCK_ID }
    val work = block?.let { b -> data.places.firstOrNull { it.id == b.placeId } }
    val home = data.places.firstOrNull { it.id == data.defaultPlaceId }

    StepTitle("¿Cómo vas?")
    if (work == null || home == null || home.id == work.id) {
        Text("Como no sales a otro sitio, no hace falta nada más aquí. Cuando añadas un destino te preguntaré cómo vas.", style = MaterialTheme.typography.bodyLarge)
        return
    }
    Text("Elige cómo vas de ${home.name} a ${work.name}. La app buscará sola la mejor ruta, te dirá a qué hora salir y cuándo poner la alarma.", style = MaterialTheme.typography.bodyLarge)
    Spacer(Modifier.height(12.dp))
    val cur = data.commute.modes[work.id]
    TravelMode.values().forEach { m ->
        val sel = cur == m.name
        val mod = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        if (sel) Button(onClick = {}, modifier = mod) { Text("${m.emoji} ${m.label}") }
        else OutlinedButton(onClick = { onChange(data.copy(commute = data.commute.copy(modes = data.commute.modes + (work.id to m.name)))) }, modifier = mod) { Text("${m.emoji} ${m.label}") }
    }
    Spacer(Modifier.height(12.dp))
    SectionCard {
        ValueStepper("Tiempo para prepararte", data.commute.prepMinutes, 0..180, step = 5, format = { "$it min" },
            subtitle = "Desde que suena la alarma hasta que sales de casa") {
            onChange(data.copy(commute = data.commute.copy(prepMinutes = it)))
        }
        ValueStepper("Llegar con margen de", data.commute.marginMinutes, 0..60, step = 5, format = { "$it min" }) {
            onChange(data.copy(commute = data.commute.copy(marginMinutes = it)))
        }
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
                            weekdayEndHour = c.weekdayEndHour,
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
    val home = data.places.firstOrNull { it.id == data.defaultPlaceId }?.name ?: "?"
    val workBlock = data.blocks.firstOrNull { it.id == WORK_BLOCK_ID }
    val workName = workBlock?.let { b -> data.places.firstOrNull { it.id == b.placeId }?.name }

    StepTitle("Todo listo")
    SectionCard {
        Text("🏠 Tu casa: $home", style = MaterialTheme.typography.bodyLarge)
        Text(
            if (workBlock != null && workName != null) "🗓 $workName, de ${fmtTime(workBlock.fromHour * 60 + workBlock.fromMinute)} a ${fmtTime(workBlock.toHour * 60)}"
            else "🗓 Estás siempre en casa", style = MaterialTheme.typography.bodyLarge
        )
        Text("👕 Recomendación de ropa configurada", style = MaterialTheme.typography.bodyLarge)
    }
    Spacer(Modifier.height(8.dp))
    Text(
        "Añade el widget de RopaTiempo a tu pantalla de inicio: ahí verás la ropa, a qué hora salir y la alarma. " +
            "Si quieres un aviso cuando haya un retraso imprevisto, actívalo en Configuración > Avisos de retraso (opcional).",
        style = MaterialTheme.typography.bodyLarge
    )
    Spacer(Modifier.height(24.dp))
    Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) { Text("Empezar") }
}
