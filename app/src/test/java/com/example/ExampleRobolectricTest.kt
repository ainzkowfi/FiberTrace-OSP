package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.ainzkowfi.fibertrace.BuildConfig
import com.ainzkowfi.fibertrace.R
import com.example.audio.SoundCue
import com.example.audio.SoundEffectsManager
import com.example.data.db.AssetPinEntity
import com.example.data.db.AssetType
import com.example.data.db.DefaultPhilippinesMap
import com.example.data.db.FiberRouteEntity
import com.example.data.db.FiberRouteWithDetails
import com.example.data.db.LabelDensity
import com.example.data.db.MapStyleMode
import com.example.data.db.OfflineMapEntry
import com.example.data.db.OfflineMapSourceType
import com.example.data.db.PreferencesRepository
import com.example.data.db.RepairLogEntity
import com.example.data.db.RepairType
import com.example.data.db.UserSettings
import com.example.location.GpsTelemetry
import com.example.map.LocalPmTilesServer
import com.example.map.MapStyleBuilder
import com.example.ui.components.DrawingActionDock
import com.example.ui.components.MapSettingsSheet
import com.example.ui.components.CompactTopStatsPill
import com.example.ui.components.TopStatModalKind
import com.example.ui.screens.IdleBottomHud
import com.example.ui.theme.FiberTraceTheme
import com.example.viewmodel.DrawingInputMode
import com.example.viewmodel.DrawingSession
import com.example.viewmodel.MainUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.HttpURLConnection
import java.net.URL

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app identity matches FiberTrace-OSP and custom applicationId`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("FiberTrace-OSP", appName)
        assertEquals("com.ainzkowfi.fibertrace", BuildConfig.APPLICATION_ID)
        assertEquals("1.4.0", BuildConfig.VERSION_NAME)
        assertEquals(5, BuildConfig.VERSION_CODE)
    }

    @Test
    fun `bundled philippines default pmtiles asset is valid v3 archive`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.assets.open(DefaultPhilippinesMap.uriOrAssetPath).use { stream ->
            val header = ByteArray(8)
            val read = stream.read(header)
            assertEquals(8, read)
            assertEquals("PMTiles", String(header, 0, 7, Charsets.US_ASCII))
            assertEquals(3, header[7].toInt() and 0xFF)
        }
    }

    @Test
    fun `offline map store keeps default Philippines map and blocks deleting below one map`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = PreferencesRepository(context)

        val initial = repo.settingsFlow.first()
        assertEquals(1, initial.offlineMaps.size)
        assertEquals(DefaultPhilippinesMap.id, initial.activeMap.id)

        // Attempt to delete when only 1 map exists -> blocked
        val blockedResult = repo.deleteMapIfAllowed(DefaultPhilippinesMap.id)
        assertNull(blockedResult)
        assertEquals(1, repo.settingsFlow.first().offlineMaps.size)

        // Import a second map -> count becomes 2 and newly added becomes active
        val secondMap = OfflineMapEntry(
            id = "custom_butuan",
            name = "Butuan City Extract",
            sourceType = OfflineMapSourceType.SAF_URI,
            uriOrAssetPath = "content://maps/butuan.pmtiles",
            fileSizeBytes = 250_000L,
            centerLat = 8.9475,
            centerLng = 125.5406,
            centerZoom = 11,
            isBuiltIn = false
        )
        repo.addAndActivateMap(secondMap)
        val afterAdd = repo.settingsFlow.first()
        assertEquals(2, afterAdd.offlineMaps.size)
        assertEquals(secondMap.id, afterAdd.activeMap.id)

        // Deleting the active second map succeeds and falls back to the remaining map
        val nextActive = repo.deleteMapIfAllowed(secondMap.id)
        assertNotNull(nextActive)
        assertEquals(DefaultPhilippinesMap.id, nextActive!!.id)

        val afterDelete = repo.settingsFlow.first()
        assertEquals(1, afterDelete.offlineMaps.size)
        assertTrue(afterDelete.offlineMaps.any { it.id == DefaultPhilippinesMap.id })

        // Deleting the last remaining map is blocked again
        val blockedAgain = repo.deleteMapIfAllowed(DefaultPhilippinesMap.id)
        assertNull(blockedAgain)
        assertEquals(1, repo.settingsFlow.first().offlineMaps.size)
    }

    @Test
    fun `local pmtiles server serves Philippines range bytes and offline glyphs`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val server = LocalPmTilesServer(context)
        try {
            val meta = server.startWithAsset(DefaultPhilippinesMap.uriOrAssetPath, "philippines_test.pmtiles")
            assertEquals(4, meta.minZoom)
            assertEquals(11, meta.maxZoom)
            assertEquals(DefaultPhilippinesMap.fileSizeBytes, meta.fileSizeBytes)

            val viewport = meta.toViewportBounds()
            val latSpan = meta.maxLat - meta.minLat
            val lngSpan = meta.maxLng - meta.minLng
            assertTrue("Expected >=49% offset beyond minLat", (meta.minLat - viewport.minLat) >= latSpan * 0.49)
            assertTrue("Expected >=49% offset beyond maxLat", (viewport.maxLat - meta.maxLat) >= latSpan * 0.49)
            assertTrue("Expected >=49% offset beyond minLng", (meta.minLng - viewport.minLng) >= lngSpan * 0.49)
            assertTrue("Expected >=49% offset beyond maxLng", (viewport.maxLng - meta.maxLng) >= lngSpan * 0.49)
            assertEquals(5.0, viewport.minZoom, 0.01)
            assertTrue(viewport.maxZoom >= 18.0)
            assertTrue(viewport.contains(meta.minLat, meta.minLng))
            assertTrue(viewport.contains(meta.maxLat, meta.maxLng))

            assertTrue(meta.contains(14.5995, 120.9842)) // Manila
            assertTrue(meta.contains(10.3157, 123.8854)) // Cebu City
            assertTrue(meta.contains(7.1907, 125.4553))  // Davao City
            assertTrue(meta.contains(8.0500, 126.0600))  // Trento, Agusan del Sur
            assertTrue(meta.contains(16.4023, 120.5960)) // Baguio
            assertTrue(meta.contains(9.7890, 118.7350))  // Puerto Princesa
            assertFalse(meta.contains(35.6762, 139.6503)) // Tokyo is outside Philippines bounds
            assertFalse(meta.contains(1.3521, 103.8198))  // Singapore is outside Philippines bounds

            val pmtilesUrl = server.getActivePmtilesUrl()
            assertNotNull(pmtilesUrl)
            val headConn = (URL(pmtilesUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
            }
            assertEquals(200, headConn.responseCode)
            assertEquals("bytes", headConn.getHeaderField("Accept-Ranges"))
            assertEquals(meta.fileSizeBytes.toString(), headConn.getHeaderField("Content-Length"))
            headConn.disconnect()

            val conn = (URL(pmtilesUrl).openConnection() as HttpURLConnection).apply {
                setRequestProperty("Range", "bytes=0-126")
            }
            assertEquals(206, conn.responseCode)
            val bytes = conn.inputStream.use { it.readBytes() }
            assertEquals(127, bytes.size)
            assertEquals("PMTiles", String(bytes, 0, 7, Charsets.US_ASCII))
            assertEquals(3, bytes[7].toInt() and 0xFF)
            conn.disconnect()

            val tilesTemplate = server.getTilesUrlTemplate()
            assertNotNull(tilesTemplate)
            val manilaTileUrl = tilesTemplate!!
                .replace("{z}", "11")
                .replace("{x}", "1712")
                .replace("{y}", "940")
            val tConn = URL(manilaTileUrl).openConnection() as HttpURLConnection
            assertEquals(200, tConn.responseCode)
            val mvtBytes = tConn.inputStream.use { it.readBytes() }
            assertTrue("Expected non-empty decoded MVT tile for Manila z11", mvtBytes.isNotEmpty())
            tConn.disconnect()

            val outsideTileUrl = tilesTemplate
                .replace("{z}", "11")
                .replace("{x}", "100")
                .replace("{y}", "100")
            val oConn = URL(outsideTileUrl).openConnection() as HttpURLConnection
            assertEquals(204, oConn.responseCode)
            oConn.disconnect()

            val glyphsUrl = server.getGlyphsUrlTemplate()!!
                .replace("{fontstack}", "Noto%20Sans%20Regular")
                .replace("{range}", "0-255")
            val gConn = URL(glyphsUrl).openConnection() as HttpURLConnection
            assertEquals(200, gConn.responseCode)
            val glyphPbf = gConn.inputStream.use { it.readBytes() }
            assertTrue("Expected bundled Noto Sans 0-255 glyph PBF", glyphPbf.size > 50_000)
            gConn.disconnect()
        } finally {
            server.stop()
        }
    }

    @Test
    fun `map style builder uses valid match filters fade transitions and direct tiles config`() {
        val sampleMeta = com.example.map.PmTilesMetadata(
            minZoom = 8,
            maxZoom = 13,
            minLat = 7.75,
            minLng = 125.0,
            maxLat = 9.32,
            maxLng = 126.45,
            centerZoom = 9,
            centerLat = 8.535,
            centerLng = 125.755,
            fileSizeBytes = 9_716_288L
        )
        val jsonStr = MapStyleBuilder.buildStyleJson(
            pmtilesHttpUrl = "http://127.0.0.1:9999/maps/agusan.pmtiles",
            glyphsUrlTemplate = "http://127.0.0.1:9999/glyphs/{fontstack}/{range}.pbf",
            styleMode = MapStyleMode.NIGHT_OUTAGE,
            labelDensity = LabelDensity.ALL,
            tilesUrlTemplate = "http://127.0.0.1:9999/tiles/agusan/{z}/{x}/{y}.pbf",
            sourceMetadata = sampleMeta
        )
        val root = JSONObject(jsonStr)
        assertEquals("http://127.0.0.1:9999/glyphs/{fontstack}/{range}.pbf", root.getString("glyphs"))
        assertTrue(root.getJSONObject("transition").getInt("duration") > 0)

        val src = root.getJSONObject("sources").getJSONObject("offline_pmtiles")
        assertEquals(8, src.getInt("minzoom"))
        assertEquals(13, src.getInt("maxzoom"))
        assertEquals("xyz", src.getString("scheme"))
        assertEquals(4, src.getJSONArray("bounds").length())

        val layers = root.getJSONArray("layers")
        val layerList = (0 until layers.length()).map { layers.getJSONObject(it) }
        val layerIds = layerList.map { it.getString("id") }
        assertTrue(layerIds.contains("earth-base"))
        assertTrue(layerIds.contains("landuse-base"))
        assertTrue(layerIds.contains("water-fill"))
        assertTrue(layerIds.contains("water-line"))
        assertTrue(layerIds.contains("boundaries-region"))
        assertTrue(layerIds.contains("pm-roads-major"))
        assertTrue(layerIds.contains("pm-place-puroks"))
        assertTrue(layerIds.contains("pm-place-barangays"))
        assertTrue(layerIds.contains("pm-place-labels"))
        assertTrue(layerIds.contains("roads-major"))
        assertTrue(layerIds.contains("place-labels"))

        val roadsMajor = layerList.first { it.getString("id") == "roads-major" }
        assertEquals("match", roadsMajor.getJSONArray("filter").getString(0))

        val placeLabels = layerList.first { it.getString("id") == "pm-place-labels" }
        val paint = placeLabels.getJSONObject("paint")
        assertTrue(paint.has("text-opacity"))
        assertTrue(paint.getJSONObject("text-opacity-transition").getInt("duration") > 0)
    }

    @Test
    fun `sound effects manager builds bounded non-empty pcm waveforms for all cues`() {
        SoundCue.entries.forEach { cue ->
            val pcm = SoundEffectsManager.buildWaveform(cue)
            assertTrue("Expected non-empty waveform for $cue", pcm.isNotEmpty())
            val maxSample = pcm.maxOf { kotlin.math.abs(it.toInt()) }
            assertTrue("Expected audible energy for $cue", maxSample > 500)
        }
        val deletePcm = SoundEffectsManager.buildWaveform(SoundCue.DELETE_CONFIRMED)
        val tickPcm = SoundEffectsManager.buildWaveform(SoundCue.TAP_TICK)
        assertTrue("Delete confirmation sound should be more substantial than tap tick", deletePcm.size > tickPcm.size)
    }

    @Test
    fun `sound effects preference defaults to true and persists updates`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = PreferencesRepository(context)
        assertTrue(repo.settingsFlow.first().soundEffectsEnabled)

        repo.setSoundEffectsEnabled(false)
        assertFalse(repo.settingsFlow.first().soundEffectsEnabled)

        repo.setSoundEffectsEnabled(true)
        assertTrue(repo.settingsFlow.first().soundEffectsEnabled)
    }

    @Test
    fun `deleting a fiber route cascades soft delete to its pins and repair logs`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            com.example.data.db.AppDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            val repo = com.example.data.db.FiberPlantRepository(db.fiberDao())
            val r1 = com.example.data.db.FiberRouteEntity(
                uuid = "route-a",
                name = "Route A",
                coreCount = "24C",
                colorHex = "#00E5FF",
                slackPercent = 3.0,
                totalPhysicalMeters = 500.0,
                updatedAt = 100L,
                updatedBy = "Tech1"
            )
            val r2 = r1.copy(uuid = "route-b", name = "Route B")
            repo.saveRoute(
                r1,
                listOf(
                    com.example.data.db.FiberVertexEntity("v1", "route-a", 0, 8.5, 125.9),
                    com.example.data.db.FiberVertexEntity("v2", "route-a", 1, 8.504, 125.9)
                )
            )
            repo.saveRoute(
                r2,
                listOf(
                    com.example.data.db.FiberVertexEntity("v3", "route-b", 0, 8.51, 125.91),
                    com.example.data.db.FiberVertexEntity("v4", "route-b", 1, 8.514, 125.91)
                )
            )

            repo.upsertPin(
                com.example.data.db.AssetPinEntity(
                    uuid = "pin-loop-a",
                    routeUuid = "route-a",
                    assetType = com.example.data.db.AssetType.SLACK_COIL.name,
                    label = "LOOP-01",
                    chainageMeters = 200.0,
                    latitude = 8.502,
                    longitude = 125.9,
                    notes = "30m service coil",
                    updatedAt = 100L,
                    updatedBy = "Tech1",
                    loopMeters = 30.0
                )
            )
            repo.upsertPin(
                com.example.data.db.AssetPinEntity(
                    uuid = "pin-b",
                    routeUuid = "route-b",
                    assetType = com.example.data.db.AssetType.NAP.name,
                    label = "NAP-01",
                    chainageMeters = 120.0,
                    latitude = 8.511,
                    longitude = 125.91,
                    notes = "Keep alive",
                    updatedAt = 100L,
                    updatedBy = "Tech1"
                )
            )
            repo.upsertRepair(
                com.example.data.db.RepairLogEntity(
                    uuid = "rep-a",
                    routeUuid = "route-a",
                    repairType = com.example.data.db.RepairType.POINT_SPLICE.name,
                    startChainageMeters = 250.0,
                    endChainageMeters = null,
                    startLat = 8.5025,
                    startLng = 125.9,
                    endLat = null,
                    endLng = null,
                    cause = "Tree/Branch",
                    hardwareUsed = "Dome Closure",
                    otdrLossDb = 0.12,
                    notes = "",
                    repairedAt = 100L,
                    repairedBy = "Tech1",
                    updatedAt = 100L
                )
            )

            val beforeRoutes = repo.activeRoutesWithDetails.first()
            val detailsA = beforeRoutes.first { it.route.uuid == "route-a" }
            assertEquals(30.0, detailsA.totalLoopMeters, 0.01)
            assertEquals(1, detailsA.linkedPinCount)

            repo.softDeleteRoute("route-a", "Tech2")

            val afterRoutes = repo.activeRoutesWithDetails.first()
            assertEquals(1, afterRoutes.size)
            assertEquals("route-b", afterRoutes.first().route.uuid)

            val afterPins = repo.activePins.first()
            assertEquals(1, afterPins.size)
            assertEquals("pin-b", afterPins.first().uuid)

            val afterRepairs = repo.activeRepairs.first()
            assertTrue(afterRepairs.isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun `settings sheet exposes Team Sync and Plant Backup cleanly`() {
        var qrClicked = false
        var scanClicked = false
        var wispClicked = false
        var geoJsonClicked = false
        var importClicked = false

        composeRule.setContent {
            FiberTraceTheme(darkTheme = true) {
                MapSettingsSheet(
                    settings = UserSettings(),
                    onDismiss = {},
                    onPickPmtilesClick = {},
                    onSelectMap = {},
                    onDeleteMap = {},
                    onStyleModeChange = {},
                    onLabelDensityChange = {},
                    onSoundEffectsChange = {},
                    onSaveTechnicianName = {},
                    onExportFullPlantQr = { qrClicked = true },
                    onOpenQrScanner = { scanClicked = true },
                    onExportFullPlantWispClick = { wispClicked = true },
                    onExportFullPlantGeoJsonClick = { geoJsonClicked = true },
                    onImportSyncFileClick = { importClicked = true }
                )
            }
        }

        composeRule.onNodeWithText("Team Sync & Plant Backup").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_generate_full_qr_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_scan_qr_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_export_wisp_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_export_geojson_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_import_sync_file_button").performScrollTo().performClick()

        assertTrue(qrClicked)
        assertTrue(scanClicked)
        assertTrue(wispClicked)
        assertTrue(geoJsonClicked)
        assertTrue(importClicked)

        // Check for Updates button & version readout
        var checkUpdatesClicks = 0
        composeRule.onNodeWithText("FiberTrace-OSP v1.4.0", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("check_updates_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `settings sheet Check for Updates button invokes callback and displays status message`() {
        var checkUpdatesClicks = 0
        composeRule.setContent {
            FiberTraceTheme(darkTheme = true) {
                MapSettingsSheet(
                    settings = UserSettings(),
                    isCheckingForUpdates = false,
                    updateCheckStatusMessage = "You are on the latest release (v1.4.0).",
                    onCheckForUpdatesClick = { checkUpdatesClicks++ },
                    onDismiss = {},
                    onPickPmtilesClick = {},
                    onSelectMap = {},
                    onDeleteMap = {},
                    onStyleModeChange = {},
                    onLabelDensityChange = {},
                    onSoundEffectsChange = {},
                    onSaveTechnicianName = {}
                )
            }
        }

        composeRule.onNodeWithTag("check_updates_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("update_check_status_text").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("You are on the latest release (v1.4.0).").assertIsDisplayed()
        assertEquals(1, checkUpdatesClicks)
    }

    @Test
    fun `flat bottom bar renders tiny labels under icons and toggles center add button`() {
        var homeClicks = 0
        var managerClicks = 0
        var gpsClicks = 0
        var settingsClicks = 0

        composeRule.setContent {
            var expanded by remember { mutableStateOf(false) }
            FiberTraceTheme(darkTheme = false) {
                IdleBottomHud(
                    state = MainUiState(),
                    fabExpanded = expanded,
                    onToggleFab = { expanded = !expanded },
                    onSetFabExpanded = { expanded = it },
                    onCenterGps = { gpsClicks++ },
                    onSnapToHomeServiceArea = { homeClicks++ },
                    onOpenManager = { managerClicks++ },
                    onOpenSettings = { settingsClicks++ }
                )
            }
        }

        composeRule.onNodeWithText("Home").assertIsDisplayed()
        composeRule.onNodeWithText("Layers").assertIsDisplayed()
        composeRule.onNodeWithText("Add").assertIsDisplayed()
        composeRule.onNodeWithText("GPS").assertIsDisplayed()
        composeRule.onNodeWithText("Settings").assertIsDisplayed()

        composeRule.onNodeWithTag("primary_add_fab").performClick()
        composeRule.onNodeWithText("Close").assertIsDisplayed()

        composeRule.onNodeWithTag("home_service_area_button").performClick()
        composeRule.onNodeWithTag("open_manager_button").performClick()
        composeRule.onNodeWithTag("center_gps_button").performClick()
        composeRule.onNodeWithTag("open_settings_button").performClick()

        assertEquals(1, homeClicks)
        assertEquals(1, managerClicks)
        assertEquals(1, gpsClicks)
        assertEquals(1, settingsClicks)
    }

    @Test
    fun `compact top stats pill displays lines repairs pins and loops without gnss telemetry`() {
        val route = FiberRouteEntity(
            uuid = "r-top-1",
            name = "Trunk 1",
            coreCount = "24C",
            colorHex = "#00E5FF",
            slackPercent = 0.0,
            totalPhysicalMeters = 1200.0,
            updatedAt = 1L,
            updatedBy = "Tech"
        )
        val loopPin = AssetPinEntity(
            uuid = "p-loop",
            routeUuid = "r-top-1",
            assetType = AssetType.SLACK_COIL.name,
            label = "LOOP-1",
            chainageMeters = 200.0,
            latitude = 8.5,
            longitude = 125.9,
            notes = "",
            updatedAt = 1L,
            updatedBy = "Tech",
            loopMeters = 50.0
        )
        val napPin = loopPin.copy(
            uuid = "p-nap",
            assetType = AssetType.NAP.name,
            label = "NAP-1",
            loopMeters = 0.0
        )
        val repair = RepairLogEntity(
            uuid = "rep-top-1",
            routeUuid = "r-top-1",
            repairType = RepairType.POINT_SPLICE.name,
            startChainageMeters = 300.0,
            endChainageMeters = null,
            startLat = 8.5,
            startLng = 125.9,
            endLat = null,
            endLng = null,
            cause = "Tree",
            hardwareUsed = "Dome Closure",
            otdrLossDb = 0.12,
            notes = "",
            repairedAt = 1L,
            repairedBy = "Tech",
            updatedAt = 1L
        )
        val uiState = MainUiState(
            routes = listOf(FiberRouteWithDetails(route, emptyList(), repairCount = 1, totalLoopMeters = 50.0)),
            pins = listOf(loopPin, napPin),
            repairs = listOf(repair),
            gpsTelemetry = GpsTelemetry(hasGpsFix = true, accuracyMeters = 4.0f)
        )
        var clickedKind: TopStatModalKind? = null

        composeRule.setContent {
            FiberTraceTheme(darkTheme = true) {
                CompactTopStatsPill(
                    state = uiState,
                    onStatClick = { clickedKind = it }
                )
            }
        }

        composeRule.onNodeWithTag("top_stats_bar").assertIsDisplayed()
        composeRule.onNodeWithText("1 · 1,250 m").assertIsDisplayed()
        composeRule.onNodeWithText("1 Rep").assertIsDisplayed()
        composeRule.onNodeWithText("2 Pins").assertIsDisplayed()
        composeRule.onNodeWithText("1 Loop").assertIsDisplayed()
        composeRule.onNodeWithTag("stat_gps").assertDoesNotExist()

        composeRule.onNodeWithTag("stat_fiber_lines").performClick()
        assertEquals(TopStatModalKind.LINES, clickedKind)
        composeRule.onNodeWithTag("stat_repairs").performClick()
        assertEquals(TopStatModalKind.REPAIRS, clickedKind)
        composeRule.onNodeWithTag("stat_pins").performClick()
        assertEquals(TopStatModalKind.PINS, clickedKind)
        composeRule.onNodeWithTag("stat_loops").performClick()
        assertEquals(TopStatModalKind.LOOPS, clickedKind)
    }

    @Test
    fun `drawing mode renders compact low-profile bottom peek dock with integrated info and actions`() {
        var droppedCrosshair = false
        var saved = false
        val session = DrawingSession(
            name = "Trunk North",
            coreCount = "24C",
            colorHex = "#00E5FF",
            slackPercent = 3.0,
            inputMode = DrawingInputMode.MANUAL,
            vertices = listOf(
                com.example.geo.LatLngPoint(8.500, 125.900),
                com.example.geo.LatLngPoint(8.502, 125.900)
            )
        )

        composeRule.setContent {
            FiberTraceTheme(darkTheme = true) {
                DrawingActionDock(
                    session = session,
                    onSwitchMode = {},
                    onTogglePause = {},
                    onDropCrosshair = { droppedCrosshair = true },
                    onDropGps = {},
                    onUndo = {},
                    onRedo = {},
                    onCancel = {},
                    onSave = { saved = true }
                )
            }
        }

        composeRule.onNodeWithTag("drawing_bottom_hud").assertIsDisplayed()
        composeRule.onNodeWithText("Trunk North (24C)").assertIsDisplayed()
        composeRule.onNodeWithText("2 dots", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("drop_dot_crosshair_button").performClick()
        composeRule.onNodeWithTag("save_drawing_button").performClick()
        composeRule.onNodeWithTag("drawing_undo_button").assertIsDisplayed()

        assertTrue(droppedCrosshair)
        assertTrue(saved)
    }
}
