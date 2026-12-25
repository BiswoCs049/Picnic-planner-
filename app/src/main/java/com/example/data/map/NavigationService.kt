package com.example.data.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import java.util.Locale

object NavigationService {
    private const val USER_AGENT = "PicnicPlannerAndroid/1.0 (https://github.com)"
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 12_000
    private const val MAX_CONCURRENT_TILES = 4

    private val tileCache = object : LruCache<String, Bitmap>(160) {}
    private val tileSemaphore = Semaphore(MAX_CONCURRENT_TILES)

    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun classifyError(error: Throwable, query: String = ""): MapError {
        val msg = error.message.orEmpty()
        return when {
            error is UnknownHostException || msg.contains("Unable to resolve host", ignoreCase = true) ||
                msg.contains("No internet", ignoreCase = true) -> MapError.NoInternet
            error is SocketTimeoutException || msg.contains("timed out", ignoreCase = true) -> MapError.Timeout
            msg.contains("(429)") || msg.contains("too many requests", ignoreCase = true) -> MapError.RateLimited
            msg.contains("Could not find", ignoreCase = true) || msg.contains("No places found", ignoreCase = true) ->
                MapError.NotFound(query.ifBlank { "that place" })
            else -> MapError.ServiceFailure(msg)
        }
    }

    suspend fun geocodePlace(query: String): Result<List<PlaceSuggestion>> =
        autocompletePlaces(query = query, limit = 5)

    suspend fun autocompletePlaces(
        query: String,
        nearPoint: GeoPoint? = null,
        radiusMeters: Double? = null,
        limit: Int = 5,
        category: String? = null
    ): Result<List<PlaceSuggestion>> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) {
            return@withContext Result.failure(IllegalArgumentException("Enter at least 2 characters for location in Odisha."))
        }
        val safeLimit = limit.coerceIn(1, 10)
        val localHits = OdishaPlacesDirectory.searchLocal(
            query = clean,
            category = category,
            nearPoint = nearPoint,
            radiusMeters = radiusMeters,
            limit = safeLimit
        )
        var rawRemoteCount = 0

        try {
            val odishaViewbox = String.format(
                Locale.US,
                "&viewbox=%.5f,%.5f,%.5f,%.5f&bounded=1",
                NavigationMath.ODISHA_MIN_LON,
                NavigationMath.ODISHA_MAX_LAT,
                NavigationMath.ODISHA_MAX_LON,
                NavigationMath.ODISHA_MIN_LAT
            )
            val viewboxParam = if (nearPoint != null && radiusMeters != null) {
                val box = NavigationMath.boundingBoxAround(nearPoint, radiusMeters)
                val minLon = kotlin.math.max(box[0], NavigationMath.ODISHA_MIN_LON)
                val minLat = kotlin.math.max(box[1], NavigationMath.ODISHA_MIN_LAT)
                val maxLon = kotlin.math.min(box[2], NavigationMath.ODISHA_MAX_LON)
                val maxLat = kotlin.math.min(box[3], NavigationMath.ODISHA_MAX_LAT)
                if (minLon < maxLon && minLat < maxLat) {
                    String.format(
                        Locale.US,
                        "&viewbox=%.5f,%.5f,%.5f,%.5f&bounded=1",
                        minLon, maxLat, maxLon, minLat
                    )
                } else {
                    odishaViewbox
                }
            } else {
                odishaViewbox
            }

            val encoded = URLEncoder.encode(clean, StandardCharsets.UTF_8.name())
            val baseParams = "format=jsonv2&countrycodes=in&addressdetails=1&limit=$safeLimit"
            val url = "https://nominatim.openstreetmap.org/search?$baseParams&q=$encoded$viewboxParam"
            val body = httpGet(url)
            rawRemoteCount = JSONArray(body).length()
            var remoteHits = parseNominatimJson(body, odishaOnly = true)

            // If bounded near-point search returned nothing, widen to full Odisha envelope (still strictly Odisha-only)
            if (remoteHits.isEmpty() && nearPoint != null && radiusMeters != null) {
                val odishaWideUrl = "https://nominatim.openstreetmap.org/search?$baseParams&q=$encoded$odishaViewbox"
                val odishaWideBody = httpGet(odishaWideUrl)
                rawRemoteCount = maxOf(rawRemoteCount, JSONArray(odishaWideBody).length())
                remoteHits = parseNominatimJson(odishaWideBody, odishaOnly = true)
            }

            // If still empty and query did not mention Odisha, try appending ", Odisha" within Odisha bounds
            if (remoteHits.isEmpty() && !clean.contains("odisha", ignoreCase = true) && !clean.contains("orissa", ignoreCase = true)) {
                val hintedEncoded = URLEncoder.encode("$clean, Odisha", StandardCharsets.UTF_8.name())
                val hintedUrl = "https://nominatim.openstreetmap.org/search?$baseParams&q=$hintedEncoded$odishaViewbox"
                val hintedBody = httpGet(hintedUrl)
                rawRemoteCount = maxOf(rawRemoteCount, JSONArray(hintedBody).length())
                remoteHits = parseNominatimJson(hintedBody, odishaOnly = true)
            }

            val merged = mergeOdishaSuggestions(localHits, remoteHits, safeLimit)
            if (merged.isEmpty()) {
                val msg = if (rawRemoteCount > 0) {
                    MapError.OutsideOdisha.userMessage
                } else {
                    MapError.NotFound(clean).userMessage
                }
                Result.failure(IllegalStateException(msg))
            } else {
                Result.success(merged)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (localHits.isNotEmpty()) {
                Result.success(localHits.take(safeLimit))
            } else {
                Result.failure(IllegalStateException(classifyError(e, clean).userMessage, e))
            }
        }
    }

    private fun mergeOdishaSuggestions(
        localHits: List<PlaceSuggestion>,
        remoteHits: List<PlaceSuggestion>,
        limit: Int
    ): List<PlaceSuggestion> {
        val out = mutableListOf<PlaceSuggestion>()
        fun addUnique(candidate: PlaceSuggestion) {
            val shortNew = candidate.displayName.substringBefore(",").trim().lowercase(Locale.US)
            val duplicate = out.any { existing ->
                val shortOld = existing.displayName.substringBefore(",").trim().lowercase(Locale.US)
                shortNew == shortOld || NavigationMath.haversineMeters(existing.point, candidate.point) < 350.0
            }
            if (!duplicate && OdishaPlacesDirectory.isOdishaLocation(
                    lat = candidate.point.lat,
                    lon = candidate.point.lon,
                    displayName = candidate.displayName
                )
            ) {
                out.add(candidate)
            }
        }
        localHits.forEach(::addUnique)
        remoteHits.forEach(::addUnique)
        return out.take(limit)
    }

    /**
     * Searches for places inside Odisha matching [query] near sampled points along [route] and filters to [corridorMeters].
     */
    suspend fun searchAlongRoute(
        query: String,
        route: NavigationRoute,
        corridorMeters: Double = 3_000.0,
        limit: Int = 8
    ): Result<List<PlaceSuggestion>> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) {
            return@withContext Result.failure(IllegalArgumentException("Enter a place or category to search along the route."))
        }
        if (route.geometry.size < 2) {
            return@withContext Result.failure(IllegalStateException("Calculate a route first to search along it."))
        }
        try {
            val samples = NavigationMath.sampleRoutePoints(route.geometry, maxSamples = 4)
            val seen = mutableSetOf<String>()
            val results = mutableListOf<PlaceSuggestion>()
            for (sample in samples) {
                val chunk = autocompletePlaces(
                    query = clean,
                    nearPoint = sample,
                    radiusMeters = corridorMeters,
                    limit = 5
                ).getOrNull().orEmpty()
                chunk.forEach { place ->
                    val key = "${place.displayName.lowercase(Locale.US).take(40)}_${(place.point.lat * 1000).toInt()}"
                    val distToRoute = NavigationMath.distanceToRouteMeters(place.point, route.geometry)
                    if (NavigationMath.isPointInOdishaBounds(place.point) &&
                        distToRoute <= corridorMeters * 1.35 &&
                        seen.add(key)
                    ) {
                        results.add(place)
                    }
                }
            }
            if (results.isEmpty()) {
                Result.failure(IllegalStateException("No \"$clean\" found in Odisha along this route."))
            } else {
                val sorted = results.sortedBy { NavigationMath.distanceToRouteMeters(it.point, route.geometry) }
                Result.success(sorted.take(limit))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(classifyError(e, clean).userMessage, e))
        }
    }

    suspend fun reverseGeocode(point: GeoPoint): Result<String> = withContext(Dispatchers.IO) {
        if (!NavigationMath.isPointInOdishaBounds(point)) {
            return@withContext Result.failure(IllegalStateException(MapError.OutsideOdisha.userMessage))
        }
        try {
            val lat = String.format(Locale.US, "%.6f", point.lat)
            val lon = String.format(Locale.US, "%.6f", point.lon)
            val url = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&addressdetails=1&lat=$lat&lon=$lon"
            val body = httpGet(url)
            val obj = JSONObject(body)
            val name = obj.optString("display_name").trim()
            val state = obj.optJSONObject("address")?.optString("state").orEmpty()
            if (!OdishaPlacesDirectory.isOdishaLocation(point.lat, point.lon, state = state, displayName = name)) {
                return@withContext Result.failure(IllegalStateException(MapError.OutsideOdisha.userMessage))
            }
            if (name.isBlank()) Result.success("$lat, $lon (Odisha)") else Result.success(name)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(classifyError(e).userMessage, e))
        }
    }

    suspend fun fetchRoutes(
        origin: GeoPoint,
        destination: GeoPoint,
        includeAvoidTollsAttempt: Boolean = true
    ): Result<List<NavigationRoute>> = withContext(Dispatchers.IO) {
        if (!NavigationMath.isPointInOdishaBounds(origin) || !NavigationMath.isPointInOdishaBounds(destination)) {
            return@withContext Result.failure(IllegalStateException(MapError.OutsideOdisha.userMessage))
        }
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
                Result.failure(IllegalStateException("No drivable route found inside Odisha between these points."))
            } else {
                Result.success(NavigationMath.rankAndLabelRoutes(collected))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(classifyError(e).userMessage, e))
        }
    }

    suspend fun fetchOsmTile(
        zoom: Int,
        x: Int,
        y: Int,
        layer: MapLayer = MapLayer.STANDARD,
        diskCache: MapTileDiskCache? = null,
        offlineOnly: Boolean = false
    ): Bitmap? = withContext(Dispatchers.IO) {
        val z = zoom.coerceIn(1, layer.maxZoom)
        val maxTiles = 1 shl z
        if (y < 0 || y >= maxTiles) return@withContext null
        val wrappedX = NavigationMath.clampTileX(x, z)
        val key = "${layer.name}_$z/$wrappedX/$y"
        tileCache.get(key)?.let { return@withContext it }

        diskCache?.read(key, allowExpired = offlineOnly)?.let { cached ->
            tileCache.put(key, cached)
            return@withContext cached
        }
        if (offlineOnly) return@withContext null

        tileSemaphore.withPermit {
            tileCache.get(key)?.let { return@withPermit it }
            var conn: HttpURLConnection? = null
            try {
                val url = URL(layer.tileUrl(z, wrappedX, y))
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
                            diskCache?.write(key, bmp)
                        }
                        bmp
                    }
                } else {
                    diskCache?.read(key, allowExpired = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                diskCache?.read(key, allowExpired = true)
            } finally {
                conn?.disconnect()
            }
        }
    }

    fun parseOdishaNominatimJson(json: String): List<PlaceSuggestion> =
        parseNominatimJson(json, odishaOnly = true)

    fun parseNominatimJson(json: String, odishaOnly: Boolean = false): List<PlaceSuggestion> {
        val arr = JSONArray(json)
        val out = mutableListOf<PlaceSuggestion>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val name = item.optString("display_name").trim()
            val lat = item.optString("lat").toDoubleOrNull() ?: continue
            val lon = item.optString("lon").toDoubleOrNull() ?: continue
            if (name.isBlank()) continue
            if (odishaOnly) {
                val state = item.optJSONObject("address")?.optString("state").orEmpty()
                if (!OdishaPlacesDirectory.isOdishaLocation(lat, lon, state = state, displayName = name)) {
                    continue
                }
            }
            out.add(PlaceSuggestion(displayName = name, point = GeoPoint(lat = lat, lon = lon)))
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
