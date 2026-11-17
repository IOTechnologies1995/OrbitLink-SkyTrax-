package com.example.data

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Vibrator
import android.os.VibrationEffect
import android.os.Build
import com.example.domain.DeviceOrientation
import com.example.domain.ObserverLocation
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.atan2

class DishSensorController(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotationSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magnetSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    private val _orientation = MutableStateFlow(
        DeviceOrientation(
            hasHardwareSensors = rotationSensor != null || (accelSensor != null && magnetSensor != null),
            accuracyLabel = if (rotationSensor != null) "ROTATION VECTOR READY" else if (accelSensor != null && magnetSensor != null) "MAG+ACCEL READY" else "NO COMPASS SENSOR"
        )
    )
    val orientation: StateFlow<DeviceOrientation> = _orientation.asStateFlow()

    private val rotationMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private val accelValues = FloatArray(3)
    private val magnetValues = FloatArray(3)
    private var hasAccel = false
    private var hasMagnet = false

    private var smoothAz = 0.0
    private var smoothPitch = 0.0
    private var smoothRoll = 0.0
    private var initialized = false

    fun start() {
        if (rotationSensor != null) {
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_UI)
        } else if (accelSensor != null && magnetSensor != null) {
            sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI)
            sensorManager.registerListener(this, magnetSensor, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                updateOrientationFromMatrix(rotationMatrix)
            }
            Sensor.TYPE_ACCELEROMETER -> {
                System.arraycopy(event.values, 0, accelValues, 0, 3)
                hasAccel = true
                if (hasMagnet && SensorManager.getRotationMatrix(rotationMatrix, null, accelValues, magnetValues)) {
                    updateOrientationFromMatrix(rotationMatrix)
                }
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                System.arraycopy(event.values, 0, magnetValues, 0, 3)
                hasMagnet = true
                if (hasAccel && SensorManager.getRotationMatrix(rotationMatrix, null, accelValues, magnetValues)) {
                    updateOrientationFromMatrix(rotationMatrix)
                }
            }
        }
    }

    private fun updateOrientationFromMatrix(matrix: FloatArray) {
        // Remap so pointing top edge of phone toward sky horizon tracks azimuth & elevation naturally
        SensorManager.remapCoordinateSystem(
            matrix,
            SensorManager.AXIS_X,
            SensorManager.AXIS_Z,
            remappedMatrix
        )
        SensorManager.getOrientation(remappedMatrix, orientationAngles)

        var rawAz = Math.toDegrees(orientationAngles[0].toDouble())
        if (rawAz < 0.0) rawAz += 360.0

        // When remapped (X, Z), pitch (-90..+90) maps upward tilt nicely
        val rawElev = (-Math.toDegrees(orientationAngles[1].toDouble())).coerceIn(-90.0, 90.0)
        val rawRoll = Math.toDegrees(orientationAngles[2].toDouble()).coerceIn(-90.0, 90.0)

        if (!initialized) {
            smoothAz = rawAz
            smoothPitch = rawElev
            smoothRoll = rawRoll
            initialized = true
        } else {
            val alpha = 0.22
            smoothAz = smoothAngleDeg(smoothAz, rawAz, alpha)
            smoothPitch = smoothPitch + alpha * (rawElev - smoothPitch)
            smoothRoll = smoothRoll + alpha * (rawRoll - smoothRoll)
        }

        _orientation.value = _orientation.value.copy(
            azimuthDeg = smoothAz,
            pitchDeg = smoothPitch,
            rollDeg = smoothRoll,
            hasHardwareSensors = true
        )
    }

    private fun smoothAngleDeg(prev: Double, target: Double, alpha: Double): Double {
        var diff = target - prev
        while (diff > 180.0) diff -= 360.0
        while (diff < -180.0) diff += 360.0
        var next = prev + alpha * diff
        if (next < 0.0) next += 360.0
        if (next >= 360.0) next -= 360.0
        return next
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        val label = when (accuracy) {
            SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> "HIGH PRECISION"
            SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> "MEDIUM PRECISION"
            SensorManager.SENSOR_STATUS_ACCURACY_LOW -> "LOW (CALIBRATE FIGURE-8)"
            else -> "UNRELIABLE"
        }
        _orientation.value = _orientation.value.copy(accuracyLabel = label)
    }

    @Suppress("DEPRECATION")
    fun triggerLockPulse() {
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            vibrator.vibrate(45L)
        }
    }
}

class GpsLocationHelper(private val context: Context) {

    private val fusedClient by lazy { LocationServices.getFusedLocationProviderClient(context) }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(): Result<ObserverLocation> {
        return suspendCancellableCoroutine { cont ->
            val cts = CancellationTokenSource()
            fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                .addOnSuccessListener { loc ->
                    if (loc != null) {
                        cont.resume(
                            Result.success(
                                ObserverLocation(
                                    name = "GPS Ground Station",
                                    latitudeDeg = loc.latitude,
                                    longitudeDeg = loc.longitude,
                                    altitudeMeters = loc.altitude,
                                    isGps = true
                                )
                            )
                        )
                    } else {
                        fusedClient.lastLocation
                            .addOnSuccessListener { last ->
                                if (last != null) {
                                    cont.resume(
                                        Result.success(
                                            ObserverLocation(
                                                name = "GPS Ground Station",
                                                latitudeDeg = last.latitude,
                                                longitudeDeg = last.longitude,
                                                altitudeMeters = last.altitude,
                                                isGps = true
                                            )
                                        )
                                    )
                                } else {
                                    cont.resume(Result.failure(IllegalStateException("GPS location unavailable")))
                                }
                            }
                            .addOnFailureListener { err ->
                                cont.resume(Result.failure(err))
                            }
                    }
                }
                .addOnFailureListener { err ->
                    cont.resume(Result.failure(err))
                }
            cont.invokeOnCancellation { cts.cancel() }
        }
    }
}
