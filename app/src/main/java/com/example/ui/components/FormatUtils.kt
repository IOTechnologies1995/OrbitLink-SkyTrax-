package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.SettingsInputAntenna
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.domain.SatelliteCategory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object FormatUtils {

    fun formatUtcClock(millis: Long): String {
        val sdf = SimpleDateFormat("HH:mm:ss 'UTC'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(millis))
    }

    fun formatShortUtcTime(millis: Long): String {
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(millis))
    }

    fun formatDateTimeUtc(millis: Long): String {
        val sdf = SimpleDateFormat("MMM dd HH:mm 'UTC'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(millis))
    }

    fun formatLat(latDeg: Double): String {
        val hemi = if (latDeg >= 0) "N" else "S"
        return "${"%.2f".format(abs(latDeg))}°$hemi"
    }

    fun formatLon(lonDeg: Double): String {
        val hemi = if (lonDeg >= 0) "E" else "W"
        return "${"%.2f".format(abs(lonDeg))}°$hemi"
    }

    fun formatCountdown(targetMillis: Long, nowMillis: Long): String {
        val diffSec = ((targetMillis - nowMillis) / 1000L).coerceAtLeast(0L)
        val hours = diffSec / 3600L
        val mins = (diffSec % 3600L) / 60L
        val secs = diffSec % 60L
        return when {
            hours > 0 -> "T-${hours}h ${mins}m"
            mins > 0 -> "T-${mins}m ${secs}s"
            else -> "T-${secs}s"
        }
    }

    fun formatAzimuthCardinal(azDeg: Double): String {
        val dirs = listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
        val idx = (((azDeg % 360.0) + 360.0) % 360.0 / 22.5 + 0.5).toInt() % 16
        return "${"%.1f".format(azDeg)}° ${dirs[idx]}"
    }

    fun categoryIcon(category: SatelliteCategory): ImageVector {
        return when (category) {
            SatelliteCategory.SPACE_STATION -> Icons.Filled.RocketLaunch
            SatelliteCategory.GNSS -> Icons.Filled.Explore
            SatelliteCategory.GEO_COMMS -> Icons.Filled.SettingsInputAntenna
            SatelliteCategory.WEATHER -> Icons.Filled.Cloud
            SatelliteCategory.EARTH_OBS -> Icons.Filled.Public
            SatelliteCategory.BROADBAND -> Icons.Filled.SatelliteAlt
        }
    }
}
