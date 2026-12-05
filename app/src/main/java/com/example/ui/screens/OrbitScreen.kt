package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.net.URL
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.WorldMapVectors
import com.example.domain.AlertEvent
import com.example.domain.GroundTrackPoint
import com.example.domain.ObserverLocation
import com.example.domain.OrbitPoint3D
import com.example.domain.SatelliteCategory
import com.example.domain.SatelliteTelemetry
import com.example.ui.OrbitLinkUiState
import com.example.ui.OrbitViewMode
import com.example.ui.components.FormatUtils
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun OrbitScreen(
    state: OrbitLinkUiState,
    onSelectSatellite: (Int) -> Unit,
    onOpenSatelliteInfo: (Int) -> Unit,
    onAlignDish: (Int) -> Unit,
    onSetViewMode: (OrbitViewMode) -> Unit,
    onSelectCategory: (SatelliteCategory?) -> Unit,
    onDismissAlertBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    var weather by remember { mutableStateOf(false) }
    var weatherText by remember { mutableStateOf("Loading weather…") }
    LaunchedEffect(weather, state.observer) {
        if (weather) {
            while (true) {
                weatherText = withContext(Dispatchers.IO) {
                    try {
                        val url = URL("https://api.open-meteo.com/v1/forecast?latitude=${state.observer.latitudeDeg}&longitude=${state.observer.longitudeDeg}&current=precipitation,rain,snowfall,cloud_cover")
                        val connection = url.openConnection().apply { connectTimeout = 10000; readTimeout = 10000 }
                        val current = JSONObject(connection.getInputStream().bufferedReader().use { it.readText() }).getJSONObject("current")
                        "Home weather: ${current.getDouble("precipitation")} mm precipitation · ${current.getInt("cloud_cover")}% cloud · ${current.getString("time")} UTC · Open-Meteo"
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { "Home weather unavailable" }
                }
                delay(600000)
            }
        }
    }
    var horizon by remember { mutableStateOf(false) }
    var follow by remember { mutableStateOf(false) }
    var night by remember { mutableStateOf(true) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var reset by remember { mutableStateOf(0) }
    val filteredTelemetry = remember(state.telemetryList, state.selectedCategoryFilter, horizon) {
        if (state.selectedCategoryFilter == null) {
            state.telemetryList
        } else {
            state.telemetryList.filter { it.satellite.category == state.selectedCategoryFilter }
        }.filter { !horizon || it.isAboveHorizon }
    }
    val selectedTel = state.selectedTelemetry

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Active Alert Notification Banner
        AnimatedVisibility(visible = state.activeBannerAlert != null) {
            state.activeBannerAlert?.let { alert ->
                ActiveAlertBanner(
                    alert = alert,
                    onDismiss = onDismissAlertBanner,
                    onInspect = {
                        alert.satelliteNoradId?.let(onOpenSatelliteInfo)
                    }
                )
            }
        }

        // View Mode + Category Filters
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(modifier = Modifier.padding(3.dp)) {
                    ModeTogglePill(
                        label = "2D",
                        icon = Icons.Filled.Map,
                        selected = state.orbitViewMode == OrbitViewMode.MAP_2D,
                        onClick = { onSetViewMode(OrbitViewMode.MAP_2D) },
                        testTag = "mode_2d_button"
                    )
                    ModeTogglePill(
                        label = "3D",
                        icon = Icons.Filled.Public,
                        selected = state.orbitViewMode == OrbitViewMode.GLOBE_3D,
                        onClick = { onSetViewMode(OrbitViewMode.GLOBE_3D) },
                        testTag = "mode_3d_button"
                    )
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = state.selectedCategoryFilter == null,
                    onClick = { onSelectCategory(null) },
                    label = { Text("All (${state.telemetryList.size})", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary
                    )
                )
                SatelliteCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = state.selectedCategoryFilter == cat,
                        onClick = {
                            onSelectCategory(if (state.selectedCategoryFilter == cat) null else cat)
                        },
                        label = { Text(cat.shortCode, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }
        }

        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(horizon, { horizon = !horizon }, { Text("Horizon") })
            FilterChip(follow, { follow = !follow }, { Text("Lock") })
            FilterChip(night, { night = !night }, { Text("Night") })
            FilterChip(weather, { weather = !weather }, { Text("Weather") })
            OutlinedButton(onClick = { follow = false; zoom = 1f; reset++ }) { Text("Home") }
            OutlinedButton(onClick = { zoom = (zoom / 1.25f).coerceIn(1f, 8f) }) { Text("−") }
            OutlinedButton(onClick = { zoom = (zoom * 1.25f).coerceIn(1f, 8f) }) { Text("+") }
        }
        // Main Real-Time Orbit Canvas
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (state.orbitViewMode == OrbitViewMode.MAP_2D) {
                    GroundTrack2DCanvas(
                        telemetryList = filteredTelemetry,
                        selectedNoradId = state.selectedNoradId,
                        groundTrack = state.groundTrack,
                        observer = state.observer,
                        solarSubPoint = state.solarSubPoint,
                        isDarkMode = state.isDarkMode,
                        zoom = zoom, onZoom = { zoom = it }, reset = reset, follow = follow, onManual = { follow = false }, night = night,
                        onSelectSatellite = onSelectSatellite
                    )
                } else {
                    Globe3DCanvas(
                        telemetryList = filteredTelemetry,
                        selectedNoradId = state.selectedNoradId,
                        orbitRing3D = state.orbitRing3D,
                        solarSubPoint = state.solarSubPoint,
                        observer = state.observer,
                        isDarkMode = state.isDarkMode,
                        zoom = zoom, onZoom = { zoom = it }, reset = reset, follow = follow, onManual = { follow = false }, night = night,
                        onSelectSatellite = onSelectSatellite
                    )
                }

                if (weather) Surface(modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f), shape = RoundedCornerShape(8.dp)) {
                    Text(weatherText + "\nWeather context only; not measured RF signal", modifier = Modifier.padding(8.dp), style = MaterialTheme.typography.labelSmall)
                }
                // Subtle Top-Left Legend Overlay
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = if (state.orbitViewMode == OrbitViewMode.MAP_2D) {
                            "GROUND TRACK • TAP SATELLITE"
                        } else {
                            "3D ORBIT • DRAG TO ROTATE"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                // Sync status pill Top-Right
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                ) {
                    Text(
                        text = state.syncStatusMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Selected Satellite Live Telemetry HUD Card
        if (selectedTel != null) {
            SelectedSatelliteHudCard(
                telemetry = selectedTel,
                onOpenInfo = { onOpenSatelliteInfo(selectedTel.satellite.noradId) },
                onAlignDish = { onAlignDish(selectedTel.satellite.noradId) }
            )
        }

        // Quick Satellite Selector Strip
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            items(filteredTelemetry, key = { it.satellite.noradId }) { tel ->
                val isSelected = tel.satellite.noradId == state.selectedNoradId
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .testTag("sat_chip_${tel.satellite.noradId}")
                        .clickable { onSelectSatellite(tel.satellite.noradId) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(
                                    color = if (tel.isAboveHorizon) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(4.dp)
                                )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tel.satellite.name,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveAlertBanner(
    alert: AlertEvent,
    onDismiss: () -> Unit,
    onInspect: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect)
            .testTag("active_alert_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.NotificationsActive,
                contentDescription = "Active satellite alert",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = alert.title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = alert.message,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Dismiss alert banner",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ModeTogglePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        modifier = Modifier
            .testTag(testTag)
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SelectedSatelliteHudCard(
    telemetry: SatelliteTelemetry,
    onOpenInfo: () -> Unit,
    onAlignDish: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = telemetry.satellite.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (telemetry.isAboveHorizon) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = if (telemetry.isAboveHorizon) "ABOVE HORIZON" else "HORIZON MASK",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (telemetry.isAboveHorizon) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "NORAD #${telemetry.satellite.noradId} • ${telemetry.satellite.category.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onOpenInfo,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("hud_info_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = "Satellite info",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Info", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Button(
                        onClick = onAlignDish,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("hud_align_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SettingsInputAntenna,
                            contentDescription = "Align dish",
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Dish", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                HudMetric("LAT", FormatUtils.formatLat(telemetry.latitudeDeg))
                HudMetric("LON", FormatUtils.formatLon(telemetry.longitudeDeg))
                HudMetric("ALT", "${"%.0f".format(telemetry.altitudeKm)} km")
                HudMetric("AZ / EL", "${"%.0f".format(telemetry.azimuthDeg)}° / ${"%.0f".format(telemetry.elevationDeg)}°")
                HudMetric("SPD", "${"%.1f".format(telemetry.velocityKmS)} km/s")
            }
        }
    }
}

@Composable
private fun HudMetric(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun GroundTrack2DCanvas(
    telemetryList: List<SatelliteTelemetry>,
    selectedNoradId: Int,
    groundTrack: List<GroundTrackPoint>,
    observer: ObserverLocation,
    solarSubPoint: Pair<Double, Double>,
    isDarkMode: Boolean,
    zoom: Float, onZoom: (Float) -> Unit, reset: Int, follow: Boolean, onManual: () -> Unit, night: Boolean,
    onSelectSatellite: (Int) -> Unit
) {
    val textMeasurer = rememberTextMeasurer()
    var pan by remember { mutableStateOf(Offset.Zero) }
    val latestTelemetry by rememberUpdatedState(telemetryList)
    val latestZoom by rememberUpdatedState(zoom)
    val select by rememberUpdatedState(onSelectSatellite)
    val zoomChange by rememberUpdatedState(onZoom)
    val manual by rememberUpdatedState(onManual)
    val target = if (follow) telemetryList.find { it.satellite.noradId == selectedNoradId } else null
    LaunchedEffect(reset, observer) { pan = Offset.Zero }
    val centerLon = target?.longitudeDeg ?: observer.longitudeDeg
    val centerLat = target?.latitudeDeg ?: observer.latitudeDeg
    val lon by rememberUpdatedState(centerLon)
    val lat by rememberUpdatedState(centerLat)
    val cyan = MaterialTheme.colorScheme.primary
    val bgColor = if (isDarkMode) Color(0xFF04070A) else Color(0xFFF3F7FA)
    val landFill = if (isDarkMode) Color(0xFF131A22) else Color(0xFFD9E2EA)
    val landStroke = if (isDarkMode) Color(0xFF33414F) else Color(0xFF8393A3)
    val gridColor = if (isDarkMode) Color(0xFF141D26) else Color(0xFFCFD9E3)
    val equatorColor = if (isDarkMode) Color(0xFF263544) else Color(0xFF9FB0C0)
    val nightShade = if (isDarkMode) Color(0x55000000) else Color(0x28101820)
    val pastTrackColor = if (isDarkMode) Color(0xFF7D8B99) else Color(0xFF6B7785)
    val labelColor = if (isDarkMode) Color(0xFFEAF6FA) else Color(0xFF0A1016)

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { _, delta, scale, _ ->
                    manual(); pan += delta; zoomChange((latestZoom * scale).coerceIn(1f, 8f))
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { tapOffset ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    var closestId: Int? = null
                    var bestDist = 72f
                    latestTelemetry.forEach { tel ->
                        val px = ((tel.longitudeDeg + 180.0) / 360.0 * w).toFloat()
                        val py = ((90.0 - tel.latitudeDeg) / 180.0 * h).toFloat()
                        val tx = (px - ((lon + 180.0) / 360.0 * w).toFloat()) * latestZoom + w / 2 + pan.x
                        val ty = (py - ((90.0 - lat) / 180.0 * h).toFloat()) * latestZoom + h / 2 + pan.y
                        val d = hypot(tapOffset.x - tx, tapOffset.y - ty)
                        if (d < bestDist) {
                            bestDist = d
                            closestId = tel.satellite.noradId
                        }
                    }
                    closestId?.let(select)
                }
            }
    ) {
        val w = size.width
        val h = size.height

        drawRect(color = bgColor)

        fun lonToX(lon: Double): Float = ((lon + 180.0) / 360.0 * w).toFloat()
        fun latToY(lat: Double): Float = ((90.0 - lat) / 180.0 * h).toFloat()

        clipRect {
        withTransform({ translate(w / 2 + pan.x - lonToX(centerLon) * zoom, h / 2 + pan.y - latToY(centerLat) * zoom); scale(zoom, zoom, Offset.Zero) }) {
        // Graticule grid
        for (lon in -150..150 step 30) {
            val x = lonToX(lon.toDouble())
            drawLine(
                color = if (lon == 0) equatorColor else gridColor,
                start = Offset(x, 0f),
                end = Offset(x, h),
                strokeWidth = if (lon == 0) 1.5f else 1f
            )
        }
        for (lat in -60..60 step 30) {
            val y = latToY(lat.toDouble())
            drawLine(
                color = if (lat == 0) equatorColor else gridColor,
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = if (lat == 0) 1.5f else 1f
            )
        }

        // Continents
        WorldMapVectors.continents.forEach { poly ->
            if (poly.size >= 3) {
                val path = Path()
                poly.forEachIndexed { idx, (lat, lon) ->
                    val x = lonToX(lon)
                    val y = latToY(lat)
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path = path, color = landFill)
                drawPath(path = path, color = landStroke, style = Stroke(width = 1.4f))
            }
        }

        // Solar Terminator Night Overlay (coarse 4-degree cells along terminator curve)
        val (sunLat, sunLon) = solarSubPoint
        val sunLatRad = Math.toRadians(sunLat)
        val sunLonRad = Math.toRadians(sunLon)
        val cols = 48
        val rows = 24
        val cellW = w / cols
        val cellH = h / rows
        for (r in 0 until rows) {
            val latDeg = 90.0 - (r + 0.5) * (180.0 / rows)
            val latRad = Math.toRadians(latDeg)
            for (c in 0 until cols) {
                val lonDeg = -180.0 + (c + 0.5) * (360.0 / cols)
                val lonRad = Math.toRadians(lonDeg)
                val cosZenith = sin(latRad) * sin(sunLatRad) +
                    cos(latRad) * cos(sunLatRad) * cos(lonRad - sunLonRad)
                if (night && cosZenith < 0.0) {
                    drawRect(
                        color = nightShade,
                        topLeft = Offset(c * cellW, r * cellH),
                        size = androidx.compose.ui.geometry.Size(cellW + 0.5f, cellH + 0.5f)
                    )
                }
            }
        }

        // Ground Track Arc (Past = dashed gray, Future = solid glowing cyan)
        if (groundTrack.size >= 2) {
            val pastPath = Path()
            val futurePath = Path()
            var pastMoved = false
            var futureMoved = false
            var prevPoint: GroundTrackPoint? = null

            for (pt in groundTrack) {
                val x = lonToX(pt.longitudeDeg)
                val y = latToY(pt.latitudeDeg)
                val datelineJump = prevPoint != null && abs(pt.longitudeDeg - prevPoint.longitudeDeg) > 180.0
                if (pt.isFuture) {
                    if (!futureMoved || datelineJump) {
                        futurePath.moveTo(x, y)
                        futureMoved = true
                    } else {
                        futurePath.lineTo(x, y)
                    }
                } else {
                    if (!pastMoved || datelineJump) {
                        pastPath.moveTo(x, y)
                        pastMoved = true
                    } else {
                        pastPath.lineTo(x, y)
                    }
                }
                prevPoint = pt
            }

            drawPath(
                path = pastPath,
                color = pastTrackColor,
                style = Stroke(width = 2.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
            )
            drawPath(
                path = futurePath,
                color = cyan.copy(alpha = 0.25f),
                style = Stroke(width = 6f)
            )
            drawPath(
                path = futurePath,
                color = cyan,
                style = Stroke(width = 2.4f)
            )
        }

        // Selected Satellite Geodesic Footprint Circle
        val selectedTel = telemetryList.find { it.satellite.noradId == selectedNoradId }
        if (selectedTel != null) {
            val angularRadiusRad = (selectedTel.footprintRadiusKm / 6378.137).coerceIn(0.02, 1.42)
            val satLatRad = Math.toRadians(selectedTel.latitudeDeg)
            val satLonRad = Math.toRadians(selectedTel.longitudeDeg)
            val footprintPath = Path()
            var prevLon = 0.0
            for (deg in 0..360 step 6) {
                val brng = Math.toRadians(deg.toDouble())
                val lat2 = asin(
                    (sin(satLatRad) * cos(angularRadiusRad) +
                        cos(satLatRad) * sin(angularRadiusRad) * cos(brng)).coerceIn(-1.0, 1.0)
                )
                val lon2 = satLonRad + atan2(
                    sin(brng) * sin(angularRadiusRad) * cos(satLatRad),
                    cos(angularRadiusRad) - sin(satLatRad) * sin(lat2)
                )
                var lon2Deg = Math.toDegrees(lon2)
                while (lon2Deg > 180.0) lon2Deg -= 360.0
                while (lon2Deg < -180.0) lon2Deg += 360.0
                val lat2Deg = Math.toDegrees(lat2)
                val fx = lonToX(lon2Deg)
                val fy = latToY(lat2Deg)
                if (deg == 0 || abs(lon2Deg - prevLon) > 180.0) {
                    footprintPath.moveTo(fx, fy)
                } else {
                    footprintPath.lineTo(fx, fy)
                }
                prevLon = lon2Deg
            }
            drawPath(
                path = footprintPath,
                color = cyan.copy(alpha = 0.10f)
            )
            drawPath(
                path = footprintPath,
                color = cyan.copy(alpha = 0.75f),
                style = Stroke(width = 1.6f)
            )
        }

        // Observer Ground Station Crosshair
        val obsX = lonToX(observer.longitudeDeg)
        val obsY = latToY(observer.latitudeDeg)
        drawCircle(color = labelColor.copy(alpha = 0.85f), radius = 5f, center = Offset(obsX, obsY))
        drawCircle(color = cyan, radius = 11f, center = Offset(obsX, obsY), style = Stroke(width = 1.5f))

        // Satellites
        telemetryList.forEach { tel ->
            val sx = lonToX(tel.longitudeDeg)
            val sy = latToY(tel.latitudeDeg)
            val isSelected = tel.satellite.noradId == selectedNoradId
            if (isSelected) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(cyan.copy(alpha = 0.45f), Color.Transparent),
                        center = Offset(sx, sy),
                        radius = 28f
                    ),
                    radius = 28f,
                    center = Offset(sx, sy)
                )
                drawCircle(color = cyan, radius = 7.5f, center = Offset(sx, sy))
                drawCircle(color = labelColor, radius = 3.5f, center = Offset(sx, sy))
                drawLabelTag(textMeasurer, tel.satellite.name, sx + 10f, sy - 10f, cyan, labelColor, w)
            } else {
                val dotColor = if (tel.isAboveHorizon) cyan.copy(alpha = 0.8f) else pastTrackColor
                drawCircle(color = dotColor, radius = 4.2f, center = Offset(sx, sy))
            }
        }
        }
        }
    }
}

@Composable
private fun Globe3DCanvas(
    telemetryList: List<SatelliteTelemetry>,
    selectedNoradId: Int,
    orbitRing3D: List<OrbitPoint3D>,
    solarSubPoint: Pair<Double, Double>,
    observer: ObserverLocation,
    isDarkMode: Boolean,
    zoom: Float, onZoom: (Float) -> Unit, reset: Int, follow: Boolean, onManual: () -> Unit, night: Boolean,
    onSelectSatellite: (Int) -> Unit
) {
    val textMeasurer = rememberTextMeasurer()
    var yawDeg by remember { mutableFloatStateOf(observer.longitudeDeg.toFloat()) }
    var pitchDeg by remember { mutableFloatStateOf(observer.latitudeDeg.toFloat()) }
    val latestZoom by rememberUpdatedState(zoom)
    val zoomChange by rememberUpdatedState(onZoom)
    val manual by rememberUpdatedState(onManual)
    val select by rememberUpdatedState(onSelectSatellite)
    val target = telemetryList.find { it.satellite.noradId == selectedNoradId }
    LaunchedEffect(reset, observer) { yawDeg = observer.longitudeDeg.toFloat(); pitchDeg = observer.latitudeDeg.toFloat() }
    LaunchedEffect(follow, target?.latitudeDeg, target?.longitudeDeg) { if (follow && target != null) { yawDeg = target.longitudeDeg.toFloat(); pitchDeg = target.latitudeDeg.toFloat() } }

    val cyan = MaterialTheme.colorScheme.primary
    val bgColor = if (isDarkMode) Color(0xFF020407) else Color(0xFFF2F6FA)
    val sphereBase = if (isDarkMode) Color(0xFF0A1016) else Color(0xFFE3ECF2)
    val gridColor = if (isDarkMode) Color(0xFF1B2733) else Color(0xFFBCCAD6)
    val frontLand = if (isDarkMode) Color(0xFF394B5C) else Color(0xFF607487)
    val backLand = if (isDarkMode) Color(0xFF161E26) else Color(0xFFCDD8E2)
    val labelColor = if (isDarkMode) Color(0xFFFFFFFF) else Color(0xFF0A1016)

    // Store screen positions for tap selection
    val projectedSats = remember { mutableListOf<Pair<Int, Offset>>() }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTransformGestures { _, dragAmount, scale, _ ->
                    manual()
                    yawDeg = (yawDeg + dragAmount.x * 180f / size.width.coerceAtLeast(1)) % 360f
                    pitchDeg = (pitchDeg + dragAmount.y * 180f / size.height.coerceAtLeast(1)).coerceIn(-89f, 89f)
                    zoomChange((latestZoom * scale).coerceIn(1f, 8f))
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { tap ->
                    var bestId: Int? = null
                    var bestDist = 72f
                    projectedSats.forEach { (id, pt) ->
                        val d = hypot(tap.x - pt.x, tap.y - pt.y)
                        if (d < bestDist) {
                            bestDist = d
                            bestId = id
                        }
                    }
                    bestId?.let(select)
                }
            }
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = (minOf(size.width, size.height) * 0.31f).coerceAtLeast(80f) * zoom

        drawRect(color = bgColor)

        val yaw = Math.toRadians(yawDeg.toDouble())
        val pitch = Math.toRadians(pitchDeg.toDouble())
        val cosYaw = cos(yaw)
        val sinYaw = sin(yaw)
        val cosPitch = cos(pitch)
        val sinPitch = sin(pitch)

        // Helper: ECEF unit/radii coords (x,y,z) -> screen (sx, sy, depthZ)
        fun project3D(ex: Double, ey: Double, ez: Double): Triple<Float, Float, Double> {
            // Rotate around Z (yaw) then X (pitch)
            val x1 = ex * cosYaw - ey * sinYaw
            val y1 = ex * sinYaw + ey * cosYaw
            val z1 = ez

            // Map ECEF: x1 -> right, y1 -> depth, z1 -> up
            val screenX = x1
            val screenY = -z1 * cosPitch - y1 * sinPitch
            val depth = -y1 * cosPitch + z1 * sinPitch
            return Triple(
                cx + (screenX * radius).toFloat(),
                cy + (screenY * radius).toFloat(),
                depth
            )
        }

        fun latLonToUnit(latDeg: Double, lonDeg: Double): Triple<Double, Double, Double> {
            val latR = Math.toRadians(latDeg)
            val lonR = Math.toRadians(lonDeg)
            return Triple(
                cos(latR) * sin(lonR),
                -cos(latR) * cos(lonR),
                sin(latR)
            )
        }

        // Earth atmosphere glow + sphere
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(cyan.copy(alpha = 0.18f), Color.Transparent),
                center = Offset(cx, cy),
                radius = radius * 1.18f
            ),
            radius = radius * 1.18f,
            center = Offset(cx, cy)
        )
        drawCircle(color = sphereBase, radius = radius, center = Offset(cx, cy))
        drawCircle(
            color = cyan.copy(alpha = 0.45f),
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = 2f)
        )

        if (night) {
            val (sunLat, sunLon) = solarSubPoint
            val (sx, sy, sz) = latLonToUnit(sunLat, sunLon)
            for (lat in -87..87 step 6) for (lon in -177..177 step 6) {
                val (ux, uy, uz) = latLonToUnit(lat.toDouble(), lon.toDouble())
                val p = project3D(ux, uy, uz)
                if (p.third > 0.05 && ux * sx + uy * sy + uz * sz < 0) {
                    drawCircle(Color.Black.copy(alpha = 0.22f), radius * 0.045f, Offset(p.first, p.second))
                }
            }
        }
        // Latitude / Longitude wireframe
        for (lat in -60..60 step 30) {
            var prev: Triple<Float, Float, Double>? = null
            for (lon in -180..180 step 10) {
                val (ux, uy, uz) = latLonToUnit(lat.toDouble(), lon.toDouble())
                val cur = project3D(ux, uy, uz)
                if (prev != null && cur.third > -0.1 && prev.third > -0.1) {
                    drawLine(
                        color = gridColor,
                        start = Offset(prev.first, prev.second),
                        end = Offset(cur.first, cur.second),
                        strokeWidth = if (lat == 0) 1.6f else 1f
                    )
                }
                prev = cur
            }
        }
        for (lon in -150..180 step 30) {
            var prev: Triple<Float, Float, Double>? = null
            for (lat in -85..85 step 10) {
                val (ux, uy, uz) = latLonToUnit(lat.toDouble(), lon.toDouble())
                val cur = project3D(ux, uy, uz)
                if (prev != null && cur.third > -0.1 && prev.third > -0.1) {
                    drawLine(
                        color = gridColor,
                        start = Offset(prev.first, prev.second),
                        end = Offset(cur.first, cur.second),
                        strokeWidth = 1f
                    )
                }
                prev = cur
            }
        }

        // Continent outlines (back & front hemisphere)
        WorldMapVectors.continents.forEach { poly ->
            for (i in 0 until poly.size - 1) {
                val (lat1, lon1) = poly[i]
                val (lat2, lon2) = poly[i + 1]
                val (ux1, uy1, uz1) = latLonToUnit(lat1, lon1)
                val (ux2, uy2, uz2) = latLonToUnit(lat2, lon2)
                val p1 = project3D(ux1, uy1, uz1)
                val p2 = project3D(ux2, uy2, uz2)
                val isFront = p1.third >= 0.0 || p2.third >= 0.0
                drawLine(
                    color = if (isFront) frontLand else backLand,
                    start = Offset(p1.first, p1.second),
                    end = Offset(p2.first, p2.second),
                    strokeWidth = if (isFront) 1.8f else 0.9f
                )
            }
        }

        // 3D Orbit Ring around Earth
        if (orbitRing3D.size >= 2) {
            for (i in 0 until orbitRing3D.size - 1) {
                val a = orbitRing3D[i]
                val b = orbitRing3D[i + 1]
                // Convert ECEF km-normalized (x=cos lat cos lon, y=cos lat sin lon, z=sin lat) to our globe frame
                val p1 = project3D(a.y, -a.x, a.z)
                val p2 = project3D(b.y, -b.x, b.z)
                val occluded = (p1.third < 0.0 && hypot(p1.first - cx, p1.second - cy) < radius) &&
                    (p2.third < 0.0 && hypot(p2.first - cx, p2.second - cy) < radius)
                drawLine(
                    color = if (occluded) cyan.copy(alpha = 0.2f) else cyan.copy(alpha = 0.85f),
                    start = Offset(p1.first, p1.second),
                    end = Offset(p2.first, p2.second),
                    strokeWidth = if (occluded) 1.2f else 2.4f
                )
            }
        }

        // Observer Ground Station
        val (ox, oy, oz) = latLonToUnit(observer.latitudeDeg, observer.longitudeDeg)
        val obsProj = project3D(ox, oy, oz)
        if (obsProj.third >= -0.05) {
            drawCircle(color = labelColor, radius = 5f, center = Offset(obsProj.first, obsProj.second))
            drawCircle(color = cyan, radius = 10f, center = Offset(obsProj.first, obsProj.second), style = Stroke(width = 1.5f))
        }

        // Satellites in 3D space
        projectedSats.clear()
        telemetryList.forEach { tel ->
            val rScale = 1.0 + (tel.altitudeKm / 6378.137).coerceAtMost(1.85)
            val (ux, uy, uz) = latLonToUnit(tel.latitudeDeg, tel.longitudeDeg)
            val satProj = project3D(ux * rScale, uy * rScale, uz * rScale)
            val surfProj = project3D(ux, uy, uz)
            val occluded = satProj.third < 0.0 && hypot(satProj.first - cx, satProj.second - cy) < radius

            if (!occluded) projectedSats.add(tel.satellite.noradId to Offset(satProj.first, satProj.second))
            val isSelected = tel.satellite.noradId == selectedNoradId
            if (isSelected) {
                drawLine(
                    color = cyan.copy(alpha = 0.5f),
                    start = Offset(surfProj.first, surfProj.second),
                    end = Offset(satProj.first, satProj.second),
                    strokeWidth = 1.4f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                )
                drawCircle(color = cyan, radius = 8f, center = Offset(satProj.first, satProj.second))
                drawCircle(color = labelColor, radius = 3.5f, center = Offset(satProj.first, satProj.second))
                drawLabelTag(textMeasurer, tel.satellite.name, satProj.first + 10f, satProj.second - 10f, cyan, labelColor, size.width)
            } else if (!occluded) {
                drawCircle(
                    color = if (tel.isAboveHorizon) cyan.copy(alpha = 0.85f) else gridColor,
                    radius = 4.2f,
                    center = Offset(satProj.first, satProj.second)
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLabelTag(
    textMeasurer: TextMeasurer,
    text: String,
    x: Float,
    y: Float,
    accent: Color,
    textColor: Color,
    canvasWidth: Float
) {
    val result = textMeasurer.measure(
        text = text,
        style = TextStyle(
            color = textColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    )
    val clampedX = x.coerceIn(4f, (canvasWidth - result.size.width - 12f).coerceAtLeast(4f))
    val clampedY = y.coerceIn(4f, (size.height - result.size.height - 8f).coerceAtLeast(4f))
    drawRoundRect(
        color = Color(0xAA05090D),
        topLeft = Offset(clampedX - 4f, clampedY - 2f),
        size = androidx.compose.ui.geometry.Size(result.size.width + 8f, result.size.height + 4f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
    )
    drawRoundRect(
        color = accent.copy(alpha = 0.7f),
        topLeft = Offset(clampedX - 4f, clampedY - 2f),
        size = androidx.compose.ui.geometry.Size(result.size.width + 8f, result.size.height + 4f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f),
        style = Stroke(width = 1f)
    )
    drawText(
        textLayoutResult = result,
        topLeft = Offset(clampedX, clampedY)
    )
}
