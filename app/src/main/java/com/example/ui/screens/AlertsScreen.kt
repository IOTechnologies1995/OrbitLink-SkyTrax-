package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.domain.AlertRuleType
import com.example.domain.GnssConstellationStatus
import com.example.domain.PositionAlertRule
import com.example.domain.SatelliteElements
import com.example.domain.SatelliteTelemetry
import com.example.ui.OrbitLinkUiState
import com.example.ui.components.FormatUtils
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AlertsScreen(
    state: OrbitLinkUiState,
    onToggleSystemNotifications: (Boolean) -> Unit,
    onToggleRule: (String) -> Unit,
    onDeleteRule: (String) -> Unit,
    onAddRule: (String, AlertRuleType, Int?, Double, Double?, Double?, Double?) -> Unit,
    onTriggerTestAlert: (SatelliteTelemetry) -> Unit,
    onOpenSatelliteInfo: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showCreateRuleDialog by remember { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onToggleSystemNotifications(granted)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Live GNSS Positioning & DOP Status Card
        item {
            GnssStatusCard(
                gnss = state.gnssStatus,
                onSelectSat = { onOpenSatelliteInfo(it) }
            )
        }

        // System Push Notification Toggle + Test Alert
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Device Positioning Notifications",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Emit local system alerts on pass AOS, sector entry, or DOP spikes",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = state.systemNotificationsEnabled,
                        onCheckedChange = { wantEnable ->
                            if (wantEnable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    onToggleSystemNotifications(true)
                                } else {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            } else {
                                onToggleSystemNotifications(wantEnable)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("system_notifications_switch")
                    )
                }
            }
        }

        // Alert Rules Header + Add Button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "GLOBAL POSITIONING ALERT RULES",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.selectedTelemetry?.let { tel ->
                        OutlinedButton(
                            onClick = { onTriggerTestAlert(tel) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("test_alert_button")
                        ) {
                            Text("Test Alert", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Button(
                        onClick = { showCreateRuleDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("add_alert_rule_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Add alert rule",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New Rule", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Alert Rule Cards
        items(state.alertRules, key = { it.id }) { rule ->
            AlertRuleCard(
                rule = rule,
                catalog = state.catalog,
                onToggle = { onToggleRule(rule.id) },
                onDelete = { onDeleteRule(rule.id) }
            )
        }

        // Triggered Alert Events Log
        item {
            Text(
                text = "TRIGGERED POSITIONING LOG",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (state.alertEvents.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Radar,
                            contentDescription = "Monitoring active",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Monitoring orbital geometry & geofences in real time. Tap 'Test Alert' or wait for a rule trigger.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(state.alertEvents, key = { it.id }) { event ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = event.satelliteNoradId != null) {
                            event.satelliteNoradId?.let(onOpenSatelliteInfo)
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = "Triggered alert",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = event.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = event.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = FormatUtils.formatShortUtcTime(event.timestampMillis),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Upcoming 12h Global Overhead Passes
        item {
            Text(
                text = "UPCOMING OVERHEAD PASSES (>10° EL)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (state.upcomingAllPasses.isEmpty()) {
            item {
                Text(
                    text = "Scanning orbital schedule...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(state.upcomingAllPasses, key = { "${it.noradId}_${it.aosMillis}" }) { pass ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenSatelliteInfo(pass.noradId) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pass.satelliteName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${FormatUtils.formatDateTimeUtc(pass.aosMillis)} • AOS ${"%.0f".format(pass.aosAzimuthDeg)}° -> LOS ${"%.0f".format(pass.losAzimuthDeg)}°",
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
                                text = FormatUtils.formatCountdown(pass.aosMillis, state.currentTimeMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateRuleDialog) {
        CreateAlertRuleDialog(
            catalog = state.catalog,
            selectedNoradId = state.selectedNoradId,
            onDismiss = { showCreateRuleDialog = false },
            onSave = { title, type, norad, thresh, lat, lon, rad ->
                onAddRule(title, type, norad, thresh, lat, lon, rad)
                showCreateRuleDialog = false
            }
        )
    }
}

@Composable
private fun GnssStatusCard(
    gnss: GnssConstellationStatus,
    onSelectSat: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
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
                Column {
                    Text(
                        text = "GNSS GLOBAL POSITIONING MONITOR",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${gnss.visibleCount} / ${gnss.totalTracked} Satellites Above 5° Mask",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Text(
                        text = gnss.qualityLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Polar Sky Radar Plot
                GnssPolarSkyCanvas(
                    visibleGnss = gnss.visibleSatellites,
                    modifier = Modifier.size(120.dp)
                )

                // DOP Metrics
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        DopBadge("PDOP", "%.2f".format(gnss.pdop))
                        DopBadge("HDOP", "%.2f".format(gnss.hdop))
                        DopBadge("VDOP", "%.2f".format(gnss.vdop))
                    }
                    Text(
                        text = if (gnss.visibleSatellites.isEmpty()) {
                            "No GNSS satellites currently above 5° horizon mask."
                        } else {
                            "Tracked: " + gnss.visibleSatellites.take(3).joinToString { it.satellite.name.substringBefore(" ") }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    gnss.visibleSatellites.firstOrNull()?.let { best ->
                        Text(
                            text = "Peak SV: ${best.satellite.name} (${"%.0f".format(best.elevationDeg)}° El)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { onSelectSat(best.satellite.noradId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DopBadge(label: String, value: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun GnssPolarSkyCanvas(
    visibleGnss: List<SatelliteTelemetry>,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val cyan = MaterialTheme.colorScheme.primary
    val ringColor = MaterialTheme.colorScheme.outline
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = minOf(size.width, size.height) * 0.44f

        drawCircle(color = ringColor, radius = r, center = Offset(cx, cy), style = Stroke(1.4f))
        drawCircle(color = ringColor.copy(alpha = 0.6f), radius = r * 0.66f, center = Offset(cx, cy), style = Stroke(1f))
        drawCircle(color = ringColor.copy(alpha = 0.6f), radius = r * 0.33f, center = Offset(cx, cy), style = Stroke(1f))
        drawLine(color = ringColor.copy(alpha = 0.5f), start = Offset(cx - r, cy), end = Offset(cx + r, cy), strokeWidth = 1f)
        drawLine(color = ringColor.copy(alpha = 0.5f), start = Offset(cx, cy - r), end = Offset(cx, cy + r), strokeWidth = 1f)

        val nText = textMeasurer.measure("N", TextStyle(color = cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold))
        drawText(nText, topLeft = Offset(cx - nText.size.width / 2f, cy - r - nText.size.height))

        visibleGnss.forEach { sat ->
            val elFrac = ((90.0 - sat.elevationDeg) / 90.0).coerceIn(0.0, 1.0)
            val azRad = Math.toRadians(sat.azimuthDeg - 90.0)
            val px = cx + (cos(azRad) * r * elFrac).toFloat()
            val py = cy + (sin(azRad) * r * elFrac).toFloat()
            drawCircle(color = cyan, radius = 5f, center = Offset(px, py))
        }
    }
}

@Composable
private fun AlertRuleCard(
    rule: PositionAlertRule,
    catalog: List<SatelliteElements>,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    val satName = rule.targetNoradId?.let { id -> catalog.find { it.noradId == id }?.name } ?: "All GNSS"
    val detail = when (rule.type) {
        AlertRuleType.PASS_ELEVATION -> "$satName • Trigger >= ${"%.0f".format(rule.thresholdValue)}° El"
        AlertRuleType.GEOFENCE_ENTRY -> "$satName • Within ${"%.0f".format(rule.radiusKm ?: 1500.0)} km of (${"%.1f".format(rule.targetLat ?: 0.0)}°, ${"%.1f".format(rule.targetLon ?: 0.0)}°)"
        AlertRuleType.GNSS_DOP_DROP -> "Trigger if PDOP > ${"%.1f".format(rule.thresholdValue)} or <4 SVs"
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (rule.enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = rule.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = rule.enabled,
                onCheckedChange = { onToggle() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = MaterialTheme.colorScheme.primary
                )
            )
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Delete alert rule",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateAlertRuleDialog(
    catalog: List<SatelliteElements>,
    selectedNoradId: Int,
    onDismiss: () -> Unit,
    onSave: (String, AlertRuleType, Int?, Double, Double?, Double?, Double?) -> Unit
) {
    var ruleType by remember { mutableStateOf(AlertRuleType.PASS_ELEVATION) }
    var targetSatId by remember { mutableStateOf(selectedNoradId) }
    var titleInput by remember { mutableStateOf("") }
    var thresholdInput by remember { mutableStateOf("15") }
    var latInput by remember { mutableStateOf("48.85") }
    var lonInput by remember { mutableStateOf("2.35") }
    var radiusInput by remember { mutableStateOf("2000") }

    val selectedSat = catalog.find { it.noradId == targetSatId } ?: catalog.first()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("Create Positioning Alert Rule", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ALERT TYPE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AlertRuleType.entries.forEach { t ->
                        FilterChip(
                            selected = ruleType == t,
                            onClick = {
                                ruleType = t
                                thresholdInput = if (t == AlertRuleType.GNSS_DOP_DROP) "5.0" else "15"
                            },
                            label = { Text(t.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                if (ruleType != AlertRuleType.GNSS_DOP_DROP) {
                    Text("TARGET SATELLITE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        catalog.take(5).forEach { sat ->
                            FilterChip(
                                selected = targetSatId == sat.noradId,
                                onClick = { targetSatId = sat.noradId },
                                label = { Text(sat.name.substringBefore(" "), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("Rule Label (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (ruleType == AlertRuleType.PASS_ELEVATION) {
                    OutlinedTextField(
                        value = thresholdInput,
                        onValueChange = { thresholdInput = it },
                        label = { Text("Min Elevation Threshold (°)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (ruleType == AlertRuleType.GEOFENCE_ENTRY) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = latInput,
                            onValueChange = { latInput = it },
                            label = { Text("Sector Lat") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = lonInput,
                            onValueChange = { lonInput = it },
                            label = { Text("Sector Lon") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = radiusInput,
                        onValueChange = { radiusInput = it },
                        label = { Text("Geofence Radius (km)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = thresholdInput,
                        onValueChange = { thresholdInput = it },
                        label = { Text("Max PDOP Alert Threshold") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val autoTitle = titleInput.ifBlank {
                        when (ruleType) {
                            AlertRuleType.PASS_ELEVATION -> "${selectedSat.name} Pass Alert"
                            AlertRuleType.GEOFENCE_ENTRY -> "${selectedSat.name} Sector Entry"
                            AlertRuleType.GNSS_DOP_DROP -> "GNSS DOP Alert"
                        }
                    }
                    onSave(
                        autoTitle,
                        ruleType,
                        if (ruleType == AlertRuleType.GNSS_DOP_DROP) null else selectedSat.noradId,
                        thresholdInput.toDoubleOrNull() ?: 15.0,
                        latInput.toDoubleOrNull(),
                        lonInput.toDoubleOrNull(),
                        radiusInput.toDoubleOrNull()
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
