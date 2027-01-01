package com.example.ropatiempo

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

// Un conjunto completo para una ocasión
class Look(
    val occasion: Occasion, val base: Garment?, val upper: Garment?, val coat: Garment?, val legs: Garment?, val shoes: Garment?,
    val tucked: Boolean, val score: Double = 0.0
) {
    val all: List<Garment> get() = listOfNotNull(base, upper, coat, legs, shoes)
    val key: String get() = all.joinToString("|") { it.id }
    fun slots(): Map<Slot, Garment?> = mapOf(Slot.BASE to base, Slot.UPPER to upper, Slot.COAT to coat, Slot.LEGS to legs, Slot.SHOES to shoes)
}

// Días que tienen que pasar para que una camisa, camiseta o polo vuelva a salir (da tiempo a lavarla)
const val WASH_DAYS = 10
val Garment.needsWash: Boolean get() = slot == Slot.BASE && !id.startsWith("def-")

// Identifica un conjunto favorito: ocasión, parte de arriba y pantalón (el abrigo depende del tiempo; la camiseta básica que no se ve, no cuenta)
fun lookId(o: Occasion, base: Garment?, upper: Garment?, legs: Garment?) =
    listOf(o.name, base?.id?.takeIf { !it.startsWith("def-") } ?: "", upper?.id ?: "", legs?.id ?: "").joinToString("|")
val Look.favId: String get() = lookId(occasion, base, upper, legs)

// Lo que la app recuerda al recomendar.
// worn: hace cuántos días te pusiste cada prenda. favs: conjuntos favoritos y su calzado.
// En el mes de prueba (trial) se rota: cuenta cuántas veces ha salido cada prenda (tried) y qué conjuntos (triedLooks), y los favoritos aún no tienen prioridad
class Memory(
    val worn: Map<String, Int> = emptyMap(), val favs: Map<String, String> = emptyMap(),
    val trial: Boolean = false, val tried: Map<String, Int> = emptyMap(), val triedLooks: Set<String> = emptySet()
) {
    fun dirty(g: Garment) = g.needsWash && (worn[g.id] ?: 99) < WASH_DAYS
}

// Pareja de prendas ya aprobada para unas ocasiones
class GoodPair(val a: String, val b: String, val occasions: Set<Occasion>)

// Motor de recomendación: con la ocasión, el tiempo y tu armario, puntúa todas las combinaciones posibles.
// Lo usan el widget, la pantalla de hoy y el generador, así que los tres siguen las mismas reglas.
object Recommender {
    @Volatile var pairs: List<GoodPair> = emptyList()

    // ---------- Color ----------
    class Lab(val l: Double, val a: Double, val b: Double) { val chroma = sqrt(a * a + b * b) }

    fun lab(argb: Int): Lab {
        fun lin(v: Int): Double { val c = v / 255.0; return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4) }
        val r = lin(argb shr 16 and 255); val g = lin(argb shr 8 and 255); val b = lin(argb and 255)
        fun f(t: Double) = if (t > 0.008856) cbrt(t) else 7.787 * t + 16.0 / 116
        val x = f((0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047); val y = f(0.2126 * r + 0.7152 * g + 0.0722 * b); val z = f((0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883)
        return Lab(116 * y - 16, 500 * (x - y), 200 * (y - z))
    }

    // Cómo quedan dos prendas juntas (1 = muy bien, negativo = mal): se busca contraste y se evitan dos tonos casi iguales o dos colores vivos
    fun match(p: Lab, q: Lab): Double {
        val dl = abs(p.l - q.l)
        val de = sqrt(dl * dl + (p.a - q.a).pow(2) + (p.b - q.b).pow(2))
        var s = (dl / 45.0).coerceAtMost(1.0)
        if (de < 14) s -= 0.8                                   // casi iguales: parece un traje mal emparejado
        else if (p.l < 32 && q.l < 32) s -= 0.45                // todo oscuro, marino con negro
        if (p.chroma > 22 && q.chroma > 22 && de > 20) s -= 0.6 // dos colores vivos compiten
        return s
    }

    private fun levelOf(g: Garment): Int = if (g.level >= 0) g.level else when (g.kind) {
        GarmentKind.AMERICANA -> 4
        GarmentKind.CAMISA, GarmentKind.ZAPATOS -> 3
        GarmentKind.JERSEY, GarmentKind.CUELLO_VUELTO -> 3
        GarmentKind.POLO, GarmentKind.CHALECO -> 2
        GarmentKind.PANTALON -> if (g.formality == Formality.TRABAJO) 3 else 2
        GarmentKind.CHANDAL, GarmentKind.FORRO -> 0
        else -> if (g.formality == Formality.DEPORTE) 0 else 1
    }

    // ---------- Qué prendas valen ----------
    private fun fits(g: Garment, o: Occasion, date: LocalDate): Boolean {
        val u = usesOf(g)
        if (Use.FINDE in u && Use.FINDE in o.uses && Occasions.weekend(date)) return true
        if (Use.TRAJE in u && o.suit) return true
        if (o.work && Use.TRABAJO_A_VECES in u && (Use.TRABAJO_A_VECES in o.uses || date.dayOfYear % 10 == 0)) return true
        return (u - Use.FINDE - Use.TRAJE - Use.TRABAJO_A_VECES).any { it in o.uses }
    }

    private fun kindsFor(slot: Slot, o: Occasion, ctx: DayContext, c: ClothingSettings): List<GarmentKind> = when (slot) {
        Slot.BASE -> when {
            o.sport -> listOf(GarmentKind.CAMISETA, GarmentKind.POLO)
            o == Occasion.CASA -> listOf(GarmentKind.CAMISETA)
            o.suit || o == Occasion.CATERING || o == Occasion.REUNION -> listOf(GarmentKind.CAMISA)
            o.work || o == Occasion.CENA -> listOf(GarmentKind.CAMISA, GarmentKind.POLO)
            else -> listOf(GarmentKind.CAMISA, GarmentKind.POLO, GarmentKind.CAMISETA)
        }
        Slot.LEGS -> when {
            o.sport -> listOf(GarmentKind.CHANDAL, GarmentKind.CORTO)
            o == Occasion.CASA -> listOf(GarmentKind.CHANDAL)
            o.kind.formal || o == Occasion.CENA || shortsAdvice(ctx, c) == Shorts.NO -> listOf(GarmentKind.PANTALON)
            else -> listOf(GarmentKind.PANTALON, GarmentKind.CORTO)
        }
        Slot.SHOES -> when {
            o.sport || o == Occasion.CASA -> listOf(GarmentKind.ZAPATILLAS, GarmentKind.BOTAS)
            o == Occasion.PLAYA -> listOf(GarmentKind.SANDALIAS, GarmentKind.ZAPATILLAS)
            else -> listOf(GarmentKind.ZAPATILLAS, GarmentKind.ZAPATOS, GarmentKind.BOTAS)
        }
        Slot.UPPER -> when {
            o.suit -> listOf(GarmentKind.CHALECO)
            o == Occasion.CATERING || o == Occasion.CORRER || o == Occasion.RUGBY -> emptyList()
            o == Occasion.REUNION -> listOf(GarmentKind.JERSEY, GarmentKind.CUELLO_VUELTO)
            o == Occasion.CENA -> listOf(GarmentKind.JERSEY, GarmentKind.CUELLO_VUELTO, GarmentKind.CHALECO)
            o.sport || o == Occasion.CASA -> listOf(GarmentKind.SUDADERA, GarmentKind.FORRO, GarmentKind.CHALECO)
            else -> listOf(GarmentKind.JERSEY, GarmentKind.CUELLO_VUELTO, GarmentKind.CHALECO, GarmentKind.SUDADERA, GarmentKind.FORRO)
        }
        Slot.COAT -> if (o.suit) listOf(GarmentKind.AMERICANA) else if (o == Occasion.CASA) emptyList() else listOf(GarmentKind.ABRIGO)
    }

    private val TEE = Garment("def-CAMISETA-x", GarmentKind.CAMISETA, null, 0xFFF2F2F2.toInt())   // la que va debajo y no se ve

    // Tus prendas apropiadas de una categoría (genéricas solo si no tienes ninguna)
    fun candidates(data: AppData, slot: Slot, o: Occasion, ctx: DayContext, date: LocalDate): List<Garment> {
        val kinds = kindsFor(slot, o, ctx, data.clothing)
        if (kinds.isEmpty()) return emptyList()
        val own = effectiveWardrobe(data).filter { it.slot == slot && it.kind in kinds }
        val season = own.filter { !it.summer || ctx.maxFeel >= SUMMER_FEEL }.ifEmpty { own }
        var l = season.filter { fits(it, o, date) }
        if (slot == Slot.COAT && !o.suit) {
            // Para el abrigo importa más no pasar frío ni mojarse: con mucho frío o lluvia vale cualquiera de los tuyos
            if (o.sport) l = l.ifEmpty { season.filter { usesOf(it).any { u -> u == Use.MONTE || u == Use.GIMNASIO || u == Use.CORRER } } }
            if (!o.work && (!o.sport || l.isEmpty())) l = l + season.filter { it !in l && Use.DIARIO in usesOf(it) }
            if (ctx.minFeel < 1) l = l + season.filter { it !in l && it.warm }
            if (ctx.maxRain >= data.clothing.rainAbove && l.none { it.waterproof }) l = l + season.filter { it !in l && it.waterproof }
        }
        if (slot == Slot.UPPER && l.isEmpty() && o == Occasion.PLAYA) l = season.filter { Use.DIARIO in usesOf(it) }
        if (l.isNotEmpty() || slot == Slot.COAT || slot == Slot.UPPER) return l
        // Nada marcado para esa ocasión: lo más parecido que tengas y, si no, una genérica
        val near = when {
            o.suit || o == Occasion.CATERING -> setOf(Use.TRABAJO)
            o.sport -> setOf(Use.MONTE, Use.GIMNASIO, Use.CORRER)
            else -> setOf(Use.DIARIO)
        }
        return season.filter { usesOf(it).any { u -> u in near } }.ifEmpty { genericWardrobe().filter { it.slot == slot && it.kind in kinds } }
    }

    // ¿Puede ir esta prenda de encima sobre esta base? (los jerséis sobre camisa; las sudaderas y el cuello alto, sin camisa a la vista)
    fun goesOver(base: Garment, upper: Garment?): Boolean {
        if (upper == null) return true
        val need = upper.under ?: when (upper.kind) {
            GarmentKind.JERSEY -> GarmentKind.CAMISA
            GarmentKind.SUDADERA, GarmentKind.FORRO, GarmentKind.CUELLO_VUELTO -> GarmentKind.CAMISETA
            else -> null
        } ?: return true
        return base.kind == need
    }

    // ---------- Capas según el frío ----------
    fun layers(o: Occasion, ctx: DayContext, c: ClothingSettings): Layers = when {
        o == Occasion.CASA -> if (ctx.minFeel < 16) Layers(if (ctx.minFeel < 6) Thickness.GRUESO else Thickness.FINO, null) else Layers(null, null)
        o.suit -> Layers(if (ctx.minFeel < 11) Thickness.FINO else null, Thickness.FINO)
        o == Occasion.CORRER -> Layers(null, if (ctx.maxRain >= c.rainAbove && ctx.maxFeel < 18) Thickness.FINO else null)
        o.sport -> layersFor(ctx.minFeel + 2, c)
        else -> layersFor(ctx.minFeel, c)
    }

    // ---------- Puntuación ----------
    private fun noise(seed: Int, id: String): Double {
        var h = seed * 31 + id.hashCode(); h = h xor (h ushr 15); h *= -0x61c88647; h = h xor (h ushr 13)
        return (h and 0xFFFF) / 65535.0
    }

    // shown: cuántas veces ha salido ya en el generador. keep: prendas que no deben cambiar. fixed: conjunto ya elegido (un favorito), solo falta el abrigo
    fun pick(
        data: AppData, o: Occasion, ctx: DayContext, date: LocalDate, seed: Int = 0,
        mem: Memory = Memory(), shown: Map<String, Int> = emptyMap(), shownLooks: Set<String> = emptySet(), keep: Set<String> = emptySet(), fixed: Look? = null
    ): Look? {
        val c = data.clothing
        val rainy = ctx.maxRain >= c.rainAbove
        val lay = layers(o, ctx, c)
        val hot = ctx.maxFeel >= SUMMER_FEEL
        val cache = HashMap<String, Lab>()
        fun lb(g: Garment) = cache.getOrPut(g.id) { lab(g.color) }
        fun own(g: Garment, lim: Double): Double {     // lo que aporta cada prenda por sí sola
            var s = noise(seed, g.id) * 0.3
            s -= abs(levelOf(g) - o.level) * (if (g.slot == Slot.SHOES) 0.16 else 0.24)
            mem.worn[g.id]?.let { s -= (lim * (1 - it / 7.0)).coerceAtLeast(0.0) }
            if (mem.trial) mem.tried[g.id]?.let { s -= 0.35 * lim * it.coerceAtMost(4) }
            shown[g.id]?.let { s -= 0.45 * lim * it }
            if (g.summer && hot) s += 0.15
            if (g.id.startsWith("def-")) s -= 0.5
            if (g.id in keep) s += 5.0
            return s
        }
        val ok = pairs.filter { o in it.occasions }.map { it.a to it.b }.toSet()
        fun approved(a: Garment, b: Garment) = if ((a.id.removePrefix("cat-") to b.id.removePrefix("cat-")) in ok) 0.35 else 0.0

        val legs = candidates(data, Slot.LEGS, o, ctx, date).associateWith { g ->
            own(g, 0.5) + (if (o.sport && g.kind == GarmentKind.CHANDAL) (if (ctx.minFeel < 13) 0.9 else -0.4) else 0.0) +
                (if (o == Occasion.RUGBY && g.kind == GarmentKind.CORTO) 1.5 else 0.0) +
                (if (o.suit && Use.TRAJE in g.uses) 1.6 else 0.0) + (if (!o.sport && g.kind == GarmentKind.CORTO && shortsAdvice(ctx, c) == Shorts.YES) 0.6 else 0.0)
        }
        val shoes = candidates(data, Slot.SHOES, o, ctx, date).associateWith { g ->
            own(g, 0.25) + (if (rainy && (g.kind == GarmentKind.BOTAS || g.waterproof)) 0.8 else 0.0) + (if (rainy && lb(g).l > 80) -0.25 else 0.0) +
                (if (o.suit && Use.TRAJE in g.uses) 1.6 else 0.0)
        }
        val ups: Map<Garment?, Double> = run {
            val l = if (lay.upper == null) emptyList() else candidates(data, Slot.UPPER, o, ctx, date)
            if (l.isEmpty()) mapOf<Garment?, Double>(null to 0.0)
            else l.associateWith<Garment?, Double> { g ->
                val fit = if (g!!.thickness == null || g.thickness == lay.upper || g.thickness == Thickness.MEDIO) 0.0 else if (lay.upper == Thickness.GRUESO) -0.45 else -0.3
                own(g, 0.7) + fit + (if (rainy && g.hood && lay.coat == null) 0.1 else 0.0)
            }
        }
        val baseAll = candidates(data, Slot.BASE, o, ctx, date)
        val bases = baseAll.associateWith { g ->
            own(g, 0.9) + (if (o.sport && g.warm) (if (ctx.minFeel < 12 && lay.upper == null) 1.2 else if (ctx.maxFeel >= 17) -1.5 else 0.0) else 0.0) +
                (if (o == Occasion.CENA && lb(g).l < 30) 0.25 else 0.0) + (if (g.kind == GarmentKind.POLO && ctx.maxFeel < 19) -0.8 else 0.0)
        }
        // Debajo de una sudadera o un cuello alto: una camiseta tuya de diario o una básica
        val tees: Map<Garment, Double> = bases.filterKeys { it.kind == GarmentKind.CAMISETA && !it.id.startsWith("def-") }.ifEmpty { mapOf(TEE to 0.0) }
        fun clean(m: Map<Garment, Double>) = m.filterKeys { it.id in keep || !mem.dirty(it) }

        fun build(legSet: Map<Garment, Double>, upSet: Map<Garment?, Double>, baseSet: Map<Garment, Double>): Look? {
            var best: Look? = null; var bs = -1e9
            for ((l, ls) in legSet) {
                // Traje: pantalón, americana y zapatos van siempre juntos
                val suited = o.suit && Use.TRAJE in l.uses
                val sh = shoes.filterKeys { !o.suit || (Use.TRAJE in it.uses) == suited || shoes.keys.none { k -> (Use.TRAJE in k.uses) == suited } }
                val (usualShoe, usualScore) = sh.entries.map { (g, s) ->
                    val cl = lb(g); val lq = lb(l)
                    g to s + 0.35 * match(cl, lq).coerceAtLeast(-0.3) + (if (g.kind == GarmentKind.ZAPATOS && cl.l > 20 && lq.l < 20) -0.4 else 0.0)
                }.maxByOrNull { it.second } ?: (null to 0.0)
                for ((u, us) in upSet) {
                    val under = if (u != null && baseSet.keys.none { goesOver(it, u) }) clean(tees).ifEmpty { mapOf(TEE to 0.0) } else if (u != null) baseSet.filterKeys { goesOver(it, u) } else baseSet
                    for ((b, bsc) in under) {
                        if (!goesOver(b, u)) continue
                        if (u == null && b === TEE) continue
                        val hidden = u != null && b.kind == GarmentKind.CAMISETA
                        val top = u ?: b
                        val id = lookId(o, b, u, l)
                        val favShoe = mem.favs[id]
                        val bestShoe = sh.keys.firstOrNull { it.id == favShoe } ?: usualShoe
                        val shoeScore = usualScore + (if (favShoe != null && !mem.trial) 3.0 else 0.0) - (if (mem.trial && id in mem.triedLooks) 1.0 else 0.0)
                        var s = ls + shoeScore + us + (if (hidden) bsc * 0.3 + levelGap(u!!, o) else bsc)
                        s += (if (suited) 0.6 * match(lb(b), lb(l)) else (if (o.sport || o == Occasion.CASA) 0.3 else 1.0) * match(lb(top), lb(l))) + approved(top, l) + (if (u != null && !hidden) approved(b, l) * 0.5 else 0.0)
                        if (u != null && !hidden) s += 0.5 * match(lb(b), lb(u)).coerceIn(-0.6, 0.8) - (if (lb(b).l < lb(u).l - 12) 0.5 else 0.0)   // la camisa, más clara que el jersey
                        if (s > bs) {
                            val lk = Look(o, b, u, null, l, bestShoe, o.tucked || (u != null && !hidden), s)
                            if (shownLooks.none { it == lk.key }) { bs = s; best = lk }
                        }
                    }
                }
            }
            return best
        }
        // Primero, solo con lo que está limpio; si no queda nada que valga, lo que lleve más días sin usarse
        val b = fixed ?: build(legs, ups, clean(bases)) ?: (if (shownLooks.isEmpty()) build(legs, ups, bases.mapValues { (g, s) -> if (mem.dirty(g) && g.id !in keep) s - 2.0 + 0.3 * (mem.worn[g.id] ?: 0) else s }) else null) ?: return null
        // El abrigo, el último: que combine con lo de debajo, del grosor que toca y que aguante la lluvia
        val needRainCoat = rainy && ctx.minFeel < 17
        val want = lay.coat ?: if (needRainCoat && !o.kind.let { o == Occasion.CASA }) Thickness.FINO else null
        val suited = o.suit && b.legs?.uses?.contains(Use.TRAJE) == true
        val coat = if (want == null || (o.suit && !suited)) null else candidates(data, Slot.COAT, o, ctx, date).filter { lay.coat != null || it.waterproof }.maxByOrNull { g ->
            own(g, 0.3) + 0.35 * match(lb(g), lb(b.upper ?: b.base ?: g)) + 0.2 * match(lb(g), lb(b.legs ?: g)) +
                (if (g.thickness == want) 0.8 else 0.0) + (if (rainy && g.waterproof) 1.6 else 0.0) + (if (rainy && g.hood) 0.2 else 0.0) + (if (g.warm && ctx.minFeel < 1) 0.9 else 0.0)
        }
        return Look(o, b.base, b.upper, coat, b.legs, b.shoes, b.tucked, b.score)
    }

    private fun levelGap(u: Garment, o: Occasion) = if (o.work && u.kind == GarmentKind.SUDADERA && o == Occasion.OFICINA) -0.25 else 0.0

    // ---------- Por qué este conjunto ----------
    fun why(l: Look, ctx: DayContext, c: ClothingSettings, mem: Memory = Memory()): List<String> {
        val r = mutableListOf<String>()
        if (l.favId in mem.favs) r += "⭐ " + tr("Es uno de tus favoritos", "One of your favourites", "Einer deiner Favoriten")
        l.base?.takeIf { mem.dirty(it) }?.let { g ->
            val d = mem.worn[g.id] ?: 0
            r += "🧺 " + tr("${g.title()}: salió hace $d días, puede que no esté lavada", "${g.title()}: suggested $d days ago, it may not be washed", "${g.title()}: vor $d Tagen dran, vielleicht nicht gewaschen")
        }
        val lo = ctx.minFeel.toInt(); val hi = ctx.maxFeel.toInt()
        val b = l.base; val u = l.upper; val coat = l.coat
        if (coat?.kind == GarmentKind.AMERICANA) {
            if (u?.kind == GarmentKind.CHALECO) r += "🦺 " + tr("Con $lo° de mínima, el chaleco entre la camisa y la americana", "With a low of $lo°, the gilet goes between shirt and jacket", "Bei $lo° die Weste zwischen Hemd und Sakko")
            if (ctx.minFeel < 4) r += "🧥 " + tr("Hace mucho frío: lleva un abrigo encima para la calle", "Very cold: wear a coat over it outdoors", "Sehr kalt: draußen einen Mantel darüber")
        } else {
            if (u != null) r += "🧶 " + tr("Mínima de $lo° y máxima de $hi° de sensación: toca capa de abrigo", "Feels like $lo° to $hi°: you need a warm layer", "Gefühlt $lo° bis $hi°: eine warme Schicht")
            else if (ctx.minFeel < c.hoodieBelow && coat != null) r += "🧥 " + tr("Mínima de $lo° de sensación: abrigo encima", "Feels like $lo° at the lowest: wear a coat", "Gefühlt mindestens $lo°: Jacke drüber")
            else if (!l.occasion.sport) r += "🌡 " + tr("De $lo° a $hi° de sensación", "Feels like $lo° to $hi°", "Gefühlt $lo° bis $hi°") + (if (ctx.minFeel >= c.hoodieBelow) tr(": no hace falta jersey", ": no jumper needed", ": kein Pulli nötig") else "")
            if (coat != null && ctx.maxRain >= c.rainAbove && coat.waterproof) r += "☂️ " + tr("Lluvia ${ctx.maxRain}%: abrigo impermeable", "Rain ${ctx.maxRain}%: waterproof coat", "Regen ${ctx.maxRain}%: wasserdichte Jacke") + (if (coat.hood) tr(" con capucha", " with hood", " mit Kapuze") else "")
        }
        if (b?.kind == GarmentKind.CAMISA) r += "👔 " + when {
            u != null && u.kind != GarmentKind.CHALECO -> tr("Mangas estiradas y el cuello por dentro", "Sleeves down, collar tucked inside", "Ärmel lang, Kragen innen")
            l.tucked -> tr("Camisa por dentro y mangas estiradas", "Shirt tucked in, sleeves down", "Hemd in der Hose, Ärmel lang")
            else -> tr("Camisa por fuera y mangas dobladas", "Shirt untucked, sleeves rolled", "Hemd locker, Ärmel hochgekrempelt")
        }
        if (l.occasion == Occasion.RUGBY) r += "🏉 " + tr("Acuérdate de las botas de tacos", "Remember your studded boots", "Denk an die Stollenschuhe")
        if (l.occasion == Occasion.MONTE && l.shoes?.kind != GarmentKind.BOTAS) r += "🥾 " + tr("No tienes botas de monte en el armario", "No hiking boots in your wardrobe", "Keine Wanderschuhe im Schrank")
        if (b != null && b.id.startsWith("def-") && u != null) r += "👕 " + tr("Debajo, una camiseta básica", "A plain T-shirt underneath", "Darunter ein einfaches T-Shirt")
        l.all.filter { it.note.isNotBlank() }.forEach { r += T(it.note) }
        return r
    }
}
