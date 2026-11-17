package com.example

import com.example.data.SeedSatelliteCatalog
import com.example.domain.ObserverLocation
import com.example.domain.OrbitalPropagator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OrbitalPropagatorTest {

    private val observerSf = ObserverLocation(
        name = "San Francisco",
        latitudeDeg = 37.7749,
        longitudeDeg = -122.4194,
        altitudeMeters = 25.0
    )

    @Test
    fun issPropagationYieldsValidLeoTelemetry() {
        val iss = SeedSatelliteCatalog.satellites.first { it.noradId == 25544 }
        val tel = OrbitalPropagator.propagate(iss, observerSf, iss.epochMillis + 1800_000L)

        assertTrue("ISS altitude should be in LEO range: ${tel.altitudeKm}", tel.altitudeKm in 380.0..460.0)
        assertTrue("ISS speed should be ~7.66 km/s: ${tel.velocityKmS}", tel.velocityKmS in 7.4..7.9)
        assertTrue("ISS period should be ~92.9 min: ${tel.periodMinutes}", tel.periodMinutes in 90.0..96.0)
        assertTrue("Azimuth within 0..360", tel.azimuthDeg in 0.0..360.0)
        assertTrue("Elevation within -90..90", tel.elevationDeg in -90.0..90.0)
    }

    @Test
    fun geoSatelliteYieldsClarkeBeltAltitudeAndDishSkew() {
        val goes16 = SeedSatelliteCatalog.satellites.first { it.noradId == 41866 }
        val tel = OrbitalPropagator.propagate(goes16, observerSf, goes16.epochMillis + 600_000L)

        assertTrue("GOES-16 altitude should be near GEO ~35,786 km: ${tel.altitudeKm}", tel.altitudeKm in 35400.0..36200.0)
        assertTrue("GOES-16 should be visible from SF: El=${tel.elevationDeg}", tel.elevationDeg > 15.0)
        assertTrue("LNB skew should be finite and within -90..90: ${tel.dishSkewDeg}", tel.dishSkewDeg in -90.0..90.0)
    }

    @Test
    fun issPassPredictionFindsMultiplePassesIn24Hours() {
        val iss = SeedSatelliteCatalog.satellites.first { it.noradId == 25544 }
        val passes = OrbitalPropagator.predictPasses(iss, observerSf, iss.epochMillis, hoursAhead = 24, minElevationDeg = 5.0)

        assertTrue("Expected at least 2 ISS passes over 24h, got ${passes.size}", passes.size >= 2)
        passes.forEach { pass ->
            assertTrue("AOS must precede LOS", pass.losMillis > pass.aosMillis)
            assertTrue("Max elevation >= 5 deg", pass.maxElevationDeg >= 5.0)
        }
    }

    @Test
    fun gnssConstellationStatusComputesValidMetrics() {
        val now = SeedSatelliteCatalog.satellites.first().epochMillis + 3600_000L
        val telemetry = SeedSatelliteCatalog.satellites.map { OrbitalPropagator.propagate(it, observerSf, now) }
        val gnss = OrbitalPropagator.computeGnssStatus(telemetry)

        assertEquals(6, gnss.totalTracked)
        assertTrue("PDOP should be positive", gnss.pdop > 0.0)
    }

    @Test
    fun groundTrackAnd3DRingGenerateFullTrajectory() {
        val iss = SeedSatelliteCatalog.satellites.first { it.noradId == 25544 }
        val track = OrbitalPropagator.computeGroundTrack(iss, observerSf, iss.epochMillis)
        val ring = OrbitalPropagator.computeOrbitRing3D(iss, observerSf, iss.epochMillis)

        assertTrue("Ground track should contain >= 50 points", track.size >= 50)
        assertTrue("3D orbit ring should contain 73 points", ring.size == 73)
    }
}
