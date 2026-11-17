package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DishSensorController
import com.example.domain.SatelliteCategory
import com.example.ui.OrbitLinkUiState
import com.example.ui.components.FormatUtils
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun DishAlignScreen(
    state: OrbitLinkUiState,
    sensorController: DishSensorController,
    onSelectDishTarget: (Int) -> Unit,
    onOpenSatelliteInfo: (Int) -> Unit,
    onSetManualGimbal: (Boolean) -> Unit,
    onUpdateManualGimbal: (Double, Double, Double) -> Unit,
    onDishLockedPulse: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Lifecycle-safe sensor registration only while on Dish Align screen
    DisposableEffect(sensorController) {
        sensorController.start()
        onDispose { sensorController.stop() }
    }

    val sortedTargets = remember(state.telemetryList) {
        state.telemetryList.sortedWith(
            compareByDescending<com.example.domain.SatelliteTelemetry> {
                it.satellite.category == SatelliteCategory.GEO_COMMS
            }.thenByDescending { it.elevationDeg }
        )
    }

    val targetTel = state.dishTargetTelemetry ?: return
    val targetAz = targetTel.azimuthDeg
    val targetEl = targetTel.elevationDeg
    val targetSkew = targetTel.dishSkewDeg

    val liveAz = if (state.useManualGimbal) state.manualAzimuthDeg else state.deviceOrientation.azimuthDeg
    val liveEl = if (state.useManualGimbal) state.manualElevationDeg else state.deviceOrientation.pitchDeg
    val liveSkew = if (state.useManualGimbal) state.manualSkewDeg else state.deviceOrientation.rollDeg

    // Shortest signed Azimuth delta (-180..+180)
    var dAz = targetAz - liveAz
    while (dAz > 180.0) dAz -= 360.0
    while (dAz < -180.0) dAz += 360.0
    val dEl = targetEl - liveEl
    val dSkew = targetSkew - liveSkew

    val isVisibleTarget = targetEl > 0.0
    val isLocked = isVisibleTarget && abs(dAz) <= 2.5 && abs(dEl) <= 2.5

    var wasLocked by remember { mutableStateOf(false) }
    LaunchedEffect(isLocked) {
        if (isLocked && !wasLocked) {
            onDishLockedPulse()
        }
        wasLocked = isLocked
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Target Satellite Selector Strip
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TARGET SATELLITE FOR DISH LOCK",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = state.observer.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(sortedTargets, key = { it.satellite.noradId }) { tel ->
                    val selected = tel.satellite.noradId == targetTel.satellite.noradId
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .testTag("dish_target_${tel.satellite.noradId}")
                            .clickable { onSelectDishTarget(tel.satellite.noradId) }
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                            Text(
                                text = tel.satellite.name,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${tel.satellite.category.shortCode} • El ${"%.0f".format(tel.elevationDeg)}°",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Target Pointing Angles Card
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
                AngleReadoutColumn("TARGET AZIMUTH", "${"%.1f".format(targetAz)}°", "LIVE ${"%.1f".format(liveAz)}°")
                AngleReadoutColumn("ELEVATION", "${"%.1f".format(targetEl)}°", "LIVE ${"%.1f".format(liveEl)}°")
                AngleReadoutColumn("LNB SKEW", "${"%+.1f".format(targetSkew)}°", "LIVE ${"%+.1f".format(liveSkew)}°")
                IconButton(
                    onClick = { onOpenSatelliteInfo(targetTel.satellite.noradId) },
                    modifier = Modifier.testTag("dish_info_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = "Inspect target satellite",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Alignment Guidance Banner
        val guidanceText = when {
            !isVisibleTarget -> "TARGET BELOW HORIZON (${"%.1f".format(targetEl)}°) — WAIT FOR PASS OR PICK GEO"
            isLocked -> "SIGNAL LOCKED • DISH ALIGNED WITHIN ±2.5°"
            else -> buildGuidanceText(dAz, dEl)
        }
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isLocked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                1.5.dp,
                if (isLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dish_guidance_banner")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (isLocked) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Signal locked",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = guidanceText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Interactive Dish Alignment Reticle & Sky Compass Canvas
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(
                1.5.dp,
                if (isLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
        ) {
            DishReticleCanvas(
                targetAz = targetAz,
                liveAz = liveAz,
                dAz = dAz,
                dEl = dEl,
                isLocked = isLocked,
                isVisibleTarget = isVisibleTarget,
                isDarkMode = state.isDarkMode
            )
        }

        // LNB Skew Polarization Gauge
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "LNB POLARIZATION SKEW",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    val skewDir = if (targetSkew >= 0) "CW" else "CCW"
                    Text(
                        text = "TARGET ${"%+.1f".format(targetSkew)}° ($skewDir) • Δ ${"%+.1f".format(dSkew)}°",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                SkewGaugeCanvas(
                    targetSkewDeg = targetSkew,
                    liveSkewDeg = liveSkew,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                )
            }
        }

        // Hardware Sensor / Manual Gimbal Calibration Panel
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
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = if (state.useManualGimbal) Icons.Filled.Tune else Icons.Filled.Sensors,
                            contentDescription = "Sensor mode",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (state.useManualGimbal) "Manual Gimbal Preview" else "Live Compass & Gyroscope",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (state.deviceOrientation.hasHardwareSensors) {
                                    "Sensor: ${state.deviceOrientation.accuracyLabel}"
                                } else {
                                    "No hardware magnetometer detected — Gimbal preview active"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = state.useManualGimbal,
                        onCheckedChange = onSetManualGimbal,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("manual_gimbal_switch")
                    )
                }

                if (state.useManualGimbal) {
                    GimbalSlider(
                        label = "Gimbal Azimuth",
                        value = state.manualAzimuthDeg.toFloat(),
                        range = 0f..360f,
                        onChange = { onUpdateManualGimbal(it.toDouble(), state.manualElevationDeg, state.manualSkewDeg) }
                    )
                    GimbalSlider(
                        label = "Gimbal Elevation",
                        value = state.manualElevationDeg.toFloat(),
                        range = 0f..90f,
                        onChange = { onUpdateManualGimbal(state.manualAzimuthDeg, it.toDouble(), state.manualSkewDeg) }
                    )
                    GimbalSlider(
                        label = "LNB Skew",
                        value = state.manualSkewDeg.toFloat(),
                        range = -45f..45f,
                        onChange = { onUpdateManualGimbal(state.manualAzimuthDeg, state.manualElevationDeg, it.toDouble()) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AngleReadoutColumn(label: String, target: String, live: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = target,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = live,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun buildGuidanceText(dAz: Double, dEl: Double): String {
    val azPart = when {
        abs(dAz) <= 2.5 -> "AZ LOCKED"
        dAz > 0 -> "TURN RIGHT ${"%.0f".format(abs(dAz))}°"
        else -> "TURN LEFT ${"%.0f".format(abs(dAz))}°"
    }
    val elPart = when {
        abs(dEl) <= 2.5 -> "EL LOCKED"
        dEl > 0 -> "TILT UP ${"%.0f".format(abs(dEl))}°"
        else -> "TILT DOWN ${"%.0f".format(abs(dEl))}°"
    }
    return "$azPart  •  $elPart"
}

@Composable
private fun DishReticleCanvas(
    targetAz: Double,
    liveAz: Double,
    dAz: Double,
    dEl: Double,
    isLocked: Boolean,
    isVisibleTarget: Boolean,
    isDarkMode: Boolean
) {
    val textMeasurer = rememberTextMeasurer()
    val cyan = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val ringBg = if (isDarkMode) Color(0xFF0A1016) else Color(0xFFEAF0F4)

    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outerR = minOf(size.width, size.height) * 0.43f
        val innerR = outerR * 0.68f

        // Compass ring background
        drawCircle(color = ringBg, radius = outerR, center = Offset(cx, cy))
        drawCircle(
            color = if (isLocked) cyan else muted.copy(alpha = 0.45f),
            radius = outerR,
            center = Offset(cx, cy),
            style = Stroke(width = 2.5f)
        )
        drawCircle(
            color = muted.copy(alpha = 0.35f),
            radius = innerR,
            center = Offset(cx, cy),
            style = Stroke(width = 1.5f)
        )
        drawCircle(
            color = if (isLocked) cyan else muted.copy(alpha = 0.45f),
            radius = innerR * 0.25f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.8f)
        )

        // Crosshair axes
        drawLine(color = muted.copy(alpha = 0.3f), start = Offset(cx - innerR, cy), end = Offset(cx + innerR, cy), strokeWidth = 1f)
        drawLine(color = muted.copy(alpha = 0.3f), start = Offset(cx, cy - innerR), end = Offset(cx, cy + innerR), strokeWidth = 1f)

        // Compass ticks & cardinal labels
        val cardinals = mapOf(0 to "N", 90 to "E", 180 to "S", 270 to "W")
        for (deg in 0 until 360 step 15) {
            val rad = Math.toRadians(deg.toDouble() - 90.0)
            val tickStart = if (deg % 45 == 0) outerR * 0.88f else outerR * 0.94f
            val x1 = cx + (cos(rad) * tickStart).toFloat()
            val y1 = cy + (sin(rad) * tickStart).toFloat()
            val x2 = cx + (cos(rad) * outerR).toFloat()
            val y2 = cy + (sin(rad) * outerR).toFloat()
            drawLine(
                color = if (deg % 90 == 0) onSurface else muted.copy(alpha = 0.5f),
                start = Offset(x1, y1),
                end = Offset(x2, y2),
                strokeWidth = if (deg % 90 == 0) 2.2f else 1.1f
            )
            cardinals[deg]?.let { label ->
                val lx = cx + (cos(rad) * (outerR * 0.78f)).toFloat()
                val ly = cy + (sin(rad) * (outerR * 0.78f)).toFloat()
                val measured = textMeasurer.measure(
                    label,
                    TextStyle(color = if (label == "N") cyan else onSurface, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                )
                drawText(measured, topLeft = Offset(lx - measured.size.width / 2f, ly - measured.size.height / 2f))
            }
        }

        // Target Azimuth Marker on Outer Ring
        val targetRad = Math.toRadians(targetAz - 90.0)
        val tx = cx + (cos(targetRad) * outerR).toFloat()
        val ty = cy + (sin(targetRad) * outerR).toFloat()
        drawCircle(color = cyan, radius = 8f, center = Offset(tx, ty))

        // Live Heading Line on Outer Ring
        val liveRad = Math.toRadians(liveAz - 90.0)
        val lx = cx + (cos(liveRad) * outerR * 0.96f).toFloat()
        val ly = cy + (sin(liveRad) * outerR * 0.96f).toFloat()
        drawLine(
            color = onSurface.copy(alpha = 0.75f),
            start = Offset(cx + (cos(liveRad) * innerR).toFloat(), cy + (sin(liveRad) * innerR).toFloat()),
            end = Offset(lx, ly),
            strokeWidth = 3f
        )

        // Central Bubble Alignment Puck (mapped from dAz & dEl within ±45 deg range)
        val maxSpan = 45.0
        val normX = (dAz / maxSpan).coerceIn(-1.0, 1.0)
        val normY = (-dEl / maxSpan).coerceIn(-1.0, 1.0)
        val puckX = cx + (normX * innerR * 0.88f).toFloat()
        val puckY = cy + (normY * innerR * 0.88f).toFloat()

        if (isVisibleTarget) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(cyan.copy(alpha = if (isLocked) 0.55f else 0.25f), Color.Transparent),
                    center = Offset(puckX, puckY),
                    radius = 36f
                ),
                radius = 36f,
                center = Offset(puckX, puckY)
            )
            drawCircle(
                color = if (isLocked) cyan else onSurface,
                radius = 12f,
                center = Offset(puckX, puckY)
            )
            drawCircle(
                color = cyan,
                radius = 12f,
                center = Offset(puckX, puckY),
                style = Stroke(width = 2.5f)
            )
        }
    }
}

@Composable
private fun SkewGaugeCanvas(
    targetSkewDeg: Double,
    liveSkewDeg: Double,
    modifier: Modifier = Modifier
) {
    val cyan = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.outline
    val markerColor = MaterialTheme.colorScheme.onSurface

    Canvas(modifier = modifier) {
        val midX = size.width / 2f
        val midY = size.height / 2f
        val barWidth = size.width - 32f
        val leftX = 16f
        val rightX = size.width - 16f

        drawLine(
            color = trackColor,
            start = Offset(leftX, midY),
            end = Offset(rightX, midY),
            strokeWidth = 4f
        )
        drawLine(
            color = trackColor,
            start = Offset(midX, midY - 10f),
            end = Offset(midX, midY + 10f),
            strokeWidth = 2f
        )

        fun skewToX(deg: Double): Float {
            val norm = (deg.coerceIn(-45.0, 45.0) + 45.0) / 90.0
            return (leftX + norm * barWidth).toFloat()
        }

        val targetX = skewToX(targetSkewDeg)
        val liveX = skewToX(liveSkewDeg)

        drawCircle(color = cyan, radius = 8f, center = Offset(targetX, midY))
        drawLine(
            color = markerColor,
            start = Offset(liveX, midY - 12f),
            end = Offset(liveX, midY + 12f),
            strokeWidth = 3f
        )
    }
}

@Composable
private fun GimbalSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${"%.1f".format(value)}°", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}
