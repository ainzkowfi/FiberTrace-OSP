package com.example

import com.example.data.db.DefaultPhilippinesMap
import com.example.data.db.PHILIPPINES_PMTILES_FILENAME
import com.example.data.db.ServiceAreaBounds
import com.example.data.db.ServiceAreaConfig
import com.example.geo.GeoMath
import com.example.geo.LatLngPoint
import com.example.map.PmTilesMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceAreaAndPmTilesTest {

    @Test
    fun nationalPhilippinesPmTilesSupportsCountryToStreetZoomRange() {
        val phMeta = PmTilesMetadata(
            minZoom = 0,
            maxZoom = 15,
            minLat = 4.5,
            minLng = 116.8,
            maxLat = 21.2,
            maxLng = 126.7,
            centerZoom = 6,
            centerLat = DefaultPhilippinesMap.centerLat,
            centerLng = DefaultPhilippinesMap.centerLng,
            fileSizeBytes = 650_000_000L
        )
        val viewport = phMeta.toViewportBounds()
        assertEquals(5.0, viewport.minZoom, 0.01)
        assertTrue("Expected maxZoom >= 18.0, got ${viewport.maxZoom}", viewport.maxZoom >= 18.0)
        assertTrue(viewport.contains(8.05, 126.06)) // Trento, Agusan del Sur
        assertTrue(viewport.contains(14.5995, 120.9842)) // Manila
    }

    @Test
    fun regionalPmTilesKeepsTighterRegionalMinZoom() {
        val agusanMeta = PmTilesMetadata(
            minZoom = 8,
            maxZoom = 13,
            minLat = 7.75,
            minLng = 125.00,
            maxLat = 9.32,
            maxLng = 126.45,
            centerZoom = 9,
            centerLat = 8.535,
            centerLng = 125.755,
            fileSizeBytes = 9_716_288L
        )
        val viewport = agusanMeta.toViewportBounds()
        assertEquals(8.3, viewport.minZoom, 0.01)
        assertTrue(viewport.maxZoom >= 18.0)
    }

    @Test
    fun serviceAreaAutoFitRoutesComputesPaddedBoundsAndCenter() {
        val routePoints = listOf(
            LatLngPoint(8.0400, 126.0500),
            LatLngPoint(8.0600, 126.0700),
            LatLngPoint(8.0550, 126.0850)
        )
        val box = GeoMath.computeBoundsForPoints(
            points = routePoints,
            paddingFraction = 0.18,
            minHalfSpanDeg = 0.004,
            minZoom = 5.0,
            maxZoom = 16.5
        )
        assertNotNull(box)
        val b = box!!
        assertTrue(b.north > 8.0600)
        assertTrue(b.south < 8.0400)
        assertTrue(b.east > 126.0850)
        assertTrue(b.west < 126.0500)
        assertEquals(8.0500, b.centerLat, 0.0001)
        assertEquals(126.0675, b.centerLng, 0.0001)
        assertTrue("Expected zoom in [11.0, 15.5], got ${b.estimatedZoom}", b.estimatedZoom in 11.0..15.5)

        val bounds = ServiceAreaBounds(b.north, b.south, b.east, b.west)
        assertTrue(bounds.isValid)
    }

    @Test
    fun serviceAreaGpsEstimateProducesStreetLevelBoundsAtZoom15() {
        val gps = LatLngPoint(8.0480, 126.0640)
        val box = GeoMath.estimateBoundsAround(gps, zoomLevel = 15.0)
        assertEquals(8.0480, box.centerLat, 0.00001)
        assertEquals(126.0640, box.centerLng, 0.00001)
        assertEquals(15.0, box.estimatedZoom, 0.0001)
        val widthMeters = GeoMath.haversineMeters(box.centerLat, box.west, box.centerLat, box.east)
        assertTrue("Expected ~1.5km horizontal window at z15, got $widthMeters", widthMeters in 900.0..2500.0)
    }

    @Test
    fun serviceAreaConfigDefaultsAndValidationWorkCleanly() {
        val defaultCfg = ServiceAreaConfig()
        assertFalse(defaultCfg.isConfigured)
        assertTrue(defaultCfg.showBoundaryOutline)
        assertTrue(defaultCfg.bounds.isValid)

        val invalidBounds = ServiceAreaBounds(north = 8.0, south = 9.0, east = 126.0, west = 125.0)
        assertFalse(invalidBounds.isValid)
    }

    @Test
    fun defaultPhilippinesMapFallbackAndViewportContainmentWorkCleanly() {
        assertEquals(PHILIPPINES_PMTILES_FILENAME, DefaultPhilippinesMap.uriOrAssetPath)
        assertEquals("Philippines (National)", DefaultPhilippinesMap.name)
        assertEquals(6, DefaultPhilippinesMap.centerZoom)

        val phMeta = PmTilesMetadata(
            minZoom = 0,
            maxZoom = 14,
            minLat = 4.5,
            minLng = 116.8,
            maxLat = 21.2,
            maxLng = 126.7,
            centerZoom = 6,
            centerLat = DefaultPhilippinesMap.centerLat,
            centerLng = DefaultPhilippinesMap.centerLng,
            fileSizeBytes = 500_000_000L
        )
        val viewport = phMeta.toViewportBounds()
        assertEquals(5.0, viewport.minZoom, 0.01)
        assertEquals(20.0, viewport.maxZoom, 0.01)
        assertTrue(viewport.contains(DefaultPhilippinesMap.centerLat, DefaultPhilippinesMap.centerLng))
        assertFalse(viewport.contains(35.6762, 139.6503)) // Outside Philippines
    }

    @Test
    fun dynamicServiceAreaExpandsWhenRouteExceedsBoundsAndHidesOutlineWhenViewingInside() {
        val baseArea = ServiceAreaConfig(
            isConfigured = true,
            areaName = "Trento Service Area",
            centerLat = 8.050,
            centerLng = 126.065,
            zoomLevel = 14.0,
            bounds = ServiceAreaBounds(
                north = 8.060,
                south = 8.040,
                east = 126.075,
                west = 126.055
            ),
            showBoundaryOutline = true
        )

        // Points entirely inside bounds -> no expansion needed
        val insidePoints = listOf(LatLngPoint(8.048, 126.060), LatLngPoint(8.055, 126.070))
        assertEquals(null, GeoMath.expandServiceAreaIfNeeded(baseArea, insidePoints))

        // Route extends further north and east -> expands dynamically
        val extendingPoints = listOf(LatLngPoint(8.052, 126.068), LatLngPoint(8.095, 126.110))
        val expanded = GeoMath.expandServiceAreaIfNeeded(baseArea, extendingPoints)
        assertNotNull(expanded)
        assertTrue(expanded!!.bounds.north > 8.095)
        assertTrue(expanded.bounds.east > 126.110)
        assertEquals(baseArea.bounds.south, expanded.bounds.south, 1e-6)
        assertEquals(baseArea.bounds.west, expanded.bounds.west, 1e-6)

        // Outline is hidden when hovering inside bounds at working zoom (>= zoomLevel - 1.25)
        assertFalse(
            GeoMath.shouldShowServiceAreaOutline(
                config = baseArea,
                cameraCenter = LatLngPoint(8.050, 126.065),
                cameraZoom = 14.0
            )
        )
        // Outline reveals when zooming out far
        assertTrue(
            GeoMath.shouldShowServiceAreaOutline(
                config = baseArea,
                cameraCenter = LatLngPoint(8.050, 126.065),
                cameraZoom = 10.5
            )
        )
        // Outline reveals when panning outside service area
        assertTrue(
            GeoMath.shouldShowServiceAreaOutline(
                config = baseArea,
                cameraCenter = LatLngPoint(8.200, 126.200),
                cameraZoom = 14.0
            )
        )
        // Disabled outline stays hidden regardless of zoom/pan
        assertFalse(
            GeoMath.shouldShowServiceAreaOutline(
                config = baseArea.copy(showBoundaryOutline = false),
                cameraCenter = LatLngPoint(8.200, 126.200),
                cameraZoom = 9.0
            )
        )
    }

    @Test
    fun routerPinAndCableBearingCalculationAreConsistent() {
        assertEquals("Router / Switch", com.example.data.db.AssetType.ROUTER.label)
        assertEquals("RTR", com.example.data.db.AssetType.ROUTER.shortCode)

        val eastbound = listOf(LatLngPoint(8.500, 125.900), LatLngPoint(8.500, 125.910))
        val bearingEast = GeoMath.bearingAtDistanceDegrees(eastbound, targetMeters = 400.0)
        assertEquals(90.0, bearingEast, 1.0)
    }

    @Test
    fun gpsFollowAndCameraBoundsClampStrictlyToServiceArea() {
        val sa = ServiceAreaConfig(
            isConfigured = true,
            areaName = "Trento Sector",
            centerLat = 8.050,
            centerLng = 126.065,
            zoomLevel = 14.0,
            bounds = ServiceAreaBounds(
                north = 8.060,
                south = 8.040,
                east = 126.075,
                west = 126.055
            )
        )

        // Inside service area -> unchanged, not clamped
        val inside = GeoMath.clampPointToServiceArea(LatLngPoint(8.050, 126.065), sa)
        assertFalse(inside.wasClampedByServiceArea)
        assertEquals(8.050, inside.target.latitude, 1e-6)
        assertEquals(126.065, inside.target.longitude, 1e-6)

        // Outside north-east -> clamped strictly to (8.060, 126.075)
        val outside = GeoMath.clampPointToServiceArea(LatLngPoint(8.250, 126.350), sa)
        assertTrue(outside.wasClampedByServiceArea)
        assertEquals(8.060, outside.target.latitude, 1e-6)
        assertEquals(126.075, outside.target.longitude, 1e-6)

        // Effective camera bounds tighten tile bounds to Service Area bounds
        val cameraBounds = GeoMath.resolveEffectiveCameraBounds(
            viewportSouth = 4.0,
            viewportWest = 116.0,
            viewportNorth = 22.0,
            viewportEast = 127.0,
            serviceArea = sa
        )
        assertEquals(8.060, cameraBounds.north, 1e-6)
        assertEquals(8.040, cameraBounds.south, 1e-6)
        assertEquals(126.075, cameraBounds.east, 1e-6)
        assertEquals(126.055, cameraBounds.west, 1e-6)
    }

    @Test
    fun computeBoundedRepairSpanReturnsStrictlyBoundedPolylineAndEndCapBearings() {
        val route = listOf(
            LatLngPoint(8.0500, 126.0600),
            LatLngPoint(8.0590, 126.0600)
        )
        val total = GeoMath.polylineLengthMeters(route)
        val span = GeoMath.computeBoundedRepairSpan(
            routePoints = route,
            startChainageMeters = 200.0,
            endChainageMeters = 450.0
        )
        assertNotNull(span)
        val s = span!!
        val spanLength = GeoMath.polylineLengthMeters(s.polyline)
        assertEquals(250.0, spanLength, 2.0)
        assertTrue(spanLength < total)
        assertEquals(0.0, s.startCapBearingDeg, 1.5)
        assertEquals(0.0, s.endCapBearingDeg, 1.5)
    }
}
