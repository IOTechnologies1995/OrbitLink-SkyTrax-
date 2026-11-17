package com.example.domain

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object OrbitalPropagator {

    private const val MU_EARTH = 398600.4418 // km^3/s^2
    private const val R_EARTH_EQ = 6378.137 // WGS-84 equatorial radius km
    private const val FLATTENING = 1.0 / 298.257223563
    private const val E2_WGS84 = FLATTENING * (2.0 - FLATTENING)
    private const val J2 = 1.08262668e-3
    private const val SPEED_OF_LIGHT_KM_S = 299792.458
    private const val TWO_PI = 2.0 * PI
    private const val DEG_TO_RAD = PI / 180.0
    private const val RAD_TO_DEG = 180.0 / PI

    fun parseIsoEpochToMillis(iso: String): Long {
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSSSS",
            "yyyy-MM-dd'T'HH:mm:ss.SSS",
            "yyyy-MM-dd'T'HH:mm:ss"
        )
        val clean = iso.trim().removeSuffix("Z")
        for (pattern in formats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                sdf.parse(clean)?.time?.let { return it }
            } catch (_: Exception) {
            }
        }
        return System.currentTimeMillis()
    }

    fun propagate(
        sat: SatelliteElements,
        observer: ObserverLocation,
        timestampMillis: Long
    ): SatelliteTelemetry {
        val dtSec = (timestampMillis - sat.epochMillis) / 1000.0
        val n0 = (sat.meanMotionRevPerDay * TWO_PI) / 86400.0 // rad/s
        val a = (MU_EARTH / (n0 * n0)).pow(1.0 / 3.0)
        val e = sat.eccentricity.coerceIn(0.0, 0.99)
        val iRad = sat.inclinationDeg * DEG_TO_RAD

        // J2 secular perturbation rates
        val p = (a * (1.0 - e * e)).coerceAtLeast(R_EARTH_EQ)
        val j2Factor = 1.5 * n0 * J2 * (R_EARTH_EQ / p).pow(2.0)
        val cosI = cos(iRad)
        val raanDot = -j2Factor * cosI
        val argPerigeeDot = 0.5 * j2Factor * (5.0 * cosI * cosI - 1.0)
        val meanAnomalyDot = n0 + 0.5 * j2Factor * sqrt(1.0 - e * e) * (3.0 * cosI * cosI - 1.0)

        val raan = normalizeAngleRad(sat.raanDeg * DEG_TO_RAD + raanDot * dtSec)
        val argP = normalizeAngleRad(sat.argPerigeeDeg * DEG_TO_RAD + argPerigeeDot * dtSec)
        val meanAnomaly = normalizeAngleRad(sat.meanAnomalyDeg * DEG_TO_RAD + meanAnomalyDot * dtSec)

        // Solve Kepler's Equation M = E - e*sin(E)
        var eccAnomaly = if (e < 0.8) meanAnomaly else PI
        for (iter in 0 until 8) {
            val f = eccAnomaly - e * sin(eccAnomaly) - meanAnomaly
            val fPrime = 1.0 - e * cos(eccAnomaly)
            eccAnomaly -= f / fPrime
        }

        val sinE = sin(eccAnomaly)
        val cosE = cos(eccAnomaly)
        val sqrtOneMinusE2 = sqrt(1.0 - e * e)
        val trueAnomaly = atan2(sqrtOneMinusE2 * sinE, cosE - e)
        val r = a * (1.0 - e * cosE)

        // Position & velocity in perifocal frame (PQW)
        val xOrb = r * cos(trueAnomaly)
        val yOrb = r * sin(trueAnomaly)
        val vFactor = sqrt(MU_EARTH * a) / r
        val vxOrb = -vFactor * sinE
        val vyOrb = vFactor * sqrtOneMinusE2 * cosE

        // Rotate PQW -> ECI
        val cosO = cos(raan)
        val sinO = sin(raan)
        val cosW = cos(argP)
        val sinW = sin(argP)
        val sinI = sin(iRad)

        val pX = cosO * cosW - sinO * sinW * cosI
        val pY = sinO * cosW + cosO * sinW * cosI
        val pZ = sinW * sinI

        val qX = -cosO * sinW - sinO * cosW * cosI
        val qY = -sinO * sinW + cosO * cosW * cosI
        val qZ = cosW * sinI

        val eciX = pX * xOrb + qX * yOrb
        val eciY = pY * xOrb + qY * yOrb
        val eciZ = pZ * xOrb + qZ * yOrb

        val eciVx = pX * vxOrb + qX * vyOrb
        val eciVy = pY * vxOrb + qY * vyOrb
        val eciVz = pZ * vxOrb + qZ * vyOrb

        val speedKmS = sqrt(eciVx * eciVx + eciVy * eciVy + eciVz * eciVz)

        // ECI -> ECEF via GMST
        val gmstRad = gmstRadians(timestampMillis)
        val cosG = cos(gmstRad)
        val sinG = sin(gmstRad)

        val ecefX = eciX * cosG + eciY * sinG
        val ecefY = -eciX * sinG + eciY * cosG
        val ecefZ = eciZ

        // ECEF velocity (accounting for Earth rotation omega_E = 7.292115e-5 rad/s)
        val omegaE = 7.2921150e-5
        val ecefVx = eciVx * cosG + eciVy * sinG + omegaE * ecefY
        val ecefVy = -eciVx * sinG + eciVy * cosG - omegaE * ecefX
        val ecefVz = eciVz

        // ECEF -> Geodetic WGS-84 (lat, lon, alt)
        val (satLatRad, satLonRad, satAltKm) = ecefToGeodetic(ecefX, ecefY, ecefZ)

        // Topocentric Look Angles from Observer
        val (obsX, obsY, obsZ) = geodeticToEcef(
            observer.latitudeDeg * DEG_TO_RAD,
            observer.longitudeDeg * DEG_TO_RAD,
            observer.altitudeMeters / 1000.0
        )
        val dx = ecefX - obsX
        val dy = ecefY - obsY
        val dz = ecefZ - obsZ
        val slantRange = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1.0)
        val rangeRate = (dx * ecefVx + dy * ecefVy + dz * ecefVz) / slantRange

        val obsLat = observer.latitudeDeg * DEG_TO_RAD
        val obsLon = observer.longitudeDeg * DEG_TO_RAD
        val sinObsLat = sin(obsLat)
        val cosObsLat = cos(obsLat)
        val sinObsLon = sin(obsLon)
        val cosObsLon = cos(obsLon)

        // SEZ (South, East, Zenith)
        val south = sinObsLat * cosObsLon * dx + sinObsLat * sinObsLon * dy - cosObsLat * dz
        val east = -sinObsLon * dx + cosObsLon * dy
        val zenith = cosObsLat * cosObsLon * dx + cosObsLat * sinObsLon * dy + sinObsLat * dz

        val horizDist = sqrt(south * south + east * east)
        val elevationRad = atan2(zenith, horizDist)
        var azimuthDeg = atan2(east, -south) * RAD_TO_DEG
        if (azimuthDeg < 0.0) azimuthDeg += 360.0

        // Doppler shift in kHz: -f0 * rangeRate / c
        val dopplerKhz = -(sat.downlinkFreqMhz * 1000.0) * (rangeRate / SPEED_OF_LIGHT_KM_S)

        // Footprint radius on Earth surface (km)
        val safeAlt = satAltKm.coerceAtLeast(50.0)
        val centralAngle = acos((R_EARTH_EQ / (R_EARTH_EQ + safeAlt)).coerceIn(-1.0, 1.0))
        val footprintRadiusKm = R_EARTH_EQ * centralAngle

        // Dish LNB Polarization Skew (degrees, positive = clockwise facing dish)
        val deltaLonRad = normalizeLongitudeRad(satLonRad - obsLon)
        val tanObsLat = tan(obsLat)
        val dishSkewDeg = if (abs(tanObsLat) < 1e-4) {
            0.0
        } else {
            -atan2(sin(deltaLonRad), tanObsLat) * RAD_TO_DEG
        }

        // Cylindrical Earth shadow check for sunlight
        val sunUnitEci = sunUnitVectorEci(timestampMillis)
        val projOnSun = eciX * sunUnitEci.first + eciY * sunUnitEci.second + eciZ * sunUnitEci.third
        val isSunlit = if (projOnSun >= 0.0) {
            true
        } else {
            val perpSq = (eciX * eciX + eciY * eciY + eciZ * eciZ) - projOnSun * projOnSun
            perpSq > (R_EARTH_EQ * R_EARTH_EQ)
        }

        val apogeeKm = (a * (1.0 + e) - R_EARTH_EQ).coerceAtLeast(100.0)
        val perigeeKm = (a * (1.0 - e) - R_EARTH_EQ).coerceAtLeast(100.0)
        val periodMinutes = 1440.0 / sat.meanMotionRevPerDay.coerceAtLeast(0.1)

        return SatelliteTelemetry(
            satellite = sat,
            timestampMillis = timestampMillis,
            latitudeDeg = satLatRad * RAD_TO_DEG,
            longitudeDeg = satLonRad * RAD_TO_DEG,
            altitudeKm = satAltKm,
            velocityKmS = speedKmS,
            azimuthDeg = azimuthDeg,
            elevationDeg = elevationRad * RAD_TO_DEG,
            slantRangeKm = slantRange,
            rangeRateKmS = rangeRate,
            dopplerShiftKhz = dopplerKhz,
            footprintRadiusKm = footprintRadiusKm,
            dishSkewDeg = dishSkewDeg,
            isSunlit = isSunlit,
            apogeeKm = apogeeKm,
            perigeeKm = perigeeKm,
            periodMinutes = periodMinutes,
            ecefXKm = ecefX,
            ecefYKm = ecefY,
            ecefZKm = ecefZ
        )
    }

    fun computeGroundTrack(
        sat: SatelliteElements,
        observer: ObserverLocation,
        centerTimeMillis: Long
    ): List<GroundTrackPoint> {
        val periodMs = ((1440.0 / sat.meanMotionRevPerDay.coerceAtLeast(0.2)) * 60_000.0)
            .toLong()
            .coerceIn(30 * 60_000L, 180 * 60_000L)
        val stepMs = (periodMs / 64L).coerceAtLeast(60_000L)
        val pastSpan = periodMs / 3L
        val futureSpan = periodMs
        val points = ArrayList<GroundTrackPoint>(96)
        var t = centerTimeMillis - pastSpan
        while (t <= centerTimeMillis + futureSpan) {
            val tel = propagate(sat, observer, t)
            points.add(
                GroundTrackPoint(
                    latitudeDeg = tel.latitudeDeg,
                    longitudeDeg = tel.longitudeDeg,
                    isFuture = t >= centerTimeMillis
                )
            )
            t += stepMs
        }
        return points
    }

    fun computeOrbitRing3D(
        sat: SatelliteElements,
        observer: ObserverLocation,
        centerTimeMillis: Long
    ): List<OrbitPoint3D> {
        val periodMs = ((1440.0 / sat.meanMotionRevPerDay.coerceAtLeast(0.2)) * 60_000.0)
            .toLong()
            .coerceIn(30 * 60_000L, 1440 * 60_000L)
        val steps = 72
        val stepMs = periodMs / steps
        val points = ArrayList<OrbitPoint3D>(steps + 1)
        for (idx in 0..steps) {
            val t = centerTimeMillis + idx * stepMs
            val tel = propagate(sat, observer, t)
            points.add(
                OrbitPoint3D(
                    x = tel.ecefXKm / R_EARTH_EQ,
                    y = tel.ecefYKm / R_EARTH_EQ,
                    z = tel.ecefZKm / R_EARTH_EQ,
                    isFuture = idx <= steps / 2
                )
            )
        }
        return points
    }

    fun predictPasses(
        sat: SatelliteElements,
        observer: ObserverLocation,
        startMillis: Long,
        hoursAhead: Int = 24,
        minElevationDeg: Double = 5.0
    ): List<SatellitePass> {
        // Geostationary satellites don't have rise/set passes
        if (sat.meanMotionRevPerDay in 0.95..1.05 && sat.eccentricity < 0.05) {
            return emptyList()
        }
        val endMillis = startMillis + hoursAhead * 3_600_000L
        val stepMs = 60_000L
        val passes = mutableListOf<SatellitePass>()
        var inPass = false
        var aosMillis = 0L
        var aosAz = 0.0
        var maxEl = -90.0
        var maxElMillis = 0L
        var maxAz = 0.0
        var prevT = startMillis
        var prevEl = propagate(sat, observer, startMillis).elevationDeg

        var t = startMillis + stepMs
        while (t <= endMillis) {
            val tel = propagate(sat, observer, t)
            val el = tel.elevationDeg
            if (!inPass && el > 0.0) {
                inPass = true
                // Refine AOS
                aosMillis = if (prevEl <= 0.0) refineHorizonCrossing(sat, observer, prevT, t, true) else t
                aosAz = propagate(sat, observer, aosMillis).azimuthDeg
                maxEl = el
                maxElMillis = t
                maxAz = tel.azimuthDeg
            } else if (inPass) {
                if (el > maxEl) {
                    maxEl = el
                    maxElMillis = t
                    maxAz = tel.azimuthDeg
                }
                if (el <= 0.0) {
                    val losMillis = refineHorizonCrossing(sat, observer, prevT, t, false)
                    val losAz = propagate(sat, observer, losMillis).azimuthDeg
                    if (maxEl >= minElevationDeg) {
                        passes.add(
                            SatellitePass(
                                noradId = sat.noradId,
                                satelliteName = sat.name,
                                aosMillis = aosMillis,
                                maxElMillis = maxElMillis,
                                losMillis = losMillis,
                                maxElevationDeg = maxEl,
                                aosAzimuthDeg = aosAz,
                                maxAzimuthDeg = maxAz,
                                losAzimuthDeg = losAz
                            )
                        )
                    }
                    inPass = false
                    if (passes.size >= 6) break
                }
            }
            prevT = t
            prevEl = el
            t += stepMs
        }
        return passes
    }

    private fun refineHorizonCrossing(
        sat: SatelliteElements,
        observer: ObserverLocation,
        t1: Long,
        t2: Long,
        rising: Boolean
    ): Long {
        var lo = t1
        var hi = t2
        repeat(6) {
            val mid = (lo + hi) / 2L
            val el = propagate(sat, observer, mid).elevationDeg
            if (rising) {
                if (el > 0.0) hi = mid else lo = mid
            } else {
                if (el > 0.0) lo = mid else hi = mid
            }
        }
        return (lo + hi) / 2L
    }

    fun computeGnssStatus(allTelemetry: List<SatelliteTelemetry>): GnssConstellationStatus {
        val gnssAll = allTelemetry.filter { it.satellite.category == SatelliteCategory.GNSS }
        val visible = gnssAll.filter { it.elevationDeg >= 5.0 }.sortedByDescending { it.elevationDeg }
        if (visible.size < 4) {
            val avgEl = if (visible.isEmpty()) 0.0 else visible.map { it.elevationDeg }.average()
            return GnssConstellationStatus(
                visibleCount = visible.size,
                totalTracked = gnssAll.size,
                pdop = 99.9,
                hdop = 99.9,
                vdop = 99.9,
                avgElevationDeg = avgEl,
                qualityLabel = if (visible.isEmpty()) "NO FIX" else "INSUFFICIENT (<4 SV)",
                visibleSatellites = visible
            )
        }

        // Build H^T * H (4x4 symmetric matrix) in ENU coordinates
        val m = Array(4) { DoubleArray(4) }
        for (sat in visible) {
            val elRad = sat.elevationDeg * DEG_TO_RAD
            val azRad = sat.azimuthDeg * DEG_TO_RAD
            val cosEl = cos(elRad)
            val row = doubleArrayOf(
                cosEl * sin(azRad), // East
                cosEl * cos(azRad), // North
                sin(elRad),         // Up
                1.0
            )
            for (r in 0..3) {
                for (c in 0..3) {
                    m[r][c] += row[r] * row[c]
                }
            }
        }

        val inv = invert4x4(m)
        if (inv == null) {
            return GnssConstellationStatus(
                visibleCount = visible.size,
                totalTracked = gnssAll.size,
                pdop = 25.0,
                hdop = 20.0,
                vdop = 15.0,
                avgElevationDeg = visible.map { it.elevationDeg }.average(),
                qualityLabel = "POOR GEOMETRY",
                visibleSatellites = visible
            )
        }

        val hdop = sqrt((inv[0][0] + inv[1][1]).coerceAtLeast(0.01)).coerceAtMost(50.0)
        val vdop = sqrt(inv[2][2].coerceAtLeast(0.01)).coerceAtMost(50.0)
        val pdop = sqrt((inv[0][0] + inv[1][1] + inv[2][2]).coerceAtLeast(0.01)).coerceAtMost(50.0)

        val quality = when {
            pdop <= 2.2 -> "EXCELLENT"
            pdop <= 4.0 -> "GOOD"
            pdop <= 6.5 -> "MODERATE"
            else -> "DEGRADED"
        }

        return GnssConstellationStatus(
            visibleCount = visible.size,
            totalTracked = gnssAll.size,
            pdop = pdop,
            hdop = hdop,
            vdop = vdop,
            avgElevationDeg = visible.map { it.elevationDeg }.average(),
            qualityLabel = quality,
            visibleSatellites = visible
        )
    }

    fun haversineDistanceKm(lat1Deg: Double, lon1Deg: Double, lat2Deg: Double, lon2Deg: Double): Double {
        val dLat = (lat2Deg - lat1Deg) * DEG_TO_RAD
        val dLon = (lon2Deg - lon1Deg) * DEG_TO_RAD
        val a = sin(dLat / 2.0).pow(2.0) +
            cos(lat1Deg * DEG_TO_RAD) * cos(lat2Deg * DEG_TO_RAD) * sin(dLon / 2.0).pow(2.0)
        return 2.0 * R_EARTH_EQ * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    fun solarSubPointLatLon(timestampMillis: Long): Pair<Double, Double> {
        val sunEci = sunUnitVectorEci(timestampMillis)
        val gmst = gmstRadians(timestampMillis)
        val cosG = cos(gmst)
        val sinG = sin(gmst)
        val x = sunEci.first * cosG + sunEci.second * sinG
        val y = -sunEci.first * sinG + sunEci.second * cosG
        val z = sunEci.third
        val lat = asin(z.coerceIn(-1.0, 1.0)) * RAD_TO_DEG
        val lon = atan2(y, x) * RAD_TO_DEG
        return lat to lon
    }

    private fun sunUnitVectorEci(timestampMillis: Long): Triple<Double, Double, Double> {
        val jd = timestampMillis / 86_400_000.0 + 2440587.5
        val n = jd - 2451545.0
        val lDeg = (280.460 + 0.9856474 * n) % 360.0
        val gRad = ((357.528 + 0.9856003 * n) % 360.0) * DEG_TO_RAD
        val lambdaRad = (lDeg + 1.915 * sin(gRad) + 0.020 * sin(2.0 * gRad)) * DEG_TO_RAD
        val epsRad = (23.439 - 0.0000004 * n) * DEG_TO_RAD
        val x = cos(lambdaRad)
        val y = cos(epsRad) * sin(lambdaRad)
        val z = sin(epsRad) * sin(lambdaRad)
        return Triple(x, y, z)
    }

    private fun gmstRadians(timestampMillis: Long): Double {
        val jd = timestampMillis / 86_400_000.0 + 2440587.5
        val d = jd - 2451545.0
        val t = d / 36525.0
        var gmstDeg = 280.46061837 + 360.98564736629 * d + 0.000387933 * t * t
        gmstDeg %= 360.0
        if (gmstDeg < 0.0) gmstDeg += 360.0
        return gmstDeg * DEG_TO_RAD
    }

    private fun ecefToGeodetic(x: Double, y: Double, z: Double): Triple<Double, Double, Double> {
        val lon = atan2(y, x)
        val p = sqrt(x * x + y * y)
        var lat = atan2(z, p * (1.0 - E2_WGS84))
        var alt = 0.0
        repeat(5) {
            val sinLat = sin(lat)
            val n = R_EARTH_EQ / sqrt(1.0 - E2_WGS84 * sinLat * sinLat)
            alt = if (abs(cos(lat)) > 1e-6) p / cos(lat) - n else abs(z) - n * (1.0 - E2_WGS84)
            lat = atan2(z, p * (1.0 - E2_WGS84 * n / (n + alt)))
        }
        return Triple(lat, lon, alt)
    }

    private fun geodeticToEcef(latRad: Double, lonRad: Double, altKm: Double): Triple<Double, Double, Double> {
        val sinLat = sin(latRad)
        val cosLat = cos(latRad)
        val n = R_EARTH_EQ / sqrt(1.0 - E2_WGS84 * sinLat * sinLat)
        val x = (n + altKm) * cosLat * cos(lonRad)
        val y = (n + altKm) * cosLat * sin(lonRad)
        val z = (n * (1.0 - E2_WGS84) + altKm) * sinLat
        return Triple(x, y, z)
    }

    private fun normalizeAngleRad(angle: Double): Double {
        var res = angle % TWO_PI
        if (res < 0.0) res += TWO_PI
        return res
    }

    private fun normalizeLongitudeRad(lon: Double): Double {
        var res = lon
        while (res > PI) res -= TWO_PI
        while (res < -PI) res += TWO_PI
        return res
    }

    private fun invert4x4(matrix: Array<DoubleArray>): Array<DoubleArray>? {
        val a = Array(4) { r -> DoubleArray(8) { c -> if (c < 4) matrix[r][c] else if (c - 4 == r) 1.0 else 0.0 } }
        for (i in 0 until 4) {
            var pivot = i
            for (r in i + 1 until 4) {
                if (abs(a[r][i]) > abs(a[pivot][i])) pivot = r
            }
            val tmp = a[i]
            a[i] = a[pivot]
            a[pivot] = tmp
            val div = a[i][i]
            if (abs(div) < 1e-9) return null
            for (c in 0 until 8) a[i][c] /= div
            for (r in 0 until 4) {
                if (r != i) {
                    val factor = a[r][i]
                    for (c in 0 until 8) {
                        a[r][c] -= factor * a[i][c]
                    }
                }
            }
        }
        return Array(4) { r -> DoubleArray(4) { c -> a[r][c + 4] } }
    }
}
