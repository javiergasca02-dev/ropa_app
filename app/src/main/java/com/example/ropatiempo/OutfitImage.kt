package com.example.ropatiempo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import org.json.JSONObject

// Monta la foto del conjunto completo con capas transparentes de cada prenda (assets/layers).
// Cada capa trae su sitio en un lienzo común de 1200 de ancho; aquí se decide el orden, la cintura y el cuello de la camisa.
object OutfitImage {
    private const val S = 0.6f            // píxeles por unidad del lienzo
    private const val WAIST = 690f        // altura de la cintura con algo por fuera
    private const val WAIST_IN = 655f     // y con la camisa por dentro
    private var spec: JSONObject? = null
    private val done = object : LinkedHashMap<String, Bitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Bitmap>?) = size > 4
    }

    private fun spec(c: Context): JSONObject = spec ?: runCatching {
        JSONObject(c.assets.open("layers/layers.json").bufferedReader().use { it.readText() })
    }.getOrDefault(JSONObject()).also { spec = it }

    private fun of(c: Context, g: Garment?, part: String): JSONObject? = g?.let { spec(c).optJSONObject(it.id.removePrefix("cat-"))?.optJSONObject(part) }

    private fun bitmap(c: Context, l: JSONObject): Bitmap? = runCatching {
        c.assets.open("layers/" + l.getString("f")).use { BitmapFactory.decodeStream(it) }
    }.getOrNull()

    // null si alguna prenda visible no tiene capa (por ejemplo, las que añades con tus fotos)
    @Synchronized
    fun render(c: Context, o: Map<Slot, Garment?>, tucked: Boolean, withCoat: Boolean): Bitmap? {
        val base = o[Slot.BASE]; val upper = o[Slot.UPPER]; val coat = o[Slot.COAT]; val legs = o[Slot.LEGS]; val shoes = o[Slot.SHOES]
        val key = listOf(base?.id, upper?.id, coat?.id.takeIf { withCoat || coat?.kind == GarmentKind.AMERICANA }, legs?.id, shoes?.id, tucked, withCoat).joinToString("|")
        done[key]?.let { return it }
        val lLegs = of(c, legs, "legs") ?: return null
        val worn = coat?.takeIf { it.kind == GarmentKind.AMERICANA }        // la americana se lleva puesta; el abrigo se cuelga al lado
        val shirt = base?.kind == GarmentKind.CAMISA
        val lUpper = if (upper != null) of(c, upper, "top") ?: return null else null
        val lWorn = if (worn != null) of(c, worn, "top") ?: return null else null
        val neckOwner = if (worn != null) worn else upper
        val neck = of(c, neckOwner, "neck")
        val aside = if (withCoat && coat != null && worn == null) of(c, coat, "top") else null

        val w = 1700; val h = 2250
        val out = Bitmap.createBitmap((w * S).toInt(), (h * S).toInt(), Bitmap.Config.ARGB_8888)
        val cv = Canvas(out); cv.scale(S, S)
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        var x0 = 9999f; var x1 = 0f; var y0 = 9999f; var y1 = 0f
        fun put(l: JSONObject, dx: Float = 0f, dy: Float = 0f, k: Float = 1f, grow: Boolean = true): RectF? {
            val b = bitmap(c, l) ?: return null
            val r = RectF(l.getInt("x") * k + dx, l.getInt("y") * k + dy, (l.getInt("x") + l.getInt("w")) * k + dx, (l.getInt("y") + l.getInt("h")) * k + dy)
            cv.drawBitmap(b, null, r, p); b.recycle()
            if (grow) { x0 = minOf(x0, r.left); x1 = maxOf(x1, r.right); y0 = minOf(y0, r.top); y1 = maxOf(y1, r.bottom) }
            return r
        }
        // 1. La camisa de debajo: el cuello, a la medida del escote de lo que va encima
        if (shirt && neck != null) {
            val top = neck.getInt("top").toFloat()
            if (worn == null && upper?.kind == GarmentKind.CHALECO) of(c, base, "in")?.let {
                cv.save(); cv.clipRect(0f, top + 4f, w.toFloat(), h.toFloat())
                put(it, 600f - 600f * 1.06f, 53f, 1.06f); cv.restore()
            }
            val cl = of(c, base, "c" + neck.getString("v")) ?: return null
            val k = (neck.getDouble("w") / 120.0).toFloat()
            put(cl, neck.getDouble("cx").toFloat() - 250f * k, neck.getDouble("y").toFloat() - 80f * k, k, grow = false)
            y0 = minOf(y0, neck.getDouble("y").toFloat() - 12f)
            if (worn != null && upper != null) of(c, upper, "mid")?.let { put(it) }
        }
        // 2. Pantalón y parte de arriba, en el orden que toca
        val single = if (neckOwner == null) (if (shirt) of(c, base, if (tucked) "in" else "roll") else of(c, base, "top")) ?: return null else null
        val hem = (single ?: lWorn ?: lUpper)?.optInt("hem", 900)?.toFloat() ?: 900f
        val waist = if (single != null && shirt && tucked) WAIST_IN else if (neck != null) WAIST else minOf(WAIST, hem - 55f)
        if (single != null && shirt && tucked) put(single)
        val legsBox = put(lLegs, 0f, waist) ?: return null
        if (single != null && !(shirt && tucked)) put(single)
        if (worn == null && lUpper != null) put(lUpper)
        lWorn?.let { put(it) }
        // 3. El calzado, bajo el pantalón
        of(c, shoes, "shoe")?.let { put(it, 0f, legsBox.bottom + (if (legs?.kind == GarmentKind.CORTO) 50f else 6f)) }
        // 4. El abrigo, colgado a la derecha
        aside?.let { val k = 0.72f; put(it, x1 + 20f - it.getInt("x") * k, 230f - it.getInt("y") * k, k) }
        val m = 14f
        val l = ((x0 - m).coerceAtLeast(0f) * S).toInt(); val t = ((y0 - m).coerceAtLeast(0f) * S).toInt()
        val r = ((x1 + m).coerceAtMost(w.toFloat()) * S).toInt(); val bt = ((y1 + m).coerceAtMost(h.toFloat()) * S).toInt()
        if (r <= l || bt <= t) return null
        return Bitmap.createBitmap(out, l, t, r - l, bt - t).also { done[key] = it }
    }

    fun small(c: Context, o: Map<Slot, Garment?>, tucked: Boolean, maxH: Int): Bitmap? = render(c, o, tucked, false)?.let { b ->
        if (b.height <= maxH) b else Bitmap.createScaledBitmap(b, (b.width * maxH / b.height).coerceAtLeast(1), maxH, true)
    }

    private val scenes = HashMap<String, Bitmap?>()
    fun scene(c: Context, o: Occasion, sample: Int = 1): Bitmap? = scenes.getOrPut("${o.name}@$sample") {
        runCatching { c.assets.open(o.scene).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } }.getOrNull()
    }
}
