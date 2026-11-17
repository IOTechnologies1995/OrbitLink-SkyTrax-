package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.SatellitePass
import com.example.domain.SatelliteTelemetry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SatelliteInfoModalSheet(
    telemetry: SatelliteTelemetry,
    passes: List<SatellitePass>,
    currentTimeMillis: Long,
    isPinned: Boolean,
    onDismiss: () -> Unit,
    onTogglePin: (Int) -> Unit,
    onAlignDish: (Int) -> Unit,
    onCreateAlert: (SatelliteTelemetry) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        SatelliteDetailContent(
            telemetry = telemetry,
            passes = passes,
            currentTimeMillis = currentTimeMillis,
            isPinned = isPinned,
            showCloseButton = true,
            onClose = onDismiss,
            onTogglePin = onTogglePin,
            onAlignDish = onAlignDish,
            onCreateAlert = onCreateAlert,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

@Composable
fun SatelliteDetailContent(
    telemetry: SatelliteTelemetry,
    passes: List<SatellitePass>,
    currentTimeMillis: Long,
    isPinned: Boolean,
    showCloseButton: Boolean,
    onClose: () -> Unit,
    onTogglePin: (Int) -> Unit,
    onAlignDish: (Int) -> Unit,
    onCreateAlert: (SatelliteTelemetry) -> Unit,
    modifier: Modifier = Modifier
) {
    val sat = telemetry.satellite
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = sat.category.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = if (telemetry.isSunlit) Icons.Filled.WbSunny else Icons.Outlined.NightsStay,
                                contentDescription = if (telemetry.isSunlit) "Sunlit" else "In Earth Shadow",
                                tint = if (telemetry.isSunlit) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (telemetry.isSunlit) "SUNLIT" else "ECLIPSED",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = sat.name,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "NORAD #${sat.noradId} • COSPAR ${sat.cosparId} • ${sat.operator} (${sat.country})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row {
                IconButton(
                    onClick = { onTogglePin(sat.noradId) },
                    modifier = Modifier.testTag("detail_pin_button")
                ) {
                    Icon(
                        imageVector = if (isPinned) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = if (isPinned) "Unpin satellite" else "Pin satellite",
                        tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (showCloseButton) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("detail_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close satellite info",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Text(
            text = sat.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )

        // Primary Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onAlignDish(sat.noradId) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("info_align_dish_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.SettingsInputAntenna,
                    contentDescription = "Align dish",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Align Dish")
            }
            OutlinedButton(
                onClick = { onCreateAlert(telemetry) },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .weight(1f)
                    .testTag("info_create_alert_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = "Create position alert",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Alert Rule", color = MaterialTheme.colorScheme.primary)
            }
        }

        // Live Telemetry Grid
        Text(
            text = "REAL-TIME TELEMETRY & LOOK ANGLES",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )

        TelemetryMetricGrid(
            items = listOf(
                "Latitude" to FormatUtils.formatLat(telemetry.latitudeDeg),
                "Longitude" to FormatUtils.formatLon(telemetry.longitudeDeg),
                "Altitude" to "${"%.1f".format(telemetry.altitudeKm)} km",
                "Velocity" to "${"%.2f".format(telemetry.velocityKmS)} km/s",
                "Azimuth" to FormatUtils.formatAzimuthCardinal(telemetry.azimuthDeg),
                "Elevation" to "${"%.1f".format(telemetry.elevationDeg)}°",
                "Slant Range" to "${"%.0f".format(telemetry.slantRangeKm)} km",
                "LNB Skew" to "${"%.1f".format(telemetry.dishSkewDeg)}°",
                "Doppler Shift" to "${"%+.2f".format(telemetry.dopplerShiftKhz)} kHz",
                "Footprint" to "${"%.0f".format(telemetry.footprintRadiusKm)} km"
            )
        )

        // Radio & Orbital Parameters
        Text(
            text = "ORBITAL ELEMENTS & RF LINK",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )

        TelemetryMetricGrid(
            items = listOf(
                "Downlink" to "${"%.3f".format(sat.downlinkFreqMhz)} MHz",
                "RF Band" to sat.orbitalBand,
                "Inclination" to "${"%.3f".format(sat.inclinationDeg)}°",
                "Eccentricity" to "${"%.6f".format(sat.eccentricity)}",
                "Period" to "${"%.1f".format(telemetry.periodMinutes)} min",
                "Apogee / Perigee" to "${"%.0f".format(telemetry.apogeeKm)} / ${"%.0f".format(telemetry.perigeeKm)} km",
                "RAAN" to "${"%.2f".format(sat.raanDeg)}°",
                "Mean Motion" to "${"%.5f".format(sat.meanMotionRevPerDay)} rev/d"
            )
        )

        // Upcoming Passes
        Text(
            text = "UPCOMING OBSERVER PASSES (24H)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )

        if (passes.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (sat.meanMotionRevPerDay in 0.95..1.05) {
                        "Geostationary orbit — continuous fixed line-of-sight (${"%.1f".format(telemetry.elevationDeg)}° El)"
                    } else {
                        "No passes exceeding 5° elevation within the next 24 hours."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else {
            passes.take(3).forEach { pass ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${FormatUtils.formatDateTimeUtc(pass.aosMillis)} • ${pass.durationSeconds / 60}m ${pass.durationSeconds % 60}s",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "AOS ${"%.0f".format(pass.aosAzimuthDeg)}° -> LOS ${"%.0f".format(pass.losAzimuthDeg)}°",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "MAX ${"%.0f".format(pass.maxElevationDeg)}°",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = FormatUtils.formatCountdown(pass.aosMillis, currentTimeMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Raw TLE Ephemeris Block
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "TWO-LINE ELEMENT (EPOCH ${sat.epochIso.take(19)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.outline
                )
                Text(
                    text = sat.tleLine1,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = sat.tleLine2,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun TelemetryMetricGrid(items: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { (label, value) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Text(
                                text = label.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = value,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
