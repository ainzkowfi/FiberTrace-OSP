package com.example.geo

import com.example.data.db.FiberRouteEntity
import com.example.data.db.FiberRouteWithDetails

data class SoloRouteSegment(
    val route: FiberRouteEntity,
    val points: List<LatLngPoint>
)

data class SharedCorridorSegment(
    val routes: List<FiberRouteEntity>,
    val start: LatLngPoint,
    val end: LatLngPoint,
    val midpoint: LatLngPoint
)

data class CorridorAnalysisResult(
    val soloSegments: List<SoloRouteSegment>,
    val sharedCorridors: List<SharedCorridorSegment>,
    val junctionSplitDots: List<LatLngPoint>
)

data class CorridorCandidate(
    val routeWithDetails: FiberRouteWithDetails,
    val snap: SnapProjection
)

object CorridorEngine {

    private const val SHARED_ENDPOINT_THRESHOLD_METERS = 14.0

    /**
     * Analyzes all visible routes to separate solo segments from shared pole corridors.
     * Two segments are considered sharing a corridor when their endpoints match within ~14m
     * in either direction (forward or reverse), OR when one segment lies tightly parallel along
     * another route's segment.
     */
    fun analyzeCorridors(visibleRoutes: List<FiberRouteWithDetails>): CorridorAnalysisResult {
        if (visibleRoutes.isEmpty()) {
            return CorridorAnalysisResult(emptyList(), emptyList(), emptyList())
        }

        data class SegmentRef(
            val route: FiberRouteEntity,
            val a: LatLngPoint,
            val b: LatLngPoint
        )

        val allSegments = mutableListOf<SegmentRef>()
        visibleRoutes.forEach { details ->
            val pts = details.vertices.map { LatLngPoint(it.latitude, it.longitude) }
            for (i in 0 until pts.lastIndex) {
                if (GeoMath.haversineMeters(pts[i], pts[i + 1]) >= 0.5) {
                    allSegments.add(SegmentRef(details.route, pts[i], pts[i + 1]))
                }
            }
        }

        val consumed = BooleanArray(allSegments.size)
        val soloSegments = mutableListOf<SoloRouteSegment>()
        val sharedCorridors = mutableListOf<SharedCorridorSegment>()
        val junctionCandidates = mutableListOf<LatLngPoint>()

        fun endpointsMatch(p1: LatLngPoint, p2: LatLngPoint, q1: LatLngPoint, q2: LatLngPoint): Boolean {
            val forward = GeoMath.haversineMeters(p1, q1) <= SHARED_ENDPOINT_THRESHOLD_METERS &&
                GeoMath.haversineMeters(p2, q2) <= SHARED_ENDPOINT_THRESHOLD_METERS
            if (forward) return true
            val reverse = GeoMath.haversineMeters(p1, q2) <= SHARED_ENDPOINT_THRESHOLD_METERS &&
                GeoMath.haversineMeters(p2, q1) <= SHARED_ENDPOINT_THRESHOLD_METERS
            return reverse
        }

        // Also treat segments whose midpoint + both endpoints project within 12m of another route's segment as shared
        fun segmentOverlaps(s1: SegmentRef, s2: SegmentRef): Boolean {
            if (s1.route.uuid == s2.route.uuid) return false
            if (endpointsMatch(s1.a, s1.b, s2.a, s2.b)) return true
            val poly2 = listOf(s2.a, s2.b)
            val snapA = GeoMath.projectPointOntoPolyline(s1.a, poly2) ?: return false
            val snapB = GeoMath.projectPointOntoPolyline(s1.b, poly2) ?: return false
            val mid = LatLngPoint(
                (s1.a.latitude + s1.b.latitude) / 2.0,
                (s1.a.longitude + s1.b.longitude) / 2.0
            )
            val snapMid = GeoMath.projectPointOntoPolyline(mid, poly2) ?: return false
            return snapA.distanceMeters <= SHARED_ENDPOINT_THRESHOLD_METERS &&
                snapB.distanceMeters <= SHARED_ENDPOINT_THRESHOLD_METERS &&
                snapMid.distanceMeters <= SHARED_ENDPOINT_THRESHOLD_METERS &&
                GeoMath.haversineMeters(s1.a, s1.b) <= GeoMath.haversineMeters(s2.a, s2.b) + SHARED_ENDPOINT_THRESHOLD_METERS
        }

        for (i in allSegments.indices) {
            if (consumed[i]) continue
            val base = allSegments[i]
            val groupRoutes = linkedMapOf(base.route.uuid to base.route)
            consumed[i] = true

            for (j in i + 1 until allSegments.size) {
                if (consumed[j]) continue
                val other = allSegments[j]
                if (segmentOverlaps(base, other) || segmentOverlaps(other, base)) {
                    if (!groupRoutes.containsKey(other.route.uuid)) {
                        groupRoutes[other.route.uuid] = other.route
                    }
                    consumed[j] = true
                }
            }

            if (groupRoutes.size >= 2) {
                val mid = LatLngPoint(
                    (base.a.latitude + base.b.latitude) / 2.0,
                    (base.a.longitude + base.b.longitude) / 2.0
                )
                sharedCorridors.add(
                    SharedCorridorSegment(
                        routes = groupRoutes.values.toList(),
                        start = base.a,
                        end = base.b,
                        midpoint = mid
                    )
                )
                junctionCandidates.add(base.a)
                junctionCandidates.add(base.b)
            } else {
                soloSegments.add(SoloRouteSegment(base.route, listOf(base.a, base.b)))
            }
        }

        // Deduplicate junction split dots and keep endpoints where shared corridor meets solo segments
        val uniqueJunctions = mutableListOf<LatLngPoint>()
        for (pt in junctionCandidates) {
            val touchesSolo = soloSegments.any { seg ->
                seg.points.any { GeoMath.haversineMeters(it, pt) <= SHARED_ENDPOINT_THRESHOLD_METERS }
            }
            if (touchesSolo && uniqueJunctions.none { GeoMath.haversineMeters(it, pt) < 10.0 }) {
                uniqueJunctions.add(pt)
            }
        }

        return CorridorAnalysisResult(
            soloSegments = soloSegments,
            sharedCorridors = sharedCorridors,
            junctionSplitDots = uniqueJunctions
        )
    }

    /**
     * Finds all visible routes within [maxRadiusMeters] of a tap point, sorted nearest-first.
     */
    fun queryRoutesAtPoint(
        tap: LatLngPoint,
        visibleRoutes: List<FiberRouteWithDetails>,
        maxRadiusMeters: Double = 35.0
    ): List<CorridorCandidate> {
        val matches = mutableListOf<CorridorCandidate>()
        for (details in visibleRoutes) {
            if (!details.route.isVisible || details.vertices.size < 2) continue
            val pts = details.vertices.map { LatLngPoint(it.latitude, it.longitude) }
            val snap = GeoMath.projectPointOntoPolyline(tap, pts) ?: continue
            if (snap.distanceMeters <= maxRadiusMeters) {
                matches.add(CorridorCandidate(details, snap))
            }
        }
        return matches.sortedBy { it.snap.distanceMeters }
    }
}
