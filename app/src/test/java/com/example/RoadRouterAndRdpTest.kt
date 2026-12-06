package com.example

import com.example.geo.GeoMath
import com.example.geo.LatLngPoint
import com.example.geo.RoadNetworkRouter
import com.example.geo.RoadRouteResult
import com.example.geo.SmartGpsDriveFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoadRouterAndRdpTest {

    @Test
    fun `auto road traces winding road curve and snaps endpoints within 40m`() {
        val windingRoad = listOf(
            LatLngPoint(8.50000, 125.90000),
            LatLngPoint(8.50040, 125.90020),
            LatLngPoint(8.50070, 125.90070),
            LatLngPoint(8.50050, 125.90120),
            LatLngPoint(8.50090, 125.90170),
            LatLngPoint(8.50140, 125.90200)
        )
        // Offset taps ~15m off the road centerline
        val tapA = LatLngPoint(8.50012, 125.89990)
        val tapB = LatLngPoint(8.50132, 125.90212)

        val result = RoadNetworkRouter.findShortestPath(
            pointA = tapA,
            pointB = tapB,
            roadPolylines = listOf(windingRoad)
        )

        assertTrue(result is RoadRouteResult.RoadPath)
        val path = result as RoadRouteResult.RoadPath
        assertTrue("Expected intermediate curve vertices, got ${path.points.size}", path.points.size >= 5)
        assertTrue(GeoMath.haversineMeters(path.snappedStart, tapA) <= 40.0)
        assertTrue(GeoMath.haversineMeters(path.snappedEnd, tapB) <= 40.0)
        assertTrue(path.pathMeters > GeoMath.haversineMeters(tapA, tapB))
    }

    @Test
    fun `auto road welds vector tile seams and routes across T junctions`() {
        // Highway broken across tile seam (~1.2m gap) + barangay side street forming a T-junction
        val highwayTile1 = listOf(
            LatLngPoint(8.51000, 125.91000),
            LatLngPoint(8.51000, 125.91100)
        )
        val highwayTile2 = listOf(
            LatLngPoint(8.51000, 125.91101), // ~1.1m gap across MVT tile boundary
            LatLngPoint(8.51000, 125.91250)
        )
        val barangayBranch = listOf(
            LatLngPoint(8.51000, 125.91180), // T-junction mid-segment on highwayTile2
            LatLngPoint(8.51060, 125.91180),
            LatLngPoint(8.51100, 125.91220)
        )

        val result = RoadNetworkRouter.findShortestPath(
            pointA = LatLngPoint(8.51005, 125.91010),
            pointB = LatLngPoint(8.51095, 125.91225),
            roadPolylines = listOf(highwayTile1, highwayTile2, barangayBranch)
        )

        assertTrue(result is RoadRouteResult.RoadPath)
        val path = result as RoadRouteResult.RoadPath
        // Should route along east highway then turn north up the barangay branch
        assertTrue(path.points.any { it.latitude > 8.51040 })
        assertTrue(path.points.size >= 4)
    }

    @Test
    fun `auto road snaps two taps onto the exact same long segment`() {
        val longSegment = listOf(
            LatLngPoint(8.52000, 125.92000),
            LatLngPoint(8.52000, 125.92400)
        )
        val result = RoadNetworkRouter.findShortestPath(
            pointA = LatLngPoint(8.52008, 125.92100),
            pointB = LatLngPoint(8.52009, 125.92300),
            roadPolylines = listOf(longSegment)
        )

        assertTrue(result is RoadRouteResult.RoadPath)
        val path = result as RoadRouteResult.RoadPath
        assertEquals(2, path.points.size)
        assertTrue(path.snappedStart.longitude < path.snappedEnd.longitude)
    }

    @Test
    fun `auto road falls back smoothly to straight line when beyond 40m or disconnected`() {
        val roadWest = listOf(
            LatLngPoint(8.53000, 125.93000),
            LatLngPoint(8.53000, 125.93050)
        )
        val roadEastDisconnected = listOf(
            LatLngPoint(8.53000, 125.93250),
            LatLngPoint(8.53000, 125.93300)
        )

        // > 40m away from any road
        val farOffRoad = RoadNetworkRouter.findShortestPath(
            pointA = LatLngPoint(8.53100, 125.93010), // ~111m north
            pointB = LatLngPoint(8.53005, 125.93040),
            roadPolylines = listOf(roadWest)
        )
        assertTrue(farOffRoad is RoadRouteResult.FallbackStraight)

        // Connected check fails between two separate islands
        val disconnected = RoadNetworkRouter.findShortestPath(
            pointA = LatLngPoint(8.53002, 125.93020),
            pointB = LatLngPoint(8.53002, 125.93270),
            roadPolylines = listOf(roadWest, roadEastDisconnected)
        )
        assertTrue(disconnected is RoadRouteResult.FallbackStraight)
    }

    @Test
    fun `gps drive filter ignores jitter under 5m and simplifies straight highway at 2_5m rdp`() {
        var filter = SmartGpsDriveFilter.BufferState()
        val p0 = LatLngPoint(8.54000, 125.94000)
        val (s0, acc0) = SmartGpsDriveFilter.step(filter, p0)
        assertTrue(acc0)
        filter = s0

        // ~2m jitter step must be ignored (< 5m threshold)
        val jitter = LatLngPoint(8.540015, 125.94000)
        val (sJitter, accJitter) = SmartGpsDriveFilter.step(filter, jitter)
        assertFalse(accJitter)
        assertEquals(filter.allVertices.size, sJitter.allVertices.size)

        // Walk a nearly straight highway with slight 0.8m wobble every ~18m
        val straightSteps = listOf(
            LatLngPoint(8.54016, 125.940005),
            LatLngPoint(8.54032, 125.939995),
            LatLngPoint(8.54048, 125.940007),
            LatLngPoint(8.54064, 125.940000)
        )
        for (pt in straightSteps) {
            val (next, accepted) = SmartGpsDriveFilter.step(filter, pt)
            assertTrue(accepted)
            filter = next
        }
        // Straight stretch collapses cleanly to start + end
        assertEquals(2, filter.allVertices.size)

        // Now make a sharp 25m dogleg bend east -> must preserve corner + endpoint
        val bendCorner = LatLngPoint(8.54064, 125.94025)
        val afterBend = LatLngPoint(8.54090, 125.94025)
        val (sBend, accBend) = SmartGpsDriveFilter.step(filter, bendCorner)
        assertTrue(accBend)
        val (sAfter, accAfter) = SmartGpsDriveFilter.step(sBend, afterBend)
        assertTrue(accAfter)

        assertTrue("Expected >= 3 vertices after 25m turn, got ${sAfter.allVertices.size}", sAfter.allVertices.size >= 3)
        assertTrue(sAfter.allVertices.any { GeoMath.haversineMeters(it, bendCorner) < 1.0 })
    }

    @Test
    fun `road measure session defaults to 3 percent sag and computes total fiber and pole estimates`() {
        val measure = com.example.viewmodel.RoadMeasureSession(
            vertices = listOf(
                LatLngPoint(8.50000, 125.90000),
                LatLngPoint(8.50000, 125.90100)
            ),
            loopReserveMeters = 20.0
        )
        assertEquals(3.0, measure.slackPercent, 0.0001)
        assertTrue(measure.roadMeters > 100.0)
        assertEquals(measure.roadMeters * 1.03, measure.fiberWithSagMeters, 0.001)
        assertEquals(measure.fiberWithSagMeters + 20.0, measure.totalFiberNeededMeters, 0.001)
        assertEquals(measure.estimatedSpans + 1, measure.estimatedPoles)
        assertTrue(measure.estimatedSpans >= 3)
    }

    @Test
    fun `gps drive filter prepend mode places newest dot at index 0 ahead of existing origin`() {
        val existingOrigin = LatLngPoint(8.55000, 125.95000)
        val existingEnd = LatLngPoint(8.55000, 125.95100)
        var filter = SmartGpsDriveFilter.BufferState(
            prefixVertices = listOf(existingOrigin, existingEnd),
            isPrepend = true
        )

        val g1 = LatLngPoint(8.55000, 125.94980) // ~22m west of origin
        val g2 = LatLngPoint(8.550005, 125.94960) // straight west
        val g3 = LatLngPoint(8.55000, 125.94940) // newest 0m origin
        listOf(g1, g2, g3).forEach { pt ->
            val (next, accepted) = SmartGpsDriveFilter.step(filter, pt)
            assertTrue(accepted)
            filter = next
        }

        val verts = filter.allVertices
        assertEquals("Newest prepended GPS dot must become Dot #0", g3, verts.first())
        assertEquals(existingOrigin, verts[verts.size - 2])
        assertEquals(existingEnd, verts.last())
        // Straight 3-point GPS stretch simplifies to [g3, g1, existingOrigin, existingEnd]
        assertEquals(4, verts.size)
    }

    @Test
    fun `route edit session recalculates vertex chainages physical and optical meters on midpoint and prepend`() {
        val route = com.example.data.db.FiberRouteEntity(
            uuid = "r-edit-1",
            name = "Trunk North",
            coreCount = "24C",
            colorHex = "#00E5FF",
            slackPercent = 3.0,
            totalPhysicalMeters = 100.0,
            isVisible = true,
            updatedAt = 1L,
            updatedBy = "Tech"
        )
        val v0 = LatLngPoint(8.50000, 125.90000)
        val v1 = LatLngPoint(8.50000, 125.90100)
        val initial = com.example.viewmodel.RouteEditSession(
            route = route,
            vertices = listOf(v0, v1),
            selectedVertexIndex = 0
        )

        assertEquals(0.0, initial.selectedChainageMeters!!, 0.001)
        assertEquals(initial.physicalMeters * 1.03, initial.opticalMeters, 0.001)

        // Insert midpoint between Dot 0 and Dot 1
        val mid = GeoMath.midpointLatLng(v0, v1)
        val withMid = initial.copy(vertices = listOf(v0, mid, v1), selectedVertexIndex = 1)
        assertEquals(3, withMid.vertices.size)
        assertEquals(initial.physicalMeters / 2.0, withMid.selectedChainageMeters!!, 0.2)
        assertEquals(initial.physicalMeters, withMid.physicalMeters, 0.2)

        // Prepend new origin west of v0
        val newOrigin = LatLngPoint(8.50000, 125.89900)
        val prepended = withMid.copy(vertices = listOf(newOrigin, v0, mid, v1), selectedVertexIndex = 0)
        assertEquals(0.0, prepended.selectedChainageMeters!!, 0.001)
        assertTrue(prepended.physicalMeters > initial.physicalMeters * 1.8)
        assertEquals(prepended.physicalMeters * 1.03, prepended.opticalMeters, 0.001)
    }
}
