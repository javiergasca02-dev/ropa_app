package com.example.ropatiempo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

// Fotos de la ropa: se recorta la prenda, se pone sobre fondo blanco y se adivina tipo y color.
// Todo ocurre en el móvil; la foto original no se guarda.
object Photos {
    const val SIZE = 640

    fun dir(context: Context) = File(context.filesDir, "wardrobe").apply { mkdirs() }

    private val cache = HashMap<String, Bitmap?>()

    // Miniatura o imagen completa de una prenda (null si no tiene foto)
    // Parejas aprobadas del catálogo, para el recomendador
    fun loadPairs(context: Context) {
        if (Recommender.pairs.isNotEmpty()) return
        runCatching {
            val a = org.json.JSONObject(context.assets.open("catalog/catalog.json").bufferedReader().use { it.readText() }).optJSONArray("pairs") ?: return
            Recommender.pairs = (0 until a.length()).map { i ->
                val o = a.getJSONObject(i); val oc = o.getJSONArray("oc")
                GoodPair(o.getString("a"), o.getString("b"), (0 until oc.length()).mapNotNull { k -> runCatching { Occasion.valueOf(oc.getString(k)) }.getOrNull() }.toSet())
            }
        }
    }

    fun load(context: Context, name: String?, maxSide: Int = 256): Bitmap? {
        if (name == null) return null
        return cache.getOrPut("$name@$maxSide") {
            runCatching {
                val f = File(dir(context), name)
                if (f.exists()) {
                    val o = BitmapFactory.Options().apply { inSampleSize = (SIZE / maxSide).coerceAtLeast(1) }
                    BitmapFactory.decodeFile(f.path, o)
                } else context.assets.open("catalog/$name").use { BitmapFactory.decodeStream(it) }
                    ?.let { b -> if (b.width > maxSide) Bitmap.createScaledBitmap(b, maxSide, (b.height * maxSide.toFloat() / b.width).toInt().coerceAtLeast(1), true) else b }
            }.getOrNull()
        }
    }

    fun delete(context: Context, name: String?) {
        if (name == null) return
        File(dir(context), name).delete()
        cache.keys.removeAll { it.startsWith("$name@") }
    }

    private fun decode(context: Context, uri: Uri): Bitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        var sample = 1
        while (o.outWidth / sample > 1600 || o.outHeight / sample > 1600) sample *= 2
        val o2 = BitmapFactory.Options().apply { inSampleSize = sample }
        val b = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o2) } ?: return null
        // Respeta la orientación de la foto
        val rot = context.contentResolver.openInputStream(uri)?.use {
            when (androidx.exifinterface.media.ExifInterface(it).getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, 1)) {
                6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f
            }
        } ?: 0f
        if (rot == 0f) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, android.graphics.Matrix().apply { postRotate(rot) }, true)
    }.getOrNull()

    private suspend fun segment(src: Bitmap): Bitmap? = suspendCoroutine { c ->
        val seg = SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundBitmap().build())
        seg.process(InputImage.fromBitmap(src, 0))
            .addOnSuccessListener { c.resume(it.foregroundBitmap) }
            .addOnFailureListener { c.resume(null) }
    }

    private suspend fun labels(src: Bitmap): List<String> = suspendCoroutine { c ->
        val opts = ImageLabelerOptions.Builder().setConfidenceThreshold(0.3f).build()
        ImageLabeling.getClient(opts).process(InputImage.fromBitmap(src, 0))
            .addOnSuccessListener { l -> c.resume(l.sortedByDescending { it.confidence }.map { it.text.lowercase() }) }
            .addOnFailureListener { c.resume(emptyList()) }
    }

    // Recorta los bordes transparentes
    private fun trim(b: Bitmap): Bitmap {
        val w = b.width; val h = b.height
        val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
        var x0 = w; var x1 = -1; var y0 = h; var y1 = -1
        for (y in 0 until h) for (x in 0 until w) if (Color.alpha(px[y * w + x]) > 40) {
            if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
        }
        if (x1 < 0) return b
        return Bitmap.createBitmap(b, x0, y0, x1 - x0 + 1, y1 - y0 + 1)
    }

    // Prenda centrada sobre fondo blanco con una sombra suave, como en una tienda
    private fun studio(fg: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out); cv.drawColor(Color.WHITE)
        val box = SIZE * 0.84f
        val k = minOf(box / fg.width, box / fg.height)
        val w = fg.width * k; val h = fg.height * k
        val l = (SIZE - w) / 2f; val t = (SIZE - h) / 2f
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(40, 0, 0, 0); maskFilter = android.graphics.BlurMaskFilter(14f, android.graphics.BlurMaskFilter.Blur.NORMAL) }
        cv.drawOval(l + w * 0.1f, t + h - 4f, l + w * 0.9f, t + h + 18f, shadow)
        cv.drawBitmap(fg, null, android.graphics.RectF(l, t, l + w, t + h), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }

    // Color dominante de la prenda (se ignora lo transparente y se acerca al color más parecido de la paleta)
    private fun dominant(fg: Bitmap): Pair<Int, Int?> {
        val s = Bitmap.createScaledBitmap(fg, 48, 48, true)
        val buckets = HashMap<Int, Int>()
        for (y in 0 until 48) for (x in 0 until 48) {
            val p = s.getPixel(x, y); if (Color.alpha(p) < 200) continue
            val nearest = GARMENT_COLORS.minByOrNull { dist(it.second, p) }!!.second
            buckets[nearest] = (buckets[nearest] ?: 0) + 1
        }
        val sorted = buckets.entries.sortedByDescending { it.value }
        val total = sorted.sumOf { it.value }.coerceAtLeast(1)
        val first = sorted.firstOrNull()?.key ?: DEFAULT_COLOR
        val second = sorted.getOrNull(1)?.takeIf { it.value * 100 / total >= 15 }?.key
        return first to second
    }

    private fun dist(a: Int, b: Int): Int {
        val dr = Color.red(a) - Color.red(b); val dg = Color.green(a) - Color.green(b); val db = Color.blue(a) - Color.blue(b)
        return dr * dr * 2 + dg * dg * 4 + db * db * 3
    }

    // Qué tipo de prenda parece, según las etiquetas de la foto
    fun guessKind(labels: List<String>): GarmentKind? {
        for (l in labels) {
            val k = when {
                "shorts" in l -> GarmentKind.CORTO
                "sweatpants" in l || "track" in l -> GarmentKind.CHANDAL
                "jeans" in l || "trousers" in l || "pants" in l || "denim" in l -> GarmentKind.PANTALON
                "boot" in l -> GarmentKind.BOTAS
                "sandal" in l || "flip" in l -> GarmentKind.SANDALIAS
                "shoe" in l || "sneaker" in l || "footwear" in l || "running" in l -> GarmentKind.ZAPATILLAS
                "coat" in l || "jacket" in l || "outerwear" in l || "parka" in l || "blazer" in l -> GarmentKind.ABRIGO
                "fleece" in l -> GarmentKind.FORRO
                "hood" in l || "sweatshirt" in l -> GarmentKind.SUDADERA
                "sweater" in l || "jersey" in l || "cardigan" in l -> GarmentKind.JERSEY
                "polo" in l -> GarmentKind.POLO
                "dress shirt" in l || l == "shirt" || "collar" in l -> GarmentKind.CAMISA
                "t-shirt" in l || "top" in l -> GarmentKind.CAMISETA
                else -> null
            }
            if (k != null) return k
        }
        return null
    }

    // Procesa una foto y devuelve la prenda ya creada (sin revisar). Si no se pudo recortar se usa la foto tal cual.
    suspend fun addFromPhoto(context: Context, uri: Uri): Garment? = withContext(Dispatchers.Default) {
        val src = decode(context, uri) ?: return@withContext null
        val fg = segment(src)?.let { trim(it) }
        val subject = fg ?: src
        val (c1, c2) = dominant(if (fg != null) fg else src)
        val kind = guessKind(labels(src))
        val id = UUID.randomUUID().toString()
        val name = "$id.png"
        File(dir(context), name).outputStream().use { studio(subject).compress(Bitmap.CompressFormat.PNG, 92, it) }
        val k = kind ?: GarmentKind.CAMISETA
        Garment(id, k, k.thicknesses().first(), c1, "", name, defaultFormality(k), c2,
            waterproof = k == GarmentKind.BOTAS, reviewed = false)
    }

    // Catálogo de prendas ya preparadas que viene con la app (assets/catalog/catalog.json).
    // Cada prenda se añade una sola vez (si la borras no vuelve) y se actualiza cuando sube la versión del catálogo.
    fun importCatalog(context: Context, data: AppData): AppData {
        val root = runCatching {
            org.json.JSONObject(context.assets.open("catalog/catalog.json").bufferedReader().readText())
        }.getOrNull() ?: return data
        val version = root.optInt("version", 1)
        val prefs = context.getSharedPreferences("ropatiempo_catalog", Context.MODE_PRIVATE)
        if (prefs.getInt("version", 0) >= version) return data
        val seen = prefs.getStringSet("seen", emptySet()).orEmpty()
        val arr = root.optJSONArray("items") ?: JSONArray()
        val items = (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val o = arr.getJSONObject(i)
                val kind = GarmentKind.valueOf(o.getString("kind"))
                Garment("cat-" + o.getString("id"), kind,
                    o.optString("thickness").takeIf { it.isNotEmpty() }?.let { Thickness.valueOf(it) } ?: kind.thicknesses().first(),
                    Color.parseColor(o.getString("color")), o.optString("name", ""), o.optString("photo").ifEmpty { null },
                    runCatching { Formality.valueOf(o.optString("formality")) }.getOrDefault(defaultFormality(kind)),
                    o.optString("color2").takeIf { it.isNotEmpty() }?.let { Color.parseColor(it) },
                    o.optBoolean("waterproof", false), true,
                    usesFrom(o.optJSONArray("uses")), o.optBoolean("summer", false),
                    o.optString("photo2").ifEmpty { null }, o.optString("note", ""),
                    runCatching { GarmentKind.valueOf(o.optString("under")) }.getOrNull(), o.optBoolean("warm", false),
                    o.optBoolean("hood", false), o.optInt("level", -1))
            }.getOrNull()
        }
        val byId = items.associateBy { it.id }
        val have = data.wardrobe.map { it.id }.toSet()
        // Ocasiones que tenía cada prenda en la versión anterior: si las tuyas son otras es que las cambiaste, y se respetan
        val before = (0 until arr.length()).associate { i ->
            val o = arr.getJSONObject(i); ("cat-" + o.optString("id")) to usesFrom(o.optJSONArray("prevUses") ?: o.optJSONArray("uses"))
        }
        fun merge(mine: Garment): Garment {
            val n = byId[mine.id] ?: return mine
            return n.copy(name = mine.name.ifBlank { n.name }, kind = mine.kind, thickness = mine.thickness, color = mine.color, color2 = mine.color2, formality = mine.formality,
                waterproof = mine.waterproof, summer = mine.summer, edited = mine.edited, uses = if (!mine.edited && mine.uses == before[mine.id]) n.uses else mine.uses)
        }
        WearState(context).resetKey()
        prefs.edit().putInt("version", version).putStringSet("seen", seen + byId.keys).apply()
        cache.clear()
        return data.copy(wardrobe = data.wardrobe.map { merge(it) } + items.filter { it.id !in have && it.id !in seen })
    }
}
