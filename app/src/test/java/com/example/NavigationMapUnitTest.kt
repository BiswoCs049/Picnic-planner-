package com.example

import com.example.data.map.GeoPoint
import com.example.data.map.NavigationMath
import com.example.data.map.NavigationRoute
import com.example.data.map.NavigationService
import com.example.data.map.RoutePreference
import com.example.data.map.RouteStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NavigationMapUnitTest {

    @Test
    fun `haversineMeters computes accurate distance between cities`() {
        val bhubaneswar = GeoPoint(20.2961, 85.8245)
        val puri = GeoPoint(19.8135, 85.8312)
        val dist = NavigationMath.haversineMeters(bhubaneswar, puri)
        assertTrue("Expected ~53.7km, got $dist", dist in 52_000.0..55_500.0)
    }

    @Test
    fun `countTollSegments detects consecutive toll highway steps as one segment and flags zero tolls`() {
        val tollSteps = listOf(
            RouteStep("Start", "MG Road", 1000.0, 90.0, isToll = false),
            RouteStep("Merge onto NH-16 Tollway", "NH-16", 12000.0, 600.0, isToll = true),
            RouteStep("Continue on NH-16 Expressway", "NH-16 Expressway", 8000.0, 420.0, isToll = true),
            RouteStep("Exit onto Beach Rd", "Beach Road", 3000.0, 240.0, isToll = false),
            RouteStep("Pass Toll Plaza", "Bypass Plaza", 500.0, 45.0, isToll = true)
        )
        val (count, segments) = NavigationMath.countTollSegments(tollSteps)
        assertEquals(2, count)
        assertTrue(segments.isNotEmpty())

        val freeSteps = listOf(
            RouteStep("Start", "Park Avenue", 2000.0, 180.0, isToll = false),
            RouteStep("Turn right", "Lake Drive", 4000.0, 320.0, isToll = false)
        )
        val (freeCount, freeSegments) = NavigationMath.countTollSegments(freeSteps)
        assertEquals(0, freeCount)
        assertTrue(freeSegments.isEmpty())
    }

    @Test
    fun `rankAndLabelRoutes identifies shortest path fewest tollgates and balanced route`() {
        val shortTollRoute = NavigationRoute(
            id = "r_short_toll",
            label = "",
            distanceMeters = 48_000.0,
            durationSeconds = 3_000.0,
            tollCount = 2,
            tollSegments = listOf("NH-16 Expressway"),
            geometry = listOf(GeoPoint(20.29, 85.82), GeoPoint(19.81, 85.83)),
            steps = emptyList()
        )
        val longerNoTollRoute = NavigationRoute(
            id = "r_no_toll",
            label = "",
            distanceMeters = 56_000.0,
            durationSeconds = 3_900.0,
            tollCount = 0,
            tollSegments = emptyList(),
            geometry = listOf(GeoPoint(20.29, 85.82), GeoPoint(19.81, 85.83)),
            steps = emptyList()
        )
        val ranked = NavigationMath.rankAndLabelRoutes(listOf(shortTollRoute, longerNoTollRoute))
        assertEquals("r_no_toll", ranked.first().id)
        assertTrue(ranked.first().isFewestTolls)
        assertEquals("Toll-Free Route", ranked.first().label)
        assertTrue(ranked.last().isShortest)
        assertEquals("Shortest Path", ranked.last().label)

        assertEquals("r_short_toll", NavigationMath.selectBestRoute(ranked, RoutePreference.SHORTEST)?.id)
        assertEquals("r_no_toll", NavigationMath.selectBestRoute(ranked, RoutePreference.FEWEST_TOLLS)?.id)
        assertEquals("r_no_toll", NavigationMath.selectBestRoute(ranked, RoutePreference.BALANCED)?.id)
    }

    @Test
    fun `rankAndLabelRoutes marks combined shortest and toll-free route`() {
        val best = NavigationRoute(
            id = "best",
            label = "",
            distanceMeters = 12_000.0,
            durationSeconds = 900.0,
            tollCount = 0,
            tollSegments = emptyList(),
            geometry = emptyList(),
            steps = emptyList()
        )
        val worse = NavigationRoute(
            id = "worse",
            label = "",
            distanceMeters = 18_000.0,
            durationSeconds = 1_400.0,
            tollCount = 1,
            tollSegments = listOf("Outer Tollway"),
            geometry = emptyList(),
            steps = emptyList()
        )
        val ranked = NavigationMath.rankAndLabelRoutes(listOf(worse, best))
        assertEquals("Shortest & Toll-Free", ranked.first().label)
        assertTrue(ranked.first().isShortest && ranked.first().isFewestTolls)
    }

    @Test
    fun `parseNominatimJson and parseOsrmRoutesJson handle real payload structures`() {
        val nominatimSample = """
            [
              {"display_name": "Emerald Lake Park, City", "lat": "20.2961", "lon": "85.8245"},
              {"display_name": "Pine Ridge Lookout", "lat": "19.8135", "lon": "85.8312"}
            ]
        """.trimIndent()
        val places = NavigationService.parseNominatimJson(nominatimSample)
        assertEquals(2, places.size)
        assertEquals("Emerald Lake Park, City", places[0].displayName)
        assertEquals(20.2961, places[0].point.lat, 0.0001)

        val osrmSample = """
            {
              "code": "Ok",
              "routes": [
                {
                  "distance": 15400.5,
                  "duration": 1120.0,
                  "geometry": {
                    "coordinates": [[85.8245, 20.2961], [85.8312, 19.8135]]
                  },
                  "legs": [
                    {
                      "steps": [
                        {
                          "name": "NH-16 Expressway",
                          "ref": "NH-16",
                          "distance": 12000.0,
                          "duration": 800.0,
                          "maneuver": {"type": "depart", "modifier": "right"}
                        },
                        {
                          "name": "Lake Road",
                          "distance": 3400.5,
                          "duration": 320.0,
                          "maneuver": {"type": "arrive"}
                        }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val parsed = NavigationService.parseOsrmRoutesJson(osrmSample, sourceTag = "std")
        assertEquals(1, parsed.size)
        assertEquals(2, parsed[0].geometry.size)
        assertEquals(1, parsed[0].tollCount)
        assertTrue(parsed[0].steps[0].isToll)
        assertFalse(parsed[0].steps[1].isToll)
        assertEquals("Start on NH-16 • NH-16 Expressway", parsed[0].steps[0].instruction)
    }

    @Test
    fun `format helpers projection fitZoom and Google Maps URL builder work accurately`() {
        assertEquals("850 m", NavigationMath.formatDistance(850.0))
        assertEquals("12.4 km", NavigationMath.formatDistance(12_420.0))
        assertEquals("125 km", NavigationMath.formatDistance(125_400.0))

        assertEquals("18 min", NavigationMath.formatDuration(1_080.0))
        assertEquals("2 hr", NavigationMath.formatDuration(7_200.0))
        assertEquals("1 hr 25 min", NavigationMath.formatDuration(5_100.0))

        val original = GeoPoint(20.2961, 85.8245)
        val (wx, wy) = NavigationMath.latLonToWorldPixel(original.lat, original.lon, 12)
        val roundTripped = NavigationMath.worldPixelToLatLon(wx, wy, 12)
        assertEquals(original.lat, roundTripped.lat, 0.0005)
        assertEquals(original.lon, roundTripped.lon, 0.0005)

        val (center, zoom) = NavigationMath.computeFitZoom(
            listOf(GeoPoint(20.2961, 85.8245), GeoPoint(19.8135, 85.8312)),
            widthPx = 800f,
            heightPx = 600f
        )
        assertNotNull(center)
        assertTrue(zoom in 6..13)

        val urlNoTolls = NavigationMath.buildGoogleMapsDirectionsUrl(
            origin = original,
            originQuery = "Start",
            destination = GeoPoint(19.8135, 85.8312),
            destinationQuery = "End",
            avoidTolls = true
        )
        assertTrue(urlNoTolls.contains("travelmode=driving"))
        assertTrue(urlNoTolls.contains("&avoid=tolls"))

        val urlStd = NavigationMath.buildGoogleMapsDirectionsUrl(
            origin = null,
            originQuery = "City Center",
            destination = null,
            destinationQuery = "Emerald Lake",
            avoidTolls = false
        )
        assertFalse(urlStd.contains("avoid=tolls"))
        assertTrue(urlStd.contains("Emerald+Lake"))
    }

    @Test
    fun `odisha bounds clamping scaleBar and Odisha-only Nominatim filter enforce state boundary`() {
        val bbsr = GeoPoint(20.2961, 85.8245)
        val puri = GeoPoint(19.7983, 85.8249)
        val kolkata = GeoPoint(22.5726, 88.3639)
        val mountainView = GeoPoint(37.4220, -122.0841)

        assertTrue(NavigationMath.isPointInOdishaBounds(bbsr))
        assertTrue(NavigationMath.isPointInOdishaBounds(puri))
        assertFalse(NavigationMath.isPointInOdishaBounds(kolkata))
        assertFalse(NavigationMath.isPointInOdishaBounds(mountainView))

        val clamped = NavigationMath.clampToOdisha(mountainView)
        assertTrue(NavigationMath.isPointInOdishaBounds(clamped))
        assertEquals(NavigationMath.ODISHA_MAX_LAT, clamped.lat, 0.0001)
        assertEquals(NavigationMath.ODISHA_MIN_LON, clamped.lon, 0.0001)

        // Empty fit-zoom defaults strictly to Odisha center & zoom
        val (defaultCenter, defaultZoom) = NavigationMath.computeFitZoom(emptyList(), 800f, 600f)
        assertEquals(NavigationMath.ODISHA_CENTER, defaultCenter)
        assertEquals(NavigationMath.ODISHA_DEFAULT_ZOOM, defaultZoom)

        // Scale bar returns valid human-readable distance & bounded bar width
        val (scaleLabel, scalePx) = NavigationMath.formatScaleBar(bbsr.lat, 11)
        assertTrue(scaleLabel.endsWith("m") || scaleLabel.endsWith("km"))
        assertTrue(scalePx in 36f..150f)

        // Odisha-only Nominatim parser accepts Odisha & Orissa while rejecting West Bengal (even inside rectangular envelope!) and Jharkhand
        val mixedNominatim = """
            [
              {"display_name": "Puri Beach, Puri, Odisha, India", "lat": "19.7983", "lon": "85.8249", "address": {"state": "Odisha"}},
              {"display_name": "Cuttack, Orissa, India", "lat": "20.4625", "lon": "85.8830", "address": {"state": "Orissa"}},
              {"display_name": "Kharagpur, West Bengal, India", "lat": "22.3460", "lon": "87.2320", "address": {"state": "West Bengal"}},
              {"display_name": "Kolkata, West Bengal, India", "lat": "22.5726", "lon": "88.3639", "address": {"state": "West Bengal"}},
              {"display_name": "Ranchi, Jharkhand, India", "lat": "23.3441", "lon": "85.3096", "address": {"state": "Jharkhand"}}
            ]
        """.trimIndent()
        val odishaOnly = NavigationService.parseOdishaNominatimJson(mixedNominatim)
        assertEquals(2, odishaOnly.size)
        assertTrue(odishaOnly.all { it.displayName.contains("Odisha") || it.displayName.contains("Orissa") })
    }
}

