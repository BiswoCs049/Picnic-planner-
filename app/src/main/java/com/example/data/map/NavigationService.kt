package com.example.data.map

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

object NavigationService {
    private const val USER_AGENT = "PicnicPlannerAndroid/1.0 (https://github.com)"
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 12_000

    private val tileCache = object : LruCache<String, Bitmap>(120) {}

    suspend fun geocodePlace(query: String): Result<List<PlaceSuggestion>> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) {
            return@withContext Result.failure(IllegalArgumentException("Enter at least 2 characters for location."))
        }
        try {
            val encoded = URLEncoder.encode(clean, StandardCharsets.UTF_8.name())
            val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=5&q=$encoded"
            val body = httpGet(url)
            val parsed = parseNominatimJson(body)
            if (parsed.isEmpty()) {
                Result.failure(IllegalStateException("Could not find location \"$clean\". Try adding city or state."))
            } else {
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun reverseGeocode(point: GeoPoint): Result<String> = withContext(Dispatchers.IO) {
        try {
            val lat = String.format(Locale.US, "%.6f", point.lat)
            val lon = String.format(Locale.US, "%.6f", point.lon)
            val url = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=$lat&lon=$lon"
            val body = httpGet(url)
            val obj = JSONObject(body)
            val name = obj.optString("display_name").trim()
            if (name.isBlank()) Result.success("$lat, $lon") else Result.success(name)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchRoutes(
        origin: GeoPoint,
        destination: GeoPoint,
        includeAvoidTollsAttempt: Boolean = true
    ): Result<List<NavigationRoute>> = withContext(Dispatchers.IO) {
        try {
            val coords = String.format(
                Locale.US,
                "%.6f,%.6f;%.6f,%.6f",
                origin.lon,
                origin.lat,
                destination.lon,
                destination.lat
            )
            val collected = mutableListOf<NavigationRoute>()

            val baseUrl = "https://router.project-osrm.org/route/v1/driving/$coords" +
                "?overview=full&geometries=geojson&alternatives=true&steps=true"
            val mainBody = httpGet(baseUrl)
            collected.addAll(parseOsrmRoutesJson(mainBody, sourceTag = "std"))

            if (includeAvoidTollsAttempt) {
                runCatching {
                    val avoidBody = httpGet("$baseUrl&exclude=toll")
                    parseOsrmRoutesJson(avoidBody, sourceTag = "notoll")
                }.onSuccess { tollFreeCandidates ->
                    tollFreeCandidates.forEach { candidate ->
                        if (collected.none { existing -> NavigationMath.isSameRoute(existing, candidate) }) {
                            collected.add(candidate)
                        }
                    }
                }
            }

            if (collected.isEmpty()) {
                Result.failure(IllegalStateException("No drivable route found between these points."))
            } else {
                Result.success(NavigationMath.rankAndLabelRoutes(collected))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchOsmTile(zoom: Int, x: Int, y: Int): Bitmap? = withContext(Dispatchers.IO) {
        val z = zoom.coerceIn(1, 18)
        val maxTiles = 1 shl z
        if (y < 0 || y >= maxTiles) return@withContext null
        val wrappedX = NavigationMath.clampTileX(x, z)
        val key = "$z/$wrappedX/$y"
        tileCache.get(key)?.let { return@withContext it }

        var conn: HttpURLConnection? = null
        try {
            val url = URL("https://tile.openstreetmap.org/$key.png")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", USER_AGENT)
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.use { stream ->
                    val bmp = BitmapFactory.decodeStream(stream)
                    if (bmp != null) {
                        tileCache.put(key, bmp)
                    }
                    bmp
                }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    fun parseNominatimJson(json: String): List<PlaceSuggestion> {
        val arr = JSONArray(json)
        val out = mutableListOf<PlaceSuggestion>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val name = item.optString("display_name").trim()
            val lat = item.optString("lat").toDoubleOrNull() ?: continue
            val lon = item.optString("lon").toDoubleOrNull() ?: continue
            if (name.isNotBlank()) {
                out.add(PlaceSuggestion(displayName = name, point = GeoPoint(lat = lat, lon = lon)))
            }
        }
        return out
    }

    fun parseOsrmRoutesJson(json: String, sourceTag: String = "std"): List<NavigationRoute> {
        val root = JSONObject(json)
        if (root.optString("code") != "Ok") return emptyList()
        val routesArr = root.optJSONArray("routes") ?: return emptyList()
        val results = mutableListOf<NavigationRoute>()

        for (i in 0 until routesArr.length()) {
            val r = routesArr.optJSONObject(i) ?: continue
            val distance = r.optDouble("distance", 0.0)
            val duration = r.optDouble("duration", 0.0)

            val geomCoords = r.optJSONObject("geometry")?.optJSONArray("coordinates")
            val points = mutableListOf<GeoPoint>()
            if (geomCoords != null) {
                for (c in 0 until geomCoords.length()) {
                    val pair = geomCoords.optJSONArray(c) ?: continue
                    if (pair.length() >= 2) {
                        val lon = pair.optDouble(0)
                        val lat = pair.optDouble(1)
                        points.add(GeoPoint(lat = lat, lon = lon))
                    }
                }
            }

            val parsedSteps = mutableListOf<RouteStep>()
            val legs = r.optJSONArray("legs")
            if (legs != null) {
                for (l in 0 until legs.length()) {
                    val stepsArr = legs.optJSONObject(l)?.optJSONArray("steps") ?: continue
                    for (s in 0 until stepsArr.length()) {
                        val stepObj = stepsArr.optJSONObject(s) ?: continue
                        val stepName = stepObj.optString("name", "").trim()
                        val stepRef = stepObj.optString("ref", "").trim()
                        val displayRoad = listOf(stepRef, stepName).filter { it.isNotBlank() }.joinToString(" • ")
                        val stepDist = stepObj.optDouble("distance", 0.0)
                        val stepDur = stepObj.optDouble("duration", 0.0)
                        val maneuver = stepObj.optJSONObject("maneuver")
                        val type = maneuver?.optString("type", "").orEmpty()
                        val modifier = maneuver?.optString("modifier", "").orEmpty()
                        val instruction = buildStepInstruction(type, modifier, displayRoad)
                        val isToll = sourceTag != "notoll" && (
                            NavigationMath.isTollIndicator(displayRoad) ||
                                NavigationMath.isTollIndicator(stepObj.optString("destinations", "")) ||
                                stepObj.optString("mode", "").equals("toll", ignoreCase = true)
                            )
                        parsedSteps.add(
                            RouteStep(
                                instruction = instruction,
                                roadName = displayRoad,
                                distanceMeters = stepDist,
                                durationSeconds = stepDur,
                                isToll = isToll
                            )
                        )
                    }
                }
            }

            val (tollCount, tollSegments) = if (sourceTag == "notoll") {
                0 to emptyList()
            } else {
                NavigationMath.countTollSegments(parsedSteps)
            }

            results.add(
                NavigationRoute(
                    id = "${sourceTag}_route_$i",
                    label = "Route ${i + 1}",
                    distanceMeters = distance,
                    durationSeconds = duration,
                    tollCount = tollCount,
                    tollSegments = tollSegments,
                    geometry = points,
                    steps = parsedSteps
                )
            )
        }
        return results
    }

    private fun buildStepInstruction(type: String, modifier: String, road: String): String {
        val roadSuffix = if (road.isNotBlank()) " onto $road" else ""
        return when (type.lowercase(Locale.US)) {
            "depart" -> if (road.isNotBlank()) "Start on $road" else "Start driving"
            "arrive" -> "Arrive at destination"
            "roundabout", "rotary" -> "Enter roundabout$roadSuffix"
            "merge" -> "Merge$roadSuffix"
            "on ramp" -> "Take ramp$roadSuffix"
            "off ramp" -> "Take exit$roadSuffix"
            "fork" -> if (modifier.isNotBlank()) "Keep $modifier$roadSuffix" else "Keep at fork$roadSuffix"
            "turn", "new name", "continue" -> {
                val action = when (modifier.lowercase(Locale.US)) {
                    "left" -> "Turn left"
                    "right" -> "Turn right"
                    "slight left" -> "Keep slight left"
                    "slight right" -> "Keep slight right"
                    "sharp left" -> "Sharp left"
                    "sharp right" -> "Sharp right"
                    "uturn" -> "Make a U-turn"
                    else -> "Continue"
                }
                "$action$roadSuffix"
            }
            else -> if (road.isNotBlank()) "Continue on $road" else "Continue"
        }
    }

    private fun httpGet(urlString: String): String {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { input ->
                BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).readText()
            }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("Map service error ($code)")
            }
            text
        } finally {
            conn?.disconnect()
        }
    }
}
