package com.example

import com.ainzkowfi.fibertrace.BuildConfig
import com.example.data.db.AssetPinEntity
import com.example.data.db.AssetType
import com.example.data.db.FiberRouteEntity
import com.example.data.db.FiberRouteWithDetails
import com.example.data.db.FiberVertexEntity
import com.example.data.db.RepairLogEntity
import com.example.data.db.RepairType
import com.example.geo.CorridorEngine
import com.example.geo.GeoMath
import com.example.geo.LatLngPoint
import com.example.location.GpsStabilizer
import com.example.location.RawLocationSample
import com.example.media.PhotoAttachmentCodec
import com.example.sync.GeoJsonSyncConverter
import com.example.sync.MultiFrameQrAssembler
import com.example.sync.QrSyncEngine
import com.example.sync.SyncBundle
import com.example.sync.SyncDecodeResult
import com.example.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FiberPlantMathAndSyncTest {

    @Test
    fun haversineAndMagneticSnapCalculateExactChainage() {
        val polyline = listOf(
            LatLngPoint(14.6000, 120.9800),
            LatLngPoint(14.6000, 120.9850),
            LatLngPoint(14.6050, 120.9850)
        )
        val total = GeoMath.polylineLengthMeters(polyline)
        assertTrue("Expected total length > 1000m, got $total", total > 1000.0)

        // Point slightly north of midpoint of first horizontal segment
        val probe = LatLngPoint(14.60015, 120.9825)
        val snap = GeoMath.projectPointOntoPolyline(probe, polyline)
        assertNotNull(snap)
        assertEquals(0, snap!!.segmentIndex)
        assertTrue("Expected distance < 25m, got ${snap.distanceMeters}", snap.distanceMeters < 25.0)
        val halfSeg = GeoMath.haversineMeters(polyline[0], polyline[1]) / 2.0
        assertEquals(halfSeg, snap.chainageMeters, 2.0)
    }

    @Test
    fun otdrFaultInterpolationAccountsForSlack() {
        val polyline = listOf(
            LatLngPoint(14.6000, 120.9800),
            LatLngPoint(14.6100, 120.9800) // ~1,112 m north
        )
        val physicalTotal = GeoMath.polylineLengthMeters(polyline)
        val opticalTotal = GeoMath.physicalToOpticalMeters(physicalTotal, slackPercent = 3.0)
        val halfOptical = opticalTotal / 2.0

        val physicalTarget = GeoMath.opticalToPhysicalMeters(halfOptical, slackPercent = 3.0)
        val interpolated = GeoMath.interpolateAtDistance(polyline, physicalTarget)
        assertNotNull(interpolated)
        assertEquals(14.6050, interpolated!!.point.latitude, 0.0002)
        assertEquals(120.9800, interpolated.point.longitude, 0.0001)
    }

    @Test
    fun corridorEngineDetectsSharedAndSoloSegmentsWithJunctionDot() {
        val sharedStart = LatLngPoint(14.6000, 120.9800)
        val sharedMid = LatLngPoint(14.6020, 120.9800)
        val branchA = LatLngPoint(14.6040, 120.9820)
        val branchB = LatLngPoint(14.6040, 120.9780)

        val r1 = FiberRouteEntity("r1", "Trunk A", "24C", "#00E5FF", 3.0, 500.0, true, 1L, "T1")
        val r2 = FiberRouteEntity("r2", "Trunk B", "12C", "#FF6D00", 3.0, 500.0, true, 1L, "T1")

        val details = listOf(
            FiberRouteWithDetails(
                r1,
                listOf(
                    FiberVertexEntity("v1", "r1", 0, sharedStart.latitude, sharedStart.longitude),
                    FiberVertexEntity("v2", "r1", 1, sharedMid.latitude, sharedMid.longitude),
                    FiberVertexEntity("v3", "r1", 2, branchA.latitude, branchA.longitude)
                ),
                0
            ),
            FiberRouteWithDetails(
                r2,
                listOf(
                    FiberVertexEntity("v4", "r2", 0, sharedStart.latitude, sharedStart.longitude),
                    FiberVertexEntity("v5", "r2", 1, sharedMid.latitude, sharedMid.longitude),
                    FiberVertexEntity("v6", "r2", 2, branchB.latitude, branchB.longitude)
                ),
                0
            )
        )

        val result = CorridorEngine.analyzeCorridors(details)
        assertEquals(1, result.sharedCorridors.size)
        assertEquals(2, result.sharedCorridors.first().routes.size)
        assertEquals(2, result.soloSegments.size)
        assertEquals(1, result.junctionSplitDots.size)
    }

    @Test
    fun corridorEnginePreservesOffsetAndUnequalNearbyRoutes() {
        // Route A: 400m north-south segment
        val r1 = FiberRouteEntity("r1", "Highway Trunk", "48C", "#00E5FF", 3.0, 400.0, true, 1L, "T1")
        // Route B: 10m east of Route A (opposite side of road)
        val r2 = FiberRouteEntity("r2", "East Distribution", "24C", "#FF6D00", 3.0, 400.0, true, 1L, "T1")
        // Route C: 50m short span running parallel near Route A
        val r3 = FiberRouteEntity("r3", "Short Drop", "12C", "#00E676", 3.0, 50.0, true, 1L, "T1")

        val details = listOf(
            FiberRouteWithDetails(
                r1,
                listOf(
                    FiberVertexEntity("a1", "r1", 0, 8.5000, 125.9700),
                    FiberVertexEntity("a2", "r1", 1, 8.5036, 125.9700)
                ),
                0
            ),
            FiberRouteWithDetails(
                r2,
                listOf(
                    FiberVertexEntity("b1", "r2", 0, 8.5000, 125.97009), // ~10m east
                    FiberVertexEntity("b2", "r2", 1, 8.5036, 125.97009)
                ),
                0
            ),
            FiberRouteWithDetails(
                r3,
                listOf(
                    FiberVertexEntity("c1", "r3", 0, 8.5010, 125.97002),
                    FiberVertexEntity("c2", "r3", 1, 8.50145, 125.97002)
                ),
                0
            )
        )

        val result = CorridorEngine.analyzeCorridors(details)
        assertEquals(0, result.sharedCorridors.size)
        assertEquals(3, result.soloSegments.size)
        val r2Seg = result.soloSegments.first { it.route.uuid == "r2" }
        assertEquals(125.97009, r2Seg.points[0].longitude, 1e-6)
        val r3Seg = result.soloSegments.first { it.route.uuid == "r3" }
        assertEquals(8.50145, r3Seg.points[1].latitude, 1e-6)
    }

    @Test
    fun multiFrameQrReassemblyWorksOutOfOrder() {
        val routes = (1..10).map { i ->
            FiberRouteEntity("route-$i", "North Trunk Sector $i", "48C", "#00E5FF", 3.0, 1250.0 + i, true, 1000L + i, "TechA")
        }
        val vertices = routes.flatMap { r ->
            (0..6).map { idx ->
                FiberVertexEntity("${r.uuid}-v$idx", r.uuid, idx, 14.6 + idx * 0.001, 120.98 + idx * 0.001)
            }
        }
        val pins = listOf(
            AssetPinEntity("pin-1", "route-1", "NAP", "NAP-01", 320.0, 14.601, 120.981, "1:8 Splitter", true, 1000L, "TechA")
        )
        val repairs = listOf(
            RepairLogEntity(
                "rep-1", "route-1", RepairType.POINT_SPLICE.name, 450.0, null,
                14.602, 120.982, null, null, "Tree/Branch", "Dome Closure", 0.14, "Clean splice",
                1000L, "TechA", true, 1000L, false
            )
        )

        val bundle = SyncBundle(
            exportedAt = 2000L,
            exportedBy = "TechA",
            scopeLabel = "Full Fiber Plant",
            routes = routes,
            vertices = vertices,
            pins = pins,
            repairs = repairs
        )

        val packets = QrSyncEngine.encodeToQrPackets(bundle)
        assertTrue(packets.frames.isNotEmpty())

        val assembler = MultiFrameQrAssembler()
        val shuffled = packets.frames.reversed()
        var finalBundle: SyncBundle? = null
        shuffled.forEach { frame ->
            val progress = assembler.ingestFrame(frame)
            if (progress.completedBundle != null) {
                finalBundle = progress.completedBundle
            }
        }
        val decoded = finalBundle
        assertNotNull(decoded)
        assertEquals(10, decoded!!.routes.size)
        assertEquals(1, decoded.pins.size)
        assertEquals(1, decoded.repairs.size)
    }

    @Test
    fun otdrResolveAccountsForServiceLoopPinsAndReverseDirection() {
        // 1000m physical line, 0% sag, with a 30m loop at 300m and a 20m loop at 700m
        val loops = listOf(
            GeoMath.LoopMarker("LOOP-1", chainageMeters = 300.0, loopMeters = 30.0),
            GeoMath.LoopMarker("LOOP-2", chainageMeters = 700.0, loopMeters = 20.0)
        )
        assertEquals(1050.0, GeoMath.totalOpticalWithLoopsMeters(1000.0, 0.0, loops), 0.01)

        // Fault before LOOP-1 (200m optical == 200m physical)
        val beforeFirst = GeoMath.resolveOtdrTargetWithLoops(
            totalPhysicalMeters = 1000.0,
            slackPercent = 0.0,
            originChainageMeters = 0.0,
            directionSign = 1,
            otdrOpticalMeters = 200.0,
            loops = loops
        )
        assertEquals(200.0, beforeFirst.targetPhysicalMetersFromStart, 0.01)
        assertEquals(0.0, beforeFirst.passedLoopMeters, 0.01)
        assertEquals(null, beforeFirst.insideLoopLabel)

        // Fault inside LOOP-1 (315m optical -> 15m into LOOP-1 at 300m physical)
        val insideFirst = GeoMath.resolveOtdrTargetWithLoops(
            totalPhysicalMeters = 1000.0,
            slackPercent = 0.0,
            originChainageMeters = 0.0,
            directionSign = 1,
            otdrOpticalMeters = 315.0,
            loops = loops
        )
        assertEquals(300.0, insideFirst.targetPhysicalMetersFromStart, 0.01)
        assertEquals("LOOP-1", insideFirst.insideLoopLabel)
        assertEquals(15.0, insideFirst.offsetInsideLoopMeters, 0.01)

        // Fault past both loops (850m optical -> minus 30m minus 20m = 800m physical)
        val afterBoth = GeoMath.resolveOtdrTargetWithLoops(
            totalPhysicalMeters = 1000.0,
            slackPercent = 0.0,
            originChainageMeters = 0.0,
            directionSign = 1,
            otdrOpticalMeters = 850.0,
            loops = loops
        )
        assertEquals(800.0, afterBoth.targetPhysicalMetersFromStart, 0.01)
        assertEquals(50.0, afterBoth.passedLoopMeters, 0.01)
        assertEquals(null, afterBoth.insideLoopLabel)

        // Reverse shot (END -> START) at 400m optical from 1000m passes LOOP-2 (20m) at 700m -> lands at 620m
        val reverseShot = GeoMath.resolveOtdrTargetWithLoops(
            totalPhysicalMeters = 1000.0,
            slackPercent = 0.0,
            originChainageMeters = 1000.0,
            directionSign = -1,
            otdrOpticalMeters = 400.0,
            loops = loops
        )
        assertEquals(620.0, reverseShot.targetPhysicalMetersFromStart, 0.01)
        assertEquals(20.0, reverseShot.passedLoopMeters, 0.01)
    }

    @Test
    fun qrSyncExportsSchemaAndAppVersionCodeAndRejectsNewerSchema() {
        val bundle = SyncBundle(
            exportedAt = 12345L,
            exportedBy = "Tech1",
            scopeLabel = "Test Scope",
            routes = emptyList(),
            vertices = emptyList(),
            pins = emptyList(),
            repairs = emptyList()
        )
        val json = QrSyncEngine.toJson(bundle)
        assertTrue(json.contains("\"schemaVersion\":1"))
        assertTrue(json.contains("\"appVersionCode\":${BuildConfig.VERSION_CODE}"))

        // Incoming future schema must be caught BEFORE Moshi fails on incompatible/missing fields
        val newerSchemaJson = """{"schemaVersion":99,"appVersionCode":25,"futureOnlyField":true}"""
        val decoded = QrSyncEngine.decodeJsonChecked(newerSchemaJson)
        assertTrue(decoded is SyncDecodeResult.UnsupportedSchema)
        val unsupported = decoded as SyncDecodeResult.UnsupportedSchema
        assertEquals(99, unsupported.incomingSchemaVersion)
        assertEquals(QrSyncEngine.SUPPORTED_SCHEMA_VERSION, unsupported.supportedSchemaVersion)

        // Multi-frame QR assembler also surfaces unsupportedSchemaVersion cleanly
        val futureBundle = bundle.copy(schemaVersion = 3)
        val packets = QrSyncEngine.encodeToQrPackets(futureBundle)
        val assembler = MultiFrameQrAssembler()
        val progress = assembler.ingestFrame(packets.frames.first())
        assertEquals(3, progress.unsupportedSchemaVersion)
        assertNull(progress.completedBundle)
    }

    @Test
    fun updateCheckerComparesSemverAndParsesGitHubReleaseSafely() {
        assertTrue(UpdateChecker.isRemoteVersionNewer("v1.1.0", "1.0.0"))
        assertTrue(UpdateChecker.isRemoteVersionNewer("v1.0.1", "1.0.0"))
        assertTrue(UpdateChecker.isRemoteVersionNewer("2.0.0", "1.9.9"))
        assertFalse(UpdateChecker.isRemoteVersionNewer("v1.0.0", "1.0.0"))
        assertFalse(UpdateChecker.isRemoteVersionNewer("v0.9.5", "1.0.0"))
        assertFalse(UpdateChecker.isRemoteVersionNewer("1.0.0-beta", "1.0.0"))

        val newerJson = """
            {
              "tag_name": "v1.2.0",
              "html_url": "https://github.com/ainzkowfi/FiberTrace-OSP/releases/tag/v1.2.0",
              "draft": false
            }
        """.trimIndent()
        val update = UpdateChecker.parseLatestReleaseJson(newerJson, "1.0.0")
        assertNotNull(update)
        assertEquals("1.2.0", update!!.latestVersion)
        assertEquals("https://github.com/ainzkowfi/FiberTrace-OSP/releases/tag/v1.2.0", update.releaseUrl)

        val sameVersionJson = """{"tag_name": "v1.0.0", "html_url": "https://github.com/ainzkowfi/FiberTrace-OSP/releases/tag/v1.0.0"}"""
        assertNull(UpdateChecker.parseLatestReleaseJson(sameVersionJson, "1.0.0"))
        assertNull(UpdateChecker.parseLatestReleaseJson("not-json-at-all", "1.0.0"))
    }

    @Test
    fun gpsStabilizerLocksStandingSwayGatesCoarseNetworkAndTracksMovement() {
        val stabilizer = GpsStabilizer()
        val baseLat = 8.506000
        val baseLng = 125.978000

        // Initial GPS fix (~4m accuracy)
        val first = stabilizer.process(
            RawLocationSample(
                latitude = baseLat,
                longitude = baseLng,
                accuracyMeters = 4.0f,
                speedMps = 0.2f,
                bearingDegrees = 0f,
                hasBearing = false,
                provider = "gps",
                timestampMs = 1_000L
            )
        )
        assertNotNull(first)
        assertTrue(first!!.isStationary)
        assertEquals(baseLat, first.latitude!!, 1e-7)
        assertEquals(baseLng, first.longitude!!, 1e-7)

        // Simulate random +/-0.5m to 0.8m standing sway in multiple directions around base
        // ~0.000005 deg lat ~= 0.56m, ~0.000005 deg lng ~= 0.55m
        val sways = listOf(
            0.000005 to 0.000004,
            -0.000005 to 0.000003,
            0.000004 to -0.000005,
            -0.000004 to -0.000004,
            0.000006 to 0.0
        )
        sways.forEachIndexed { idx, (dLat, dLng) ->
            val out = stabilizer.process(
                RawLocationSample(
                    latitude = baseLat + dLat,
                    longitude = baseLng + dLng,
                    accuracyMeters = 4.2f,
                    speedMps = 0.35f,
                    bearingDegrees = 45f * idx,
                    hasBearing = true,
                    provider = "gps",
                    timestampMs = 2_000L + idx * 1_000L
                )
            )
            assertNotNull(out)
            assertTrue("Should stay locked during standing sway #$idx", out!!.isStationary)
            assertEquals("Latitude must not sway while standing (#$idx)", baseLat, out.latitude!!, 1e-7)
            assertEquals("Longitude must not sway while standing (#$idx)", baseLng, out.longitude!!, 1e-7)
        }

        // Coarse network fix 30m away arriving within 15s must be rejected
        val rejectedNet = stabilizer.process(
            RawLocationSample(
                latitude = baseLat + 0.0003,
                longitude = baseLng + 0.0003,
                accuracyMeters = 28.0f,
                speedMps = 0f,
                bearingDegrees = 0f,
                hasBearing = false,
                provider = "network",
                timestampMs = 7_500L
            )
        )
        assertNull("Coarse network fix should be rejected while fresh GPS is active", rejectedNet)

        // Walking 10m north at 1.4 m/s breaks deadband and updates location smoothly
        val movedLat = baseLat + 0.00009 // ~10m north
        val moved = stabilizer.process(
            RawLocationSample(
                latitude = movedLat,
                longitude = baseLng,
                accuracyMeters = 3.8f,
                speedMps = 1.4f,
                bearingDegrees = 0f,
                hasBearing = true,
                provider = "gps",
                timestampMs = 9_000L
            )
        )
        assertNotNull(moved)
        assertFalse(moved!!.isStationary)
        assertTrue("Expected smoothed coordinate to advance north", moved.latitude!! > baseLat + 0.00003)
        assertTrue("Expected smoothed EMA coordinate not to overshoot target", moved.latitude <= movedLat)

        // Circular compass smoothing wraps cleanly across 355 -> 5 degrees
        val wrapped = GpsStabilizer.smoothCompassBearing(355f, 5f, alpha = 0.5f)
        assertEquals(0f, GpsStabilizer.angularDistanceDegrees(wrapped, 0f), 0.1f)
    }

    @Test
    fun geoJsonExportAndImportRoundTripsPlantAndChecksSchemaVersion() {
        val route = FiberRouteEntity(
            uuid = "route-geo-1",
            name = "San Francisco Trunk",
            coreCount = "48C",
            colorHex = "#00E5FF",
            slackPercent = 3.0,
            totalPhysicalMeters = 640.0,
            isVisible = true,
            updatedAt = 5000L,
            updatedBy = "TechGeo"
        )
        val vertices = listOf(
            FiberVertexEntity("v-geo-0", route.uuid, 0, 8.5010, 125.9710),
            FiberVertexEntity("v-geo-1", route.uuid, 1, 8.5040, 125.9740)
        )
        val loopPin = AssetPinEntity(
            uuid = "pin-loop-1",
            routeUuid = route.uuid,
            assetType = AssetType.SLACK_COIL.name,
            label = "LOOP-BAYUGAN-1",
            chainageMeters = 250.0,
            latitude = 8.5025,
            longitude = 125.9725,
            notes = "Pole #14 service coil",
            isVisible = true,
            updatedAt = 5100L,
            updatedBy = "TechGeo",
            loopMeters = 35.0
        )
        val repair = RepairLogEntity(
            uuid = "repair-geo-1",
            routeUuid = route.uuid,
            repairType = RepairType.REPLACED_SPAN.name,
            startChainageMeters = 310.0,
            endChainageMeters = 360.0,
            startLat = 8.5028,
            startLng = 125.9728,
            endLat = 8.5032,
            endLng = 125.9732,
            cause = "Truck Snag",
            hardwareUsed = "Dome Closure",
            otdrLossDb = 0.18,
            notes = "Mid-span splice",
            repairedAt = 5200L,
            repairedBy = "TechGeo",
            isVisible = true,
            updatedAt = 5200L,
            isDeleted = false
        )

        val bundle = SyncBundle(
            exportedAt = 6000L,
            exportedBy = "TechGeo",
            scopeLabel = "Full Fiber Plant",
            routes = listOf(route),
            vertices = vertices,
            pins = listOf(loopPin),
            repairs = listOf(repair)
        )

        val geoJson = GeoJsonSyncConverter.exportToGeoJson(bundle)
        assertTrue(geoJson.contains("\"FeatureCollection\""))
        assertTrue(geoJson.contains("\"LineString\""))
        assertTrue(geoJson.contains("\"schemaVersion\": 1"))

        val decodedResult = GeoJsonSyncConverter.decodeGeoJsonOrWisp(geoJson)
        assertTrue(decodedResult is SyncDecodeResult.Success)
        val decoded = (decodedResult as SyncDecodeResult.Success).bundle
        assertEquals(1, decoded.routes.size)
        assertEquals("San Francisco Trunk", decoded.routes.first().name)
        assertEquals(2, decoded.vertices.size)
        assertEquals(1, decoded.pins.size)
        assertEquals(35.0, decoded.pins.first().loopMeters, 0.01)
        assertEquals(AssetType.SLACK_COIL.name, decoded.pins.first().assetType)
        assertEquals(1, decoded.repairs.size)
        assertEquals(0.18, decoded.repairs.first().otdrLossDb, 0.01)
        assertEquals(8.5032, decoded.repairs.first().endLat!!, 1e-6)

        // Also accepts native .wisp JSON seamlessly
        val wispJson = QrSyncEngine.toJson(bundle)
        val wispDecoded = GeoJsonSyncConverter.decodeGeoJsonOrWisp(wispJson)
        assertTrue(wispDecoded is SyncDecodeResult.Success)
        assertEquals(1, (wispDecoded as SyncDecodeResult.Success).bundle.routes.size)

        // Rejects GeoJSON carrying a newer schemaVersion
        val futureGeoJson = """
            {
              "type": "FeatureCollection",
              "properties": {"schemaVersion": 99},
              "features": []
            }
        """.trimIndent()
        val futureRes = GeoJsonSyncConverter.decodeGeoJsonOrWisp(futureGeoJson)
        assertTrue(futureRes is SyncDecodeResult.UnsupportedSchema)
    }

    @Test
    fun photoAttachmentCodecSanitizesNamesAndRoundTripsSync() {
        val raw = "osp_1.jpg|../secret.jpg|osp_2.jpg|bad/path.png|osp_1.jpg| "
        val decoded = PhotoAttachmentCodec.decode(raw)
        assertEquals(listOf("osp_1.jpg", "osp_2.jpg"), decoded)

        val appended = PhotoAttachmentCodec.append(PhotoAttachmentCodec.encode(decoded), listOf("osp_3.jpg", "evil..jpg"))
        assertEquals("osp_1.jpg|osp_2.jpg|osp_3.jpg", appended)

        val removed = PhotoAttachmentCodec.remove(appended, "osp_2.jpg")
        assertEquals("osp_1.jpg|osp_3.jpg", removed)

        val pin = AssetPinEntity(
            uuid = "pin-photo-1",
            routeUuid = null,
            assetType = AssetType.NAP.name,
            label = "NAP-12",
            chainageMeters = 0.0,
            latitude = 8.501,
            longitude = 125.971,
            notes = "Clear pole shot",
            isVisible = true,
            updatedAt = 7000L,
            updatedBy = "TechA",
            photoPaths = removed
        )
        val bundle = SyncBundle(
            exportedAt = 7100L,
            exportedBy = "TechA",
            scopeLabel = "Pin Photos",
            routes = emptyList(),
            vertices = emptyList(),
            pins = listOf(pin),
            repairs = emptyList()
        )
        val geoJson = GeoJsonSyncConverter.exportToGeoJson(bundle)
        val decodedGeo = GeoJsonSyncConverter.decodeGeoJsonOrWisp(geoJson) as SyncDecodeResult.Success
        assertEquals("osp_1.jpg|osp_3.jpg", decodedGeo.bundle.pins.first().photoPaths)

        val wispJson = QrSyncEngine.toJson(bundle)
        val decodedWisp = GeoJsonSyncConverter.decodeGeoJsonOrWisp(wispJson) as SyncDecodeResult.Success
        assertEquals("osp_1.jpg|osp_3.jpg", decodedWisp.bundle.pins.first().photoPaths)
    }

    @Test
    fun dotOverlapGuardPreventsDuplicateDotsAndSupportsMoveIgnoreIndex() {
        val existing = listOf(
            LatLngPoint(8.500000, 125.970000),
            LatLngPoint(8.500500, 125.970000) // ~55.6m north
        )
        // ~0.5m away from existing[0] -> rejected
        val nearStart = LatLngPoint(8.500004, 125.970002)
        assertTrue(GeoMath.isTooCloseToExisting(nearStart, existing))

        // When moving existing[0] slightly (<2m from its old position), ignoreIndex = 0 permits it
        assertFalse(GeoMath.isTooCloseToExisting(nearStart, existing, ignoreIndex = 0))

        // Still rejects if moving existing[0] within <2m of existing[1]
        val nearSecond = LatLngPoint(8.500503, 125.970001)
        assertTrue(GeoMath.isTooCloseToExisting(nearSecond, existing, ignoreIndex = 0))

        // Batch filtering removes candidates close to existing AND internal near-duplicates
        val farPoint1 = LatLngPoint(8.501000, 125.970000)
        val duplicateOfFar1 = LatLngPoint(8.501003, 125.970002)
        val farPoint2 = LatLngPoint(8.501500, 125.970000)
        val filtered = GeoMath.filterNonOverlappingBatch(
            candidates = listOf(nearStart, farPoint1, duplicateOfFar1, farPoint2),
            existing = existing
        )
        assertEquals(listOf(farPoint1, farPoint2), filtered)
    }
}
