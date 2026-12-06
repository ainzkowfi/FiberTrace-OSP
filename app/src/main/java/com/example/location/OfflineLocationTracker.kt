package com.example.location

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import com.example.geo.GeoMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

data class GpsTelemetry(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Float = 0f,
    val speedMps: Float = 0f,
    val bearingDegrees: Float = 0f,
    val compassBearingDegrees: Float = 0f,
    val hasGpsFix: Boolean = false,
    val provider: String = "GPS",
    val updatedAtMillis: Long = 0L,
    val isStationary: Boolean = false
) {
    val effectiveBearing: Float
        get() = if (!isStationary && speedMps > 1.2f && bearingDegrees > 0f) {
            bearingDegrees
        } else {
            compassBearingDegrees
        }
}

data class RawLocationSample(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val speedMps: Float,
    val bearingDegrees: Float,
    val hasBearing: Boolean,
    val provider: String,
    val timestampMs: Long
)

/**
 * Pure Kotlin GNSS fix stabilizer:
 * - Gates out coarse network fixes while a recent GPS/Fused fix is active.
 * - Rejects sudden high-accuracy-error spikes and unconfirmed teleport glitches.
 * - Locks coordinates inside an adaptive stationary deadband (>= 1.8m) so 0.5m-1.5m
 *   standing multipath sway produces zero visual puck jitter while refining a hidden
 *   accuracy-weighted centroid in the background.
 * - Switches smoothly to velocity-adaptive EMA tracking as soon as real movement starts.
 */
class GpsStabilizer {

    private var hasFix = false
    private var outputLat = 0.0
    private var outputLng = 0.0
    private var outputAccuracy = 0f
    private var outputSpeed = 0f
    private var outputBearing = 0f
    private var outputProvider = "GPS"
    private var isStationary = false

    private var centroidLat = 0.0
    private var centroidLng = 0.0
    private var stationaryCount = 0

    private var lastNonNetworkMs = 0L
    private var lastAcceptedMs = 0L
    private var pendingJumpSample: RawLocationSample? = null

    fun process(sample: RawLocationSample): GpsTelemetry? {
        val isNetwork = sample.provider.equals("network", ignoreCase = true)

        if (!hasFix) {
            hasFix = true
            outputLat = sample.latitude
            outputLng = sample.longitude
            centroidLat = sample.latitude
            centroidLng = sample.longitude
            outputAccuracy = sample.accuracyMeters
            outputSpeed = if (sample.speedMps < 0.7f) 0f else sample.speedMps
            outputBearing = if (sample.hasBearing) sample.bearingDegrees else 0f
            outputProvider = sample.provider
            isStationary = sample.speedMps < 0.85f
            stationaryCount = if (isStationary) 1 else 0
            lastAcceptedMs = sample.timestampMs
            if (!isNetwork) lastNonNetworkMs = sample.timestampMs
            return snapshot(sample.timestampMs)
        }

        // Gate coarse network fixes whenever a fresh GPS/Fused fix is available
        if (isNetwork && (sample.timestampMs - lastNonNetworkMs) < NETWORK_GATE_WINDOW_MS) {
            val netTooCoarse = sample.accuracyMeters <= 0f ||
                sample.accuracyMeters > maxOf(outputAccuracy * 1.5f, 12f)
            if (netTooCoarse) {
                return null
            }
        }

        val dtMs = (sample.timestampMs - lastAcceptedMs).coerceAtLeast(0L)

        // Reject extreme noisy outliers if we already hold a fresh, cleaner lock
        if (dtMs < OUTLIER_GATE_WINDOW_MS &&
            sample.accuracyMeters > 0f &&
            outputAccuracy > 0f &&
            sample.accuracyMeters > maxOf(outputAccuracy * 3.5f, 45f)
        ) {
            return null
        }

        val distFromOutput = GeoMath.haversineMeters(
            outputLat,
            outputLng,
            sample.latitude,
            sample.longitude
        )

        // Reject single-frame multipath teleport jumps (> 60m with mediocre accuracy) unless confirmed
        if (dtMs in 1L..4_000L &&
            distFromOutput > 60.0 &&
            sample.speedMps < 4.0f &&
            sample.accuracyMeters > 12f
        ) {
            val prevPending = pendingJumpSample
            if (prevPending == null ||
                GeoMath.haversineMeters(
                    prevPending.latitude,
                    prevPending.longitude,
                    sample.latitude,
                    sample.longitude
                ) > 25.0
            ) {
                pendingJumpSample = sample
                return null
            }
        }
        pendingJumpSample = null

        val effectiveAcc = if (sample.accuracyMeters > 0f) sample.accuracyMeters else outputAccuracy
        val deadbandMeters = if (effectiveAcc > 0f) {
            (effectiveAcc * 0.30).coerceIn(MIN_DEADBAND_METERS, MAX_DEADBAND_METERS)
        } else {
            2.0
        }

        val centroidDistBefore = GeoMath.haversineMeters(outputLat, outputLng, centroidLat, centroidLng)

        // Stationary state: sample sits inside deadband AND speed is below walking threshold
        if (distFromOutput < deadbandMeters &&
            centroidDistBefore < deadbandMeters * 0.90 &&
            sample.speedMps < WALKING_SPEED_THRESHOLD_MPS
        ) {
            isStationary = true
            stationaryCount += 1

            // Inverse-variance blend into hidden centroid to average away GNSS multipath jitter
            val sampleAcc = effectiveAcc.coerceAtLeast(1.5f)
            val prevAcc = outputAccuracy.coerceAtLeast(1.5f)
            val relWeight = ((prevAcc * prevAcc) / (sampleAcc * sampleAcc)).toDouble()
            val centroidAlpha = (0.14 * relWeight).coerceIn(0.06, 0.28)
            centroidLat += (sample.latitude - centroidLat) * centroidAlpha
            centroidLng += (sample.longitude - centroidLng) * centroidAlpha

            val accuracyImprovedSharply = sample.accuracyMeters > 0f &&
                outputAccuracy > 0f &&
                sample.accuracyMeters < outputAccuracy * 0.60f

            val convergedDrift = GeoMath.haversineMeters(outputLat, outputLng, centroidLat, centroidLng)

            if (accuracyImprovedSharply || (stationaryCount >= 5 && convergedDrift >= 0.9)) {
                outputLat = centroidLat
                outputLng = centroidLng
                stationaryCount = 1
            }

            if (sample.accuracyMeters > 0f) {
                outputAccuracy = if (outputAccuracy <= 0f) {
                    sample.accuracyMeters
                } else {
                    (outputAccuracy * 0.75f + sample.accuracyMeters * 0.25f)
                        .coerceAtMost(maxOf(outputAccuracy, sample.accuracyMeters))
                }
            }
            outputSpeed = 0f
            outputProvider = sample.provider
            lastAcceptedMs = sample.timestampMs
            if (!isNetwork) lastNonNetworkMs = sample.timestampMs
            return snapshot(sample.timestampMs)
        }

        // Moving state: adaptive EMA tracking
        isStationary = false
        stationaryCount = 0

        val alpha = when {
            dtMs > 12_000L || distFromOutput > 40.0 -> 1.0
            sample.speedMps >= 6.0f || distFromOutput > 15.0 -> 0.85
            sample.speedMps >= 2.5f || distFromOutput > 5.5 -> 0.70
            else -> 0.48
        }

        outputLat += (sample.latitude - outputLat) * alpha
        outputLng += (sample.longitude - outputLng) * alpha
        centroidLat = outputLat
        centroidLng = outputLng
        if (sample.accuracyMeters > 0f) {
            outputAccuracy = if (outputAccuracy <= 0f) sample.accuracyMeters else (outputAccuracy * 0.5f + sample.accuracyMeters * 0.5f)
        }
        outputSpeed = sample.speedMps
        if (sample.hasBearing && sample.speedMps >= 0.85f) {
            outputBearing = sample.bearingDegrees
        }
        outputProvider = sample.provider
        lastAcceptedMs = sample.timestampMs
        if (!isNetwork) lastNonNetworkMs = sample.timestampMs
        return snapshot(sample.timestampMs)
    }

    private fun snapshot(timestampMs: Long): GpsTelemetry = GpsTelemetry(
        latitude = outputLat,
        longitude = outputLng,
        accuracyMeters = outputAccuracy,
        speedMps = outputSpeed,
        bearingDegrees = outputBearing,
        hasGpsFix = true,
        provider = outputProvider,
        updatedAtMillis = timestampMs,
        isStationary = isStationary
    )

    companion object {
        const val MIN_DEADBAND_METERS = 1.8
        const val MAX_DEADBAND_METERS = 3.2
        const val WALKING_SPEED_THRESHOLD_MPS = 0.85f
        const val NETWORK_GATE_WINDOW_MS = 15_000L
        const val OUTLIER_GATE_WINDOW_MS = 25_000L

        /**
         * Circular shortest-arc EMA smoothing for compass azimuth in [0, 360).
         */
        fun smoothCompassBearing(currentDeg: Float, targetDeg: Float, alpha: Float = 0.20f): Float {
            val normalizedTarget = ((targetDeg % 360f) + 360f) % 360f
            val normalizedCurrent = ((currentDeg % 360f) + 360f) % 360f
            var delta = normalizedTarget - normalizedCurrent
            if (delta > 180f) delta -= 360f
            if (delta < -180f) delta += 360f
            return (((normalizedCurrent + delta * alpha) % 360f) + 360f) % 360f
        }

        fun angularDistanceDegrees(a: Float, b: Float): Float {
            var delta = abs(((a - b) % 360f))
            if (delta > 180f) delta = 360f - delta
            return delta
        }
    }
}

class OfflineLocationTracker(context: Context) {

    private val appContext = context.applicationContext
    private val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val _telemetry = MutableStateFlow(GpsTelemetry())
    val telemetry: StateFlow<GpsTelemetry> = _telemetry.asStateFlow()

    private val stabilizer = GpsStabilizer()
    private var smoothedCompassDeg: Float? = null
    private var lastEmittedCompassDeg: Float = 0f

    private var isTracking = false
    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private val gravity = FloatArray(3)
    private val geomagnetic = FloatArray(3)
    private var hasGravity = false
    private var hasMagnetic = false

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            updateFromLocation(location)
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            when (event.sensor.type) {
                Sensor.TYPE_ROTATION_VECTOR -> {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    SensorManager.getOrientation(rotationMatrix, orientationAngles)
                    val azimuth = ((Math.toDegrees(orientationAngles[0].toDouble()) + 360.0) % 360.0).toFloat()
                    updateSmoothedCompass(azimuth)
                }
                Sensor.TYPE_ACCELEROMETER -> {
                    System.arraycopy(event.values, 0, gravity, 0, 3)
                    hasGravity = true
                    computeFallbackCompass()
                }
                Sensor.TYPE_MAGNETIC_FIELD -> {
                    System.arraycopy(event.values, 0, geomagnetic, 0, 3)
                    hasMagnetic = true
                    computeFallbackCompass()
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    private fun updateSmoothedCompass(rawAzimuth: Float) {
        val next = smoothedCompassDeg?.let {
            GpsStabilizer.smoothCompassBearing(it, rawAzimuth, alpha = 0.20f)
        } ?: rawAzimuth
        smoothedCompassDeg = next

        if (GpsStabilizer.angularDistanceDegrees(next, lastEmittedCompassDeg) >= 2.0f) {
            lastEmittedCompassDeg = next
            _telemetry.value = _telemetry.value.copy(compassBearingDegrees = next)
        }
    }

    private fun computeFallbackCompass() {
        if (hasGravity && hasMagnetic &&
            SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)
        ) {
            SensorManager.getOrientation(rotationMatrix, orientationAngles)
            val azimuth = ((Math.toDegrees(orientationAngles[0].toDouble()) + 360.0) % 360.0).toFloat()
            updateSmoothedCompass(azimuth)
        }
    }

    private fun updateFromLocation(location: Location) {
        val sample = RawLocationSample(
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else 0f,
            speedMps = if (location.hasSpeed()) location.speed else 0f,
            bearingDegrees = if (location.hasBearing()) location.bearing else 0f,
            hasBearing = location.hasBearing(),
            provider = location.provider ?: LocationManager.GPS_PROVIDER,
            timestampMs = System.currentTimeMillis()
        )
        val next = stabilizer.process(sample) ?: return
        val current = _telemetry.value
        val coordsUnchanged = current.latitude == next.latitude &&
            current.longitude == next.longitude &&
            current.isStationary == next.isStationary &&
            abs(current.accuracyMeters - next.accuracyMeters) < 0.5f &&
            abs(current.speedMps - next.speedMps) < 0.2f &&
            current.provider == next.provider
        if (coordsUnchanged && (next.updatedAtMillis - current.updatedAtMillis) < 5_000L) {
            return
        }
        _telemetry.value = next.copy(
            compassBearingDegrees = current.compassBearingDegrees
        )
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (isTracking) return
        isTracking = true

        runCatching {
            val lastGps = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            val lastFused = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                locationManager.getLastKnownLocation(LocationManager.FUSED_PROVIDER)
            } else null
            val best = when {
                lastGps != null && lastFused != null ->
                    if (lastGps.time >= lastFused.time - 15_000L) lastGps else lastFused
                else -> lastGps ?: lastFused
            }
            if (best != null) updateFromLocation(best)
        }

        var hasPrimaryGnss = false
        runCatching {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                // minDistance = 0f feeds continuous 1Hz GNSS fixes into GpsStabilizer for centroid refinement
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    1000L,
                    0f,
                    locationListener
                )
                hasPrimaryGnss = true
            }
        }
        if (!hasPrimaryGnss && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                if (locationManager.isProviderEnabled(LocationManager.FUSED_PROVIDER)) {
                    locationManager.requestLocationUpdates(
                        LocationManager.FUSED_PROVIDER,
                        1000L,
                        0f,
                        locationListener
                    )
                    hasPrimaryGnss = true
                }
            }
        }
        runCatching {
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    5000L,
                    10.0f,
                    locationListener
                )
            }
        }

        val rotSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (rotSensor != null) {
            sensorManager.registerListener(sensorListener, rotSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_UI)
            }
            sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)?.let {
                sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_UI)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshBestKnownLocation(onResolved: (GpsTelemetry) -> Unit) {
        if (!isTracking) {
            start()
        }
        val bestLast = runCatching {
            val candidates = buildList {
                runCatching { locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()?.let(::add)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching { locationManager.getLastKnownLocation(LocationManager.FUSED_PROVIDER) }.getOrNull()?.let(::add)
                }
                runCatching { locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()?.let(::add)
            }
            candidates.maxWithOrNull { a, b ->
                val aNet = a.provider.equals(LocationManager.NETWORK_PROVIDER, ignoreCase = true)
                val bNet = b.provider.equals(LocationManager.NETWORK_PROVIDER, ignoreCase = true)
                when {
                    aNet != bNet && abs(a.time - b.time) < 60_000L -> if (!aNet) 1 else -1
                    else -> a.time.compareTo(b.time)
                }
            }
        }.getOrNull()

        if (bestLast != null) {
            updateFromLocation(bestLast)
            onResolved(_telemetry.value)
            return
        }

        val current = _telemetry.value
        if (current.latitude != null && current.longitude != null) {
            onResolved(current)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val provider = when {
                runCatching { locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ->
                    LocationManager.GPS_PROVIDER
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    runCatching { locationManager.isProviderEnabled(LocationManager.FUSED_PROVIDER) }.getOrDefault(false) ->
                    LocationManager.FUSED_PROVIDER
                runCatching { locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) ->
                    LocationManager.NETWORK_PROVIDER
                else -> null
            }
            if (provider != null) {
                var delivered = false
                runCatching {
                    locationManager.getCurrentLocation(
                        provider,
                        null,
                        appContext.mainExecutor
                    ) { loc ->
                        if (delivered) return@getCurrentLocation
                        delivered = true
                        if (loc != null) {
                            updateFromLocation(loc)
                        }
                        onResolved(_telemetry.value)
                    }
                    return
                }
            }
        }
        onResolved(_telemetry.value)
    }

    fun stop() {
        if (!isTracking) return
        isTracking = false
        runCatching { locationManager.removeUpdates(locationListener) }
        runCatching { sensorManager.unregisterListener(sensorListener) }
    }
}
