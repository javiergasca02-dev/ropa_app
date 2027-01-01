package com.example.ropatiempo

import android.content.Context
import java.time.DayOfWeek
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

class AppStorage(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("ropatiempo", Context.MODE_PRIVATE)

    fun load(): AppData {
        val text = prefs.getString("data", null) ?: return defaultData()
        return try {
            fromJson(JSONObject(text))
        } catch (e: Exception) {
            defaultData()
        }
    }

    fun save(data: AppData) {
        prefs.edit().putString("data", toJson(data).toString()).apply()
    }

    private fun daysToJson(days: Set<DayOfWeek>) = JSONArray(days.map { it.value })

    private fun JSONArray.toDays(): Set<DayOfWeek> =
        (0 until length()).map { DayOfWeek.of(getInt(it)) }.toSet()

    private fun <T> JSONArray.mapObjects(f: (JSONObject) -> T): List<T> =
        (0 until length()).map { f(getJSONObject(it)) }

    private fun toJson(d: AppData): JSONObject = JSONObject().apply {
        put("places", JSONArray(d.places.map { p ->
            JSONObject().put("id", p.id).put("name", p.name)
                .put("lat", p.lat).put("lon", p.lon)
        }))
        put("defaultPlaceId", d.defaultPlaceId)
        put("blocks", JSONArray(d.blocks.map { b ->
            JSONObject().put("id", b.id).put("days", daysToJson(b.days))
                .put("from", b.fromHour).put("to", b.toHour).put("placeId", b.placeId)
                .put("preferred", b.preferredId).put("backup", b.backupId)
                .put("outRoute", b.outRouteId ?: "").put("backRoute", b.backRouteId ?: "")
                .put("kind", b.kind.name).put("fromMin", b.fromMinute).put("occasion", b.occasion?.name ?: "")
        }))
        put("wakeUps", JSONArray(d.wakeUps.map { w ->
            JSONObject().put("days", daysToJson(w.days))
                .put("hour", w.hour).put("minute", w.minute)
        }))
        put("temporary", JSONArray(d.temporaryChanges.map { t ->
            JSONObject().put("id", t.id)
                .put("start", t.startDate.toString()).put("end", t.endDate.toString())
                .put("placeId", t.placeId).put("from", t.fromHour).put("to", t.toHour)
        }))
        put("clothing", JSONObject()
            .put("coatBelow", d.clothing.coatBelow)
            .put("hoodieBelow", d.clothing.hoodieBelow)
            .put("rainAbove", d.clothing.rainAbove)
            .put("dayEnd", d.clothing.dayEndHour)
            .put("weekdayEnd", d.clothing.weekdayEndHour)
            .put("tripMargin", d.clothing.tripMarginMinutes)
            .put("wakeWeekday", d.clothing.wakeWeekdayHour ?: -1)
            .put("wakeWeekend", d.clothing.wakeWeekendHour ?: -1)
            .put("pajamaHour", d.clothing.pajamaHour)
            .put("upperThick", d.clothing.upperThickBelow)
            .put("coatThick", d.clothing.coatThickBelow)
            .put("bothThick", d.clothing.bothThickBelow))

        put("notify", JSONObject()
            .put("source", d.notify.source.name)
            .put("start", d.notify.windowStartHour)
            .put("end", d.notify.windowEndHour)
            .put("lead", d.notify.leadMinutes)
            .put("enabled", d.notify.enabled))
        put("transports", JSONArray(d.transports.map { t ->
            JSONObject().put("id", t.id).put("type", t.type.name).put("line", t.line)
        }))
        put("commute", JSONObject()
            .put("modes", JSONObject(d.commute.modes))
            .put("choices", JSONObject(d.commute.choices))
            .put("prep", d.commute.prepMinutes)
            .put("margin", d.commute.marginMinutes)
            .put("delay", d.commute.delayAlerts))
        put("routes", JSONArray(d.routes.map { r ->
            JSONObject().put("id", r.id).put("name", r.name)
                .put("from", r.fromPlaceId).put("to", r.toPlaceId)
                .put("legs", JSONArray(r.legs.map { t ->
                    JSONObject().put("id", t.id).put("type", t.type.name).put("line", t.line)
                        .put("path", encodePath(t.path))
                }))
        }))
        put("favorites", JSONArray(d.favorites.map { t ->
            JSONObject().put("id", t.id).put("type", t.type.name).put("line", t.line)
        }))
        put("wardrobe", JSONArray(d.wardrobe.map { g ->
            JSONObject().put("id", g.id).put("name", g.name).put("kind", g.kind.name)
                .put("thickness", g.thickness?.name ?: "").put("color", g.color)
                .put("photo", g.photo ?: "").put("formality", g.formality.name)
                .put("color2", g.color2 ?: JSONObject.NULL).put("waterproof", g.waterproof).put("reviewed", g.reviewed)
                .put("uses", JSONArray(g.uses.map { it.name })).put("summer", g.summer).put("photo2", g.photo2 ?: "").put("note", g.note)
                .put("under", g.under?.name ?: "").put("warm", g.warm).put("hood", g.hood).put("level", g.level).put("edited", g.edited)
        }))
    }

    private fun fromJson(j: JSONObject) = AppData(
        places = j.getJSONArray("places").mapObjects {
            Place(it.getString("name"), it.getDouble("lat"), it.getDouble("lon"), it.getString("id"))
        },
        defaultPlaceId = j.getString("defaultPlaceId"),
        blocks = j.getJSONArray("blocks").mapObjects {
            ScheduleBlock(
                it.getString("id"), it.getJSONArray("days").toDays(),
                it.getInt("from"), it.getInt("to"), it.getString("placeId"),
                it.optString("preferred", "").ifEmpty { null },
                it.optString("backup", "").ifEmpty { null },
                it.optString("outRoute", "").ifEmpty { null },
                it.optString("backRoute", "").ifEmpty { null },
                runCatching { PlaceKind.valueOf(it.optString("kind", "CASUAL")) }.getOrDefault(PlaceKind.CASUAL),
                it.optInt("fromMin", 0),
                runCatching { Occasion.valueOf(it.optString("occasion")) }.getOrNull()
            )
        },
        wakeUps = j.getJSONArray("wakeUps").mapObjects {
            WakeUp(it.getJSONArray("days").toDays(), it.getInt("hour"), it.getInt("minute"))
        },
        temporaryChanges = j.getJSONArray("temporary").mapObjects {
            TemporaryChange(
                it.getString("id"),
                LocalDate.parse(it.getString("start")), LocalDate.parse(it.getString("end")),
                it.getString("placeId"), it.getInt("from"), it.getInt("to")
            )
        },
        clothing = j.getJSONObject("clothing").let {
            ClothingSettings(
                it.getDouble("coatBelow"),
                it.getDouble("hoodieBelow"),
                it.getInt("rainAbove"),
                it.optInt("dayEnd", 22),
                it.optInt("weekdayEnd", 21),
                it.optInt("tripMargin", 30),
                it.optInt("wakeWeekday", -1).takeIf { h -> h >= 0 },
                it.optInt("wakeWeekend", -1).takeIf { h -> h >= 0 },
                it.optInt("pajamaHour", 20),
                it.optInt("upperThick", 12),
                it.optInt("coatThick", 4),
                it.optInt("bothThick", 0)
            )
        },
        notify = j.optJSONObject("notify")?.let {
            NotifySettings(
                runCatching { WakeSource.valueOf(it.optString("source", "CLOCK")) }
                    .getOrDefault(WakeSource.CLOCK),
                it.optInt("start", 5),
                it.optInt("end", 12),
                it.optInt("lead", 0),
                it.optBoolean("enabled", false)
            )
        } ?: NotifySettings(),
        transports = (j.optJSONArray("transports")?.mapObjects {
            runCatching {
                Transport(
                    it.getString("id"),
                    TransportType.valueOf(it.getString("type")),
                    it.optString("line", "")
                )
            }.getOrNull()
        } ?: emptyList()).filterNotNull(),
        commute = j.optJSONObject("commute")?.let { c ->
            fun map(k: String): Map<String, String> = c.optJSONObject(k)?.let { o ->
                o.keys().asSequence().associateWith { key -> o.optString(key) }
            } ?: emptyMap()
            CommuteSettings(map("modes"), map("choices"), c.optInt("prep", 30), c.optInt("margin", 10), c.optBoolean("delay", false))
        } ?: CommuteSettings(),
        routes = (j.optJSONArray("routes")?.mapObjects { r ->
            runCatching {
                Route(
                    r.getString("id"), r.getString("name"),
                    r.getString("from"), r.getString("to"),
                    (r.optJSONArray("legs")?.mapObjects { l ->
                        runCatching {
                            Transport(
                                l.getString("id"),
                                TransportType.valueOf(l.getString("type")),
                                l.optString("line", ""),
                                decodePath(l.optString("path", ""))
                            )
                        }.getOrNull()
                    } ?: emptyList()).filterNotNull()
                )
            }.getOrNull()
        } ?: emptyList()).filterNotNull(),
        favorites = (j.optJSONArray("favorites")?.mapObjects {
            runCatching {
                Transport(
                    it.getString("id"),
                    TransportType.valueOf(it.getString("type")),
                    it.optString("line", "")
                )
            }.getOrNull()
        } ?: emptyList()).filterNotNull(),
        wardrobe = (j.optJSONArray("wardrobe")?.mapObjects {
            runCatching {
                val kind = GarmentKind.valueOf(it.getString("kind"))
                Garment(
                    it.getString("id"), kind,
                    if (kind.hasThickness) {
                        val t = runCatching { Thickness.valueOf(it.optString("thickness")) }.getOrDefault(Thickness.GRUESO)
                        if (kind == GarmentKind.CUELLO_VUELTO) Thickness.MEDIO
                        else if (t == Thickness.MEDIO) Thickness.GRUESO else t
                    } else null,
                    it.getInt("color"), it.optString("name", ""),
                    it.optString("photo", "").ifEmpty { null },
                    runCatching { Formality.valueOf(it.optString("formality")) }.getOrDefault(defaultFormality(kind)),
                    if (it.isNull("color2") || !it.has("color2")) null else it.getInt("color2"),
                    it.optBoolean("waterproof", false), it.optBoolean("reviewed", true),
                    usesFrom(it.optJSONArray("uses")), it.optBoolean("summer", false),
                    it.optString("photo2", "").ifEmpty { null }, it.optString("note", ""),
                    runCatching { GarmentKind.valueOf(it.optString("under")) }.getOrNull(), it.optBoolean("warm", false),
                    it.optBoolean("hood", false), it.optInt("level", -1), it.optBoolean("edited", false)
                )
            }.getOrNull()
        } ?: emptyList()).filterNotNull()
    )
}

// El trazado se guarda como texto compacto: "lat,lon;lat,lon;…"
fun encodePath(path: List<Pair<Double, Double>>): String =
    path.joinToString(";") { "%.5f,%.5f".format(java.util.Locale.US, it.first, it.second) }

fun decodePath(s: String): List<Pair<Double, Double>> =
    if (s.isBlank()) emptyList()
    else s.split(';').mapNotNull { p ->
        val parts = p.split(',')
        val la = parts.getOrNull(0)?.toDoubleOrNull()
        val lo = parts.getOrNull(1)?.toDoubleOrNull()
        if (parts.size == 2 && la != null && lo != null) la to lo else null
    }
// Ocasiones guardadas de una prenda (se ignoran las que no se reconozcan)
fun usesFrom(a: JSONArray?): Set<Use> =
    (0 until (a?.length() ?: 0)).mapNotNull { i -> runCatching { Use.valueOf(a!!.getString(i)) }.getOrNull() }.toSet()
