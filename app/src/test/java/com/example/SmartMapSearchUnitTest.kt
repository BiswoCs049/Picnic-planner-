package com.example

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.map.GeoPoint
import com.example.data.map.MapError
import com.example.data.map.MapMarker
import com.example.data.map.MapMarkerKind
import com.example.data.map.MapTileDiskCache
import com.example.data.map.NavigationMath
import com.example.data.map.NavigationRoute
import com.example.data.map.NavigationService
import com.example.data.map.PlaceSuggestion
import com.example.data.map.RecentSearch
import com.example.data.map.SavedPlace
import com.example.data.map.SmartMapSearchEngine
import com.example.ui.screens.SmartPlaceSearchSection
import com.example.ui.theme.PicnicPlannerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class SmartMapSearchUnitTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun typoTolerance_fixesCommonMisspellings() {
        val (rest, restChanged) = SmartMapSearchEngine.correctQuery("resturant")
        assertTrue(restChanged)
        assertEquals("restaurant", rest)

        val (cafe, cafeChanged) = SmartMapSearchEngine.correctQuery("caef")
        assertTrue(cafeChanged)
        assertEquals("cafe", cafe)

        val (hosp, hospChanged) = SmartMapSearchEngine.correctQuery("hosptal")
        assertTrue(hospChanged)
        assertEquals("hospital", hosp)

        val (wf, wfChanged) = SmartMapSearchEngine.correctQuery("watrfall")
        assertTrue(wfChanged)
        assertEquals("waterfall", wf)
    }

    @Test
    fun naturalLanguageParser_extractsCategoryOpenNowRadiusAlongRouteAndTypoFix() {
        val q1 = SmartMapSearchEngine.parseNaturalQuery("cafes open now within 2 km")
        assertEquals("cafe", q1.category)
        assertTrue(q1.openNow)
        assertFalse(q1.alongRoute)
        assertEquals(2000.0, q1.radiusMeters ?: 0.0, 0.1)
        assertTrue(q1.activeFiltersSummary.contains("Open now"))
        assertTrue(q1.activeFiltersSummary.contains("2.0 km"))

        val q2 = SmartMapSearchEngine.parseNaturalQuery("resturant along route")
        assertEquals("restaurant", q2.category)
        assertTrue(q2.alongRoute)
        assertTrue(q2.wasCorrected)

        val q3 = SmartMapSearchEngine.parseNaturalQuery("pharmacy within 500 m")
        assertEquals("pharmacy", q3.category)
        assertEquals(500.0, q3.radiusMeters ?: 0.0, 0.1)
    }

    @Test
    fun ghostSuffix_returnsMatchingTailCaseInsensitively() {
        assertEquals("ald Lake Park", SmartMapSearchEngine.ghostSuffix("emer", "Emerald Lake Park, City"))
        assertEquals("urant Hub", SmartMapSearchEngine.ghostSuffix("Resta", "Restaurant Hub"))
        assertEquals("", SmartMapSearchEngine.ghostSuffix("xyz", "Emerald Lake Park"))
        assertEquals("", SmartMapSearchEngine.ghostSuffix("", "Emerald Lake Park"))
    }

    @Test
    fun placePredictions_prioritizeSavedRecentTimeOfDayAndDistance() {
        val now = 1_700_000_000_000L
        val user = GeoPoint(20.2961, 85.8245)

        val nearCafe = SavedPlace(
            id = "s1",
            name = "Morning Brew Cafe",
            address = "MG Road",
            point = GeoPoint(20.2990, 85.8260),
            category = "cafe",
            savedAtMillis = now - 3_600_000L
        )
        val farHotel = SavedPlace(
            id = "s2",
            name = "Distant Grand Hotel",
            address = "Highway",
            point = GeoPoint(21.5000, 87.0000),
            category = "hotel",
            savedAtMillis = now - 72_000_000L
        )
        val recentPark = RecentSearch(
            query = "Lake Park",
            displayName = "Lake Park",
            point = GeoPoint(20.3050, 85.8300),
            category = "park",
            timestampMillis = now - 1_800_000L,
            count = 4
        )

        val morning = SmartMapSearchEngine.predictPlaces(
            savedPlaces = listOf(farHotel, nearCafe),
            recentSearches = listOf(recentPark),
            userLocation = user,
            hourOfDay = 8,
            nowMillis = now,
            limit = 5
        )
        assertTrue(morning.isNotEmpty())
        assertEquals("Morning Brew Cafe", morning.first().title)
        assertTrue(morning.first().isSaved)
        assertTrue(morning.size <= 5)
    }

    @Test
    fun offRouteDetection_routeSampling_andMarkerClusteringWorkAccurately() {
        val route = NavigationRoute(
            id = "r1",
            label = "Main",
            distanceMeters = 10_000.0,
            durationSeconds = 600.0,
            tollCount = 0,
            tollSegments = emptyList(),
            geometry = listOf(
                GeoPoint(20.2900, 85.8200),
                GeoPoint(20.3000, 85.8200),
                GeoPoint(20.3100, 85.8200),
                GeoPoint(20.3200, 85.8200),
                GeoPoint(20.3300, 85.8200),
                GeoPoint(20.3400, 85.8200)
            ),
            steps = emptyList()
        )
        val onRoute = GeoPoint(20.3050, 85.8202)
        val farOffRoute = GeoPoint(20.3050, 85.8250)
        assertFalse(NavigationMath.isOffRoute(onRoute, route, thresholdMeters = 75.0))
        assertTrue(NavigationMath.isOffRoute(farOffRoute, route, thresholdMeters = 75.0))

        val sampled = NavigationMath.sampleRoutePoints(route.geometry, maxSamples = 3)
        assertEquals(3, sampled.size)
        assertEquals(route.geometry.first(), sampled.first())
        assertEquals(route.geometry.last(), sampled.last())

        val closeMarkers = listOf(
            MapMarker("m1", "Pin 1", "", GeoPoint(20.2961, 85.8245), MapMarkerKind.SAVED),
            MapMarker("m2", "Pin 2", "", GeoPoint(20.2965, 85.8248), MapMarkerKind.SAVED),
            MapMarker("m3", "Pin 3", "", GeoPoint(20.2968, 85.8251), MapMarkerKind.SEARCH_RESULT)
        )
        val lowZoomClusters = NavigationMath.clusterMarkers(closeMarkers, zoom = 10)
        assertEquals(1, lowZoomClusters.size)
        assertTrue(lowZoomClusters.first().isCluster)
        assertEquals(3, lowZoomClusters.first().markers.size)

        val highZoomClusters = NavigationMath.clusterMarkers(closeMarkers, zoom = 18)
        assertTrue(highZoomClusters.size >= 2)
    }

    @Test
    fun tileDiskCache_andErrorClassificationHandleOfflineAndFailures() {
        val tempDir = Files.createTempDirectory("tile_cache_test").toFile()
        try {
            val cache = MapTileDiskCache(tempDir, maxAgeMillis = 10_000L, maxBytes = 1024 * 1024L)
            val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
            cache.write("STANDARD_10/100/200", bmp)
            assertEquals(1, cache.cachedTileCount())
            assertNotNull(cache.read("STANDARD_10/100/200"))
            assertNull(cache.read("STANDARD_10/100/200", allowExpired = false, nowMillis = System.currentTimeMillis() + 60_000L))
            assertNotNull(cache.read("STANDARD_10/100/200", allowExpired = true, nowMillis = System.currentTimeMillis() + 60_000L))
            cache.clearAll()
            assertEquals(0, cache.cachedTileCount())
        } finally {
            tempDir.deleteRecursively()
        }

        assertTrue(NavigationService.classifyError(UnknownHostException("no host")) is MapError.NoInternet)
        assertTrue(NavigationService.classifyError(SocketTimeoutException("timed out")) is MapError.Timeout)
        assertTrue(NavigationService.classifyError(IllegalStateException("Map service error (429)")) is MapError.RateLimited)
        assertTrue(NavigationService.classifyError(IllegalStateException("No places found"), "cafe") is MapError.NotFound)
    }

    @Test
    fun smartPlaceSearchSection_displaysGhostTypingTypoHintAndUpTo5Suggestions() {
        var ghostAccepted = false
        var pickedName: String? = null
        val suggestions = (1..6).map { idx ->
            PlaceSuggestion("Emerald Spot $idx, City", GeoPoint(20.29 + idx * 0.01, 85.82))
        }
        val parsed = SmartMapSearchEngine.parseNaturalQuery("resturant open now within 2 km")

        composeRule.setContent {
            PicnicPlannerTheme {
                SmartPlaceSearchSection(
                    query = "emer",
                    ghostSuffix = "ald Spot 1",
                    parsedQuery = parsed,
                    isSuggesting = false,
                    suggestions = suggestions,
                    predictions = emptyList(),
                    savedPlaces = listOf(SavedPlace("s1", "Home Lake", "Park Rd", GeoPoint(20.3, 85.8))),
                    savedNames = setOf("home lake"),
                    onQueryChange = {},
                    onAcceptGhost = { ghostAccepted = true },
                    onSubmitSearch = {},
                    onPickSuggestion = { pickedName = it.displayName },
                    onToggleSaveSuggestion = {},
                    onPickPrediction = {},
                    onPickSavedPlace = {},
                    onRemoveSavedPlace = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ghost_typing_suggestion").assertIsDisplayed().performClick()
        assertTrue(ghostAccepted)

        composeRule.onNodeWithTag("smart_search_parsed_hint").assertIsDisplayed()
        composeRule.onNodeWithTag("autocomplete_item_0").assertIsDisplayed().performClick()
        assertEquals("Emerald Spot 1, City", pickedName)

        // Autocomplete list strictly caps displayed suggestions at 5
        composeRule.onNodeWithTag("autocomplete_item_4").assertIsDisplayed()
        composeRule.onNodeWithTag("autocomplete_item_5").assertDoesNotExist()
        composeRule.onNodeWithText("Home Lake").assertIsDisplayed()
    }

    @Test
    fun odishaPlacesDirectory_locatesOdishaDestinationsAndRejectsOutOfState() {
        // Typo tolerance against Odisha place vocabulary
        val (bbsr, bbsrChanged) = SmartMapSearchEngine.correctQuery("bhubneswar")
        assertTrue(bbsrChanged)
        assertEquals("bhubaneswar", bbsr)

        val (chilika, chilikaChanged) = SmartMapSearchEngine.correctQuery("chilka")
        assertFalse(chilikaChanged) // already in Odisha vocabulary / keyword
        assertEquals("chilka", chilika)

        // Local search finds Odisha lakes, beaches, temples, and cities immediately
        val puriHits = com.example.data.map.OdishaPlacesDirectory.searchLocal("Puri")
        assertTrue(puriHits.any { it.displayName.contains("Puri Beach") })
        assertTrue(puriHits.all { it.displayName.contains("Odisha") })

        val lakeHits = com.example.data.map.OdishaPlacesDirectory.searchLocal("chilika")
        assertTrue(lakeHits.any { it.displayName.contains("Chilika") })

        // Out-of-state searches return empty locally and are rejected by isOdishaLocation
        assertTrue(com.example.data.map.OdishaPlacesDirectory.searchLocal("Mumbai").isEmpty())
        assertTrue(com.example.data.map.OdishaPlacesDirectory.searchLocal("Kolkata").isEmpty())

        assertTrue(com.example.data.map.OdishaPlacesDirectory.isOdishaLocation(20.2961, 85.8245, "Odisha", "Bhubaneswar, Odisha"))
        assertFalse(com.example.data.map.OdishaPlacesDirectory.isOdishaLocation(22.3460, 87.2320, "West Bengal", "Kharagpur, West Bengal"))
        assertFalse(com.example.data.map.OdishaPlacesDirectory.isOdishaLocation(22.3460, 87.2320, null, "Kharagpur, West Bengal"))
        assertFalse(com.example.data.map.OdishaPlacesDirectory.isOdishaLocation(28.6139, 77.2090, "Delhi", "New Delhi, Delhi"))
    }
}

