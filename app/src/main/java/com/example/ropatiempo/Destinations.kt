package com.example.ropatiempo

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.example.ropatiempo.LText as Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color
import androidx.glance.appwidget.updateAll

// Fila de un destino: emoticono del tiempo actual, nombre, y a la derecha máxima/mínima y lluvia
@Composable
fun DestinationLine(name: String, subtitle: String?, weather: PlaceWeather?, failed: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val current = weather?.now?.current
        Text(
            if (current != null) weatherEmoji(current.weatherCode, partOf(current.hour).night) else "⏳",
            fontSize = 28.sp
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            when {
                weather != null -> {
                    Text(
                        "${weather.now.dayMax.roundToInt()}° / ${weather.now.dayMin.roundToInt()}°",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text("🌧 ${weather.now.rainLeft}%")
                }
                failed -> Text("sin datos")
                else -> Text("…")
            }
        }
    }
}

// Evolución del día: un emoticono cada 3 horas con su temperatura debajo (se desliza hacia los lados)
@Composable
private fun DayStrip(hours: List<HourForecast>) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 6.dp)
    ) {
        hours.filterIndexed { i, _ -> i % 3 == 0 }.forEach { h ->
            Column(Modifier.width(54.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${h.hour}h", style = MaterialTheme.typography.labelSmall)
                Text(weatherEmoji(h.weatherCode, partOf(h.hour).night), fontSize = 24.sp)
                Text("${h.temperature.roundToInt()}°", style = MaterialTheme.typography.bodyMedium)
                if (h.rainProbability >= 30) {
                    Text("🌧${h.rainProbability}%", style = MaterialTheme.typography.labelSmall)
                } else {
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
    }
}

// Tarjeta del tiempo de un lugar: resumen y evolución; al pulsar se expande el detalle por franjas
@Composable
private fun PlaceWeatherCard(
    name: String,
    subtitle: String?,
    result: Result<PlaceWeather>?,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val pw = result?.getOrNull()
    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(vertical = 10.dp)
        ) {
            DestinationLine(
                name = name,
                subtitle = subtitle,
                weather = pw,
                failed = result?.isFailure == true
            )
            if (pw != null) {
                val feels = pw.next24h.map { it.feelsLike }
                Text(
                    "Sensación ${feels.min().roundToInt()}° a ${feels.max().roundToInt()}° (próximas 24 h)",
                    style = MaterialTheme.typography.bodySmall
                )
                DayStrip(pw.next24h)
            }
            Text(
                if (expanded) "Toca para ocultar el detalle" else "Toca para ver el detalle",
                style = MaterialTheme.typography.labelSmall
            )
        }
        if (expanded) {
            when {
                pw != null -> segmentsOf(pw.next24h).forEach { SegmentCard(it) }
                result?.isFailure == true ->
                    Text("No se pudo descargar el tiempo: ${result.exceptionOrNull()?.message}")
                else -> Text("Cargando…")
            }
        }
        HorizontalDivider()
    }
}

// Título de sección con atajos a los ajustes relacionados
@Composable
private fun SectionHeader(title: String, actions: List<Pair<String, () -> Unit>>) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        actions.forEach { (label, go) -> TextButton(onClick = go) { Text(label) } }
    }
}

// Pantalla principal: resumen de hoy, el tiempo y, abajo, las incidencias
@Composable
fun TodayScreen(
    data: AppData,
    onOpen: (Screen) -> Unit,
    focusIncidents: Int = 0,
    modifier: Modifier = Modifier
) {
    val start = remember { hourStart() }
    val groups = remember(data) {
        upcomingStops(data, start).groupBy { it.place.id }.values.toList()
    }

    var plan by remember { mutableStateOf<DayPlan?>(null) }
    var planIsTomorrow by remember { mutableStateOf(false) }
    var planMessage by remember { mutableStateOf("Calculando…") }
    var trips by remember { mutableStateOf<List<TripCheck>>(emptyList()) }
    var weather by remember { mutableStateOf<Map<String, Result<PlaceWeather>>>(emptyMap()) }
    var expandedId by remember(groups) { mutableStateOf("") }
    var incidents by remember { mutableStateOf<List<String>?>(null) }
    var commuteLine by remember { mutableStateOf<String?>(null) }
    var sections by remember { mutableStateOf<List<IncidentSection>>(emptyList()) }
    var showDetail by remember { mutableStateOf(false) }

    val appContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(data) {
        commuteLine = runCatching {
            commuteSummary(appContext, data, LocalDateTime.now())?.let { c ->
                listOfNotNull(c.headline, alarmAdvice(appContext, c, LocalDateTime.now())).joinToString("\n")
            }
        }.getOrNull()
    }

    // Resumen de incidencias de las próximas 24 horas (DGT, Consorcio y Cercanías)
    LaunchedEffect(data) {
        incidents = null
        val report = runCatching { incidentReport(data, start, start.plusHours(24)) }.getOrNull()
        sections = report?.sections.orEmpty()
        incidents = report?.summaryLines() ?: emptyList()
    }

    // Resumen: lo que queda de hoy y, si el día ya terminó, el de mañana
    LaunchedEffect(data) {
        plan = null
        planIsTomorrow = false
        planMessage = "Calculando…"
        try {
            val now = LocalDateTime.now()
            var result = planDay(data, now.toLocalDate(), now.hour)
            if (result == null) {
                result = planDay(data, now.toLocalDate().plusDays(1))
                planIsTomorrow = result != null
            }
            plan = result
            if (result == null) planMessage = "No hay datos para hoy ni para mañana"
        } catch (e: Exception) {
            planMessage = "No se pudo calcular: ${e.message}"
        }
    }

    // Trayectos al aire libre de las próximas 24 horas
    LaunchedEffect(data) {
        trips = try {
            tripChecks(data, start, start.plusHours(24))
        } catch (e: Exception) {
            emptyList()
        }
    }

    // Tiempo de cada destino de las próximas 24 horas
    LaunchedEffect(groups) {
        weather = emptyMap()
        val places = groups.map { it.first().place }
        weather = coroutineScope {
            places.map { p -> async { p.id to runCatching { weatherFor(p) } } }.awaitAll()
        }.toMap()
    }

    // El conjunto de hoy: el mismo que enseña el widget
    val scope = rememberCoroutineScope()
    var today by remember { mutableStateOf<TodayLook?>(null) }
    LaunchedEffect(data) { today = runCatching { todayLook(appContext, data, LocalDateTime.now()) }.getOrNull() }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    // Desde el widget: bajar hasta las incidencias (la última tarjeta)
    LaunchedEffect(focusIncidents, groups.size) {
        if (focusIncidents > 0) {
            kotlinx.coroutines.delay(300)
            listState.animateScrollToItem((if (commuteLine != null) 1 else 0) + 3 + groups.size)
        }
    }

    LazyColumn(modifier.padding(horizontal = 16.dp), state = listState) {
        // 0. Cómo llegar y alarma
        commuteLine?.let { line ->
            item {
                androidx.compose.material3.Card(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp),
                    colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("🚪 " + tr("Tu próximo trayecto", "Your next trip", "Deine nächste Fahrt"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }
        // Lo que toca llevar, montado con tus prendas, y el acceso al generador
        item {
            val t = today
            val look = t?.look()
            if (t == null || t.plan.mode == WearMode.NIGHT || look == null || look.all.isEmpty()) SectionCard(title = "✨ " + tr("¿Qué vas a hacer?", "What are you up to?", "Was hast du vor?")) {
                Text(tr("Dime el plan y te monto un conjunto con tu ropa y el tiempo que va a hacer.", "Tell me the plan and I'll put together an outfit from your clothes and the forecast.", "Sag mir, was du vorhast, und ich stelle ein Outfit zusammen."), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { onOpen(Screen.GENERATE) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(tr("Generar conjunto", "Generate outfit", "Outfit generieren")) }
            } else SectionCard(title = "${t.occasion.emoji} ${t.occasion.label}", subtitle = if (t.manual) tr("Cambio de planes: elegido por ti", "Change of plans: chosen by you", "Planänderung: von dir gewählt") else tr("Lo que toca llevar hoy", "What to wear today", "Was du heute tragen solltest")) {
                OutfitPicture(look)
                FavoriteButton(look)
                Text(look.all.joinToString(" · ") { it.title() }, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                t.ctx?.let { c -> Recommender.why(look, c, data.clothing, WearState(appContext).memory(java.time.LocalDate.now())).forEach { Text(it, style = MaterialTheme.typography.bodySmall) } }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                        scope.launch {
                            today = runCatching { todayLook(appContext, data, LocalDateTime.now(), another = true) }.getOrNull() ?: today
                            runCatching { WearWidget().updateAll(appContext) }
                        }
                    }) { Text("🔄 " + tr("Otro", "Another", "Anderes")) }
                    Button(modifier = Modifier.weight(1f), onClick = { onOpen(Screen.GENERATE) }) { Text("✨ " + tr("Cambio de planes", "Change of plans", "Planänderung"), maxLines = 1) }
                }
            }
        }
        // 1. Resumen de hoy (y trayectos con lluvia)
        item {
            SectionCard(title = if (planIsTomorrow) tr("Mañana","Tomorrow","Morgen") else tr("Hoy","Today","Heute")) {
                Text(
                    plan?.toSummary() ?: planMessage,
                    style = MaterialTheme.typography.titleMedium
                )
                if (trips.any { it.risky }) {
                    Spacer(Modifier.height(16.dp))
                    trips.filter { it.risky }.forEach { c ->
                        Text(
                            c.describeTrip(start.toLocalDate()),
                            color = if (c.risky) MaterialTheme.colorScheme.error else Color.Unspecified,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                }
            }
        }
        item { Text(tr("El tiempo","Weather","Wetter"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp)) }
        // 2. El tiempo en cada lugar
        items(groups) { stops ->
            val place = stops.first().place
            PlaceWeatherCard(
                name = place.name,
                subtitle = stops.joinToString(" y ") { it.label(start) },
                result = weather[place.id],
                expanded = expandedId == place.id,
                onToggle = { expandedId = if (expandedId == place.id) "" else place.id }
            )
        }
        // 3. Incidencias: una línea de resumen y, si quieres, el detalle
        item {
            SectionCard(title = "🚦 " + tr("Incidencias","Incidents","Störungen")) {
                if (incidents == null) Text(tr("Comprobando…","Checking…","Prüfe…"))
                else if (incidents!!.isEmpty()) Text(tr("Sin trayectos que comprobar. Añade rutas en Configuración.","No trips to check. Add routes in Settings.","Keine Strecken zu prüfen."))
                else {
                    incidents!!.take(4).forEach {
                        Text(
                            it,
                            color = if (it.startsWith("⚠") || it.startsWith("❔")) MaterialTheme.colorScheme.error else Color.Unspecified,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                    if (incidents!!.size > 4) Text("+ ${incidents!!.size - 4} más", style = MaterialTheme.typography.bodySmall)
                }
                // Una sección por tipo de transporte, solo con datos comprobados
                sections.forEach { sec ->
                    Spacer(Modifier.height(8.dp))
                    Text("${sec.emoji} ${sec.title}", style = MaterialTheme.typography.titleSmall)
                    sec.items.forEach {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (it.startsWith("⚠") || it.startsWith("❔")) MaterialTheme.colorScheme.error else Color.Unspecified,
                            modifier = Modifier.padding(start = 8.dp, bottom = 2.dp)
                        )
                    }
                }
                TextButton(onClick = { showDetail = !showDetail }) {
                    Text(if (showDetail) tr("Ocultar detalle ▴","Hide details ▴","Details ausblenden ▴") else tr("Ver detalle ▾","Show details ▾","Details anzeigen ▾"))
                }
                if (showDetail) {
                    TransportStatusSection(data, start)
                    CercaniasStatusSection(data, start)
                    RoadStatusSection(data)
                    MissingRoutesNotice(data, start)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// Gestionar destinos: lista con el tiempo de cada uno
@Composable
fun ManageDestinationsScreen(
    data: AppData,
    onChange: (AppData) -> Unit,
    onOpen: (Place) -> Unit,
    modifier: Modifier = Modifier
) {
    var weather by remember { mutableStateOf<Map<String, Result<PlaceWeather>>>(emptyMap()) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(data.places) {
        weather = coroutineScope {
            data.places.map { p -> async { p.id to runCatching { weatherFor(p) } } }.awaitAll()
        }.toMap()
    }

    Column(modifier.padding(horizontal = 16.dp)) {
        message?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(8.dp))
        }
        LazyColumn {
            items(data.places) { p ->
                val result = weather[p.id]
                val isDefault = p.id == data.defaultPlaceId
                SectionCard {
                    Column(Modifier.fillMaxWidth().clickable { onOpen(p) }) {
                        DestinationLine(
                            name = p.name,
                            subtitle = if (isDefault) "Casa o residencia habitual" else null,
                            weather = result?.getOrNull(),
                            failed = result?.isFailure == true
                        )
                    }
                    if (!isDefault) {
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(tr("Voy en", "I go by", "Ich fahre mit"), style = MaterialTheme.typography.bodySmall)
                            TravelMode.values().forEach { m ->
                                androidx.compose.material3.FilterChip(
                                    selected = data.commute.modes[p.id] == m.name,
                                    onClick = { onChange(data.copy(commute = data.commute.copy(modes = data.commute.modes + (p.id to m.name)))) },
                                    label = { Text(m.emoji) }
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            enabled = !isDefault,
                            onClick = {
                                onChange(data.copy(defaultPlaceId = p.id))
                                message = null
                            }
                        ) { Text("Hacer mi casa habitual") }
                        TextButton(onClick = {
                            val used = data.blocks.any { it.placeId == p.id } ||
                                    data.temporaryChanges.any { it.placeId == p.id }
                            when {
                                isDefault ->
                                    message = "${p.name} es tu casa o residencia habitual. Elige otra como habitual antes de borrarla."
                                used ->
                                    message = "${p.name} se usa en tu horario. Cámbialo o quítalo del horario antes de borrarlo."
                                else -> {
                                    onChange(data.copy(places = data.places.filter { it.id != p.id }))
                                    message = null
                                }
                            }
                        }) { Text("Borrar") }
                    }
                }
            }
        }
    }
}

// El tiempo de las próximas 24 horas de un destino cualquiera
@Composable
fun PlaceDetailScreen(place: Place, modifier: Modifier = Modifier) {
    var result by remember(place.id) { mutableStateOf<Result<PlaceWeather>?>(null) }
    LaunchedEffect(place.id) { result = runCatching { weatherFor(place) } }

    LazyColumn(modifier.padding(horizontal = 16.dp)) {
        item {
            Column {
                Text("Próximas 24 horas", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
            }
        }
        val r = result
        when {
            r == null -> item { Text("Cargando…") }
            r.isFailure -> item { Text("No se pudo descargar el tiempo: ${r.exceptionOrNull()?.message}") }
            else -> items(segmentsOf(r.getOrThrow().next24h)) { seg -> SegmentCard(seg) }
        }
    }
}

// Buscador para añadir un destino
@Composable
fun AddDestinationScreen(
    data: AppData,
    onChange: (AppData) -> Unit,
    onPicked: (Place) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<PlaceResult>>(emptyList()) }
    var searchMessage by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Place?>(null) }
    val scope = rememberCoroutineScope()

    // Al añadir un destino se pregunta cómo vas
    pending?.let { place ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { },
            title = { Text(tr("¿Cómo vas a ${place.name}?", "How do you get to ${place.name}?", "Wie kommst du nach ${place.name}?")) },
            text = {
                Column {
                    Text(tr("Con esto calculo a qué hora salir y cuándo poner la alarma.", "With this I work out when to leave and when to set the alarm.", "Damit berechne ich, wann du losgehen und den Wecker stellen sollst."))
                    TravelMode.values().forEach { m ->
                        TextButton(onClick = {
                            val d = if (data.places.any { it.id == place.id }) data else data.copy(places = data.places + place)
                            onChange(d.copy(commute = d.commute.copy(modes = d.commute.modes + (place.id to m.name))))
                            pending = null
                            onPicked(place)
                        }) { Text("${m.emoji} ${m.label}") }
                    }
                }
            },
            confirmButton = { }
        )
    }

    Column(modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Buscar lugar") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Button(
                enabled = query.trim().length >= 2,
                onClick = {
                    scope.launch {
                        searchMessage = "Buscando…"
                        results = emptyList()
                        try {
                            results = searchPlaces(query)
                            searchMessage =
                                if (results.isEmpty()) "No se ha encontrado ningún lugar" else null
                        } catch (e: Exception) {
                            searchMessage = "No se pudo buscar: ${e.message}"
                        }
                    }
                }
            ) { Text("Buscar") }
        }
        searchMessage?.let { Text(it) }
        results.forEach { r ->
            TextButton(onClick = {
                // Si ya lo tenías guardado se reutiliza, y si no se añade
                val existing = data.places.firstOrNull {
                    it.name == r.place.name && abs(it.lat - r.place.lat) < 0.05
                }
                results = emptyList()
                query = ""
                val place = existing ?: r.place
                if (existing != null && data.commute.modes.containsKey(existing.id)) onPicked(existing)
                else pending = place
            }) { Text(r.description) }
        }
    }
}
