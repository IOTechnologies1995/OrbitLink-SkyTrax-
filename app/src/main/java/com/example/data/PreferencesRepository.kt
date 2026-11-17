package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AlertRuleType
import com.example.domain.ObserverLocation
import com.example.domain.PositionAlertRule
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.orbitDataStore: DataStore<Preferences> by preferencesDataStore(name = "orbit_link_prefs")

@JsonClass(generateAdapter = true)
data class AlertRuleDto(
    val id: String,
    val title: String,
    val type: String,
    val targetNoradId: Int?,
    val thresholdValue: Double,
    val targetLat: Double?,
    val targetLon: Double?,
    val radiusKm: Double?,
    val enabled: Boolean
)

class PreferencesRepository(private val context: Context) {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val ruleListType = Types.newParameterizedType(List::class.java, AlertRuleDto::class.java)
    private val rulesAdapter = moshi.adapter<List<AlertRuleDto>>(ruleListType)

    private object Keys {
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val SYSTEM_NOTIFICATIONS = booleanPreferencesKey("system_notifications")
        val OBS_NAME = stringPreferencesKey("obs_name")
        val OBS_LAT = doublePreferencesKey("obs_lat")
        val OBS_LON = doublePreferencesKey("obs_lon")
        val OBS_ALT = doublePreferencesKey("obs_alt")
        val OBS_IS_GPS = booleanPreferencesKey("obs_is_gps")
        val PINNED_IDS = stringSetPreferencesKey("pinned_norad_ids")
        val ALERT_RULES_JSON = stringPreferencesKey("alert_rules_json")
    }

    val defaultAlertRules = listOf(
        PositionAlertRule(
            id = "rule_iss_pass",
            title = "ISS (ZARYA) Overhead Pass",
            type = AlertRuleType.PASS_ELEVATION,
            targetNoradId = 25544,
            thresholdValue = 15.0,
            enabled = true
        ),
        PositionAlertRule(
            id = "rule_geofence_na",
            title = "ISS North America Sector Entry",
            type = AlertRuleType.GEOFENCE_ENTRY,
            targetNoradId = 25544,
            thresholdValue = 0.0,
            targetLat = 39.8,
            targetLon = -98.5,
            radiusKm = 2400.0,
            enabled = true
        ),
        PositionAlertRule(
            id = "rule_gnss_dop",
            title = "Global Positioning PDOP Threshold",
            type = AlertRuleType.GNSS_DOP_DROP,
            targetNoradId = null,
            thresholdValue = 5.0,
            enabled = true
        )
    )

    val isDarkMode: Flow<Boolean> = context.orbitDataStore.data.map { prefs ->
        prefs[Keys.DARK_MODE] ?: true
    }

    val systemNotificationsEnabled: Flow<Boolean> = context.orbitDataStore.data.map { prefs ->
        prefs[Keys.SYSTEM_NOTIFICATIONS] ?: false
    }

    val observerLocation: Flow<ObserverLocation> = context.orbitDataStore.data.map { prefs ->
        ObserverLocation(
            name = prefs[Keys.OBS_NAME] ?: "San Francisco Ground Stn",
            latitudeDeg = prefs[Keys.OBS_LAT] ?: 37.7749,
            longitudeDeg = prefs[Keys.OBS_LON] ?: -122.4194,
            altitudeMeters = prefs[Keys.OBS_ALT] ?: 25.0,
            isGps = prefs[Keys.OBS_IS_GPS] ?: false
        )
    }

    val pinnedNoradIds: Flow<Set<Int>> = context.orbitDataStore.data.map { prefs ->
        val raw = prefs[Keys.PINNED_IDS]
        if (raw == null) {
            setOf(25544, 48274, 41866, 51850)
        } else {
            raw.mapNotNull { it.toIntOrNull() }.toSet()
        }
    }

    val alertRules: Flow<List<PositionAlertRule>> = context.orbitDataStore.data.map { prefs ->
        val json = prefs[Keys.ALERT_RULES_JSON]
        if (json.isNullOrBlank()) {
            defaultAlertRules
        } else {
            runCatching {
                rulesAdapter.fromJson(json)?.map { dto ->
                    PositionAlertRule(
                        id = dto.id,
                        title = dto.title,
                        type = AlertRuleType.valueOf(dto.type),
                        targetNoradId = dto.targetNoradId,
                        thresholdValue = dto.thresholdValue,
                        targetLat = dto.targetLat,
                        targetLon = dto.targetLon,
                        radiusKm = dto.radiusKm,
                        enabled = dto.enabled
                    )
                }
            }.getOrNull() ?: defaultAlertRules
        }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.orbitDataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun setSystemNotificationsEnabled(enabled: Boolean) {
        context.orbitDataStore.edit { it[Keys.SYSTEM_NOTIFICATIONS] = enabled }
    }

    suspend fun setObserverLocation(location: ObserverLocation) {
        context.orbitDataStore.edit { prefs ->
            prefs[Keys.OBS_NAME] = location.name
            prefs[Keys.OBS_LAT] = location.latitudeDeg
            prefs[Keys.OBS_LON] = location.longitudeDeg
            prefs[Keys.OBS_ALT] = location.altitudeMeters
            prefs[Keys.OBS_IS_GPS] = location.isGps
        }
    }

    suspend fun togglePinnedSatellite(noradId: Int) {
        context.orbitDataStore.edit { prefs ->
            val current = prefs[Keys.PINNED_IDS]?.toMutableSet()
                ?: mutableSetOf("25544", "48274", "41866", "51850")
            val key = noradId.toString()
            if (current.contains(key)) current.remove(key) else current.add(key)
            prefs[Keys.PINNED_IDS] = current
        }
    }

    suspend fun saveAlertRules(rules: List<PositionAlertRule>) {
        val dtos = rules.map {
            AlertRuleDto(
                id = it.id,
                title = it.title,
                type = it.type.name,
                targetNoradId = it.targetNoradId,
                thresholdValue = it.thresholdValue,
                targetLat = it.targetLat,
                targetLon = it.targetLon,
                radiusKm = it.radiusKm,
                enabled = it.enabled
            )
        }
        val json = rulesAdapter.toJson(dtos)
        context.orbitDataStore.edit { it[Keys.ALERT_RULES_JSON] = json }
    }
}
