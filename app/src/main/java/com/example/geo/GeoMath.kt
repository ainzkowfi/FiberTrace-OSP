package com.example.geo

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLngPoint(
    val latitude: Double,
    val longitude: Double
)

data class SnapProjection(
    val snappedPoint: LatLngPoint,
    val distanceMeters: Double,
    val segmentIndex: Int,
    val segmentFraction: Double,
    val chainageMeters: Double
)

data class InterpolatedPoint(
    val point: LatLngPoint,
    val bearingDegrees: Double,
    val clampedPhysicalMeters: Double
)

object GeoMath {

    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun haversineMeters(
        lat1: Double,
        lng1: Double,
        lat2: Double,
        lng2: Double
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(rLat1) * cos(rLat2) * sin(dLng / 2.0) * sin(dLng / 2.0)
        val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return EARTH_RADIUS_METERS * c
    }

    fun haversineMeters(a: LatLngPoint, b: LatLngPoint): Double =
        haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)

    fun polylineLengthMeters(points: List<LatLngPoint>): Double {
        if (points.size < 2) return 0.0
        var total = 0.0
        for (i in 0 until points.lastIndex) {
            total += haversineMeters(points[i], points[i + 1])
        }
        return total
    }

    fun cumulativeChainages(points: List<LatLngPoint>): List<Double> {
        if (points.isEmpty()) return emptyList()
        val result = ArrayList<Double>(points.size)
        var acc = 0.0
        result.add(0.0)
        for (i in 0 until points.lastIndex) {
            acc += haversineMeters(points[i], points[i + 1])
            result.add(acc)
        }
        return result
    }

    fun physicalToOpticalMeters(physicalMeters: Double, slackPercent: Double): Double =
        physicalMeters * (1.0 + slackPercent / 100.0)

    fun opticalToPhysicalMeters(opticalMeters: Double, slackPercent: Double): Double {
        val divisor = (1.0 + slackPercent / 100.0).coerceAtLeast(0.01)
        return opticalMeters / divisor
    }

    data class LoopMarker(
        val label: String,
        val chainageMeters: Double,
        val loopMeters: Double
    )

    data class OtdrFaultResolution(
        val targetPhysicalMetersFromStart: Double,
        val totalRouteOpticalMeters: Double,
        val passedLoopMeters: Double,
        val insideLoopLabel: String?,
        val offsetInsideLoopMeters: Double
    )

    fun totalOpticalWithLoopsMeters(
        physicalMeters: Double,
        slackPercent: Double,
        loops: List<LoopMarker>
    ): Double {
        val baseOptical = physicalToOpticalMeters(physicalMeters.coerceAtLeast(0.0), slackPercent)
        val extraLoopMeters = loops.sumOf { it.loopMeters.coerceAtLeast(0.0) }
        return baseOptical + extraLoopMeters
    }

    /**
     * Resolves an OTDR optical distance into an exact physical chainage along a route,
     * piecewise-accounting for every Service Loop pin coil encountered along the shot direction.
     *
     * @param directionSign +1 when shooting forward toward end of route, -1 when shooting backward toward start.
     */
    fun resolveOtdrTargetWithLoops(
        totalPhysicalMeters: Double,
        slackPercent: Double,
        originChainageMeters: Double,
        directionSign: Int,
        otdrOpticalMeters: Double,
        loops: List<LoopMarker>
    ): OtdrFaultResolution {
        val safeTotal = totalPhysicalMeters.coerceAtLeast(0.0)
        val factor = (1.0 + slackPercent / 100.0).coerceAtLeast(0.01)
        val safeOrigin = originChainageMeters.coerceIn(0.0, safeTotal)
        val safeOptical = otdrOpticalMeters.coerceAtLeast(0.0)
        val totalOptical = totalOpticalWithLoopsMeters(safeTotal, slackPercent, loops)

        val dir = if (directionSign >= 0) 1 else -1
        val orderedLoops = if (dir > 0) {
            loops
                .filter { it.loopMeters > 0.0 }
                .map { it.copy(chainageMeters = it.chainageMeters.coerceIn(0.0, safeTotal)) }
                .filter {
                    if (safeOrigin <= 0.01) it.chainageMeters >= 0.0
                    else it.chainageMeters > safeOrigin + 0.01
                }
                .sortedBy { it.chainageMeters }
        } else {
            loops
                .filter { it.loopMeters > 0.0 }
                .map { it.copy(chainageMeters = it.chainageMeters.coerceIn(0.0, safeTotal)) }
                .filter {
                    if (safeOrigin >= safeTotal - 0.01) it.chainageMeters <= safeTotal
                    else it.chainageMeters < safeOrigin - 0.01
                }
                .sortedByDescending { it.chainageMeters }
        }

        var remainingOptical = safeOptical
        var currentPhysical = safeOrigin
        var passedLoopMeters = 0.0

        for (loop in orderedLoops) {
            val spanPhysical = abs(loop.chainageMeters - currentPhysical)
            val spanOptical = spanPhysical * factor
            if (remainingOptical <= spanOptical + 1e-6) {
                val physicalDelta = remainingOptical / factor
                val target = (currentPhysical + dir * physicalDelta).coerceIn(0.0, safeTotal)
                return OtdrFaultResolution(
                    targetPhysicalMetersFromStart = target,
                    totalRouteOpticalMeters = totalOptical,
                    passedLoopMeters = passedLoopMeters,
                    insideLoopLabel = null,
                    offsetInsideLoopMeters = 0.0
                )
            }
            remainingOptical -= spanOptical
            currentPhysical = loop.chainageMeters

            if (remainingOptical <= loop.loopMeters + 1e-6) {
                return OtdrFaultResolution(
                    targetPhysicalMetersFromStart = loop.chainageMeters.coerceIn(0.0, safeTotal),
                    totalRouteOpticalMeters = totalOptical,
                    passedLoopMeters = passedLoopMeters + remainingOptical,
                    insideLoopLabel = loop.label,
                    offsetInsideLoopMeters = remainingOptical
                )
            }
            remainingOptical -= loop.loopMeters
            passedLoopMeters += loop.loopMeters
        }

        val finalDelta = remainingOptical / factor
        val finalTarget = (currentPhysical + dir * finalDelta).coerceIn(0.0, safeTotal)
        return OtdrFaultResolution(
            targetPhysicalMetersFromStart = finalTarget,
            totalRouteOpticalMeters = totalOptical,
            passedLoopMeters = passedLoopMeters,
            insideLoopLabel = null,
            offsetInsideLoopMeters = 0.0
        )
    }

    fun bearingDegrees(a: LatLngPoint, b: LatLngPoint): Double {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLng = Math.toRadians(b.longitude - a.longitude)
        val y = sin(dLng) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
        val deg = Math.toDegrees(atan2(y, x))
        return (deg + 360.0) % 360.0
    }

    fun angleDiffDegrees(a: Double, b: Double): Double {
        val diff = abs(a - b) % 360.0
        return if (diff > 180.0) 360.0 - diff else diff
    }

    /**
     * Projects [target] perpendicularly onto the nearest segment of [polyline]
     * using a local equirectangular tangent plane centered at [target].
     */
    fun projectPointOntoPolyline(
        target: LatLngPoint,
        polyline: List<LatLngPoint>
    ): SnapProjection? {
        if (polyline.isEmpty()) return null
        if (polyline.size == 1) {
            val d = haversineMeters(target, polyline[0])
            return SnapProjection(
                snappedPoint = polyline[0],
                distanceMeters = d,
                segmentIndex = 0,
                segmentFraction = 0.0,
                chainageMeters = 0.0
            )
        }

        val cosLat = cos(Math.toRadians(target.latitude)).coerceAtLeast(0.01)
        val metersPerDegLat = (PI / 180.0) * EARTH_RADIUS_METERS
        val metersPerDegLng = metersPerDegLat * cosLat

        fun toLocalXY(p: LatLngPoint): Pair<Double, Double> {
            val x = (p.longitude - target.longitude) * metersPerDegLng
            val y = (p.latitude - target.latitude) * metersPerDegLat
            return x to y
        }

        val chainages = cumulativeChainages(polyline)
        var bestDist = Double.MAX_VALUE
        var bestSnap: SnapProjection? = null

        for (i in 0 until polyline.lastIndex) {
            val a = polyline[i]
            val b = polyline[i + 1]
            val (ax, ay) = toLocalXY(a)
            val (bx, by) = toLocalXY(b)
            val dx = bx - ax
            val dy = by - ay
            val lenSq = dx * dx + dy * dy
            val t = if (lenSq < 1e-9) {
                0.0
            } else {
                // Target is at local (0, 0)
                ((-ax * dx) + (-ay * dy)) / lenSq
            }.coerceIn(0.0, 1.0)

            val projX = ax + t * dx
            val projY = ay + t * dy
            val distMeters = hypot(projX, projY)
            if (distMeters < bestDist) {
                bestDist = distMeters
                val snappedLat = a.latitude + t * (b.latitude - a.latitude)
                val snappedLng = a.longitude + t * (b.longitude - a.longitude)
                val segLen = haversineMeters(a, b)
                val chainage = chainages[i] + t * segLen
                bestSnap = SnapProjection(
                    snappedPoint = LatLngPoint(snappedLat, snappedLng),
                    distanceMeters = distMeters,
                    segmentIndex = i,
                    segmentFraction = t,
                    chainageMeters = chainage
                )
            }
        }
        return bestSnap
    }

    /**
     * Interpolates an exact coordinate and bearing at [physicalMeters] along [polyline].
     */
    fun interpolateAtDistance(
        polyline: List<LatLngPoint>,
        physicalMeters: Double
    ): InterpolatedPoint? {
        if (polyline.isEmpty()) return null
        if (polyline.size == 1) {
            return InterpolatedPoint(polyline.first(), 0.0, 0.0)
        }
        val total = polylineLengthMeters(polyline)
        val clamped = physicalMeters.coerceIn(0.0, total)
        var acc = 0.0
        for (i in 0 until polyline.lastIndex) {
            val a = polyline[i]
            val b = polyline[i + 1]
            val segLen = haversineMeters(a, b)
            if (acc + segLen >= clamped || i == polyline.lastIndex - 1) {
                val t = if (segLen < 1e-6) 0.0 else ((clamped - acc) / segLen).coerceIn(0.0, 1.0)
                val lat = a.latitude + t * (b.latitude - a.latitude)
                val lng = a.longitude + t * (b.longitude - a.longitude)
                return InterpolatedPoint(
                    point = LatLngPoint(lat, lng),
                    bearingDegrees = bearingDegrees(a, b),
                    clampedPhysicalMeters = clamped
                )
            }
            acc += segLen
        }
        return InterpolatedPoint(polyline.last(), 0.0, total)
    }

    /**
     * Extracts the sub-polyline between [startMeters] and [endMeters] (inclusive) along [polyline].
     */
    fun extractSubPolyline(
        polyline: List<LatLngPoint>,
        startMeters: Double,
        endMeters: Double
    ): List<LatLngPoint> {
        if (polyline.size < 2) return emptyList()
        val low = minOf(startMeters, endMeters).coerceAtLeast(0.0)
        val high = maxOf(startMeters, endMeters)
        val startPt = interpolateAtDistance(polyline, low)?.point ?: return emptyList()
        val endPt = interpolateAtDistance(polyline, high)?.point ?: return emptyList()
        val chainages = cumulativeChainages(polyline)
        val out = mutableListOf(startPt)
        for (i in polyline.indices) {
            val c = chainages[i]
            if (c > low + 0.01 && c < high - 0.01) {
                out.add(polyline[i])
            }
        }
        out.add(endPt)
        return out
    }

    fun formatMeters(meters: Double): String {
        return if (meters >= 1000.0) {
            String.format(java.util.Locale.US, "%,.0f m (%.2f km)", meters, meters / 1000.0)
        } else {
            String.format(java.util.Locale.US, "%,.0f m", meters)
        }
    }

    fun formatCompactMeters(meters: Double): String =
        String.format(java.util.Locale.US, "%,.0f m", meters)
}
