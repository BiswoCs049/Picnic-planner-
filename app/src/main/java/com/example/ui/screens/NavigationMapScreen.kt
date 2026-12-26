package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.map.GeoPoint
import com.example.data.map.MapError
import com.example.data.map.MapMarker
import com.example.data.map.MapMarkerKind
import com.example.data.map.MapPreferencesStore
import com.example.data.map.MapTileDiskCache
import com.example.data.map.NavigationMath
import com.example.data.map.NavigationRoute
import com.example.data.map.NavigationService
import com.example.data.map.OdishaPlacesDirectory
import com.example.data.map.PlaceSuggestion
import com.example.data.map.RoutePreference
import com.example.data.map.SmartMapSearchEngine
import com.example.data.model.PicnicPlan
import com.example.ui.theme.BerryCrimson
import com.example.ui.theme.BerryCrimsonContainer
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.HarvestAmber
import com.example.ui.theme.HarvestAmberContainer
import com.example.ui.theme.MeadowEmerald
import com.example.ui.theme.MeadowEmeraldContainer
import com.example.ui.viewmodel.WorkspaceDataState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun NavigationMapScreen(
    data: WorkspaceDataState,
    initialPlan: PicnicPlan? = null,
    onConsumeInitialPlan: () -> Unit = {},
    onFeedback: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val plans = remember(data.planSummaries) { data.planSummaries.map { it.plan } }

    val mapStore = remember { MapPreferencesStore(context) }
    val diskCache = remember { MapTileDiskCache(context) }

    var activeLayer by remember { mutableStateOf(mapStore.loadLayer()) }
    var savedPlaces by remember { mutableStateOf(mapStore.loadSavedPlaces()) }
    var recentSearches by remember { mutableStateOf(mapStore.loadRecentSearches()) }
    val savedNames = remember(savedPlaces) { savedPlaces.map { it.name.trim().lowercase() }.toSet() }
    var isOnline by remember { mutableStateOf(NavigationService.isOnline(context)) }

    // Route planner state
    var originQuery by remember {
        mutableStateOf(initialPlan?.startingLocation?.ifBlank { "" } ?: "")
    }
    var destinationQuery by remember {
        mutableStateOf(initialPlan?.destination?.ifBlank { "" } ?: "")
    }
    var originPoint by remember { mutableStateOf<GeoPoint?>(null) }
    var destinationPoint by remember { mutableStateOf<GeoPoint?>(null) }
    var userGpsPoint by remember { mutableStateOf<GeoPoint?>(null) }
    var liveTrackingEnabled by remember { mutableStateOf(false) }
    var isOffRoute by remember { mutableStateOf(false) }
    var lastRerouteMillis by remember { mutableLongStateOf(0L) }

    // Smart search state
    var smartQuery by remember { mutableStateOf("") }
    var isSuggesting by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }
    var searchMarkers by remember { mutableStateOf<List<MapMarker>>(emptyList()) }
    var suggestJob by remember { mutableStateOf<Job?>(null) }

    var preference by remember { mutableStateOf(RoutePreference.BALANCED) }
    var routes by remember { mutableStateOf<List<NavigationRoute>>(emptyList()) }
    var selectedRouteId by remember { mutableStateOf<String?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showAllSteps by remember { mutableStateOf(false) }

    // Map viewport state (centered strictly on Odisha)
    var mapCenter by remember { mutableStateOf(NavigationMath.ODISHA_CENTER) }
    var mapZoom by remember { mutableIntStateOf(NavigationMath.ODISHA_DEFAULT_ZOOM) }
    var lastViewportSize by remember { mutableStateOf(800f to 680f) }

    val selectedRoute = remember(routes, selectedRouteId, preference) {
        routes.firstOrNull { it.id == selectedRouteId }
            ?: NavigationMath.selectBestRoute(routes, preference)
    }

    val parsedQuery = remember(smartQuery, savedPlaces, recentSearches) {
        if (smartQuery.isBlank()) null
        else SmartMapSearchEngine.parseNaturalQuery(
            rawQuery = smartQuery,
            localPlaceNames = savedPlaces.map { it.name } + recentSearches.map { it.displayName }
        )
    }

    val ghostSuffix = remember(smartQuery, suggestions, parsedQuery) {
        val top = suggestions.firstOrNull()?.displayName ?: parsedQuery?.correctedQuery
        SmartMapSearchEngine.ghostSuffix(smartQuery, top)
    }

    val predictions = remember(savedPlaces, recentSearches, userGpsPoint) {
        SmartMapSearchEngine.predictPlaces(
            savedPlaces = savedPlaces,
            recentSearches = recentSearches,
            userLocation = userGpsPoint ?: mapCenter,
            limit = 5
        )
    }

    fun fitToActiveGeometry(activeRoutes: List<NavigationRoute>, o: GeoPoint?, d: GeoPoint?) {
        val allPts = buildList {
            activeRoutes.forEach { addAll(it.geometry) }
            if (isEmpty()) {
                o?.let { add(it) }
                d?.let { add(it) }
                searchMarkers.forEach { add(it.point) }
            }
        }
        val (center, zoom) = NavigationMath.computeFitZoom(
            points = allPts,
            widthPx = lastViewportSize.first,
            heightPx = lastViewportSize.second
        )
        mapCenter = center
        mapZoom = zoom
    }

    fun runRouteSearch(
        startOverride: GeoPoint? = originPoint,
        destOverride: GeoPoint? = destinationPoint,
        startText: String = originQuery,
        destText: String = destinationQuery,
        silentReroute: Boolean = false
    ) {
        if (startOverride == null && startText.trim().length < 2) {
            if (!silentReroute) errorMessage = "Enter a starting location or tap Use My GPS."
            return
        }
        if (destOverride == null && destText.trim().length < 2) {
            if (!silentReroute) errorMessage = "Enter a destination or pick a picnic plan above."
            return
        }
        isOnline = NavigationService.isOnline(context)
        if (!isOnline) {
            if (!silentReroute) errorMessage = MapError.NoInternet.userMessage
            return
        }
        scope.launch {
            if (!silentReroute) {
                isSearching = true
                errorMessage = null
            }
            try {
                val resolvedStart = startOverride ?: run {
                    val fixed = SmartMapSearchEngine.correctQuery(startText).first
                    NavigationService.geocodePlace(fixed).getOrElse {
                        errorMessage = it.message ?: "Could not find starting location in Odisha."
                        return@launch
                    }.first().also {
                        originQuery = it.displayName.substringBefore(",").ifBlank { startText }
                    }.point
                }

                val resolvedDest = destOverride ?: run {
                    val fixed = SmartMapSearchEngine.correctQuery(destText).first
                    NavigationService.geocodePlace(fixed).getOrElse {
                        errorMessage = it.message ?: "Could not find destination in Odisha."
                        return@launch
                    }.first().also {
                        destinationQuery = it.displayName.substringBefore(",").ifBlank { destText }
                    }.point
                }

                if (!NavigationMath.isPointInOdishaBounds(resolvedStart) ||
                    !NavigationMath.isPointInOdishaBounds(resolvedDest)
                ) {
                    errorMessage = MapError.OutsideOdisha.userMessage
                    return@launch
                }

                originPoint = resolvedStart
                destinationPoint = resolvedDest
                recentSearches = mapStore.recordRecentSearch(
                    query = destinationQuery,
                    displayName = destinationQuery,
                    point = resolvedDest
                )

                val fetched = NavigationService.fetchRoutes(
                    origin = resolvedStart,
                    destination = resolvedDest,
                    includeAvoidTollsAttempt = true
                ).getOrElse {
                    errorMessage = it.message ?: "Unable to fetch Odisha driving routes."
                    return@launch
                }

                routes = fetched
                val best = NavigationMath.selectBestRoute(fetched, preference) ?: fetched.first()
                selectedRouteId = best.id
                isOffRoute = false
                if (!silentReroute) {
                    showAllSteps = false
                    fitToActiveGeometry(fetched, resolvedStart, resolvedDest)
                } else {
                    onFeedback("Rerouted via ${best.label} (${NavigationMath.formatDuration(best.durationSeconds)}).")
                }
            } finally {
                if (!silentReroute) isSearching = false
            }
        }
    }

    // Debounced smart search autocomplete (300ms) with cancellation of outdated requests
    fun triggerSmartAutocomplete(input: String, immediate: Boolean = false) {
        smartQuery = input
        suggestJob?.cancel()
        if (input.trim().length < 2) {
            suggestions = emptyList()
            isSuggesting = false
            return
        }
        suggestJob = scope.launch {
            if (!immediate) delay(300L)
            isSuggesting = true
            try {
                val parsed = SmartMapSearchEngine.parseNaturalQuery(
                    rawQuery = input,
                    localPlaceNames = savedPlaces.map { it.name } + recentSearches.map { it.displayName }
                )
                isOnline = NavigationService.isOnline(context)
                if (!isOnline) {
                    // Graceful offline search over saved places + curated Odisha places directory
                    val savedHits = savedPlaces
                        .filter { NavigationMath.isPointInOdishaBounds(it.point) }
                        .map { it to SmartMapSearchEngine.fuzzyMatchScore(parsed.correctedQuery, "${it.name} ${it.address}") }
                        .filter { it.second >= 0.45 }
                        .sortedByDescending { it.second }
                        .map { (p, _) -> PlaceSuggestion(p.name, p.point) }
                    val directoryHits = OdishaPlacesDirectory.searchLocal(
                        query = parsed.correctedQuery,
                        category = parsed.category,
                        nearPoint = userGpsPoint ?: mapCenter,
                        radiusMeters = parsed.radiusMeters,
                        limit = 5
                    )
                    val combinedOffline = (savedHits + directoryHits).distinctBy { it.displayName.substringBefore(",").trim().lowercase() }.take(5)
                    suggestions = combinedOffline
                    errorMessage = if (combinedOffline.isEmpty()) MapError.NoInternet.userMessage else null
                    return@launch
                }

                val searchResult = if (parsed.alongRoute && selectedRoute != null) {
                    NavigationService.searchAlongRoute(
                        query = parsed.correctedQuery,
                        route = selectedRoute,
                        corridorMeters = parsed.radiusMeters ?: 3_000.0,
                        limit = 5
                    )
                } else {
                    NavigationService.autocompletePlaces(
                        query = parsed.correctedQuery,
                        nearPoint = userGpsPoint ?: mapCenter,
                        radiusMeters = parsed.radiusMeters,
                        limit = 5,
                        category = parsed.category
                    )
                }

                searchResult.onSuccess { list ->
                    suggestions = list.take(5)
                    errorMessage = null
                    if (immediate) {
                        searchMarkers = list.mapIndexed { idx, p ->
                            val short = p.displayName.substringBefore(",").trim().ifBlank { p.displayName }
                            MapMarker(
                                id = "search_$idx",
                                title = short,
                                subtitle = p.displayName,
                                point = p.point,
                                kind = MapMarkerKind.SEARCH_RESULT,
                                category = parsed.category.orEmpty(),
                                openNow = if (parsed.openNow) true else null
                            )
                        }
                        if (list.isNotEmpty()) {
                            mapCenter = list.first().point
                            mapZoom = if (parsed.radiusMeters != null && parsed.radiusMeters <= 3_000.0) 14 else 12
                            recentSearches = mapStore.recordRecentSearch(
                                query = input,
                                displayName = list.first().displayName.substringBefore(","),
                                point = list.first().point,
                                category = parsed.category.orEmpty()
                            )
                        }
                    }
                }.onFailure { err ->
                    suggestions = emptyList()
                    if (immediate) errorMessage = err.message ?: MapError.NotFound(input).userMessage
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                isSuggesting = false
            }
        }
    }

    fun applySelectedPlace(name: String, point: GeoPoint, address: String = "", category: String = "") {
        if (!NavigationMath.isPointInOdishaBounds(point)) {
            errorMessage = MapError.OutsideOdisha.userMessage
            return
        }
        val short = name.substringBefore(",").trim().ifBlank { name }
        destinationQuery = short
        destinationPoint = point
        smartQuery = short
        suggestions = emptyList()
        errorMessage = null
        searchMarkers = listOf(
            MapMarker(
                id = "search_selected",
                title = short,
                subtitle = address.ifBlank { "$short, Odisha" },
                point = point,
                kind = MapMarkerKind.SEARCH_RESULT,
                category = category
            )
        )
        recentSearches = mapStore.recordRecentSearch(short, short, point, category)
        mapCenter = point
        mapZoom = 13
        if (originPoint != null || originQuery.trim().length >= 2) {
            runRouteSearch(startOverride = originPoint, destOverride = point, startText = originQuery, destText = short)
        }
    }

    fun useDeviceLocation() {
        val last = getLastKnownLocation(context)
        if (last != null) {
            val pt = GeoPoint(last.latitude, last.longitude)
            if (!NavigationMath.isPointInOdishaBounds(pt)) {
                errorMessage = "Your GPS (${String.format(java.util.Locale.US, "%.2f, %.2f", pt.lat, pt.lon)}) is outside Odisha. Pick an Odisha starting location or quick spot below."
                return
            }
            userGpsPoint = pt
            originPoint = pt
            originQuery = "My GPS Location (Odisha)"
            errorMessage = null
            if (NavigationService.isOnline(context)) {
                scope.launch {
                    NavigationService.reverseGeocode(pt).onSuccess { label ->
                        originQuery = label.substringBefore(",").ifBlank { "My GPS Location (Odisha)" }
                    }
                }
            }
            if (destinationQuery.isNotBlank()) {
                runRouteSearch(startOverride = pt, destOverride = destinationPoint, startText = originQuery, destText = destinationQuery)
            } else {
                mapCenter = pt
                mapZoom = 13
            }
            onFeedback("Odisha GPS location captured.")
        } else {
            errorMessage = "No recent GPS fix found. Turn on location services or pick an Odisha starting point."
        }
    }

    val locationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            useDeviceLocation()
        } else {
            liveTrackingEnabled = false
            errorMessage = "Location permission denied. You can still search and enter addresses manually."
        }
    }

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun requestGpsOrUse() {
        if (hasLocationPermission()) {
            useDeviceLocation()
        } else {
            locationPermLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    // Live GPS tracking & automatic rerouting when user leaves the active route (> 75m off-route)
    DisposableEffect(liveTrackingEnabled, selectedRoute?.id) {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (!liveTrackingEnabled || lm == null || !hasLocationPermission()) {
            return@DisposableEffect onDispose {}
        }
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val pt = GeoPoint(location.latitude, location.longitude)
                userGpsPoint = pt
                val active = selectedRoute ?: return
                val off = NavigationMath.isOffRoute(pt, active, thresholdMeters = 75.0)
                isOffRoute = off
                val now = System.currentTimeMillis()
                if (off && destinationPoint != null && (now - lastRerouteMillis) > 15_000L) {
                    lastRerouteMillis = now
                    runRouteSearch(
                        startOverride = pt,
                        destOverride = destinationPoint,
                        startText = "My GPS Location",
                        destText = destinationQuery,
                        silentReroute = true
                    )
                }
            }

            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
        }
        runCatching {
            @SuppressLint("MissingPermission")
            fun register() {
                if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 4_000L, 12f, listener, Looper.getMainLooper())
                }
                if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                    lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 6_000L, 20f, listener, Looper.getMainLooper())
                }
            }
            register()
        }
        onDispose {
            runCatching { lm.removeUpdates(listener) }
        }
    }

    LaunchedEffect(initialPlan?.id) {
        if (initialPlan != null) {
            originQuery = initialPlan.startingLocation
            destinationQuery = initialPlan.destination
            originPoint = null
            destinationPoint = null
            if (initialPlan.startingLocation.isNotBlank() && initialPlan.destination.isNotBlank()) {
                runRouteSearch(null, null, initialPlan.startingLocation, initialPlan.destination)
            }
            onConsumeInitialPlan()
        }
    }

    // Build combined markers list for clustering on map canvas
    val mapMarkers = remember(originPoint, destinationPoint, userGpsPoint, savedPlaces, searchMarkers, originQuery, destinationQuery) {
        buildList {
            userGpsPoint?.let {
                add(MapMarker("gps_me", "My Location", "Live GPS fix", it, MapMarkerKind.USER_GPS))
            }
            originPoint?.let {
                add(MapMarker("origin_pin", originQuery.ifBlank { "Start" }, "Starting point", it, MapMarkerKind.ORIGIN))
            }
            destinationPoint?.let {
                add(MapMarker("dest_pin", destinationQuery.ifBlank { "Destination" }, "Destination", it, MapMarkerKind.DESTINATION))
            }
            savedPlaces.forEach { saved ->
                add(MapMarker("saved_${saved.id}", saved.name, saved.address, saved.point, MapMarkerKind.SAVED, saved.category))
            }
            addAll(searchMarkers)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("navigation_map_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Smart Search, Predictions & Saved Places Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Odisha Smart Map & Routes",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Odisha-only places • Ghost autocomplete, offline directory & low-toll routes",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = MeadowEmeraldContainer,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.testTag("odisha_only_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Route, contentDescription = null, tint = MeadowEmerald, modifier = Modifier.size(14.dp))
                                Text("Odisha Only", style = MaterialTheme.typography.labelSmall, color = MeadowEmerald, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    // Quick 1-tap Odisha picnic & landmark chips
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.testTag("odisha_quick_spots_row")
                    ) {
                        items(OdishaPlacesDirectory.featuredQuickSpots, key = { it.id }) { spot ->
                            FilterChip(
                                selected = destinationQuery.equals(spot.name, ignoreCase = true),
                                onClick = {
                                    applySelectedPlace(
                                        name = spot.name,
                                        point = spot.point,
                                        address = spot.formattedDisplayName,
                                        category = spot.category
                                    )
                                },
                                label = { Text(spot.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("odisha_spot_chip_${spot.id}")
                            )
                        }
                    }

                    SmartPlaceSearchSection(
                        query = smartQuery,
                        ghostSuffix = ghostSuffix,
                        parsedQuery = parsedQuery,
                        isSuggesting = isSuggesting,
                        suggestions = suggestions,
                        predictions = predictions,
                        savedPlaces = savedPlaces,
                        savedNames = savedNames,
                        onQueryChange = { triggerSmartAutocomplete(it, immediate = false) },
                        onAcceptGhost = {
                            val accepted = (smartQuery + ghostSuffix).trim()
                            if (accepted.isNotBlank()) {
                                triggerSmartAutocomplete(accepted, immediate = true)
                            }
                        },
                        onSubmitSearch = { triggerSmartAutocomplete(smartQuery, immediate = true) },
                        onPickSuggestion = { s ->
                            applySelectedPlace(s.displayName, s.point, s.displayName, parsedQuery?.category.orEmpty())
                        },
                        onToggleSaveSuggestion = { s ->
                            val short = s.displayName.substringBefore(",").trim().ifBlank { s.displayName }
                            savedPlaces = mapStore.toggleSavedPlace(short, s.displayName, s.point, parsedQuery?.category.orEmpty())
                            onFeedback(if (short.lowercase() in savedPlaces.map { it.name.lowercase() }) "Saved $short" else "Removed $short")
                        },
                        onPickPrediction = { pred ->
                            if (pred.point != null) {
                                applySelectedPlace(pred.title, pred.point, pred.subtitle, pred.category)
                            } else {
                                triggerSmartAutocomplete(pred.title, immediate = true)
                            }
                        },
                        onPickSavedPlace = { saved ->
                            applySelectedPlace(saved.name, saved.point, saved.address, saved.category)
                        },
                        onRemoveSavedPlace = { saved ->
                            savedPlaces = mapStore.removeSavedPlace(saved.id)
                        }
                    )
                }
            }
        }

        // 2. Interactive Multi-Layer Odisha Map Canvas with Clustering & Long-Press Drop Pin
        item {
            InteractiveRouteMapCard(
                center = mapCenter,
                zoom = mapZoom,
                layer = activeLayer,
                isOnline = isOnline,
                isOffRoute = isOffRoute,
                markers = mapMarkers,
                routes = routes,
                selectedRouteId = selectedRoute?.id,
                diskCache = diskCache,
                savedNames = savedNames,
                onSelectLayer = { layer ->
                    activeLayer = layer
                    mapStore.saveLayer(layer)
                },
                onViewportSize = { w, h -> lastViewportSize = w to h },
                onPanBy = { dx, dy ->
                    val (cx, cy) = NavigationMath.latLonToWorldPixel(mapCenter.lat, mapCenter.lon, mapZoom)
                    val nextCenter = NavigationMath.worldPixelToLatLon(cx - dx, cy - dy, mapZoom)
                    mapCenter = NavigationMath.clampToOdisha(nextCenter)
                },
                onZoomIn = { mapZoom = (mapZoom + 1).coerceAtMost(activeLayer.maxZoom) },
                onZoomOut = { mapZoom = (mapZoom - 1).coerceAtLeast(6) },
                onZoomToPoint = { pt, targetZoom ->
                    if (NavigationMath.isPointInOdishaBounds(pt)) {
                        mapCenter = pt
                        mapZoom = targetZoom.coerceIn(6, activeLayer.maxZoom)
                    } else {
                        errorMessage = MapError.OutsideOdisha.userMessage
                    }
                },
                onRecenter = { fitToActiveGeometry(routes, originPoint, destinationPoint) },
                onToggleSaveMarker = { marker ->
                    savedPlaces = mapStore.toggleSavedPlace(marker.title, marker.subtitle, marker.point, marker.category)
                    onFeedback(if (marker.title.lowercase() in savedPlaces.map { it.name.lowercase() }) "Saved ${marker.title}" else "Removed ${marker.title}")
                },
                onRouteToMarker = { marker ->
                    destinationQuery = marker.title
                    destinationPoint = marker.point
                    if (originPoint != null || originQuery.trim().length >= 2) {
                        runRouteSearch(originPoint, marker.point, originQuery, marker.title)
                    } else {
                        onFeedback("Enter a starting point in Odisha or tap GPS to route to ${marker.title}.")
                    }
                },
                onLongPressPoint = { pt ->
                    if (!NavigationMath.isPointInOdishaBounds(pt)) {
                        errorMessage = MapError.OutsideOdisha.userMessage
                    } else {
                        errorMessage = null
                        val coordsLabel = String.format(java.util.Locale.US, "%.4f, %.4f", pt.lat, pt.lon)
                        val pinMarker = MapMarker(
                            id = "dropped_pin",
                            title = "Odisha Pin ($coordsLabel)",
                            subtitle = "Dropped location in Odisha",
                            point = pt,
                            kind = MapMarkerKind.SEARCH_RESULT
                        )
                        searchMarkers = listOf(pinMarker)
                        mapCenter = pt
                        if (NavigationService.isOnline(context)) {
                            scope.launch {
                                NavigationService.reverseGeocode(pt).onSuccess { resolved ->
                                    val short = resolved.substringBefore(",").trim().ifBlank { pinMarker.title }
                                    searchMarkers = listOf(
                                        pinMarker.copy(title = short, subtitle = resolved)
                                    )
                                }.onFailure { err ->
                                    errorMessage = err.message
                                }
                            }
                        }
                        onFeedback("Dropped pin in Odisha ($coordsLabel)")
                    }
                }
            )
        }

        // 3. Route Planner & Picnic Quick Chips
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (plans.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(plans, key = { it.id }) { plan ->
                                FilterChip(
                                    selected = destinationQuery == plan.destination && plan.destination.isNotBlank(),
                                    onClick = {
                                        originQuery = plan.startingLocation
                                        destinationQuery = plan.destination
                                        originPoint = null
                                        destinationPoint = null
                                        if (originQuery.isNotBlank() && destinationQuery.isNotBlank()) {
                                            runRouteSearch(null, null, plan.startingLocation, plan.destination)
                                        }
                                    },
                                    label = { Text(plan.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("map_plan_chip_${plan.id}")
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = originQuery,
                            onValueChange = {
                                originQuery = it
                                originPoint = null
                            },
                            label = { Text("Starting location") },
                            leadingIcon = { Icon(Icons.Rounded.Place, contentDescription = null, tint = MeadowEmerald) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("map_origin_input")
                        )
                        IconButton(
                            onClick = { requestGpsOrUse() },
                            modifier = Modifier.testTag("map_use_gps_button")
                        ) {
                            Icon(Icons.Rounded.MyLocation, contentDescription = "Use my GPS location", tint = MaterialTheme.colorScheme.primary)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = destinationQuery,
                            onValueChange = {
                                destinationQuery = it
                                destinationPoint = null
                            },
                            label = { Text("Destination") },
                            leadingIcon = { Icon(Icons.Rounded.Flag, contentDescription = null, tint = BerryCrimson) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("map_destination_input")
                        )
                        IconButton(
                            onClick = {
                                val tmpQ = originQuery
                                val tmpP = originPoint
                                originQuery = destinationQuery
                                originPoint = destinationPoint
                                destinationQuery = tmpQ
                                destinationPoint = tmpP
                            },
                            modifier = Modifier.testTag("map_swap_button")
                        ) {
                            Icon(Icons.Rounded.SwapVert, contentDescription = "Swap start and destination")
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(RoutePreference.entries) { pref ->
                            FilterChip(
                                selected = preference == pref,
                                onClick = {
                                    preference = pref
                                    NavigationMath.selectBestRoute(routes, pref)?.let { best ->
                                        selectedRouteId = best.id
                                    }
                                },
                                label = { Text(pref.label) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("route_pref_${pref.name.lowercase()}")
                            )
                        }
                        item {
                            FilterChip(
                                selected = liveTrackingEnabled,
                                onClick = {
                                    if (!liveTrackingEnabled && !hasLocationPermission()) {
                                        locationPermLauncher.launch(
                                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                        )
                                    } else {
                                        liveTrackingEnabled = !liveTrackingEnabled
                                        if (!liveTrackingEnabled) isOffRoute = false
                                    }
                                },
                                label = { Text(if (liveTrackingEnabled) "Auto-Reroute ON" else "Auto-Reroute") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("map_auto_reroute_chip")
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { runRouteSearch() },
                            enabled = !isSearching,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("find_routes_button")
                        ) {
                            if (isSearching) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Finding Routes...")
                            } else {
                                Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Find Routes", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (destinationPoint != null && destinationQuery.isNotBlank()) {
                            val isSaved = destinationQuery.trim().lowercase() in savedNames
                            OutlinedButton(
                                onClick = {
                                    savedPlaces = mapStore.toggleSavedPlace(destinationQuery, destinationQuery, destinationPoint!!)
                                    onFeedback(if (isSaved) "Removed $destinationQuery" else "Saved $destinationQuery")
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("save_destination_button")
                            ) {
                                Icon(
                                    if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    contentDescription = if (isSaved) "Remove saved destination" else "Save destination",
                                    tint = if (isSaved) HarvestAmber else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    errorMessage?.let { err ->
                        Surface(
                            color = BerryCrimsonContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, BerryCrimson.copy(alpha = 0.25f)),
                            modifier = Modifier.testTag("map_error_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = BerryCrimson, modifier = Modifier.size(18.dp))
                                Text(err, style = MaterialTheme.typography.labelSmall, color = BerryCrimson)
                            }
                        }
                    }
                }
            }
        }

        // 4. Route Comparison Cards + Start External Turn-by-Turn Navigation + Directions
        if (routes.isNotEmpty()) {
            item {
                Text(
                    text = "Available Routes (${routes.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            items(routes, key = { it.id }) { route ->
                RouteOptionCard(
                    route = route,
                    isSelected = route.id == selectedRoute?.id,
                    onClick = { selectedRouteId = route.id }
                )
            }

            selectedRoute?.let { active ->
                item {
                    Button(
                        onClick = {
                            val avoidTolls = preference == RoutePreference.FEWEST_TOLLS || active.isFewestTolls
                            val url = NavigationMath.buildGoogleMapsDirectionsUrl(
                                origin = originPoint,
                                originQuery = originQuery,
                                destination = destinationPoint,
                                destinationQuery = destinationQuery,
                                avoidTolls = avoidTolls
                            )
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            runCatching { context.startActivity(intent) }.onFailure {
                                onFeedback("Could not open Google Maps on this device.")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("start_turn_by_turn_button")
                    ) {
                        Icon(Icons.Rounded.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (active.isFewestTolls) "Start Navigation (Avoid Tolls)" else "Start Turn-by-Turn Navigation",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (active.steps.isNotEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Directions • ${active.label}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${active.steps.size} steps",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                val shownSteps = if (showAllSteps) active.steps else active.steps.take(6)
                                shownSteps.forEachIndexed { idx, step ->
                                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(step.instruction, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                            Text(
                                                text = "${NavigationMath.formatDistance(step.distanceMeters)} • ${NavigationMath.formatDuration(step.durationSeconds)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (step.isToll || NavigationMath.isTollIndicator(step.roadName)) {
                                            Surface(color = HarvestAmberContainer, shape = RoundedCornerShape(999.dp)) {
                                                Text(
                                                    text = "Toll",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = HarvestAmber,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                if (active.steps.size > 6) {
                                    OutlinedButton(
                                        onClick = { showAllSteps = !showAllSteps },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Text(if (showAllSteps) "Show Less" else "Show All ${active.steps.size} Steps")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun RouteOptionCard(
    route: NavigationRoute,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MeadowEmeraldContainer.copy(alpha = 0.48f) else MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("route_option_${route.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(route.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (route.tollCount == 0) {
                        Surface(color = MeadowEmeraldContainer, shape = RoundedCornerShape(999.dp)) {
                            Text(
                                "Toll-Free",
                                style = MaterialTheme.typography.labelSmall,
                                color = MeadowEmerald,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    } else if (route.isFewestTolls) {
                        Surface(color = HarvestAmberContainer, shape = RoundedCornerShape(999.dp)) {
                            Text(
                                "Least Tolls",
                                style = MaterialTheme.typography.labelSmall,
                                color = HarvestAmber,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = NavigationMath.formatDuration(route.durationSeconds),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = NavigationMath.formatDistance(route.distanceMeters),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(
                        Icons.Rounded.Toll,
                        contentDescription = null,
                        tint = if (route.tollCount == 0) MeadowEmerald else HarvestAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (route.tollCount == 0) "0 tollgates" else "${route.tollCount} est. toll segment(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (route.tollCount == 0) MeadowEmerald else HarvestAmber
                    )
                }
            }

            if (route.tollSegments.isNotEmpty()) {
                Text(
                    text = "Via: ${route.tollSegments.take(2).joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@SuppressLint("MissingPermission")
private fun getLastKnownLocation(context: Context): Location? {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER
    )
    return providers.mapNotNull { provider ->
        runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
    }.maxByOrNull { it.time }
}
