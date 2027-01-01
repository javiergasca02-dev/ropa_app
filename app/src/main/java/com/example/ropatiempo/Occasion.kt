package com.example.ropatiempo

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

// Qué vas a hacer. Cada ocasión tiene su escenario (assets/scenes), lo arreglado que hay que ir (level, 0 deporte … 4 traje)
// y qué prendas valen. rank decide cuál manda si en el mismo día hay varias: la más formal.
enum class Occasion(
    val emoji: String, private val es: String, private val en: String, private val de: String,
    val kind: PlaceKind, val level: Int, val rank: Int, val uses: Set<Use>, val tucked: Boolean = false
) {
    OFICINA("💼", "Oficina", "Office", "Büro", PlaceKind.TRABAJO, 3, 50, setOf(Use.TRABAJO), true),
    REUNION("🤝", "Reunión importante", "Important meeting", "Wichtiges Treffen", PlaceKind.TRABAJO, 4, 70, setOf(Use.TRABAJO, Use.TRABAJO_A_VECES), true),
    VIERNES("☕", "Oficina informal", "Casual office", "Lockeres Büro", PlaceKind.TRABAJO, 2, 45, setOf(Use.TRABAJO)),
    CENA("🍷", "Cena o cita", "Dinner or date", "Abendessen oder Date", PlaceKind.CASUAL, 3, 44, setOf(Use.DIARIO, Use.FINDE)),
    FAMILIA("🥘", "Comida familiar", "Family lunch", "Familienessen", PlaceKind.CASUAL, 2, 40, setOf(Use.DIARIO, Use.FINDE)),
    AMIGOS("🍻", "Cañas con amigos", "Drinks with friends", "Mit Freunden unterwegs", PlaceKind.CASUAL, 2, 30, setOf(Use.DIARIO, Use.FINDE)),
    PASEO("🚶", "Paseo o recados", "Walk or errands", "Spaziergang oder Besorgungen", PlaceKind.CASUAL, 1, 20, setOf(Use.DIARIO)),
    VIAJE("✈️", "Viaje", "Travelling", "Reise", PlaceKind.CASUAL, 1, 25, setOf(Use.DIARIO)),
    EVENTO("🎉", "Boda o evento", "Wedding or event", "Hochzeit oder Feier", PlaceKind.EVENTO, 4, 90, setOf(Use.EVENTO, Use.TRAJE), true),
    NAVIDAD("🎄", "Nochebuena, Navidad o Nochevieja", "Christmas or New Year's Eve", "Weihnachten oder Silvester", PlaceKind.EVENTO, 4, 95, setOf(Use.EVENTO, Use.TRAJE), true),
    CATERING("🍽", "Catering", "Catering", "Catering", PlaceKind.CATERING, 3, 80, setOf(Use.CATERING), true),
    GIMNASIO("🏋️", "Gimnasio", "Gym", "Fitnessstudio", PlaceKind.DEPORTE, 0, 5, setOf(Use.GIMNASIO)),
    CORRER("🏃", "Salir a correr", "Running", "Laufen", PlaceKind.DEPORTE, 0, 5, setOf(Use.CORRER)),
    RUGBY("🏉", "Rugby", "Rugby", "Rugby", PlaceKind.DEPORTE, 0, 6, setOf(Use.RUGBY)),
    MONTE("🥾", "Monte o senderismo", "Hiking", "Wandern", PlaceKind.DEPORTE, 0, 10, setOf(Use.MONTE)),
    PLAYA("🏖", "Playa", "Beach", "Strand", PlaceKind.PLAYA, 1, 15, setOf(Use.PLAYA)),
    CASA("🏠", "En casa", "At home", "Zu Hause", PlaceKind.CASUAL, 0, 0, setOf(Use.CASA));

    val label: String get() = tr(es, en, de)
    val sport: Boolean get() = kind == PlaceKind.DEPORTE
    val suit: Boolean get() = this == EVENTO || this == NAVIDAD
    val work: Boolean get() = kind == PlaceKind.TRABAJO
    val scene: String get() = "scenes/${name.lowercase()}.webp"
}

// La ocasión de un tramo del horario que solo tiene el tipo de sitio
fun defaultOccasion(k: PlaceKind): Occasion = when (k) {
    PlaceKind.TRABAJO -> Occasion.OFICINA
    PlaceKind.DEPORTE -> Occasion.MONTE
    PlaceKind.CATERING -> Occasion.CATERING
    PlaceKind.EVENTO -> Occasion.EVENTO
    PlaceKind.PLAYA -> Occasion.PLAYA
    PlaceKind.CASUAL -> Occasion.PASEO
}

object Occasions {
    // Palabras que delatan la ocasión, de lo más concreto a lo más general (sin tildes)
    private val WORDS: List<Pair<Occasion, List<String>>> = listOf(
        Occasion.NAVIDAD to listOf("nochebuena", "nochevieja", "navidad", "fin de ano", "ano nuevo", "christmas", "new year", "weihnacht", "silvester"),
        Occasion.CATERING to listOf("catering", "camarero", "servir mesas"),
        Occasion.EVENTO to listOf("boda", "bautizo", "comunion", "graduacion", "gala", "evento", "funeral", "ceremonia", "traje", "wedding", "hochzeit", "feier"),
        Occasion.RUGBY to listOf("rugby", "melee", "partido", "touch"),
        Occasion.GIMNASIO to listOf("gimnasio", "gym", "pesas", "entrenar", "entreno", "crossfit", "padel", "fitness", "spinning"),
        Occasion.CORRER to listOf("correr", "running", "carrera", "trotar", "estirar las piernas", "footing", "laufen", "joggen", "a run"),
        Occasion.MONTE to listOf("monte", "montana", "senderismo", "ruta", "excursion", "sierra", "campo", "hiking", "wandern", "camping"),
        Occasion.PLAYA to listOf("playa", "piscina", "beach", "strand", "pool"),
        Occasion.REUNION to listOf("reunion", "entrevista", "presentacion", "cliente", "meeting", "interview", "conferencia", "congreso", "defensa"),
        Occasion.VIERNES to listOf("oficina informal", "casual friday", "viernes en la oficina", "coworking", "teletrabajo", "clase", "universidad", "estudiar", "biblioteca"),
        Occasion.OFICINA to listOf("oficina", "trabajo", "trabajar", "curro", "currar", "office", "work", "buro", "arbeit", "getafe"),
        Occasion.CENA to listOf("cena", "cenar", "cita", "restaurante", "teatro", "opera", "novia", "aniversario", "discoteca", "salir de noche", "fiesta", "dinner", "date", "abendessen", "concierto"),
        Occasion.FAMILIA to listOf("familia", "abuel", "padres", "comida", "comer", "cumpleanos", "lunch", "familie", "suegr", "tios"),
        Occasion.AMIGOS to listOf("amigos", "canas", "cana", "terraza", "bar", "tapas", "cerveza", "cervezas", "copas", "drinks", "freunde", "cine"),
        Occasion.VIAJE to listOf("viaje", "viajar", "avion", "tren", "aeropuerto", "travel", "flight", "reise", "vuelo"),
        Occasion.CASA to listOf("casa", "sofa", "pelicula", "home", "zu hause", "descansar"),
        Occasion.PASEO to listOf("paseo", "pasear", "recados", "compra", "comprar", "compras", "supermercado", "medico", "dentista", "perro", "museo", "vuelta", "walk", "shopping", "spazier")
    )

    fun plain(s: String): String = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    // "Voy a una boda" → EVENTO; null si no se reconoce nada
    fun detect(text: String): Occasion? {
        val t = " " + plain(text).replace(Regex("[^a-z0-9 ]"), " ") + " "
        return WORDS.firstOrNull { (_, w) -> w.any { Regex("\\b" + Regex.escape(it) + (if (it.length >= 5) "" else "\\b")).containsMatchIn(t) } }?.first
    }

    fun isHoliday(d: LocalDate) = (d.monthValue == 12 && d.dayOfMonth in listOf(24, 25, 31))
    fun weekend(d: LocalDate) = d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY
}

// Lo que dura un tramo en un sitio
class StopAt(val place: Place, val from: LocalDateTime, val to: LocalDateTime)

// Un plan del día: una o varias cosas seguidas (sin volver a casa a cambiarse) con la ropa de la más formal
class DayItem(val occasion: Occasion, val block: ScheduleBlock, val stops: List<StopAt>, val bag: List<Occasion>) {
    val from: LocalDateTime get() = stops.first().from
    val to: LocalDateTime get() = stops.last().to     // una hora más allá del final: es la vuelta a casa
}

private const val HOME_GAP = 4   // con menos horas que estas entre dos planes no da tiempo a cambiarse

fun occasionOf(b: ScheduleBlock, date: LocalDate, hasSuit: Boolean): Occasion {
    val o = b.occasion ?: defaultOccasion(b.kind)
    if (hasSuit && Occasions.isHoliday(date) && !o.sport && o != Occasion.CATERING) return Occasion.NAVIDAD
    return if (o == Occasion.OFICINA && date.dayOfWeek == DayOfWeek.FRIDAY) Occasion.VIERNES else o
}

// Agrupa el horario de un día: lo que va seguido comparte conjunto (el más formal); el deporte siempre lleva el suyo
fun dayItems(data: AppData, date: LocalDate): List<DayItem> {
    val suit = data.wardrobe.any { it.kind == GarmentKind.AMERICANA }
    fun stop(b: ScheduleBlock) = StopAt(placeAt(data, date, b.fromHour), date.atTime(minOf(b.fromHour, 23), 0), date.atTime(0, 0).plusHours((b.toHour + 1).toLong()))
    val blocks = blocksOn(data, date).map { it to occasionOf(it, date, suit) }
    val sport = blocks.filter { it.second.sport }
    val groups = mutableListOf<MutableList<Pair<ScheduleBlock, Occasion>>>()
    blocks.filter { !it.second.sport }.forEach { p ->
        val last = groups.lastOrNull()
        if (last != null && p.first.fromHour - last.maxOf { it.first.toHour } < HOME_GAP) last += p else groups += mutableListOf(p)
    }
    val items = groups.map { g ->
        val main = g.maxByOrNull { it.second.rank }!!
        val end = g.maxOf { it.first.toHour }
        val bag = sport.filter { it.first.fromHour in g.first().first.fromHour..(end + 1) }.map { it.second }
        DayItem(main.second, main.first, g.map { stop(it.first) }, bag)
    } + sport.map { (b, o) -> DayItem(o, b, listOf(stop(b)), emptyList()) }
    return items.sortedBy { it.from }
}

// El plan que toca a una hora: durante el deporte manda el deporte; si no, el primero que no haya terminado
fun currentItem(items: List<DayItem>, now: LocalDateTime): DayItem? {
    fun end(i: DayItem) = i.to.minusHours(1)
    return items.firstOrNull { it.occasion.sport && !now.isBefore(it.from) && now.isBefore(end(it)) }
        ?: items.filter { now.isBefore(end(it)) }.minByOrNull { it.from }
}
