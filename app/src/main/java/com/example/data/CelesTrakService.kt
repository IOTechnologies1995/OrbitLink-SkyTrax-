package com.example.data

import com.example.domain.OrbitalPropagator
import com.example.domain.SatelliteCategory
import com.example.domain.SatelliteElements
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class CelesTrakGpDto(
    @Json(name = "OBJECT_NAME") val objectName: String?,
    @Json(name = "OBJECT_ID") val objectId: String?,
    @Json(name = "EPOCH") val epoch: String?,
    @Json(name = "MEAN_MOTION") val meanMotion: Double?,
    @Json(name = "ECCENTRICITY") val eccentricity: Double?,
    @Json(name = "INCLINATION") val inclination: Double?,
    @Json(name = "RA_OF_ASC_NODE") val raan: Double?,
    @Json(name = "ARG_OF_PERICENTER") val argPerigee: Double?,
    @Json(name = "MEAN_ANOMALY") val meanAnomaly: Double?,
    @Json(name = "NORAD_CAT_ID") val noradCatId: Int?,
    @Json(name = "BSTAR") val bstar: Double?
)

interface CelesTrakApi {
    @GET("NORAD/elements/gp.php")
    suspend fun fetchGroup(
        @Query("GROUP") group: String,
        @Query("FORMAT") format: String = "json"
    ): List<CelesTrakGpDto>
}

class LiveOrbitalRepository {

    private val api: CelesTrakApi by lazy {
        val client = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        Retrofit.Builder()
            .baseUrl("https://celestrak.org/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(CelesTrakApi::class.java)
    }

    /**
     * Fetches live GP orbital elements from CelesTrak and merges updated epochs/elements
     * into the catalog while preserving rich metadata and offline resilience.
     */
    suspend fun syncLiveCatalog(current: List<SatelliteElements>): Result<List<SatelliteElements>> {
        return try {
            val stations = runCatching { api.fetchGroup("stations") }.getOrDefault(emptyList())
            val gpsOps = runCatching { api.fetchGroup("gps-ops") }.getOrDefault(emptyList())
            val geo = runCatching { api.fetchGroup("geo") }.getOrDefault(emptyList())
            val weather = runCatching { api.fetchGroup("weather") }.getOrDefault(emptyList())

            val liveById = (stations + gpsOps + geo + weather)
                .filter { it.noradCatId != null && it.meanMotion != null }
                .associateBy { it.noradCatId!! }

            if (liveById.isEmpty()) {
                return Result.failure(IllegalStateException("CelesTrak returned no orbital records"))
            }

            val updated = current.map { existing ->
                val dto = liveById[existing.noradId]
                if (dto != null) {
                    val epochIso = dto.epoch ?: existing.epochIso
                    existing.copy(
                        name = dto.objectName?.trim()?.takeIf { it.isNotEmpty() } ?: existing.name,
                        cosparId = dto.objectId?.trim()?.takeIf { it.isNotEmpty() } ?: existing.cosparId,
                        epochIso = epochIso,
                        epochMillis = OrbitalPropagator.parseIsoEpochToMillis(epochIso),
                        inclinationDeg = dto.inclination ?: existing.inclinationDeg,
                        raanDeg = dto.raan ?: existing.raanDeg,
                        eccentricity = dto.eccentricity ?: existing.eccentricity,
                        argPerigeeDeg = dto.argPerigee ?: existing.argPerigeeDeg,
                        meanAnomalyDeg = dto.meanAnomaly ?: existing.meanAnomalyDeg,
                        meanMotionRevPerDay = dto.meanMotion ?: existing.meanMotionRevPerDay,
                        bstar = dto.bstar ?: existing.bstar
                    )
                } else {
                    existing
                }
            }

            // Also append up to 6 notable live satellites not already in seed
            val existingIds = updated.map { it.noradId }.toSet()
            val extra = (stations.take(3) + gpsOps.take(3) + geo.take(3))
                .filter { it.noradCatId != null && it.noradCatId !in existingIds }
                .distinctBy { it.noradCatId }
                .take(6)
                .mapNotNull { dto -> dtoToSatellite(dto) }

            Result.success(updated + extra)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun dtoToSatellite(dto: CelesTrakGpDto): SatelliteElements? {
        val norad = dto.noradCatId ?: return null
        val mm = dto.meanMotion ?: return null
        val epochIso = dto.epoch ?: return null
        val name = dto.objectName?.trim().orEmpty().ifEmpty { "SAT-$norad" }
        val category = when {
            name.contains("GPS", true) || name.contains("GALILEO", true) || name.contains("GLONASS", true) -> SatelliteCategory.GNSS
            mm < 1.2 -> SatelliteCategory.GEO_COMMS
            name.contains("ISS", true) || name.contains("CSS", true) || name.contains("TIANGONG", true) -> SatelliteCategory.SPACE_STATION
            name.contains("NOAA", true) || name.contains("METEOR", true) || name.contains("GOES", true) -> SatelliteCategory.WEATHER
            else -> SatelliteCategory.BROADBAND
        }
        return SatelliteElements(
            noradId = norad,
            cosparId = dto.objectId ?: "LIVE-GP",
            name = name,
            operator = "CelesTrak Live GP",
            country = "Global",
            category = category,
            description = "Live orbital GP element synced directly from CelesTrak catalog.",
            downlinkFreqMhz = if (category == SatelliteCategory.GEO_COMMS) 11700.0 else 1575.42,
            orbitalBand = if (category == SatelliteCategory.GEO_COMMS) "Ku-Band" else "Telemetry / L-Band",
            epochIso = epochIso,
            epochMillis = OrbitalPropagator.parseIsoEpochToMillis(epochIso),
            inclinationDeg = dto.inclination ?: 0.0,
            raanDeg = dto.raan ?: 0.0,
            eccentricity = dto.eccentricity ?: 0.0001,
            argPerigeeDeg = dto.argPerigee ?: 0.0,
            meanAnomalyDeg = dto.meanAnomaly ?: 0.0,
            meanMotionRevPerDay = mm,
            bstar = dto.bstar ?: 0.0,
            tleLine1 = "GP LIVE NORAD $norad EPOCH $epochIso",
            tleLine2 = "INC ${dto.inclination ?: 0.0} RAAN ${dto.raan ?: 0.0} MM $mm"
        )
    }
}
