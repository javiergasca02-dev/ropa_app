package com.example.ropatiempo

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.updateAll
import com.example.ropatiempo.LText as Text
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// El conjunto montado delante del escenario de la ocasión. Si alguna prenda no tiene capa, se enseñan sus fotos sueltas
@Composable
fun OutfitPicture(look: Look, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var pic by remember { mutableStateOf<Bitmap?>(null) }
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(look.key, look.tucked) {
        pic = withContext(Dispatchers.Default) { runCatching { OutfitImage.render(context, look.slots(), look.tucked, true) }.getOrNull() }
        ready = true
    }
    val scene = remember(look.occasion) { OutfitImage.scene(context, look.occasion) }
    Box(modifier.fillMaxWidth().aspectRatio(0.8f).clip(RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) {
        scene?.let { Image(it.asImageBitmap(), look.occasion.label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        val p = pic
        if (p != null) Image(p.asImageBitmap(), look.all.joinToString { it.title() }, Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 12.dp), contentScale = ContentScale.Fit)
        else if (ready) Surface(color = Color(0xE6FFFFFF), shape = RoundedCornerShape(16.dp), modifier = Modifier.padding(16.dp)) {
            LooseGarments(look.all, Modifier.padding(12.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LooseGarments(l: List<Garment>, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { l.forEach { GarmentIcon(it, 88.dp) } }
}

// Estrella para guardar el conjunto en favoritos o quitarlo
@Composable
fun FavoriteButton(look: Look, modifier: Modifier = Modifier, onChange: () -> Unit = {}) {
    val context = LocalContext.current
    var on by remember(look.favId) { mutableStateOf(Favorites(context).has(look)) }
    TextButton(onClick = { on = Favorites(context).toggle(look); onChange() }, modifier = modifier) {
        Text(if (on) "⭐ " + tr("En favoritos (tocar para quitar)", "In favourites (tap to remove)", "In Favoriten (zum Entfernen tippen)") else "☆ " + tr("Guardar en favoritos", "Save to favourites", "Zu Favoriten"))
    }
}

// Las prendas del conjunto, una por línea, con su foto
@Composable
fun LookList(look: Look) {
    val names = listOf(
        look.base to tr("Base", "Base", "Basis"), look.upper to tr("Encima", "Over it", "Darüber"), look.coat to tr("Abrigo", "Coat", "Jacke"),
        look.legs to tr("Pantalón", "Trousers", "Hose"), look.shoes to tr("Calzado", "Shoes", "Schuhe")
    )
    names.forEach { (g, slot) ->
        if (g != null) Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            GarmentIcon(g, 44.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(g.title(), style = MaterialTheme.typography.bodyMedium)
                Text(if (g.kind == GarmentKind.AMERICANA) tr("Americana", "Jacket", "Sakko") else slot, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private enum class Span(val from: Int, val to: Int) { MORNING(8, 14), AFTERNOON(14, 20), NIGHT(20, 24), DAY(8, 22) }
private fun Span.label() = when (this) {
    Span.MORNING -> tr("Mañana", "Morning", "Vormittag"); Span.AFTERNOON -> tr("Tarde", "Afternoon", "Nachmittag")
    Span.NIGHT -> tr("Noche", "Evening", "Abend"); Span.DAY -> tr("Todo el día", "All day", "Ganzer Tag")
}

// Generador: dices qué vas a hacer y monta un conjunto para la ocasión; cada toque en «Generar otro» da uno distinto
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GenerateScreen(data: AppData, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val wear = remember { WearState(context) }
    val scroll = rememberScrollState()

    var text by remember { mutableStateOf("") }
    var occasion by remember { mutableStateOf<Occasion?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var tomorrow by remember { mutableStateOf(false) }
    var span by remember { mutableStateOf(LocalDateTime.now().hour.let { if (it < 13) Span.MORNING else if (it < 19) Span.AFTERNOON else Span.NIGHT }) }
    var placeId by remember { mutableStateOf(data.defaultPlaceId) }
    var fake by remember { mutableStateOf(false) }
    var temp by remember { mutableStateOf(10f) }
    var rain by remember { mutableStateOf(false) }

    var look by remember { mutableStateOf<Look?>(null) }
    var reasons by remember { mutableStateOf<List<String>>(emptyList()) }
    var weatherLine by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var resultY by remember { mutableStateOf(0) }
    // Lo que ya ha salido, para que el siguiente sea distinto (se olvida al cambiar de ocasión o de condiciones)
    var turn by remember { mutableStateOf(0) }
    val shown = remember { HashMap<String, Int>() }
    val looks = remember { HashSet<String>() }
    var manual by remember { mutableStateOf(wear.hasOverride(LocalDate.now()) || wear.hasOverride(LocalDate.now().plusDays(1))) }

    var favs by remember { mutableStateOf(Favorites(context).looks(data)) }
    var trialLeft by remember { mutableStateOf(wear.trialLeft()) }

    val setting = listOf(occasion, tomorrow, span, placeId, fake, temp.roundToInt(), rain)
    var last by remember { mutableStateOf<List<Any?>?>(null) }

    // fixed: un favorito concreto, al que solo se le añade el abrigo que pida el tiempo
    fun generate(o: Occasion, fixed: Look? = null) {
        if (busy) return
        busy = true
        focus.clearFocus()
        val now = listOf(o, tomorrow, span, placeId, fake, temp.roundToInt(), rain)
        if (last != now) { shown.clear(); looks.clear(); last = now }
        scope.launch {
            val date = LocalDate.now().plusDays(if (tomorrow) 1 else 0)
            val ctx: DayContext? = if (fake) DayContext(o.kind, temp.toDouble(), temp + 6.0, if (rain) 80 else 0, if (rain) "12:00" else null, 10.0)
            else {
                val place = data.places.firstOrNull { it.id == placeId } ?: homePlace(data)
                val all = runCatching { weatherFor(place).all }.getOrNull()
                val from = date.atTime(span.from, 0); val to = date.atStartOfDay().plusHours(span.to + 1L)
                val rest = all?.filter { !it.dateTime.isBefore(maxOf(from, LocalDateTime.now().withMinute(0).withSecond(0).withNano(0))) && it.dateTime.isBefore(to) }
                // Si la franja ya ha pasado, lo que queda de las próximas horas
                (rest?.ifEmpty { all.filter { !it.dateTime.isBefore(LocalDateTime.now().minusHours(1)) }.take(3) })?.let { contextOf(data, it, o.kind) }
            }
            if (ctx == null) {
                message = tr("No he podido consultar el tiempo. Prueba otra vez o usa «Probar otro tiempo».", "Could not get the weather. Try again or use «Try other weather».", "Wetter nicht verfügbar. Versuche es erneut oder nutze «Anderes Wetter testen».")
                busy = false
                return@launch
            }
            turn++
            val seed = (System.currentTimeMillis() / 1000).toInt() * 31 + turn
            val mem = withContext(Dispatchers.Default) { wear.memory(date) }
            val l = withContext(Dispatchers.Default) {
                Photos.loadPairs(context)
                if (fixed != null) Recommender.pick(data, o, ctx, date, seed, mem, fixed = fixed)
                else Recommender.pick(data, o, ctx, date, seed, mem, shown, looks)
                    ?: run { shown.clear(); looks.clear(); Recommender.pick(data, o, ctx, date, seed, mem) }
            }
            if (l != null) {
                l.all.forEach { shown[it.id] = (shown[it.id] ?: 0) + 1 }
                looks += Look(o, l.base, l.upper, null, l.legs, l.shoes, l.tucked).key
                reasons = Recommender.why(l, ctx, data.clothing, mem)
                weatherLine = "🌡 ${ctx.minFeel.roundToInt()}° " + tr("a", "to", "bis") + " ${ctx.maxFeel.roundToInt()}°  ·  ☂ ${ctx.maxRain}%"
                message = null
            }
            look = l
            busy = false
            kotlinx.coroutines.delay(120)
            scroll.animateScrollTo(resultY)
        }
    }

    fun fromText() {
        val o = Occasions.detect(text)
        if (o == null) message = tr("No sé qué ocasión es. Elige la que más se parezca de la lista.", "I don't recognise that occasion. Pick the closest one below.", "Diesen Anlass kenne ich nicht. Wähle den ähnlichsten aus der Liste.")
        else { occasion = o; message = null; generate(o) }
    }

    Column(modifier.verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp)) {
        OutlinedTextField(
            value = text, onValueChange = { text = it },
            label = { Text(tr("¿Qué vas a hacer?", "What are you going to do?", "Was hast du vor?")) },
            placeholder = { Text(tr("Ej.: voy a cenar con mi novia", "E.g. dinner with my girlfriend", "Z. B. Abendessen mit Freunden")) },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { if (text.isNotBlank()) fromText() })
        )
        message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
        Spacer(Modifier.height(10.dp))
        Text(tr("O elige la ocasión", "Or pick the occasion", "Oder wähle den Anlass"), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Occasion.values().forEach { o ->
                val on = o == occasion
                Column(Modifier.width(104.dp).clickable { occasion = o; text = ""; message = null }, horizontalAlignment = Alignment.CenterHorizontally) {
                    val img = remember(o) { OutfitImage.scene(context, o, 4) }
                    Box(Modifier.width(104.dp).height(112.dp).clip(RoundedCornerShape(14.dp))
                        .border(if (on) 3.dp else 0.dp, if (on) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(14.dp))) {
                        img?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                        Text(o.emoji, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.align(Alignment.Center))
                    }
                    Text(o.label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, minLines = 2, maxLines = 2,
                        color = if (on) MaterialTheme.colorScheme.primary else Color.Unspecified, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = !tomorrow, onClick = { tomorrow = false }, label = { Text(tr("Hoy", "Today", "Heute")) })
            FilterChip(selected = tomorrow, onClick = { tomorrow = true }, label = { Text(tr("Mañana", "Tomorrow", "Morgen")) })
            Spacer(Modifier.width(6.dp))
            Span.values().forEach { s -> FilterChip(selected = span == s, onClick = { span = s }, label = { Text("🕒 " + s.label()) }) }
        }
        if (data.places.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            data.places.forEach { p -> FilterChip(selected = placeId == p.id, onClick = { placeId = p.id }, label = { Text("📍 ${p.name}") }) }
        }
        SwitchRow(tr("Probar otro tiempo", "Try other weather", "Anderes Wetter testen"), fake, tr("Para ver qué recomendaría con frío, calor o lluvia", "See what it suggests when cold, hot or rainy", "Was bei Kälte, Hitze oder Regen empfohlen wird")) { fake = it }
        if (fake) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${temp.roundToInt()}°", Modifier.width(44.dp), style = MaterialTheme.typography.titleMedium)
            Slider(temp, { temp = it }, Modifier.weight(1f), valueRange = -5f..35f)
            FilterChip(selected = rain, onClick = { rain = !rain }, label = { Text("☂️ " + tr("Lluvia", "Rain", "Regen")) }, modifier = Modifier.padding(start = 8.dp))
        }
        val again = look != null && last == setting && text.isBlank().let { it || Occasions.detect(text) == occasion }
        Button(
            enabled = !busy && (occasion != null || text.isNotBlank()), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            onClick = { val o = occasion; if (text.isNotBlank() && Occasions.detect(text) != o) fromText() else if (o != null) generate(o) else fromText() }
        ) { Text(if (busy) tr("Montando…", "Putting it together…", "Wird zusammengestellt…") else if (again) "🔄 " + tr("Generar otro", "Generate another", "Anderes generieren") else "✨ " + tr("Generar", "Generate", "Generieren"), style = MaterialTheme.typography.titleMedium) }
        if (manual) TextButton(onClick = {
            wear.clearOverride(); manual = false
            scope.launch { WearWidget().updateAll(context) }
        }) { Text("↩ " + tr("Quitar el cambio de planes y volver a lo automático", "Undo the change of plans and go back to automatic", "Planänderung aufheben, zurück zur Automatik")) }

        Spacer(Modifier.height(1.dp).onGloballyPositioned { resultY = it.positionInParent().y.roundToInt() })
        look?.let { l ->
            Text("${l.occasion.emoji} ${l.occasion.label}", style = MaterialTheme.typography.titleLarge)
            Text(weatherLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            OutfitPicture(l)
            FavoriteButton(l) { favs = Favorites(context).looks(data) }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !busy, onClick = { generate(l.occasion) }, modifier = Modifier.weight(1f)) { Text("🔄 " + tr("Otro", "Another", "Anderes")) }
                Button(modifier = Modifier.weight(1f), onClick = {
                    val date = LocalDate.now().plusDays(if (tomorrow) 1 else 0)
                    wear.setOverride(date, l); manual = true
                    scope.launch { WearWidget().updateAll(context) }
                    android.widget.Toast.makeText(context, if (tomorrow) tr("Mañana saldrá en el widget", "It will be on the widget tomorrow", "Morgen im Widget") else tr("Puesto en el widget para hoy", "On the widget for today", "Für heute im Widget"), android.widget.Toast.LENGTH_SHORT).show()
                }) { Text("✔ " + if (tomorrow) tr("Para mañana", "For tomorrow", "Für morgen") else tr("Me lo pongo", "Wear it", "Anziehen")) }
            }
            SectionCard { LookList(l) }
            if (reasons.isNotEmpty()) SectionCard(title = tr("Por qué", "Why", "Warum")) { reasons.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 4.dp)) } }
        }
        SectionCard(title = "⭐ " + tr("Tus favoritos", "Your favourites", "Deine Favoriten")) {
            if (favs.isEmpty()) Text(tr("Cuando un conjunto te guste, toca «Guardar en favoritos» y aparecerá aquí.", "When you like an outfit, tap «Save to favourites» and it will show here.", "Gefällt dir ein Outfit, tippe auf «Zu Favoriten», dann erscheint es hier."), style = MaterialTheme.typography.bodyMedium)
            else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                favs.forEach { f ->
                    androidx.compose.runtime.key(f.favId) {
                        Column(Modifier.width(132.dp).clickable(enabled = !busy) { occasion = f.occasion; text = ""; generate(f.occasion, f) }) {
                            OutfitPicture(f)
                            Text("${f.occasion.emoji} ${f.occasion.label}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
                            Text(listOfNotNull(f.upper ?: f.base, f.legs).joinToString(" + ") { it.title() }, style = MaterialTheme.typography.labelSmall, maxLines = 2)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(if (trialLeft > 0) "🔁 " + tr("Mes de prueba: quedan $trialLeft días. Se va rotando la ropa para que pruebes conjuntos; después saldrán primero tus favoritos.", "Trial month: $trialLeft days left. Clothes rotate so you can try outfits; after that your favourites come first.", "Testmonat: noch $trialLeft Tage. Die Kleidung rotiert zum Ausprobieren; danach kommen deine Favoriten zuerst.")
                else tr("Tus favoritos salen primero cuando encajan con la ocasión y el tiempo.", "Your favourites come first when they suit the occasion and the weather.", "Deine Favoriten kommen zuerst, wenn sie zu Anlass und Wetter passen."), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { if (trialLeft > 0) wear.endTrial() else wear.restartTrial(); trialLeft = wear.trialLeft(); last = null }) {
                Text(if (trialLeft > 0) tr("Terminar ya y priorizar favoritos", "End now and put favourites first", "Jetzt beenden, Favoriten zuerst") else tr("Empezar otro mes de prueba", "Start another trial month", "Neuen Testmonat starten"))
            }
            Text("🧺 " + tr("Camisas, camisetas y polos descansan $WASH_DAYS días antes de volver a salir.", "Shirts, T-shirts and polos rest $WASH_DAYS days before coming up again.", "Hemden, T-Shirts und Polos pausieren $WASH_DAYS Tage."), style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(24.dp))
    }
}

