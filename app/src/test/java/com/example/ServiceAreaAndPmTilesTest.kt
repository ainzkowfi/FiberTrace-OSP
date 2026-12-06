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
}
