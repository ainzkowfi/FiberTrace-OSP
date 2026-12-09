package com.example.geo

import com.example.data.db.ServiceAreaBounds
import com.example.data.db.ServiceAreaConfig
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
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

    fun perpendicularDistanceToSegmentMeters(
        point: LatLngPoint,
        segStart: LatLngPoint,
        segEnd: LatLngPoint
    ): Double {
        val cosLat = cos(Math.toRadians(point.latitude)).coerceAtLeast(0.01)
        val metersPerDegLat = (PI / 180.0) * EARTH_RADIUS_METERS
        val metersPerDegLng = metersPerDegLat * cosLat
        val ax = (segStart.longitude - point.longitude) * metersPerDegLng
        val ay = (segStart.latitude - point.latitude) * metersPerDegLat
        val bx = (segEnd.longitude - point.longitude) * metersPerDegLng
        val by = (segEnd.latitude - point.latitude) * metersPerDegLat
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        val t = if (lenSq < 1e-9) 0.0 else ((-ax * dx) + (-ay * dy)) / lenSq
        val clampedT = t.coerceIn(0.0, 1.0)
        val projX = ax + clampedT * dx
        val projY = ay + clampedT * dy
        return hypot(projX, projY)
    }

    /**
     * Iterative Ramer-Douglas-Peucker polyline simplification using geodesic-scaled local meter tolerance.
     * Preserves endpoints while eliminating intermediate points within [toleranceMeters].
     */
    fun ramerDouglasPeucker(
        points: List<LatLngPoint>,
        toleranceMeters: Double
    ): List<LatLngPoint> {
        if (points.size <= 2 || toleranceMeters <= 0.0) return points
        val keep = BooleanArray(points.size)
        keep[0] = true
        keep[points.lastIndex] = true
        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.addLast(0 to points.lastIndex)

        while (stack.isNotEmpty()) {
            val (start, end) = stack.removeLast()
            if (end - start <= 1) continue
            var maxDist = -1.0
            var maxIdx = -1
            for (i in (start + 1) until end) {
                val dist = perpendicularDistanceToSegmentMeters(points[i], points[start], points[end])
                if (dist > maxDist) {
                    maxDist = dist
                    maxIdx = i
                }
            }
            if (maxDist > toleranceMeters && maxIdx > start) {
                keep[maxIdx] = true
                stack.addLast(start to maxIdx)
                stack.addLast(maxIdx to end)
            }
        }

        return points.filterIndexed { index, _ -> keep[index] }
    }

    fun midpointLatLng(a: LatLngPoint, b: LatLngPoint): LatLngPoint =
        LatLngPoint(
            latitude = (a.latitude + b.latitude) / 2.0,
            longitude = (a.longitude + b.longitude) / 2.0
        )

    fun formatMeters(meters: Double): String {
        return if (meters >= 1000.0) {
            String.format(java.util.Locale.US, "%,.0f m (%.2f km)", meters, meters / 1000.0)
        } else {
            String.format(java.util.Locale.US, "%,.0f m", meters)
        }
    }

    fun formatCompactMeters(meters: Double): String =
        String.format(java.util.Locale.US, "%,.0f m", meters)

    const val MIN_DOT_SPACING_METERS = 2.0

    fun isTooCloseToExisting(
        candidate: LatLngPoint,
        existing: List<LatLngPoint>,
        ignoreIndex: Int = -1,
        minMeters: Double = MIN_DOT_SPACING_METERS
    ): Boolean {
        for (i in existing.indices) {
            if (i == ignoreIndex) continue
            if (haversineMeters(candidate, existing[i]) < minMeters) {
                return true
            }
        }
        return false
    }

    fun filterNonOverlappingBatch(
        candidates: List<LatLngPoint>,
        existing: List<LatLngPoint>,
        minMeters: Double = MIN_DOT_SPACING_METERS
    ): List<LatLngPoint> {
        if (candidates.isEmpty()) return emptyList()
        val accepted = mutableListOf<LatLngPoint>()
        for (pt in candidates) {
            if (!isTooCloseToExisting(pt, existing, minMeters = minMeters) &&
                !isTooCloseToExisting(pt, accepted, minMeters = minMeters)
            ) {
                accepted.add(pt)
            }
        }
        return accepted
    }

    data class GeoBoundingBox(
        val north: Double,
        val south: Double,
        val east: Double,
        val west: Double,
        val centerLat: Double,
        val centerLng: Double,
        val estimatedZoom: Double
    )

    fun computeBoundsForPoints(
        points: List<LatLngPoint>,
        paddingFraction: Double = 0.18,
        minHalfSpanDeg: Double = 0.004,
        minZoom: Double = 5.0,
        maxZoom: Double = 16.5
    ): GeoBoundingBox? {
        if (points.isEmpty()) return null
        var minLat = Double.POSITIVE_INFINITY
        var maxLat = Double.NEGATIVE_INFINITY
        var minLng = Double.POSITIVE_INFINITY
        var maxLng = Double.NEGATIVE_INFINITY
        for (pt in points) {
            if (pt.latitude < minLat) minLat = pt.latitude
            if (pt.latitude > maxLat) maxLat = pt.latitude
            if (pt.longitude < minLng) minLng = pt.longitude
            if (pt.longitude > maxLng) maxLng = pt.longitude
        }
        val centerLat = (minLat + maxLat) / 2.0
        val centerLng = (minLng + maxLng) / 2.0
        val rawLatSpan = (maxLat - minLat).coerceAtLeast(0.0)
        val rawLngSpan = (maxLng - minLng).coerceAtLeast(0.0)
        val halfLat = maxOf(rawLatSpan * (0.5 + paddingFraction), minHalfSpanDeg)
        val halfLng = maxOf(rawLngSpan * (0.5 + paddingFraction), minHalfSpanDeg)

        val south = (centerLat - halfLat).coerceIn(-85.0, 85.0)
        val north = (centerLat + halfLat).coerceIn(-85.0, 85.0)
        val west = (centerLng - halfLng).coerceIn(-180.0, 180.0)
        val east = (centerLng + halfLng).coerceIn(-180.0, 180.0)

        val safeLatSpan = (north - south).coerceAtLeast(0.001)
        val safeLngSpan = (east - west).coerceAtLeast(0.001)
        val ln2 = ln(2.0)
        val zoomLng = ln(360.0 * 1.4 / safeLngSpan) / ln2
        val zoomLat = ln(180.0 * 1.4 / safeLatSpan) / ln2
        val estZoom = minOf(zoomLng, zoomLat).coerceIn(minZoom, maxZoom)

        return GeoBoundingBox(
            north = north,
            south = south,
            east = east,
            west = west,
            centerLat = centerLat,
            centerLng = centerLng,
            estimatedZoom = estZoom
        )
    }

    fun estimateBoundsAround(
        center: LatLngPoint,
        zoomLevel: Double
    ): GeoBoundingBox {
        val safeZoom = zoomLevel.coerceIn(2.0, 20.0)
        val halfLngSpan = (360.0 * 0.7 / 2.0.pow(safeZoom)).coerceIn(0.002, 12.0)
        val cosLat = cos(Math.toRadians(center.latitude)).coerceAtLeast(0.2)
        val halfLatSpan = (halfLngSpan * cosLat).coerceIn(0.002, 12.0)
        val south = (center.latitude - halfLatSpan).coerceIn(-85.0, 85.0)
        val north = (center.latitude + halfLatSpan).coerceIn(-85.0, 85.0)
        val west = (center.longitude - halfLngSpan).coerceIn(-180.0, 180.0)
        val east = (center.longitude + halfLngSpan).coerceIn(-180.0, 180.0)
        return GeoBoundingBox(
            north = north,
            south = south,
            east = east,
            west = west,
            centerLat = center.latitude,
            centerLng = center.longitude,
            estimatedZoom = safeZoom
        )
    }

    fun bearingAtDistanceDegrees(
        points: List<LatLngPoint>,
        targetMeters: Double
    ): Double {
        if (points.size < 2) return 0.0
        val interp = interpolateAtDistance(points, targetMeters.coerceAtLeast(0.0))
        return interp?.bearingDegrees ?: bearingDegrees(points[0], points[1])
    }

    /**
     * Dynamically expands a configured Service Area whenever added, edited, or imported fiber lines
     * extend beyond its current boundaries. Returns null if no expansion is needed.
     */
    fun expandServiceAreaIfNeeded(
        config: ServiceAreaConfig,
        points: List<LatLngPoint>,
        edgePaddingDeg: Double = 0.002,
        minZoom: Double = 5.0,
        maxZoom: Double = 16.5
    ): ServiceAreaConfig? {
        if (!config.isConfigured || !config.bounds.isValid || points.isEmpty()) return null
        val b = config.bounds
        var newSouth = b.south
        var newNorth = b.north
        var newWest = b.west
        var newEast = b.east
        var expanded = false

        for (pt in points) {
            if (pt.latitude < b.south) {
                newSouth = minOf(newSouth, (pt.latitude - edgePaddingDeg).coerceAtLeast(-85.0))
                expanded = true
            }
            if (pt.latitude > b.north) {
                newNorth = maxOf(newNorth, (pt.latitude + edgePaddingDeg).coerceAtMost(85.0))
                expanded = true
            }
            if (pt.longitude < b.west) {
                newWest = minOf(newWest, (pt.longitude - edgePaddingDeg).coerceAtLeast(-180.0))
                expanded = true
            }
            if (pt.longitude > b.east) {
                newEast = maxOf(newEast, (pt.longitude + edgePaddingDeg).coerceAtMost(180.0))
                expanded = true
            }
        }
        if (!expanded) return null

        val expandedBounds = ServiceAreaBounds(
            north = newNorth,
            south = newSouth,
            east = newEast,
            west = newWest
        )
        val centerLat = expandedBounds.centerLat()
        val centerLng = expandedBounds.centerLng()
        val safeLatSpan = (newNorth - newSouth).coerceAtLeast(0.001)
        val safeLngSpan = (newEast - newWest).coerceAtLeast(0.001)
        val ln2 = ln(2.0)
        val zoomLng = ln(360.0 * 1.4 / safeLngSpan) / ln2
        val zoomLat = ln(180.0 * 1.4 / safeLatSpan) / ln2
        val fittedZoom = minOf(zoomLng, zoomLat).coerceIn(minZoom, maxZoom)
        val updatedZoom = minOf(config.zoomLevel, fittedZoom).coerceIn(minZoom, maxZoom)

        return config.copy(
            centerLat = centerLat,
            centerLng = centerLng,
            zoomLevel = updatedZoom,
            bounds = expandedBounds
        )
    }

    /**
     * Hides the dashed Service Area boundary while actively viewing/hovering inside it at
     * working zoom, and reveals it automatically when zooming out far or panning outside.
     */
    fun shouldShowServiceAreaOutline(
        config: ServiceAreaConfig,
        cameraCenter: LatLngPoint,
        cameraZoom: Double
    ): Boolean {
        if (!config.isConfigured || !config.showBoundaryOutline || !config.bounds.isValid) return false
        val b = config.bounds
        val isCenterInside = cameraCenter.latitude in b.south..b.north &&
            cameraCenter.longitude in b.west..b.east
        val workingZoomThreshold = (config.zoomLevel - 1.25).coerceAtLeast(10.0)
        if (isCenterInside && cameraZoom >= workingZoomThreshold) {
            return false
        }
        return true
    }

    data class ClampedGpsTarget(
        val target: LatLngPoint,
        val wasClampedByServiceArea: Boolean
    )

    /**
     * Clamps a GPS coordinate strictly within active Service Area bounds.
     * Returns whether clamping occurred so live GPS follow can surface a non-intrusive hint.
     */
    fun clampPointToServiceArea(
        point: LatLngPoint,
        serviceArea: ServiceAreaConfig?
    ): ClampedGpsTarget {
        if (serviceArea == null || !serviceArea.isConfigured || !serviceArea.bounds.isValid) {
            return ClampedGpsTarget(point, wasClampedByServiceArea = false)
        }
        val b = serviceArea.bounds
        val clampedLat = point.latitude.coerceIn(b.south, b.north)
        val clampedLng = point.longitude.coerceIn(b.west, b.east)
        val clamped = clampedLat != point.latitude || clampedLng != point.longitude
        return ClampedGpsTarget(
            target = LatLngPoint(clampedLat, clampedLng),
            wasClampedByServiceArea = clamped
        )
    }

    /**
     * Resolves active MapLibre camera target bounds, restricting panning & GPS target moves to
     * Home Service Area bounds when configured (intersected safely with tile viewport bounds).
     */
    fun resolveEffectiveCameraBounds(
        viewportSouth: Double,
        viewportWest: Double,
        viewportNorth: Double,
        viewportEast: Double,
        serviceArea: ServiceAreaConfig?
    ): ServiceAreaBounds {
        val vpBounds = ServiceAreaBounds(
            north = viewportNorth,
            south = viewportSouth,
            east = viewportEast,
            west = viewportWest
        )
        if (serviceArea == null || !serviceArea.isConfigured || !serviceArea.bounds.isValid) {
            return vpBounds
        }
        val sa = serviceArea.bounds
        val iSouth = maxOf(vpBounds.south, sa.south)
        val iNorth = minOf(vpBounds.north, sa.north)
        val iWest = maxOf(vpBounds.west, sa.west)
        val iEast = minOf(vpBounds.east, sa.east)
        val intersected = ServiceAreaBounds(
            north = iNorth,
            south = iSouth,
            east = iEast,
            west = iWest
        )
        return if (intersected.isValid) intersected else sa
    }

    data class RepairSpanOverlayGeometry(
        val polyline: List<LatLngPoint>,
        val startCapPoint: LatLngPoint,
        val startCapBearingDeg: Double,
        val endCapPoint: LatLngPoint,
        val endCapBearingDeg: Double
    )

    /**
     * Extracts a replaced-span sub-polyline strictly bounded between [startChainageMeters] and
     * [endChainageMeters], along with perpendicular end-cap anchor coordinates and bearings.
     */
    fun computeBoundedRepairSpan(
        routePoints: List<LatLngPoint>,
        startChainageMeters: Double,
        endChainageMeters: Double
    ): RepairSpanOverlayGeometry? {
        if (routePoints.size < 2) return null
        val total = polylineLengthMeters(routePoints)
        val minC = minOf(startChainageMeters, endChainageMeters).coerceIn(0.0, total)
        val maxC = maxOf(startChainageMeters, endChainageMeters).coerceIn(0.0, total)
        val pts = extractSubPolyline(routePoints, minC, maxC)
        if (pts.size < 2) return null
        return RepairSpanOverlayGeometry(
            polyline = pts,
            startCapPoint = pts.first(),
            startCapBearingDeg = bearingAtDistanceDegrees(routePoints, minC),
            endCapPoint = pts.last(),
            endCapBearingDeg = bearingAtDistanceDegrees(routePoints, maxC)
        )
    }
}

object SmartGpsDriveFilter {
    const val MIN_MOVEMENT_METERS = 5.0
    const val RDP_TOLERANCE_METERS = 2.5
    private const val MAX_RAW_WINDOW = 160

    data class BufferState(
        val prefixVertices: List<LatLngPoint> = emptyList(),
        val rawBuffer: List<LatLngPoint> = emptyList(),
        val lastAcceptedPoint: LatLngPoint? = null,
        val isPrepend: Boolean = false
    ) {
        val allVertices: List<LatLngPoint>
            get() {
                if (rawBuffer.isEmpty()) return prefixVertices
                val simplified = GeoMath.ramerDouglasPeucker(rawBuffer, RDP_TOLERANCE_METERS)
                return if (isPrepend) {
                    simplified.reversed() + prefixVertices
                } else {
                    prefixVertices + simplified
                }
            }
    }

    fun step(state: BufferState, candidate: LatLngPoint): Pair<BufferState, Boolean> {
        val last = state.lastAcceptedPoint
        if (last != null && GeoMath.haversineMeters(last, candidate) < MIN_MOVEMENT_METERS) {
            return state to false
        }
        var nextPrefix = state.prefixVertices
        var nextBuffer = state.rawBuffer + candidate
        if (nextBuffer.size > MAX_RAW_WINDOW) {
            val simplified = GeoMath.ramerDouglasPeucker(nextBuffer, RDP_TOLERANCE_METERS)
            if (simplified.size >= 3) {
                val flushed = simplified.dropLast(2)
                nextPrefix = if (state.isPrepend) {
                    flushed.reversed() + nextPrefix
                } else {
                    nextPrefix + flushed
                }
                val anchor = simplified[simplified.lastIndex - 1]
                val anchorIdx = nextBuffer.indexOfLast { it == anchor }.coerceAtLeast(0)
                nextBuffer = nextBuffer.subList(anchorIdx, nextBuffer.size)
            }
        }
        return BufferState(
            prefixVertices = nextPrefix,
            rawBuffer = nextBuffer,
            lastAcceptedPoint = candidate,
            isPrepend = state.isPrepend
        ) to true
    }
}
