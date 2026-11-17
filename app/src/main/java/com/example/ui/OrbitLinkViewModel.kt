package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AlertNotificationHelper
import com.example.data.DishSensorController
import com.example.data.GpsLocationHelper
import com.example.data.LiveOrbitalRepository
import com.example.data.PreferencesRepository
import com.example.data.SeedSatelliteCatalog
import com.example.domain.AlertEvent
import com.example.domain.AlertRuleType
import com.example.domain.AlertSeverity
import com.example.domain.DeviceOrientation
import com.example.domain.GnssConstellationStatus
import com.example.domain.GroundTrackPoint
import com.example.domain.ObserverLocation
import com.example.domain.OrbitPoint3D
import com.example.domain.OrbitalPropagator
import com.example.domain.PositionAlertRule
import com.example.domain.SatelliteCategory
import com.example.domain.SatelliteElements
import com.example.domain.SatellitePass
import com.example.domain.SatelliteTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class OrbitViewMode {
    MAP_2D,
    GLOBE_3D
}

data class OrbitLinkUiState(
    val isDarkMode: Boolean = true,
    val systemNotificationsEnabled: Boolean = false,
    val currentTimeMillis: Long = System.currentTimeMillis(),
    val observer: ObserverLocation = ObserverLocation(
        name = "San Francisco Ground Stn",
        latitudeDeg = 37.7749,
        longitudeDeg = -122.4194,
        altitudeMeters = 25.0
    ),
    val catalog: List<SatelliteElements> = SeedSatelliteCatalog.satellites,
    val telemetryList: List<SatelliteTelemetry> = emptyList(),
    val selectedNoradId: Int = 25544,
    val dishTargetNoradId: Int = 41866,
    val pinnedNoradIds: Set<Int> = setOf(25544, 48274, 41866, 51850),
    val selectedCategoryFilter: SatelliteCategory? = null,
    val orbitViewMode: OrbitViewMode = OrbitViewMode.MAP_2D,
    val groundTrack: List<GroundTrackPoint> = emptyList(),
    val orbitRing3D: List<OrbitPoint3D> = emptyList(),
    val solarSubPoint: Pair<Double, Double> = 0.0 to 0.0,
    val selectedPasses: List<SatellitePass> = emptyList(),
    val upcomingAllPasses: List<SatellitePass> = emptyList(),
    val gnssStatus: GnssConstellationStatus = GnssConstellationStatus(
        visibleCount = 0,
        totalTracked = 0,
        pdop = 0.0,
        hdop = 0.0,
        vdop = 0.0,
        avgElevationDeg = 0.0,
        qualityLabel = "INIT",
        visibleSatellites = emptyList()
    ),
    val alertRules: List<PositionAlertRule> = emptyList(),
    val alertEvents: List<AlertEvent> = emptyList(),
    val activeBannerAlert: AlertEvent? = null,
    val isSyncingTle: Boolean = false,
    val syncStatusMessage: String = "Built-in Ephemeris Active",
    val isFetchingGps: Boolean = false,
    val infoSheetNoradId: Int? = null,
    val showObserverDialog: Boolean = false,
    val deviceOrientation: DeviceOrientation = DeviceOrientation(),
    val useManualGimbal: Boolean = false,
    val manualAzimuthDeg: Double = 140.0,
    val manualElevationDeg: Double = 35.0,
    val manualSkewDeg: Double = -12.0
) {
    val selectedTelemetry: SatelliteTelemetry?
        get() = telemetryList.find { it.satellite.noradId == selectedNoradId }
            ?: telemetryList.firstOrNull()

    val dishTargetTelemetry: SatelliteTelemetry?
        get() = telemetryList.find { it.satellite.noradId == dishTargetNoradId }
            ?: telemetryList.firstOrNull { it.satellite.category == SatelliteCategory.GEO_COMMS }
            ?: telemetryList.firstOrNull()

    val infoSheetTelemetry: SatelliteTelemetry?
        get() = infoSheetNoradId?.let { id -> telemetryList.find { it.satellite.noradId == id } }
}

class OrbitLinkViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = PreferencesRepository(application)
    private val liveRepo = LiveOrbitalRepository()
    private val gpsHelper = GpsLocationHelper(application)
    private val notificationHelper = AlertNotificationHelper(application)
    val sensorController = DishSensorController(application)

    private val _uiState = MutableStateFlow(OrbitLinkUiState())
    val uiState: StateFlow<OrbitLinkUiState> = _uiState.asStateFlow()

    private val lastAlertTriggerMillis = mutableMapOf<String, Long>()
    private var lastPassScanMillis = 0L
    private var lastTrackNoradId = -1
    private var lastTrackComputeMillis = 0L

    init {
        notificationHelper.ensureChannel()

        // Observe persisted preferences
        viewModelScope.launch {
            combine(
                prefsRepo.isDarkMode,
                prefsRepo.systemNotificationsEnabled,
                prefsRepo.observerLocation,
                prefsRepo.pinnedNoradIds,
                prefsRepo.alertRules
            ) { dark, sysNotif, obs, pinned, rules ->
                Tuple5(dark, sysNotif, obs, pinned, rules)
            }.collect { (dark, sysNotif, obs, pinned, rules) ->
                val observerChanged = obs != _uiState.value.observer
                _uiState.update {
                    it.copy(
                        isDarkMode = dark,
                        systemNotificationsEnabled = sysNotif,
                        observer = obs,
                        pinnedNoradIds = pinned,
                        alertRules = rules
                    )
                }
                if (observerChanged) {
                    lastPassScanMillis = 0L
                }
            }
        }

        // Observe hardware dish sensors
        viewModelScope.launch {
            sensorController.orientation.collect { orient ->
                _uiState.update { state ->
                    state.copy(
                        deviceOrientation = orient,
                        useManualGimbal = state.useManualGimbal || !orient.hasHardwareSensors
                    )
                }
            }
        }

        // Real-time 1 Hz orbital propagation ticker
        viewModelScope.launch {
            while (isActive) {
                tickPropagation()
                delay(1000L)
            }
        }
    }

    private suspend fun tickPropagation() {
        val now = System.currentTimeMillis()
        val state = _uiState.value
        val catalog = state.catalog
        val observer = state.observer
        val selectedId = state.selectedNoradId

        val computed = withContext(Dispatchers.Default) {
            val telemetry = catalog.map { sat ->
                OrbitalPropagator.propagate(sat, observer, now)
            }
            val gnss = OrbitalPropagator.computeGnssStatus(telemetry)
            val solar = OrbitalPropagator.solarSubPointLatLon(now)

            val selectedSat = catalog.find { it.noradId == selectedId } ?: catalog.first()
            val shouldRecomputeTrack =
                selectedSat.noradId != lastTrackNoradId || (now - lastTrackComputeMillis > 15_000L)
            val groundTrack = if (shouldRecomputeTrack || state.groundTrack.isEmpty()) {
                OrbitalPropagator.computeGroundTrack(selectedSat, observer, now)
            } else {
                state.groundTrack
            }
            val ring3d = if (shouldRecomputeTrack || state.orbitRing3D.isEmpty()) {
                OrbitalPropagator.computeOrbitRing3D(selectedSat, observer, now)
            } else {
                state.orbitRing3D
            }
            if (shouldRecomputeTrack) {
                lastTrackNoradId = selectedSat.noradId
                lastTrackComputeMillis = now
            }

            val shouldScanPasses = (now - lastPassScanMillis > 60_000L) || state.upcomingAllPasses.isEmpty()
            val selectedPasses = if (shouldRecomputeTrack || shouldScanPasses) {
                OrbitalPropagator.predictPasses(selectedSat, observer, now, hoursAhead = 24, minElevationDeg = 5.0)
            } else {
                state.selectedPasses
            }
            val allUpcomingPasses = if (shouldScanPasses) {
                lastPassScanMillis = now
                catalog
                    .filter { it.category != SatelliteCategory.GEO_COMMS && it.category != SatelliteCategory.GNSS }
                    .flatMap { sat ->
                        OrbitalPropagator.predictPasses(sat, observer, now, hoursAhead = 12, minElevationDeg = 10.0)
                    }
                    .sortedBy { it.aosMillis }
                    .take(12)
            } else {
                state.upcomingAllPasses
            }

            PropagationResult(
                telemetry = telemetry,
                gnss = gnss,
                solar = solar,
                groundTrack = groundTrack,
                ring3d = ring3d,
                selectedPasses = selectedPasses,
                allPasses = allUpcomingPasses
            )
        }

        val triggeredAlerts = evaluateAlerts(
            rules = state.alertRules,
            telemetry = computed.telemetry,
            gnss = computed.gnss,
            now = now
        )

        _uiState.update { current ->
            val updatedEvents = if (triggeredAlerts.isNotEmpty()) {
                (triggeredAlerts + current.alertEvents).distinctBy { it.id }.take(30)
            } else {
                current.alertEvents
            }
            current.copy(
                currentTimeMillis = now,
                telemetryList = computed.telemetry,
                gnssStatus = computed.gnss,
                solarSubPoint = computed.solar,
                groundTrack = computed.groundTrack,
                orbitRing3D = computed.ring3d,
                selectedPasses = computed.selectedPasses,
                upcomingAllPasses = computed.allPasses,
                alertEvents = updatedEvents,
                activeBannerAlert = triggeredAlerts.firstOrNull() ?: current.activeBannerAlert
            )
        }

        if (state.systemNotificationsEnabled) {
            triggeredAlerts.forEach { notificationHelper.postAlert(it) }
        }
    }

    private fun evaluateAlerts(
        rules: List<PositionAlertRule>,
        telemetry: List<SatelliteTelemetry>,
        gnss: GnssConstellationStatus,
        now: Long
    ): List<AlertEvent> {
        val newlyTriggered = mutableListOf<AlertEvent>()
        val cooldownMs = 120_000L

        for (rule in rules) {
            if (!rule.enabled) continue
            val lastFired = lastAlertTriggerMillis[rule.id] ?: 0L
            if (now - lastFired < cooldownMs) continue

            when (rule.type) {
                AlertRuleType.PASS_ELEVATION -> {
                    val satTel = telemetry.find { it.satellite.noradId == rule.targetNoradId } ?: continue
                    if (satTel.elevationDeg >= rule.thresholdValue) {
                        lastAlertTriggerMillis[rule.id] = now
                        newlyTriggered.add(
                            AlertEvent(
                                id = "${rule.id}_$now",
                                ruleId = rule.id,
                                title = "OVERHEAD PASS: ${satTel.satellite.name}",
                                message = "Elevation ${"%.1f".format(satTel.elevationDeg)}° • Az ${"%.0f".format(satTel.azimuthDeg)}° • Range ${"%.0f".format(satTel.slantRangeKm)} km",
                                timestampMillis = now,
                                satelliteNoradId = satTel.satellite.noradId,
                                severity = AlertSeverity.CRITICAL
                            )
                        )
                    }
                }
                AlertRuleType.GEOFENCE_ENTRY -> {
                    val satTel = telemetry.find { it.satellite.noradId == rule.targetNoradId } ?: continue
                    val tLat = rule.targetLat ?: continue
                    val tLon = rule.targetLon ?: continue
                    val radius = rule.radiusKm ?: 1500.0
                    val dist = OrbitalPropagator.haversineDistanceKm(
                        satTel.latitudeDeg,
                        satTel.longitudeDeg,
                        tLat,
                        tLon
                    )
                    if (dist <= radius) {
                        lastAlertTriggerMillis[rule.id] = now
                        newlyTriggered.add(
                            AlertEvent(
                                id = "${rule.id}_$now",
                                ruleId = rule.id,
                                title = "SECTOR ENTRY: ${satTel.satellite.name}",
                                message = "${"%.0f".format(dist)} km from target (${"%.1f".format(satTel.latitudeDeg)}°, ${"%.1f".format(satTel.longitudeDeg)}°)",
                                timestampMillis = now,
                                satelliteNoradId = satTel.satellite.noradId,
                                severity = AlertSeverity.NOTICE
                            )
                        )
                    }
                }
                AlertRuleType.GNSS_DOP_DROP -> {
                    if (gnss.pdop > rule.thresholdValue || gnss.visibleCount < 4) {
                        lastAlertTriggerMillis[rule.id] = now
                        newlyTriggered.add(
                            AlertEvent(
                                id = "${rule.id}_$now",
                                ruleId = rule.id,
                                title = "GNSS POSITIONING ALERT",
                                message = "PDOP ${"%.1f".format(gnss.pdop)} • ${gnss.visibleCount} GNSS satellites above 5° mask (${gnss.qualityLabel})",
                                timestampMillis = now,
                                satelliteNoradId = null,
                                severity = AlertSeverity.CRITICAL
                            )
                        )
                    }
                }
            }
        }
        return newlyTriggered
    }

    fun toggleDarkMode() {
        val next = !_uiState.value.isDarkMode
        viewModelScope.launch { prefsRepo.setDarkMode(next) }
    }

    fun setSystemNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSystemNotificationsEnabled(enabled) }
    }

    fun selectSatellite(noradId: Int) {
        _uiState.update { it.copy(selectedNoradId = noradId) }
        lastTrackNoradId = -1
        viewModelScope.launch { tickPropagation() }
    }

    fun selectDishTarget(noradId: Int) {
        _uiState.update { it.copy(dishTargetNoradId = noradId) }
    }

    fun openSatelliteInfo(noradId: Int) {
        selectSatellite(noradId)
        _uiState.update { it.copy(infoSheetNoradId = noradId) }
    }

    fun closeSatelliteInfo() {
        _uiState.update { it.copy(infoSheetNoradId = null) }
    }

    fun setOrbitViewMode(mode: OrbitViewMode) {
        _uiState.update { it.copy(orbitViewMode = mode) }
    }

    fun setCategoryFilter(category: SatelliteCategory?) {
        _uiState.update { it.copy(selectedCategoryFilter = category) }
    }

    fun togglePinSatellite(noradId: Int) {
        viewModelScope.launch { prefsRepo.togglePinnedSatellite(noradId) }
    }

    fun dismissBannerAlert() {
        _uiState.update { it.copy(activeBannerAlert = null) }
    }

    fun setObserverDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(showObserverDialog = visible) }
    }

    fun updateObserverLocation(location: ObserverLocation) {
        viewModelScope.launch {
            prefsRepo.setObserverLocation(location)
            _uiState.update { it.copy(showObserverDialog = false) }
            lastPassScanMillis = 0L
            tickPropagation()
        }
    }

    fun fetchGpsObserverLocation() {
        viewModelScope.launch {
            _uiState.update { it.copy(isFetchingGps = true) }
            val result = gpsHelper.fetchCurrentLocation()
            result.onSuccess { loc ->
                prefsRepo.setObserverLocation(loc)
                lastPassScanMillis = 0L
                _uiState.update { it.copy(isFetchingGps = false, showObserverDialog = false) }
                tickPropagation()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isFetchingGps = false,
                        syncStatusMessage = "GPS unavailable: ${err.localizedMessage ?: "Use manual coordinates"}"
                    )
                }
            }
        }
    }

    fun syncLiveTleCatalog() {
        if (_uiState.value.isSyncingTle) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingTle = true, syncStatusMessage = "Syncing CelesTrak GP...") }
            val result = withContext(Dispatchers.IO) {
                liveRepo.syncLiveCatalog(_uiState.value.catalog)
            }
            result.onSuccess { updated ->
                lastTrackNoradId = -1
                lastPassScanMillis = 0L
                _uiState.update {
                    it.copy(
                        catalog = updated,
                        isSyncingTle = false,
                        syncStatusMessage = "Live CelesTrak GP Synced (${updated.size} sats)"
                    )
                }
                tickPropagation()
            }.onFailure {
                _uiState.update {
                    it.copy(
                        isSyncingTle = false,
                        syncStatusMessage = "Offline Ephemeris Active (${it.catalog.size} sats)"
                    )
                }
            }
        }
    }

    fun toggleAlertRule(ruleId: String) {
        val updated = _uiState.value.alertRules.map {
            if (it.id == ruleId) it.copy(enabled = !it.enabled) else it
        }
        viewModelScope.launch { prefsRepo.saveAlertRules(updated) }
    }

    fun deleteAlertRule(ruleId: String) {
        val updated = _uiState.value.alertRules.filterNot { it.id == ruleId }
        viewModelScope.launch { prefsRepo.saveAlertRules(updated) }
    }

    fun addAlertRule(
        title: String,
        type: AlertRuleType,
        targetNoradId: Int?,
        thresholdValue: Double,
        targetLat: Double? = null,
        targetLon: Double? = null,
        radiusKm: Double? = null
    ) {
        val newRule = PositionAlertRule(
            id = "rule_${UUID.randomUUID().toString().take(8)}",
            title = title,
            type = type,
            targetNoradId = targetNoradId,
            thresholdValue = thresholdValue,
            targetLat = targetLat,
            targetLon = targetLon,
            radiusKm = radiusKm,
            enabled = true
        )
        val updated = _uiState.value.alertRules + newRule
        viewModelScope.launch {
            prefsRepo.saveAlertRules(updated)
            tickPropagation()
        }
    }

    fun triggerTestGlobalAlert(sat: SatelliteTelemetry) {
        val now = System.currentTimeMillis()
        val testEvent = AlertEvent(
            id = "test_$now",
            ruleId = "manual_test",
            title = "POSITION LOCK: ${sat.satellite.name}",
            message = "Sub-point ${"%.2f".format(sat.latitudeDeg)}°, ${"%.2f".format(sat.longitudeDeg)}° • Alt ${"%.0f".format(sat.altitudeKm)} km • Az ${"%.0f".format(sat.azimuthDeg)}°",
            timestampMillis = now,
            satelliteNoradId = sat.satellite.noradId,
            severity = AlertSeverity.CRITICAL
        )
        _uiState.update {
            it.copy(
                alertEvents = (listOf(testEvent) + it.alertEvents).take(30),
                activeBannerAlert = testEvent
            )
        }
        if (_uiState.value.systemNotificationsEnabled) {
            notificationHelper.postAlert(testEvent)
        }
    }

    fun setManualGimbalEnabled(enabled: Boolean) {
        _uiState.update { it.copy(useManualGimbal = enabled) }
    }

    fun updateManualGimbal(az: Double, el: Double, skew: Double) {
        _uiState.update {
            it.copy(
                manualAzimuthDeg = az,
                manualElevationDeg = el,
                manualSkewDeg = skew
            )
        }
    }

    fun triggerDishLockHaptic() {
        sensorController.triggerLockPulse()
    }

    private data class PropagationResult(
        val telemetry: List<SatelliteTelemetry>,
        val gnss: GnssConstellationStatus,
        val solar: Pair<Double, Double>,
        val groundTrack: List<GroundTrackPoint>,
        val ring3d: List<OrbitPoint3D>,
        val selectedPasses: List<SatellitePass>,
        val allPasses: List<SatellitePass>
    )

    private data class Tuple5<A, B, C, D, E>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
        val fifth: E
    )
}
