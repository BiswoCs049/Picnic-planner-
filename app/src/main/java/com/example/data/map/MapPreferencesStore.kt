package com.example.data.map

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Local SharedPreferences store for Saved Places, Recent Searches, and preferred MapLayer.
 */
class MapPreferencesStore(
    private val prefs: SharedPreferences
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    fun loadLayer(): MapLayer {
        val raw = prefs.getString(KEY_LAYER, MapLayer.STANDARD.name)
        return MapLayer.entries.firstOrNull { it.name == raw } ?: MapLayer.STANDARD
    }

    fun saveLayer(layer: MapLayer) {
        prefs.edit().putString(KEY_LAYER, layer.name).apply()
    }

    fun loadSavedPlaces(): List<SavedPlace> {
        val raw = prefs.getString(KEY_SAVED_PLACES, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                    val name = obj.optString("name").trim()
                    val lat = obj.optDouble("lat", Double.NaN)
                    val lon = obj.optDouble("lon", Double.NaN)
                    if (name.isBlank() || lat.isNaN() || lon.isNaN()) continue
                    add(
                        SavedPlace(
                            id = id,
                            name = name,
                            address = obj.optString("address"),
                            point = GeoPoint(lat, lon),
                            category = obj.optString("category", "place"),
                            savedAtMillis = obj.optLong("savedAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun toggleSavedPlace(name: String, address: String, point: GeoPoint, category: String = "place"): List<SavedPlace> {
        val current = loadSavedPlaces().toMutableList()
        val existingIdx = current.indexOfFirst {
            it.name.equals(name.trim(), ignoreCase = true) ||
                NavigationMath.haversineMeters(it.point, point) < 40.0
        }
        if (existingIdx >= 0) {
            current.removeAt(existingIdx)
        } else {
            current.add(
                0,
                SavedPlace(
                    id = UUID.randomUUID().toString().take(8),
                    name = name.trim().ifBlank { "Saved Place" },
                    address = address.trim(),
                    point = point,
                    category = category,
                    savedAtMillis = System.currentTimeMillis()
                )
            )
        }
        persistSavedPlaces(current.take(MAX_SAVED_PLACES))
        return current.take(MAX_SAVED_PLACES)
    }

    fun removeSavedPlace(id: String): List<SavedPlace> {
        val updated = loadSavedPlaces().filterNot { it.id == id }
        persistSavedPlaces(updated)
        return updated
    }

    private fun persistSavedPlaces(places: List<SavedPlace>) {
        val arr = JSONArray()
        places.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("address", p.address)
                    put("lat", p.point.lat)
                    put("lon", p.point.lon)
                    put("category", p.category)
                    put("savedAt", p.savedAtMillis)
                }
            )
        }
        prefs.edit().putString(KEY_SAVED_PLACES, arr.toString()).apply()
    }

    fun loadRecentSearches(): List<RecentSearch> {
        val raw = prefs.getString(KEY_RECENTS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val query = obj.optString("query").trim()
                    if (query.isBlank()) continue
                    val lat = obj.optDouble("lat", Double.NaN)
                    val lon = obj.optDouble("lon", Double.NaN)
                    val point = if (!lat.isNaN() && !lon.isNaN()) GeoPoint(lat, lon) else null
                    add(
                        RecentSearch(
                            query = query,
                            displayName = obj.optString("displayName", query),
                            point = point,
                            category = obj.optString("category"),
                            timestampMillis = obj.optLong("timestamp", System.currentTimeMillis()),
                            count = obj.optInt("count", 1).coerceAtLeast(1)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun recordRecentSearch(query: String, displayName: String = query, point: GeoPoint? = null, category: String = ""): List<RecentSearch> {
        val clean = query.trim()
        if (clean.length < 2) return loadRecentSearches()
        val current = loadRecentSearches().toMutableList()
        val existingIdx = current.indexOfFirst { it.query.equals(clean, ignoreCase = true) }
        val nextCount = if (existingIdx >= 0) {
            val old = current.removeAt(existingIdx)
            old.count + 1
        } else {
            1
        }
        current.add(
            0,
            RecentSearch(
                query = clean,
                displayName = displayName.trim().ifBlank { clean },
                point = point,
                category = category,
                timestampMillis = System.currentTimeMillis(),
                count = nextCount
            )
        )
        val trimmed = current.take(MAX_RECENTS)
        val arr = JSONArray()
        trimmed.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("query", r.query)
                    put("displayName", r.displayName)
                    if (r.point != null) {
                        put("lat", r.point.lat)
                        put("lon", r.point.lon)
                    }
                    put("category", r.category)
                    put("timestamp", r.timestampMillis)
                    put("count", r.count)
                }
            )
        }
        prefs.edit().putString(KEY_RECENTS, arr.toString()).apply()
        return trimmed
    }

    fun clearRecents() {
        prefs.edit().remove(KEY_RECENTS).apply()
    }

    companion object {
        private const val PREFS_NAME = "picnic_map_preferences"
        private const val KEY_LAYER = "preferred_layer"
        private const val KEY_SAVED_PLACES = "saved_places_json"
        private const val KEY_RECENTS = "recent_searches_json"
        private const val MAX_SAVED_PLACES = 30
        private const val MAX_RECENTS = 20
    }
}

/**
 * Polite, bounded disk cache for raster map tiles viewed by the user.
 * Never bulk-downloads tiles; enforces a 7-day TTL and 24 MB size cap
 * in compliance with OpenStreetMap tile usage guidelines.
 */
class MapTileDiskCache(
    private val cacheDir: File,
    private val maxAgeMillis: Long = SEVEN_DAYS_MILLIS,
    private val maxBytes: Long = MAX_CACHE_BYTES
) {
    constructor(context: Context) : this(File(context.applicationContext.cacheDir, "map_tiles"))

    init {
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }
    }

    private fun fileForKey(key: String): File {
        val safeName = key.replace(Regex("[^a-zA-Z0-9._-]"), "_") + ".png"
        return File(cacheDir, safeName)
    }

    fun read(key: String, allowExpired: Boolean = false, nowMillis: Long = System.currentTimeMillis()): Bitmap? {
        val file = fileForKey(key)
        if (!file.exists()) return null
        if (!allowExpired && (nowMillis - file.lastModified()) > maxAgeMillis) {
            return null
        }
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    fun write(key: String, bitmap: Bitmap) {
        runCatching {
            if (!cacheDir.exists()) cacheDir.mkdirs()
            val file = fileForKey(key)
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            pruneIfNeeded()
        }
    }

    fun cachedTileCount(): Int = cacheDir.listFiles()?.count { it.isFile && it.name.endsWith(".png") } ?: 0

    fun clearAll() {
        cacheDir.listFiles()?.forEach { runCatching { it.delete() } }
    }

    fun pruneIfNeeded() {
        val files = cacheDir.listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= maxBytes) break
            val len = file.length()
            if (runCatching { file.delete() }.getOrDefault(false)) {
                total -= len
            }
        }
    }

    companion object {
        const val SEVEN_DAYS_MILLIS = 7L * 24L * 60L * 60L * 1000L
        const val MAX_CACHE_BYTES = 24L * 1024L * 1024L
    }
}
