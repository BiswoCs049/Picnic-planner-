package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.map.GeoPoint
import com.example.data.map.MapLayer
import com.example.data.map.MapMarker
import com.example.data.map.MapMarkerKind
import com.example.data.map.MapTileDiskCache
import com.example.data.map.NavigationMath
import com.example.data.map.NavigationRoute
import com.example.data.map.NavigationService
import com.example.ui.theme.BerryCrimson
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.HarvestAmber
import com.example.ui.theme.HarvestAmberContainer
import com.example.ui.theme.MeadowEmerald
import com.example.ui.theme.SkySlate
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun InteractiveRouteMapCard(
    center: GeoPoint,
    zoom: Int,
    layer: MapLayer,
    isOnline: Boolean,
    isOffRoute: Boolean,
    markers: List<MapMarker>,
    routes: List<NavigationRoute>,
    selectedRouteId: String?,
    diskCache: MapTileDiskCache,
    savedNames: Set<String>,
    onSelectLayer: (MapLayer) -> Unit,
    onViewportSize: (Float, Float) -> Unit,
    onPanBy: (Float, Float) -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomToPoint: (GeoPoint, Int) -> Unit,
    onRecenter: () -> Unit,
    onToggleSaveMarker: (MapMarker) -> Unit,
    onRouteToMarker: (MapMarker) -> Unit,
    onLongPressPoint: (GeoPoint) -> Unit = {}
) {
    val tileBitmaps = remember { mutableStateMapOf<String, Bitmap>() }
    val density = LocalDensity.current
    var showLayers by remember { mutableStateOf(false) }
    var selectedMarker by remember { mutableStateOf<MapMarker?>(null) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val primaryArgb = primaryColor.toArgb()

    val latestCenter by rememberUpdatedState(center)
    val latestZoom by rememberUpdatedState(zoom)
    val latestOnPan by rememberUpdatedState(onPanBy)
    val latestOnZoomIn by rememberUpdatedState(onZoomIn)
    val latestOnZoomOut by rememberUpdatedState(onZoomOut)
    val latestOnZoomToPoint by rememberUpdatedState(onZoomToPoint)
    val latestOnLongPressPoint by rememberUpdatedState(onLongPressPoint)

    val clusters = remember(markers, zoom) {
        NavigationMath.clusterMarkers(markers = markers, zoom = zoom, clusterRadiusPx = 58.0)
    }
    val latestClusters by rememberUpdatedState(clusters)

    val clusterTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(360.dp)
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
            val maxTileIndex = (1 shl zoom.coerceIn(1, layer.maxZoom)) - 1

            // Load visible tiles concurrently (throttled to 4 parallel requests in NavigationService)
            LaunchedEffect(layer, zoom, minTX, maxTX, minTY, maxTY, isOnline) {
                val needed = buildList {
                    for (tx in minTX..maxTX) {
                        val wrappedX = NavigationMath.clampTileX(tx, zoom)
                        for (ty in minTY..maxTY) {
                            if (ty < 0 || ty > maxTileIndex) continue
                            val key = "${layer.name}_$zoom/$wrappedX/$ty"
                            if (!tileBitmaps.containsKey(key)) {
                                add(Triple(key, wrappedX, ty))
                            }
                        }
                    }
                }
                if (needed.isNotEmpty()) {
                    coroutineScope {
                        needed.map { (key, wx, ty) ->
                            async {
                                val bmp = NavigationService.fetchOsmTile(
                                    zoom = zoom,
                                    x = wx,
                                    y = ty,
                                    layer = layer,
                                    diskCache = diskCache,
                                    offlineOnly = !isOnline
                                )
                                if (bmp != null) {
                                    tileBitmaps[key] = bmp
                                }
                            }
                        }.awaitAll()
                    }
                }
            }

            val baseBg = when (layer) {
                MapLayer.TOPO -> listOf(Color(0xFFEAE5D5), Color(0xFFDFD8C5))
                MapLayer.HUMANITARIAN -> listOf(Color(0xFFEFF3F6), Color(0xFFE2E9EF))
                MapLayer.STANDARD -> listOf(Color(0xFFE7F0E9), Color(0xFFDCE7DF))
            }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(baseBg))
                    .pointerInput(Unit) {
                        var accumScale = 1f
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            if (pan != Offset.Zero) {
                                latestOnPan(pan.x, pan.y)
                            }
                            if (gestureZoom != 1f) {
                                accumScale *= gestureZoom
                                if (accumScale >= 1.35f) {
                                    latestOnZoomIn()
                                    accumScale = 1f
                                } else if (accumScale <= 0.72f) {
                                    latestOnZoomOut()
                                    accumScale = 1f
                                }
                            }
                        }
                    }
                    .pointerInput(widthPx, heightPx) {
                        detectTapGestures(
                            onLongPress = { pressOffset ->
                                val curZ = latestZoom
                                val (cwx, cwy) = NavigationMath.latLonToWorldPixel(
                                    latestCenter.lat,
                                    latestCenter.lon,
                                    curZ,
                                    tileSize
                                )
                                val tlX = cwx - widthPx / 2.0
                                val tlY = cwy - heightPx / 2.0
                                val geo = NavigationMath.worldPixelToLatLon(
                                    tlX + pressOffset.x,
                                    tlY + pressOffset.y,
                                    curZ,
                                    tileSize
                                )
                                latestOnLongPressPoint(geo)
                            },
                            onTap = { tapOffset ->
                                val curZ = latestZoom
                                val (cwx, cwy) = NavigationMath.latLonToWorldPixel(
                                    latestCenter.lat,
                                    latestCenter.lon,
                                    curZ,
                                    tileSize
                                )
                                val tlX = cwx - widthPx / 2.0
                                val tlY = cwy - heightPx / 2.0

                                val hit = latestClusters.minByOrNull { cluster ->
                                    val (mx, my) = NavigationMath.latLonToWorldPixel(
                                        cluster.center.lat,
                                        cluster.center.lon,
                                        curZ,
                                        tileSize
                                    )
                                    hypot((mx - tlX).toFloat() - tapOffset.x, (my - tlY).toFloat() - tapOffset.y)
                                }
                                if (hit != null) {
                                    val (hx, hy) = NavigationMath.latLonToWorldPixel(
                                        hit.center.lat,
                                        hit.center.lon,
                                        curZ,
                                        tileSize
                                    )
                                    val dist = hypot((hx - tlX).toFloat() - tapOffset.x, (hy - tlY).toFloat() - tapOffset.y)
                                    if (dist <= 48f) {
                                        if (hit.isCluster) {
                                            selectedMarker = null
                                            latestOnZoomToPoint(hit.center, (curZ + 2).coerceAtMost(17))
                                        } else {
                                            selectedMarker = hit.markers.first()
                                        }
                                        return@detectTapGestures
                                    }
                                }
                                selectedMarker = null
                            }
                        )
                    }
            ) {
                // Offline-safe subtle grid underneath tiles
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

                // Draw fetched map tiles
                for (tx in minTX..maxTX) {
                    val wrappedX = NavigationMath.clampTileX(tx, zoom)
                    for (ty in minTY..maxTY) {
                        if (ty < 0 || ty > maxTileIndex) continue
                        val key = "${layer.name}_$zoom/$wrappedX/$ty"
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

                // Draw alternate routes first, active route on top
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
                        selected && isOffRoute -> Color(0xFFD97706)
                        selected && route.isFewestTolls -> Color(0xFF15803D)
                        selected -> primaryColor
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

                // Draw clustered & individual markers
                clusters.forEach { cluster ->
                    val p = toScreen(cluster.center)
                    if (p.x < -60f || p.x > size.width + 60f || p.y < -60f || p.y > size.height + 60f) return@forEach
                    if (cluster.isCluster) {
                        drawCircle(Color.White, radius = 26f, center = p)
                        drawCircle(Color(primaryArgb), radius = 22f, center = p)
                        drawContext.canvas.nativeCanvas.drawText(
                            cluster.markers.size.toString(),
                            p.x,
                            p.y + 10f,
                            clusterTextPaint
                        )
                    } else {
                        val marker = cluster.markers.first()
                        val pinColor = when (marker.kind) {
                            MapMarkerKind.ORIGIN -> Color(0xFF15803D)
                            MapMarkerKind.DESTINATION -> Color(0xFFB91C1C)
                            MapMarkerKind.USER_GPS -> Color(0xFF2563EB)
                            MapMarkerKind.SAVED -> Color(0xFFD97706)
                            MapMarkerKind.SEARCH_RESULT -> Color(0xFF6D28D9)
                            MapMarkerKind.PICNIC_PLAN -> Color(0xFF0F766E)
                        }
                        if (marker.kind == MapMarkerKind.USER_GPS) {
                            drawCircle(Color(0x332563EB), radius = 24f, center = p)
                        }
                        drawCircle(Color.White, radius = 14f, center = p)
                        drawCircle(pinColor, radius = 10f, center = p)
                    }
                }
            }

            // Top-left status badges (offline / off-route)
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!isOnline) {
                    Surface(
                        color = HarvestAmberContainer.copy(alpha = 0.96f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, HarvestAmber.copy(alpha = 0.35f)),
                        modifier = Modifier.testTag("map_offline_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = HarvestAmber, modifier = Modifier.size(14.dp))
                            Text(
                                text = "Offline • ${diskCache.cachedTileCount()} cached",
                                style = MaterialTheme.typography.labelSmall,
                                color = HarvestAmber,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                if (isOffRoute) {
                    Surface(
                        color = HarvestAmberContainer.copy(alpha = 0.96f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, HarvestAmber.copy(alpha = 0.45f)),
                        modifier = Modifier.testTag("map_off_route_badge")
                    ) {
                        Text(
                            text = "Off route — rerouting...",
                            style = MaterialTheme.typography.labelSmall,
                            color = HarvestAmber,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Right-side map controls (all 48dp touch targets)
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
                    IconButton(onClick = { showLayers = !showLayers }, modifier = Modifier.testTag("map_layers_button")) {
                        Icon(Icons.Rounded.Layers, contentDescription = "Map layers", tint = if (showLayers) primaryColor else MaterialTheme.colorScheme.onSurface)
                    }
                }
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), shadowElevation = 2.dp) {
                    IconButton(onClick = onRecenter, modifier = Modifier.testTag("map_recenter_button")) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = "Recenter Odisha view", tint = primaryColor)
                    }
                }
            }

            // Layer switcher strip
            if (showLayers) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp, bottom = 36.dp)
                        .testTag("map_layer_picker")
                ) {
                    LazyRow(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(MapLayer.entries) { entry ->
                            FilterChip(
                                selected = layer == entry,
                                onClick = {
                                    onSelectLayer(entry)
                                    showLayers = false
                                },
                                label = { Text(entry.label) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("map_layer_${entry.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Selected single marker callout card
            selectedMarker?.let { marker ->
                val isSaved = marker.title.trim().lowercase() in savedNames
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 34.dp)
                        .clickable { selectedMarker = null }
                        .testTag("map_marker_callout")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = marker.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (marker.subtitle.isNotBlank()) {
                                Text(
                                    text = marker.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = { onToggleSaveMarker(marker) },
                            modifier = Modifier.testTag("marker_save_button")
                        ) {
                            Icon(
                                if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = if (isSaved) "Remove saved place" else "Save place",
                                tint = if (isSaved) HarvestAmber else SkySlate
                            )
                        }
                        TextButton(
                            onClick = {
                                onRouteToMarker(marker)
                                selectedMarker = null
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("marker_route_button")
                        ) {
                            Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(16.dp), tint = primaryColor)
                            Text(" Route", color = primaryColor, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Bottom-left Odisha zoom & metric scale bar
            val (scaleLabel, scaleWidthPx) = NavigationMath.formatScaleBar(center.lat, zoom)
            val scaleWidthDp = with(density) { scaleWidthPx.toDp() }
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .testTag("map_scale_badge")
            ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Text(
                        text = "Odisha • ${zoom}x • $scaleLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                    Box(
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(width = scaleWidthDp, height = 3.dp)
                            .background(primaryColor, RoundedCornerShape(2.dp))
                    )
                }
            }

            // Attribution chip
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
            ) {
                Text(
                    text = layer.attribution,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}
