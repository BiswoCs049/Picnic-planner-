package com.example.data.map

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan

data class GeoPoint(
    val lat: Double,
    val lon: Double
)

data class PlaceSuggestion(
    val displayName: String,
    val point: GeoPoint
)

data class RouteStep(
    val instruction: String,
    val roadName: String,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val isToll: Boolean
)

enum class RoutePreference(val label: String) {
    SHORTEST("Shortest Path"),
    FEWEST_TOLLS("Fewer Tolls"),
    BALANCED("Best Match")
}

data class NavigationRoute(
    val id: String,
    val label: String,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val tollCount: Int,
    val tollSegments: List<String>,
    val geometry: List<GeoPoint>,
    val steps: List<RouteStep>,
    val isShortest: Boolean = false,
    val isFewestTolls: Boolean = false
)

enum class MapLayer(
    val label: String,
    val urlTemplate: String,
    val attribution: String,
    val maxZoom: Int = 18
) {
    STANDARD(
        label = "Street",
        urlTemplate = "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
        attribution = "© OpenStreetMap • OSRM",
        maxZoom = 18
    ),
    TOPO(
        label = "Terrain",
        urlTemplate = "https://a.tile.opentopomap.org/{z}/{x}/{y}.png",
        attribution = "© OpenTopoMap • OSM",
        maxZoom = 16
    ),
    HUMANITARIAN(
        label = "Clear",
        urlTemplate = "https://a.tile.openstreetmap.fr/hot/{z}/{x}/{y}.png",
        attribution = "© HOT • OpenStreetMap",
        maxZoom = 18
    );

    fun tileUrl(zoom: Int, x: Int, y: Int): String =
        urlTemplate
            .replace("{z}", zoom.toString())
            .replace("{x}", x.toString())
            .replace("{y}", y.toString())
}

enum class MapMarkerKind {
    ORIGIN,
    DESTINATION,
    USER_GPS,
    SAVED,
    SEARCH_RESULT,
    PICNIC_PLAN
}

data class MapMarker(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val point: GeoPoint,
    val kind: MapMarkerKind,
    val category: String = "",
    val openNow: Boolean? = null
)

data class MarkerCluster(
    val id: String,
    val center: GeoPoint,
    val markers: List<MapMarker>
) {
    val isCluster: Boolean get() = markers.size > 1
}

data class SavedPlace(
    val id: String,
    val name: String,
    val address: String,
    val point: GeoPoint,
    val category: String = "place",
    val savedAtMillis: Long = System.currentTimeMillis()
)

data class RecentSearch(
    val query: String,
    val displayName: String,
    val point: GeoPoint? = null,
    val category: String = "",
    val timestampMillis: Long = System.currentTimeMillis(),
    val count: Int = 1
)

sealed class MapError(val userMessage: String) {
    data object NoInternet : MapError("No internet connection. Showing cached map tiles & Odisha places.")
    data object Timeout : MapError("Map service took too long to respond. Please try again.")
    data object RateLimited : MapError("Too many map requests right now. Wait a moment and retry.")
    data object OutsideOdisha : MapError("Picnic Planner Map only locates places inside Odisha, India.")
    data class NotFound(val query: String) : MapError("No Odisha places found for \"$query\". Try another city, lake, beach, or temple.")
    data class ServiceFailure(val detail: String) : MapError(detail.ifBlank { "Map service unavailable. Please try again." })
}

object NavigationMath {
    private const val EARTH_RADIUS_METERS = 6_371_000.0
    const val ODISHA_MIN_LAT = 17.78
    const val ODISHA_MAX_LAT = 22.58
    const val ODISHA_MIN_LON = 81.37
    const val ODISHA_MAX_LON = 87.49
    val ODISHA_CENTER = GeoPoint(20.55, 84.45)
    const val ODISHA_DEFAULT_ZOOM = 7

    private val TOLL_KEYWORDS = listOf(
        "toll",
        "turnpike",
        "expressway",
        "tollway",
        "thruway",
        "motorway",
        "autoroute",
        "peage",
        "péage",
        "maut",
        "autopista",
        "tpk",
        "nh-",
        "nh ",
        "national highway",
        "highway plaza",
        "plaza"
    )

    fun isPointInOdishaBounds(point: GeoPoint): Boolean =
        point.lat in ODISHA_MIN_LAT..ODISHA_MAX_LAT &&
            point.lon in ODISHA_MIN_LON..ODISHA_MAX_LON

    fun clampToOdisha(point: GeoPoint): GeoPoint = GeoPoint(
        lat = point.lat.coerceIn(ODISHA_MIN_LAT, ODISHA_MAX_LAT),
        lon = point.lon.coerceIn(ODISHA_MIN_LON, ODISHA_MAX_LON)
    )

    fun haversineMeters(a: GeoPoint, b: GeoPoint): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(h), sqrt(max(0.0, 1.0 - h)))
        return EARTH_RADIUS_METERS * c
    }

    fun isTollIndicator(text: String): Boolean {
        if (text.isBlank()) return false
        val lower = text.lowercase(Locale.US)
        return TOLL_KEYWORDS.any { keyword -> lower.contains(keyword) }
    }

    fun countTollSegments(steps: List<RouteStep>): Pair<Int, List<String>> {
        val detected = linkedSetOf<String>()
        var count = 0
        var inTollRun = false
        for (step in steps) {
            val marked = step.isToll || isTollIndicator(step.roadName) || isTollIndicator(step.instruction)
            if (marked) {
                val label = step.roadName.trim().ifBlank { "Toll road segment" }
                detected.add(label)
                if (!inTollRun) {
                    count++
                    inTollRun = true
                }
            } else {
                inTollRun = false
            }
        }
        return count to detected.toList()
    }

    fun rankAndLabelRoutes(rawRoutes: List<NavigationRoute>): List<NavigationRoute> {
        if (rawRoutes.isEmpty()) return emptyList()
        val minDistance = rawRoutes.minOf { it.distanceMeters }
        val minTolls = rawRoutes.minOf { it.tollCount }
        val tagged = rawRoutes.mapIndexed { idx, route ->
            val shortest = route.distanceMeters <= minDistance + 50.0
            val fewest = route.tollCount == minTolls
            val label = when {
                shortest && fewest && route.tollCount == 0 -> "Shortest & Toll-Free"
                shortest && fewest -> "Shortest & Fewer Tolls"
                shortest -> "Shortest Path"
                fewest && route.tollCount == 0 -> "Toll-Free Route"
                fewest -> "Fewer Tollgates"
                else -> "Alternate ${idx + 1}"
            }
            route.copy(
                label = label,
                isShortest = shortest,
                isFewestTolls = fewest
            )
        }
        return tagged.sortedWith(
            compareBy<NavigationRoute> { it.tollCount }
                .thenBy { it.distanceMeters }
                .thenBy { it.durationSeconds }
        )
    }

    fun selectBestRoute(
        routes: List<NavigationRoute>,
        preference: RoutePreference
    ): NavigationRoute? {
        if (routes.isEmpty()) return null
        return when (preference) {
            RoutePreference.SHORTEST -> routes.minWithOrNull(
                compareBy<NavigationRoute> { it.distanceMeters }.thenBy { it.tollCount }
            )
            RoutePreference.FEWEST_TOLLS -> routes.minWithOrNull(
                compareBy<NavigationRoute> { it.tollCount }.thenBy { it.distanceMeters }
            )
            RoutePreference.BALANCED -> routes.minByOrNull { route ->
                val tollPenaltyMeters = route.tollCount * 6_000.0
                route.distanceMeters + tollPenaltyMeters
            }
        }
    }

    fun formatDistance(meters: Double): String {
        if (meters.isNaN() || meters.isInfinite() || meters < 0.0) return "0 m"
        return if (meters < 1000.0) {
            "${meters.toInt()} m"
        } else {
            val km = meters / 1000.0
            if (km >= 100.0) String.format(Locale.US, "%.0f km", km)
            else String.format(Locale.US, "%.1f km", km)
        }
    }

    fun formatDuration(seconds: Double): String {
        if (seconds.isNaN() || seconds.isInfinite() || seconds <= 0.0) return "1 min"
        val totalMinutes = max(1, (seconds / 60.0).toInt())
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return when {
            hours == 0 -> "$mins min"
            mins == 0 -> "$hours hr"
            else -> "$hours hr $mins min"
        }
    }

    fun latLonToWorldPixel(lat: Double, lon: Double, zoom: Int, tileSize: Double = 256.0): Pair<Double, Double> {
        val clampedLat = lat.coerceIn(-85.0511, 85.0511)
        val n = 2.0.pow(zoom.toDouble())
        val x = ((lon + 180.0) / 360.0) * n * tileSize
        val latRad = Math.toRadians(clampedLat)
        val y = ((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0) * n * tileSize
        return x to y
    }

    fun worldPixelToLatLon(x: Double, y: Double, zoom: Int, tileSize: Double = 256.0): GeoPoint {
        val n = 2.0.pow(zoom.toDouble())
        val lon = (x / (n * tileSize)) * 360.0 - 180.0
        val latRad = atan(sinh(PI * (1.0 - 2.0 * y / (n * tileSize))))
        val lat = Math.toDegrees(latRad).coerceIn(-85.0511, 85.0511)
        return GeoPoint(lat = lat, lon = lon.coerceIn(-180.0, 180.0))
    }

    fun computeFitZoom(
        points: List<GeoPoint>,
        widthPx: Float,
        heightPx: Float,
        paddingPx: Float = 96f,
        tileSize: Double = 256.0
    ): Pair<GeoPoint, Int> {
        if (points.isEmpty()) return ODISHA_CENTER to ODISHA_DEFAULT_ZOOM
        if (points.size == 1) return points.first() to 13
        val minLat = points.minOf { it.lat }
        val maxLat = points.maxOf { it.lat }
        val minLon = points.minOf { it.lon }
        val maxLon = points.maxOf { it.lon }
        val center = GeoPoint(
            lat = (minLat + maxLat) / 2.0,
            lon = (minLon + maxLon) / 2.0
        )
        val availW = max(120.0, (widthPx - paddingPx * 2).toDouble())
        val availH = max(120.0, (heightPx - paddingPx * 2).toDouble())

        var bestZoom = 12
        for (z in 16 downTo 6) {
            val (x1, y1) = latLonToWorldPixel(maxLat, minLon, z, tileSize)
            val (x2, y2) = latLonToWorldPixel(minLat, maxLon, z, tileSize)
            val spanX = kotlin.math.abs(x2 - x1)
            val spanY = kotlin.math.abs(y2 - y1)
            if (spanX <= availW && spanY <= availH) {
                bestZoom = z
                break
            }
        }
        return center to bestZoom
    }

    fun metersPerPixel(lat: Double, zoom: Int, tileSize: Double = 256.0): Double {
        val clampedLat = lat.coerceIn(-85.0, 85.0)
        return (cos(Math.toRadians(clampedLat)) * 2.0 * PI * EARTH_RADIUS_METERS) /
            (tileSize * 2.0.pow(zoom.toDouble()))
    }

    fun formatScaleBar(lat: Double, zoom: Int, maxBarPx: Float = 150f, tileSize: Double = 256.0): Pair<String, Float> {
        val mpp = metersPerPixel(lat, zoom, tileSize).coerceAtLeast(0.01)
        val candidates = doubleArrayOf(
            50.0, 100.0, 200.0, 500.0,
            1_000.0, 2_000.0, 5_000.0, 10_000.0,
            20_000.0, 50_000.0, 100_000.0, 200_000.0
        )
        var chosen = candidates.first()
        for (dist in candidates) {
            if ((dist / mpp) <= maxBarPx) {
                chosen = dist
            }
        }
        val px = (chosen / mpp).toFloat().coerceIn(36f, maxBarPx)
        return formatDistance(chosen) to px
    }

    fun clampTileX(x: Int, zoom: Int): Int {
        val maxTiles = 1 shl zoom.coerceIn(0, 19)
        return ((x % maxTiles) + maxTiles) % maxTiles
    }

    fun buildGoogleMapsDirectionsUrl(
        origin: GeoPoint?,
        originQuery: String,
        destination: GeoPoint?,
        destinationQuery: String,
        avoidTolls: Boolean
    ): String {
        val originParam = if (origin != null) {
            "${origin.lat},${origin.lon}"
        } else {
            originQuery.trim()
        }
        val destParam = if (destination != null) {
            "${destination.lat},${destination.lon}"
        } else {
            destinationQuery.trim()
        }
        val encodedOrigin = URLEncoder.encode(originParam, StandardCharsets.UTF_8.name())
        val encodedDest = URLEncoder.encode(destParam, StandardCharsets.UTF_8.name())
        val avoid = if (avoidTolls) "&avoid=tolls" else ""
        return "https://www.google.com/maps/dir/?api=1&origin=$encodedOrigin&destination=$encodedDest&travelmode=driving$avoid"
    }

    fun isSameRoute(a: NavigationRoute, b: NavigationRoute): Boolean {
        val distDiff = kotlin.math.abs(a.distanceMeters - b.distanceMeters)
        val durDiff = kotlin.math.abs(a.durationSeconds - b.durationSeconds)
        return distDiff < 120.0 && durDiff < 45.0 && a.tollCount == b.tollCount
    }

    fun floorTile(worldCoord: Double, tileSize: Double = 256.0): Int = floor(worldCoord / tileSize).toInt()

    /**
     * Shortest great-circle-approximated distance (meters) from point p to segment [a, b].
     */
    fun pointToSegmentDistanceMeters(p: GeoPoint, a: GeoPoint, b: GeoPoint): Double {
        if (a.lat == b.lat && a.lon == b.lon) return haversineMeters(p, a)
        val refLatRad = Math.toRadians((a.lat + b.lat) / 2.0)
        val cosLat = cos(refLatRad).coerceAtLeast(0.01)
        val ax = Math.toRadians(a.lon) * cosLat * EARTH_RADIUS_METERS
        val ay = Math.toRadians(a.lat) * EARTH_RADIUS_METERS
        val bx = Math.toRadians(b.lon) * cosLat * EARTH_RADIUS_METERS
        val by = Math.toRadians(b.lat) * EARTH_RADIUS_METERS
        val px = Math.toRadians(p.lon) * cosLat * EARTH_RADIUS_METERS
        val py = Math.toRadians(p.lat) * EARTH_RADIUS_METERS

        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        if (lenSq <= 1e-6) return sqrt((px - ax) * (px - ax) + (py - ay) * (py - ay))
        val t = (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0.0, 1.0)
        val projX = ax + t * dx
        val projY = ay + t * dy
        return sqrt((px - projX) * (px - projX) + (py - projY) * (py - projY))
    }

    fun distanceToRouteMeters(point: GeoPoint, geometry: List<GeoPoint>): Double {
        if (geometry.isEmpty()) return Double.POSITIVE_INFINITY
        if (geometry.size == 1) return haversineMeters(point, geometry.first())
        var best = Double.POSITIVE_INFINITY
        for (i in 0 until geometry.lastIndex) {
            val d = pointToSegmentDistanceMeters(point, geometry[i], geometry[i + 1])
            if (d < best) best = d
        }
        return best
    }

    fun isOffRoute(
        currentLocation: GeoPoint,
        route: NavigationRoute,
        thresholdMeters: Double = 75.0
    ): Boolean {
        if (route.geometry.size < 2) return false
        return distanceToRouteMeters(currentLocation, route.geometry) > thresholdMeters
    }

    /**
     * Evenly samples up to [maxSamples] points along a route geometry for along-route POI search.
     */
    fun sampleRoutePoints(geometry: List<GeoPoint>, maxSamples: Int = 5): List<GeoPoint> {
        if (geometry.isEmpty() || maxSamples <= 0) return emptyList()
        if (geometry.size <= maxSamples) return geometry
        val out = mutableListOf<GeoPoint>()
        val lastIdx = geometry.lastIndex
        for (i in 0 until maxSamples) {
            val idx = ((i.toDouble() / (maxSamples - 1).coerceAtLeast(1)) * lastIdx).toInt().coerceIn(0, lastIdx)
            out.add(geometry[idx])
        }
        return out.distinct()
    }

    /**
     * Simple greedy screen-space marker clustering at the current zoom level.
     */
    fun clusterMarkers(
        markers: List<MapMarker>,
        zoom: Int,
        clusterRadiusPx: Double = 58.0,
        tileSize: Double = 256.0
    ): List<MarkerCluster> {
        if (markers.isEmpty()) return emptyList()
        val projected = markers.map { m ->
            val (wx, wy) = latLonToWorldPixel(m.point.lat, m.point.lon, zoom, tileSize)
            Triple(m, wx, wy)
        }
        val used = BooleanArray(projected.size)
        val clusters = mutableListOf<MarkerCluster>()
        val rSq = clusterRadiusPx * clusterRadiusPx

        for (i in projected.indices) {
            if (used[i]) continue
            val (seed, sx, sy) = projected[i]
            used[i] = true
            val members = mutableListOf(seed)
            var sumLat = seed.point.lat
            var sumLon = seed.point.lon

            for (j in i + 1 until projected.size) {
                if (used[j]) continue
                val (other, ox, oy) = projected[j]
                val dx = ox - sx
                val dy = oy - sy
                if (dx * dx + dy * dy <= rSq) {
                    used[j] = true
                    members.add(other)
                    sumLat += other.point.lat
                    sumLon += other.point.lon
                }
            }

            clusters.add(
                MarkerCluster(
                    id = if (members.size == 1) seed.id else "cluster_${members.joinToString("_") { it.id }}",
                    center = GeoPoint(sumLat / members.size, sumLon / members.size),
                    markers = members
                )
            )
        }
        return clusters
    }

    /**
     * Returns (minLon, minLat, maxLon, maxLat) bounding box around [center] with given [radiusMeters].
     */
    fun boundingBoxAround(center: GeoPoint, radiusMeters: Double): DoubleArray {
        val deltaLat = (radiusMeters / EARTH_RADIUS_METERS) * (180.0 / PI)
        val cosLat = cos(Math.toRadians(center.lat)).coerceAtLeast(0.05)
        val deltaLon = (radiusMeters / (EARTH_RADIUS_METERS * cosLat)) * (180.0 / PI)
        return doubleArrayOf(
            (center.lon - deltaLon).coerceIn(-180.0, 180.0),
            (center.lat - deltaLat).coerceIn(-85.0, 85.0),
            (center.lon + deltaLon).coerceIn(-180.0, 180.0),
            (center.lat + deltaLat).coerceIn(-85.0, 85.0)
        )
    }
}
