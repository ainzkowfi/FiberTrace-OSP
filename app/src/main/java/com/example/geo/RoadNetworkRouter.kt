package com.example.geo

import java.util.PriorityQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToLong

sealed interface RoadRouteResult {
    data class RoadPath(
        val points: List<LatLngPoint>,
        val snappedStart: LatLngPoint,
        val snappedEnd: LatLngPoint,
        val pathMeters: Double
    ) : RoadRouteResult

    data class FallbackStraight(
        val reason: String
    ) : RoadRouteResult
}

data class RoadSnapResult(
    val point: LatLngPoint,
    val distanceMeters: Double,
    val isSnapped: Boolean
)

/**
 * Lightweight local A* road router built on-the-fly from offline PMTiles vector LineStrings.
 * Handles MVT tile-boundary quantization (~2.5m vertex welding), T-junction segment splitting,
 * 40m road snapping for arbitrary map taps, and graceful straight-line fallback.
 */
object RoadNetworkRouter {

    const val DEFAULT_MAX_SNAP_METERS = 40.0
    private const val VERTEX_WELD_METERS = 2.5
    private const val T_JUNCTION_TOLERANCE_METERS = 3.2
    private const val MIN_POINT_SPACING_METERS = 1.5

    private data class Edge(
        val to: Int,
        val weightMeters: Double
    )

    private data class RawSegment(
        val aNode: Int,
        val bNode: Int
    )

    private data class SegmentProjection(
        val segmentIndex: Int,
        val snappedPoint: LatLngPoint,
        val distanceMeters: Double,
        val t: Double
    )

    private class LocalGraph(
        val polylines: List<List<LatLngPoint>>,
        refLat: Double
    ) {
        val nodes = ArrayList<LatLngPoint>()
        val adj = ArrayList<MutableList<Edge>>()
        val segments = ArrayList<RawSegment>()

        private val cosLat = cos(Math.toRadians(refLat)).coerceAtLeast(0.05)
        private val metersPerDegLat = (PI / 180.0) * 6_371_000.0
        private val metersPerDegLng = metersPerDegLat * cosLat
        private val spatialBuckets = HashMap<Long, MutableList<Int>>()

        init {
            build()
        }

        private fun bucketKey(lat: Double, lng: Double, cellMeters: Double = 4.0): Long {
            val gx = ((lng * metersPerDegLng) / cellMeters).roundToLong()
            val gy = ((lat * metersPerDegLat) / cellMeters).roundToLong()
            return (gx shl 32) xor (gy and 0xFFFFFFFFL)
        }

        private fun getOrCreateNode(pt: LatLngPoint): Int {
            val cellMeters = 4.0
            val gx0 = ((pt.longitude * metersPerDegLng) / cellMeters).roundToLong()
            val gy0 = ((pt.latitude * metersPerDegLat) / cellMeters).roundToLong()
            for (dx in -1..1) {
                for (dy in -1..1) {
                    val key = ((gx0 + dx) shl 32) xor ((gy0 + dy) and 0xFFFFFFFFL)
                    val candidates = spatialBuckets[key] ?: continue
                    for (id in candidates) {
                        if (GeoMath.haversineMeters(nodes[id], pt) <= VERTEX_WELD_METERS) {
                            return id
                        }
                    }
                }
            }
            val newId = nodes.size
            nodes.add(pt)
            adj.add(mutableListOf())
            val key = bucketKey(pt.latitude, pt.longitude, cellMeters)
            spatialBuckets.getOrPut(key) { mutableListOf() }.add(newId)
            return newId
        }

        private fun addUndirectedEdge(u: Int, v: Int) {
            if (u == v) return
            val w = GeoMath.haversineMeters(nodes[u], nodes[v]).coerceAtLeast(0.01)
            if (adj[u].none { it.to == v }) {
                adj[u].add(Edge(v, w))
            }
            if (adj[v].none { it.to == u }) {
                adj[v].add(Edge(u, w))
            }
            segments.add(RawSegment(u, v))
        }

        private fun build() {
            val polylineEndpoints = mutableListOf<Int>()
            for (line in polylines) {
                if (line.size < 2) continue
                var prevId = getOrCreateNode(line.first())
                polylineEndpoints.add(prevId)
                for (i in 1 until line.size) {
                    val curId = getOrCreateNode(line[i])
                    if (curId != prevId) {
                        addUndirectedEdge(prevId, curId)
                        prevId = curId
                    }
                }
                polylineEndpoints.add(prevId)
            }

            // Weld T-junctions where a road's endpoint meets the middle of another road segment
            val distinctEndpoints = polylineEndpoints.distinct()
            val initialSegmentCount = segments.size
            for (epId in distinctEndpoints) {
                val ep = nodes[epId]
                for (segIdx in 0 until initialSegmentCount) {
                    val seg = segments[segIdx]
                    if (epId == seg.aNode || epId == seg.bNode) continue
                    val a = nodes[seg.aNode]
                    val b = nodes[seg.bNode]
                    val minLat = minOf(a.latitude, b.latitude) - 0.0001
                    val maxLat = maxOf(a.latitude, b.latitude) + 0.0001
                    val minLng = minOf(a.longitude, b.longitude) - 0.0001
                    val maxLng = maxOf(a.longitude, b.longitude) + 0.0001
                    if (ep.latitude !in minLat..maxLat || ep.longitude !in minLng..maxLng) continue

                    val proj = projectOntoSegment(ep, a, b)
                    if (proj.second > 0.02 && proj.second < 0.98 && proj.first <= T_JUNCTION_TOLERANCE_METERS) {
                        addUndirectedEdge(seg.aNode, epId)
                        addUndirectedEdge(epId, seg.bNode)
                    }
                }
            }
        }

        fun projectOntoSegment(target: LatLngPoint, a: LatLngPoint, b: LatLngPoint): Pair<Double, Double> {
            val ax = (a.longitude - target.longitude) * metersPerDegLng
            val ay = (a.latitude - target.latitude) * metersPerDegLat
            val bx = (b.longitude - target.longitude) * metersPerDegLng
            val by = (b.latitude - target.latitude) * metersPerDegLat
            val dx = bx - ax
            val dy = by - ay
            val lenSq = dx * dx + dy * dy
            val t = if (lenSq < 1e-9) 0.0 else ((-ax * dx) + (-ay * dy)) / lenSq
            val clampedT = t.coerceIn(0.0, 1.0)
            val px = ax + clampedT * dx
            val py = ay + clampedT * dy
            return hypot(px, py) to clampedT
        }

        fun findNearestSegment(target: LatLngPoint, maxSnapMeters: Double): SegmentProjection? {
            var best: SegmentProjection? = null
            var bestDist = maxSnapMeters
            for (idx in segments.indices) {
                val seg = segments[idx]
                val a = nodes[seg.aNode]
                val b = nodes[seg.bNode]
                val (dist, t) = projectOntoSegment(target, a, b)
                if (dist <= bestDist) {
                    bestDist = dist
                    val snapped = LatLngPoint(
                        latitude = a.latitude + t * (b.latitude - a.latitude),
                        longitude = a.longitude + t * (b.longitude - a.longitude)
                    )
                    best = SegmentProjection(idx, snapped, dist, t)
                }
            }
            return best
        }

        fun injectSnapNode(proj: SegmentProjection): Int {
            val seg = segments[proj.segmentIndex]
            if (GeoMath.haversineMeters(proj.snappedPoint, nodes[seg.aNode]) <= VERTEX_WELD_METERS) {
                return seg.aNode
            }
            if (GeoMath.haversineMeters(proj.snappedPoint, nodes[seg.bNode]) <= VERTEX_WELD_METERS) {
                return seg.bNode
            }
            val newId = nodes.size
            nodes.add(proj.snappedPoint)
            adj.add(mutableListOf())
            addUndirectedEdge(seg.aNode, newId)
            addUndirectedEdge(newId, seg.bNode)
            return newId
        }
    }

    /**
     * Snaps a single initial point to the closest extracted road segment within [maxSnapMeters].
     */
    fun snapSinglePoint(
        point: LatLngPoint,
        roadPolylines: List<List<LatLngPoint>>,
        maxSnapMeters: Double = DEFAULT_MAX_SNAP_METERS
    ): RoadSnapResult {
        if (roadPolylines.isEmpty()) {
            return RoadSnapResult(point, Double.MAX_VALUE, isSnapped = false)
        }
        val filtered = filterPolylinesInBounds(roadPolylines, point, point, padMeters = maxSnapMeters + 120.0)
        if (filtered.isEmpty()) {
            return RoadSnapResult(point, Double.MAX_VALUE, isSnapped = false)
        }
        val graph = LocalGraph(filtered, point.latitude)
        val proj = graph.findNearestSegment(point, maxSnapMeters)
            ?: return RoadSnapResult(point, Double.MAX_VALUE, isSnapped = false)
        return RoadSnapResult(proj.snappedPoint, proj.distanceMeters, isSnapped = true)
    }

    /**
     * Queries a shortest path over [roadPolylines] from [pointA] to [pointB] using A*,
     * snapping both endpoints within [maxSnapMeters].
     */
    fun findShortestPath(
        pointA: LatLngPoint,
        pointB: LatLngPoint,
        roadPolylines: List<List<LatLngPoint>>,
        maxSnapMeters: Double = DEFAULT_MAX_SNAP_METERS
    ): RoadRouteResult {
        if (GeoMath.haversineMeters(pointA, pointB) < 1.0) {
            return RoadRouteResult.FallbackStraight("Same location")
        }
        if (roadPolylines.isEmpty()) {
            return RoadRouteResult.FallbackStraight("No road geometry in view — straight span")
        }

        val spanMeters = GeoMath.haversineMeters(pointA, pointB)
        val padMeters = maxOf(250.0, spanMeters * 0.55)
        val candidateLines = filterPolylinesInBounds(roadPolylines, pointA, pointB, padMeters)
        if (candidateLines.isEmpty()) {
            return RoadRouteResult.FallbackStraight("No road near path — straight span")
        }

        val graph = LocalGraph(candidateLines, (pointA.latitude + pointB.latitude) / 2.0)
        if (graph.segments.isEmpty()) {
            return RoadRouteResult.FallbackStraight("No road segments in view — straight span")
        }

        val projA = graph.findNearestSegment(pointA, maxSnapMeters)
            ?: return RoadRouteResult.FallbackStraight("Start >40m from road — straight span")
        val projB = graph.findNearestSegment(pointB, maxSnapMeters)
            ?: return RoadRouteResult.FallbackStraight("Target >40m from road — straight span")

        val startId: Int
        val goalId: Int
        if (projA.segmentIndex == projB.segmentIndex) {
            // Both points snap to the exact same road segment: insert in parametric t order
            val seg = graph.segments[projA.segmentIndex]
            startId = graph.injectSnapNode(projA)
            goalId = graph.injectSnapNode(projB)
            if (startId != goalId) {
                val aId = seg.aNode
                val bId = seg.bNode
                if (projA.t <= projB.t) {
                    connectIfDistinct(graph, aId, startId)
                    connectIfDistinct(graph, startId, goalId)
                    connectIfDistinct(graph, goalId, bId)
                } else {
                    connectIfDistinct(graph, aId, goalId)
                    connectIfDistinct(graph, goalId, startId)
                    connectIfDistinct(graph, startId, bId)
                }
            }
        } else {
            startId = graph.injectSnapNode(projA)
            goalId = graph.injectSnapNode(projB)
        }

        if (startId == goalId) {
            val pts = listOf(projA.snappedPoint, projB.snappedPoint)
            return RoadRouteResult.RoadPath(
                points = pts,
                snappedStart = projA.snappedPoint,
                snappedEnd = projB.snappedPoint,
                pathMeters = GeoMath.polylineLengthMeters(pts)
            )
        }

        val nodePath = runAStar(graph, startId, goalId)
            ?: return RoadRouteResult.FallbackStraight("Roads disconnected in view — straight span")

        val rawPoints = nodePath.map { graph.nodes[it] }
        val deduped = deduplicateClosePoints(rawPoints, MIN_POINT_SPACING_METERS)
        if (deduped.size < 2) {
            val pts = listOf(projA.snappedPoint, projB.snappedPoint)
            return RoadRouteResult.RoadPath(
                points = pts,
                snappedStart = projA.snappedPoint,
                snappedEnd = projB.snappedPoint,
                pathMeters = GeoMath.polylineLengthMeters(pts)
            )
        }
        return RoadRouteResult.RoadPath(
            points = deduped,
            snappedStart = projA.snappedPoint,
            snappedEnd = projB.snappedPoint,
            pathMeters = GeoMath.polylineLengthMeters(deduped)
        )
    }

    private fun connectIfDistinct(graph: LocalGraph, u: Int, v: Int) {
        if (u == v) return
        val w = GeoMath.haversineMeters(graph.nodes[u], graph.nodes[v]).coerceAtLeast(0.01)
        if (graph.adj[u].none { it.to == v }) graph.adj[u].add(Edge(v, w))
        if (graph.adj[v].none { it.to == u }) graph.adj[v].add(Edge(u, w))
    }

    private fun runAStar(graph: LocalGraph, startId: Int, goalId: Int): List<Int>? {
        val n = graph.nodes.size
        val gScore = DoubleArray(n) { Double.POSITIVE_INFINITY }
        val cameFrom = IntArray(n) { -1 }
        val closed = BooleanArray(n)
        val goalPt = graph.nodes[goalId]

        data class QueueItem(val node: Int, val f: Double) : Comparable<QueueItem> {
            override fun compareTo(other: QueueItem): Int = f.compareTo(other.f)
        }

        gScore[startId] = 0.0
        val pq = PriorityQueue<QueueItem>()
        pq.add(QueueItem(startId, GeoMath.haversineMeters(graph.nodes[startId], goalPt)))

        while (pq.isNotEmpty()) {
            val current = pq.poll() ?: break
            val u = current.node
            if (u == goalId) {
                val path = ArrayList<Int>()
                var cur = goalId
                while (cur != -1) {
                    path.add(cur)
                    cur = cameFrom[cur]
                }
                path.reverse()
                return path
            }
            if (closed[u]) continue
            closed[u] = true

            val uG = gScore[u]
            for (edge in graph.adj[u]) {
                val v = edge.to
                if (closed[v]) continue
                val tentativeG = uG + edge.weightMeters
                if (tentativeG < gScore[v]) {
                    cameFrom[v] = u
                    gScore[v] = tentativeG
                    val f = tentativeG + GeoMath.haversineMeters(graph.nodes[v], goalPt)
                    pq.add(QueueItem(v, f))
                }
            }
        }
        return null
    }

    private fun filterPolylinesInBounds(
        polylines: List<List<LatLngPoint>>,
        a: LatLngPoint,
        b: LatLngPoint,
        padMeters: Double
    ): List<List<LatLngPoint>> {
        val midLat = (a.latitude + b.latitude) / 2.0
        val cosLat = cos(Math.toRadians(midLat)).coerceAtLeast(0.05)
        val padLat = padMeters / 111_111.0
        val padLng = padMeters / (111_111.0 * cosLat)
        val minLat = minOf(a.latitude, b.latitude) - padLat
        val maxLat = maxOf(a.latitude, b.latitude) + padLat
        val minLng = minOf(a.longitude, b.longitude) - padLng
        val maxLng = maxOf(a.longitude, b.longitude) + padLng

        return polylines.filter { line ->
            if (line.size < 2) return@filter false
            var lineMinLat = Double.MAX_VALUE
            var lineMaxLat = -Double.MAX_VALUE
            var lineMinLng = Double.MAX_VALUE
            var lineMaxLng = -Double.MAX_VALUE
            for (pt in line) {
                if (pt.latitude < lineMinLat) lineMinLat = pt.latitude
                if (pt.latitude > lineMaxLat) lineMaxLat = pt.latitude
                if (pt.longitude < lineMinLng) lineMinLng = pt.longitude
                if (pt.longitude > lineMaxLng) lineMaxLng = pt.longitude
            }
            !(lineMaxLat < minLat || lineMinLat > maxLat || lineMaxLng < minLng || lineMinLng > maxLng)
        }
    }

    private fun deduplicateClosePoints(points: List<LatLngPoint>, minMeters: Double): List<LatLngPoint> {
        if (points.size <= 2) return points
        val out = ArrayList<LatLngPoint>(points.size)
        out.add(points.first())
        for (i in 1 until points.lastIndex) {
            if (GeoMath.haversineMeters(out.last(), points[i]) >= minMeters) {
                out.add(points[i])
            }
        }
        if (GeoMath.haversineMeters(out.last(), points.last()) >= 0.5 || out.size == 1) {
            out.add(points.last())
        }
        return out
    }
}
