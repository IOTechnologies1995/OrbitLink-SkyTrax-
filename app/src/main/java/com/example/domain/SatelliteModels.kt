package com.example.domain

enum class SatelliteCategory(val label: String, val shortCode: String) {
    SPACE_STATION("Space Station", "ISS/CSS"),
    GNSS("GNSS Positioning", "GNSS"),
    GEO_COMMS("GEO Dish / Comms", "GEO"),
    WEATHER("Weather", "WX"),
    EARTH_OBS("Earth Observation", "EO"),
    BROADBAND("Broadband LEO", "LEO")
}

data class SatelliteElements(
    val noradId: Int,
    val cosparId: String,
    val name: String,
    val operator: String,
    val country: String,
    val category: SatelliteCategory,
    val description: String,
    val downlinkFreqMhz: Double,
    val orbitalBand: String,
    val epochIso: String,
    val epochMillis: Long,
    val inclinationDeg: Double,
    val raanDeg: Double,
    val eccentricity: Double,
    val argPerigeeDeg: Double,
    val meanAnomalyDeg: Double,
    val meanMotionRevPerDay: Double,
    val bstar: Double = 0.0,
    val tleLine1: String,
    val tleLine2: String
)

data class SatelliteTelemetry(
    val satellite: SatelliteElements,
    val timestampMillis: Long,
    val latitudeDeg: Double,
    val longitudeDeg: Double,
    val altitudeKm: Double,
    val velocityKmS: Double,
    val azimuthDeg: Double,
    val elevationDeg: Double,
    val slantRangeKm: Double,
    val rangeRateKmS: Double,
    val dopplerShiftKhz: Double,
    val footprintRadiusKm: Double,
    val dishSkewDeg: Double,
    val isSunlit: Boolean,
    val apogeeKm: Double,
    val perigeeKm: Double,
    val periodMinutes: Double,
    val ecefXKm: Double,
    val ecefYKm: Double,
    val ecefZKm: Double
) {
    val isAboveHorizon: Boolean get() = elevationDeg > 0.0
}

data class GroundTrackPoint(
    val latitudeDeg: Double,
    val longitudeDeg: Double,
    val isFuture: Boolean
)

data class OrbitPoint3D(
    val x: Double,
    val y: Double,
    val z: Double,
    val isFuture: Boolean
)

data class SatellitePass(
    val noradId: Int,
    val satelliteName: String,
    val aosMillis: Long,
    val maxElMillis: Long,
    val losMillis: Long,
    val maxElevationDeg: Double,
    val aosAzimuthDeg: Double,
    val maxAzimuthDeg: Double,
    val losAzimuthDeg: Double
) {
    val durationSeconds: Long get() = ((losMillis - aosMillis) / 1000L).coerceAtLeast(1L)
}

data class ObserverLocation(
    val name: String,
    val latitudeDeg: Double,
    val longitudeDeg: Double,
    val altitudeMeters: Double = 25.0,
    val isGps: Boolean = false
)

enum class AlertRuleType(val label: String) {
    PASS_ELEVATION("Overhead Pass Elevation"),
    GEOFENCE_ENTRY("Global Geofence Entry"),
    GNSS_DOP_DROP("GNSS Positioning DOP")
}

data class PositionAlertRule(
    val id: String,
    val title: String,
    val type: AlertRuleType,
    val targetNoradId: Int? = null,
    val thresholdValue: Double,
    val targetLat: Double? = null,
    val targetLon: Double? = null,
    val radiusKm: Double? = null,
    val enabled: Boolean = true
)

enum class AlertSeverity {
    CRITICAL,
    NOTICE
}

data class AlertEvent(
    val id: String,
    val ruleId: String,
    val title: String,
    val message: String,
    val timestampMillis: Long,
    val satelliteNoradId: Int? = null,
    val severity: AlertSeverity = AlertSeverity.NOTICE
)

data class GnssConstellationStatus(
    val visibleCount: Int,
    val totalTracked: Int,
    val pdop: Double,
    val hdop: Double,
    val vdop: Double,
    val avgElevationDeg: Double,
    val qualityLabel: String,
    val visibleSatellites: List<SatelliteTelemetry>
)

data class DeviceOrientation(
    val azimuthDeg: Double = 0.0,
    val pitchDeg: Double = 0.0,
    val rollDeg: Double = 0.0,
    val hasHardwareSensors: Boolean = false,
    val accuracyLabel: String = "STANDBY"
)
