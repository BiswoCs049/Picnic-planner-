package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Remove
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.map.GeoPoint
import com.example.data.map.NavigationMath
import com.example.data.map.NavigationRoute
import com.example.data.map.NavigationService
import com.example.data.map.RoutePreference
import com.example.data.model.PicnicPlan
import com.example.ui.theme.BerryCrimson
import com.example.ui.theme.BerryCrimsonContainer
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.HarvestAmber
import com.example.ui.theme.HarvestAmberContainer
import com.example.ui.theme.MeadowEmerald
import com.example.ui.theme.MeadowEmeraldContainer
import com.example.ui.viewmodel.WorkspaceDataState
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.roundToInt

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

    var originQuery by remember {
        mutableStateOf(initialPlan?.startingLocation?.ifBlank { "" } ?: "")
    }
    var destinationQuery by remember {
        mutableStateOf(initialPlan?.destination?.ifBlank { "" } ?: "")
    }
    var originPoint by remember { mutableStateOf<GeoPoint?>(null) }
    var destinationPoint by remember { mutableStateOf<GeoPoint?>(null) }

    var preference by remember { mutableStateOf(RoutePreference.BALANCED) }
    var routes by remember { mutableStateOf<List<NavigationRoute>>(emptyList()) }
    var selectedRouteId by remember { mutableStateOf<String?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showAllSteps by remember { mutableStateOf(false) }

    // Map viewport state
    var mapCenter by remember { mutableStateOf(GeoPoint(20.5937, 78.9629)) }
    var mapZoom by remember { mutableIntStateOf(5) }
    var lastViewportSize by remember { mutableStateOf(800f to 640f) }

    fun fitToActiveGeometry(activeRoutes: List<NavigationRoute>, o: GeoPoint?, d: GeoPoint?) {
        val allPts = buildList {
            activeRoutes.forEach { addAll(it.geometry) }
            if (isEmpty()) {
                o?.let { add(it) }
                d?.let { add(it) }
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
        destText: String = destinationQuery
    ) {
        if (startOverride == null && startText.trim().length < 2) {
            errorMessage = "Enter a starting location or tap Use My GPS."
            return
        }
        if (destOverride == null && destText.trim().length < 2) {
            errorMessage = "Enter a destination or pick a picnic plan above."
            return
        }
        scope.launch {
            isSearching = true
            errorMessage = null
            try {
                val resolvedStart = startOverride ?: NavigationService.geocodePlace(startText).getOrElse {
                    errorMessage = it.message ?: "Could not find starting location."
                    return@launch
                }.first().also {
                    originQuery = it.displayName.substringBefore(",").ifBlank { startText }
                }.point

                val resolvedDest = destOverride ?: NavigationService.geocodePlace(destText).getOrElse {
                    errorMessage = it.message ?: "Could not find destination."
                    return@launch
                }.first().also {
                    destinationQuery = it.displayName.substringBefore(",").ifBlank { destText }
                }.point

                originPoint = resolvedStart
                destinationPoint = resolvedDest

                val fetched = NavigationService.fetchRoutes(
                    origin = resolvedStart,
                    destination = resolvedDest,
                    includeAvoidTollsAttempt = true
                ).getOrElse {
                    errorMessage = it.message ?: "Unable to fetch driving routes."
                    return@launch
                }

                routes = fetched
                val best = NavigationMath.selectBestRoute(fetched, preference) ?: fetched.first()
                selectedRouteId = best.id
                showAllSteps = false
                fitToActiveGeometry(fetched, resolvedStart, resolvedDest)
            } finally {
                isSearching = false
            }
        }
    }

    fun useDeviceLocation() {
        val last = getLastKnownLocation(context)
        if (last != null) {
            val pt = GeoPoint(last.latitude, last.longitude)
            originPoint = pt
            originQuery = "My GPS Location"
            scope.launch {
                NavigationService.reverseGeocode(pt).onSuccess { label ->
                    originQuery = label.substringBefore(",").ifBlank { "My GPS Location" }
                }
            }
            if (destinationQuery.isNotBlank()) {
                runRouteSearch(startOverride = pt, destOverride = null, startText = originQuery, destText = destinationQuery)
            } else {
                mapCenter = pt
                mapZoom = 13
            }
            onFeedback("GPS location captured.")
        } else {
            errorMessage = "No recent GPS fix found. Turn on location services or type your starting point."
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
            errorMessage = "Location permission denied. You can still type any starting address."
        }
    }

    fun requestGpsOrUse() {
        val fineGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fineGranted || coarseGranted) {
            useDeviceLocation()
        } else {
            locationPermLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    LaunchedEffect(initialPlan?.id) {
        if (initialPlan != null) {
            originQuery = initialPlan.startingLocation
            destinationQuery = initialPlan.destination
            originPoint = null
            destinationPoint = null
            if (initialPlan.startingLocation.isNotBlank() && initialPlan.destination.isNotBlank()) {
                runRouteSearch(
                    startOverride = null,
                    destOverride = null,
                    startText = initialPlan.startingLocation,
                    destText = initialPlan.destination
                )
            }
            onConsumeInitialPlan()
        }
    }

    val selectedRoute = remember(routes, selectedRouteId, preference) {
        routes.firstOrNull { it.id == selectedRouteId }
            ?: NavigationMath.selectBestRoute(routes, preference)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("navigation_map_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Header & Route Controls Card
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
                                text = "Shortest & Fewer-Toll Route",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Compare live driving paths and minimize tollgates",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = MeadowEmeraldContainer,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Route, contentDescription = null, tint = MeadowEmerald, modifier = Modifier.size(14.dp))
                                Text("OSM + OSRM", style = MaterialTheme.typography.labelSmall, color = MeadowEmerald, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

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
                            Icon(Icons.Rounded.MyLocation, contentDescription = "Use my GPS location", tint = ForestPrimary)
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
                    }

                    Button(
                        onClick = { runRouteSearch() },
                        enabled = !isSearching,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("find_routes_button")
                    ) {
                        if (isSearching) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Finding Best Routes...")
                        } else {
                            Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Find Shortest & Low-Toll Routes", fontWeight = FontWeight.SemiBold)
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

        // 2. Interactive OSM Tile + Route Overlay Map
        item {
            InteractiveRouteMapCard(
                center = mapCenter,
                zoom = mapZoom,
                origin = originPoint,
                destination = destinationPoint,
                routes = routes,
                selectedRouteId = selectedRoute?.id,
                onViewportSize = { w, h -> lastViewportSize = w to h },
                onPanBy = { dx, dy ->
                    val (cx, cy) = NavigationMath.latLonToWorldPixel(mapCenter.lat, mapCenter.lon, mapZoom)
                    mapCenter = NavigationMath.worldPixelToLatLon(cx - dx, cy - dy, mapZoom)
                },
                onZoomIn = { mapZoom = (mapZoom + 1).coerceAtMost(17) },
                onZoomOut = { mapZoom = (mapZoom - 1).coerceAtLeast(3) },
                onRecenter = { fitToActiveGeometry(routes, originPoint, destinationPoint) }
            )
        }

        // 3. Route Comparison Cards + Start External Turn-by-Turn Navigation
        if (routes.isNotEmpty()) {
            item {
                Text(
                    text = "Available Routes (${routes.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            items(routes, key = { it.id }) { route ->
                val isSelected = route.id == selectedRoute?.id
                RouteOptionCard(
                    route = route,
                    isSelected = isSelected,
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
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ForestPrimary,
                            contentColor = Color.White
                        ),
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

                // 4. Turn-by-turn Steps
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
                                            Text(
                                                text = step.instruction,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium
                                            )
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
    val borderColor = if (isSelected) ForestPrimary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MeadowEmeraldContainer.copy(alpha = 0.48f) else MaterialTheme.colorScheme.surface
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
                    color = ForestPrimary,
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

@Composable
private fun InteractiveRouteMapCard(
    center: GeoPoint,
    zoom: Int,
    origin: GeoPoint?,
    destination: GeoPoint?,
    routes: List<NavigationRoute>,
    selectedRouteId: String?,
    onViewportSize: (Float, Float) -> Unit,
    onPanBy: (Float, Float) -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onRecenter: () -> Unit
) {
    val tileBitmaps = remember { mutableStateMapOf<String, Bitmap>() }
    val density = LocalDensity.current

    Card(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(320.dp)
            .testTag("interactive_route_map_card")
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }
            LaunchedEffect(widthPx, heightPx) {
                onViewportSize(widthPx, heightPx)
            }

            val tileSize = 256.0
            val (centerWX, centerWY) = NavigationMath.latLonToWorldPixel(center.lat, center.lon, zoom, tileSize)
            val topLeftWX = centerWX - widthPx / 2.0
            val topLeftWY = centerWY - heightPx / 2.0
            val minTX = NavigationMath.floorTile(topLeftWX, tileSize)
            val maxTX = ceil((topLeftWX + widthPx) / tileSize).toInt()
            val minTY = NavigationMath.floorTile(topLeftWY, tileSize)
            val maxTY = ceil((topLeftWY + heightPx) / tileSize).toInt()
            val maxTileIndex = (1 shl zoom.coerceIn(1, 18)) - 1

            LaunchedEffect(zoom, minTX, maxTX, minTY, maxTY) {
                for (tx in minTX..maxTX) {
                    val wrappedX = NavigationMath.clampTileX(tx, zoom)
                    for (ty in minTY..maxTY) {
                        if (ty < 0 || ty > maxTileIndex) continue
                        val key = "$zoom/$wrappedX/$ty"
                        if (!tileBitmaps.containsKey(key)) {
                            val bmp = NavigationService.fetchOsmTile(zoom, wrappedX, ty)
                            if (bmp != null) {
                                tileBitmaps[key] = bmp
                            }
                        }
                    }
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFFE7F0E9), Color(0xFFDCE7DF))
                        )
                    )
                    .pointerInput(zoom) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            if (pan != Offset.Zero) {
                                onPanBy(pan.x, pan.y)
                            }
                            if (gestureZoom > 1.25f) onZoomIn()
                            else if (gestureZoom < 0.78f) onZoomOut()
                        }
                    }
            ) {
                // Draw subtle offline-safe grid underneath tiles
                val gridStep = 64f
                var gx = 0f
                while (gx < size.width) {
                    drawLine(Color(0x182D6A4F), Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
                    gx += gridStep
                }
                var gy = 0f
                while (gy < size.height) {
                    drawLine(Color(0x182D6A4F), Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
                    gy += gridStep
                }

                // Draw fetched OpenStreetMap raster tiles
                for (tx in minTX..maxTX) {
                    val wrappedX = NavigationMath.clampTileX(tx, zoom)
                    for (ty in minTY..maxTY) {
                        if (ty < 0 || ty > maxTileIndex) continue
                        val key = "$zoom/$wrappedX/$ty"
                        val bmp = tileBitmaps[key] ?: continue
                        val drawX = (tx * tileSize - topLeftWX).roundToInt()
                        val drawY = (ty * tileSize - topLeftWY).roundToInt()
                        drawImage(
                            image = bmp.asImageBitmap(),
                            dstOffset = IntOffset(drawX, drawY),
                            dstSize = IntSize(tileSize.toInt() + 1, tileSize.toInt() + 1)
                        )
                    }
                }

                fun toScreen(pt: GeoPoint): Offset {
                    val (wx, wy) = NavigationMath.latLonToWorldPixel(pt.lat, pt.lon, zoom, tileSize)
                    return Offset((wx - topLeftWX).toFloat(), (wy - topLeftWY).toFloat())
                }

                // Draw alternate routes first, selected route on top
                val ordered = routes.sortedBy { if (it.id == selectedRouteId) 1 else 0 }
                ordered.forEach { route ->
                    if (route.geometry.size < 2) return@forEach
                    val path = Path().apply {
                        val first = toScreen(route.geometry.first())
                        moveTo(first.x, first.y)
                        for (i in 1 until route.geometry.size) {
                            val p = toScreen(route.geometry[i])
                            lineTo(p.x, p.y)
                        }
                    }
                    val selected = route.id == selectedRouteId
                    val color = when {
                        selected && route.isFewestTolls -> Color(0xFF15803D)
                        selected -> Color(0xFF2D6A4F)
                        route.isFewestTolls -> Color(0xFFD97706).copy(alpha = 0.65f)
                        else -> Color(0xFF64748B).copy(alpha = 0.55f)
                    }
                    if (selected) {
                        drawPath(
                            path = path,
                            color = Color.White.copy(alpha = 0.88f),
                            style = Stroke(width = 14f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                    drawPath(
                        path = path,
                        color = color,
                        style = Stroke(
                            width = if (selected) 8.5f else 5.5f,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                // Origin pin (emerald)
                origin?.let { o ->
                    val p = toScreen(o)
                    drawCircle(Color.White, radius = 14f, center = p)
                    drawCircle(Color(0xFF15803D), radius = 10f, center = p)
                }
                // Destination pin (crimson)
                destination?.let { d ->
                    val p = toScreen(d)
                    drawCircle(Color.White, radius = 15f, center = p)
                    drawCircle(Color(0xFFB91C1C), radius = 10.5f, center = p)
                }
            }

            // Zoom & recenter controls (48dp touch targets)
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), shadowElevation = 2.dp) {
                    IconButton(onClick = onZoomIn, modifier = Modifier.testTag("map_zoom_in_button")) {
                        Icon(Icons.Rounded.Add, contentDescription = "Zoom in")
                    }
                }
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), shadowElevation = 2.dp) {
                    IconButton(onClick = onZoomOut, modifier = Modifier.testTag("map_zoom_out_button")) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Zoom out")
                    }
                }
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), shadowElevation = 2.dp) {
                    IconButton(onClick = onRecenter, modifier = Modifier.testTag("map_recenter_button")) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = "Recenter route", tint = ForestPrimary)
                    }
                }
            }

            // Attribution chip
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
            ) {
                Text(
                    text = "© OpenStreetMap • OSRM",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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
