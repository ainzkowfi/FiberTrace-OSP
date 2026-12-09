package com.example

import android.graphics.PointF
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.example.data.db.AssetPinEntity
import com.example.data.db.AssetType
import com.example.data.db.FiberRouteEntity
import com.example.data.db.FiberRouteWithDetails
import com.example.data.db.FiberVertexEntity
import com.example.data.db.RepairLogEntity
import com.example.data.db.RepairType
import com.example.geo.CorridorCandidate
import com.example.geo.LatLngPoint
import com.example.geo.SnapProjection
import com.example.location.GpsTelemetry
import com.example.ui.components.AssetPinDialog
import com.example.ui.components.AssetPinVisuals
import com.example.ui.components.DrawingActionDock
import com.example.ui.components.EditPinActionDock
import com.example.ui.components.EditRouteActionDock
import com.example.ui.components.OtdrActionDock
import com.example.ui.components.OtdrLiveCountdownPill
import com.example.ui.components.PinInspectionActionDock
import com.example.ui.components.RepairInspectionActionDock
import com.example.ui.components.RepairLogSheet
import com.example.ui.components.RepairPickActionDock
import com.example.ui.components.RoadMeasureActionDock
import com.example.ui.components.RouteInspectionActionDock
import com.example.ui.theme.FiberTraceTheme
import com.example.viewmodel.SnapAnchor
import com.example.viewmodel.ActiveOverlayState
import com.example.viewmodel.AnchorBubbleState
import com.example.viewmodel.DrawingInputMode
import com.example.viewmodel.DrawingSession
import com.example.viewmodel.MapInteractionMode
import com.example.viewmodel.OtdrOriginMode
import com.example.viewmodel.OtdrSession
import com.example.viewmodel.PendingPinPlacement
import com.example.viewmodel.PinEditSession
import com.example.viewmodel.RepairPickSession
import com.example.viewmodel.RoadMeasureSession
import com.example.viewmodel.RouteEditSession
import com.example.viewmodel.resolveActiveOverlayState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OverlayHudArchitectureTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleRoute(uuid: String = "route-1", name: String = "Trunk Alpha"): FiberRouteWithDetails {
        val entity = FiberRouteEntity(
            uuid = uuid,
            name = name,
            coreCount = "24C",
            colorHex = "#00E5FF",
            slackPercent = 3.0,
            totalPhysicalMeters = 900.0,
            updatedAt = 1L,
            updatedBy = "Tech"
        )
        val vertices = listOf(
            FiberVertexEntity("v0", uuid, 0, 8.0500, 126.0600),
            FiberVertexEntity("v1", uuid, 1, 8.0545, 126.0600),
            FiberVertexEntity("v2", uuid, 2, 8.0581, 126.0600)
        )
        return FiberRouteWithDetails(entity, vertices, repairCount = 1, totalLoopMeters = 20.0)
    }

    private fun samplePin(): AssetPinEntity = AssetPinEntity(
        uuid = "pin-1",
        routeUuid = "route-1",
        assetType = AssetType.NAP.name,
        label = "NAP-101",
        chainageMeters = 250.0,
        latitude = 8.052,
        longitude = 126.060,
        notes = "Pole #14",
        updatedAt = 1L,
        updatedBy = "Tech"
    )

    private fun sampleRepair(): RepairLogEntity = RepairLogEntity(
        uuid = "rep-1",
        routeUuid = "route-1",
        repairType = RepairType.POINT_SPLICE.name,
        startChainageMeters = 410.0,
        endChainageMeters = null,
        startLat = 8.053,
        startLng = 126.060,
        endLat = null,
        endLng = null,
        cause = "Tree",
        hardwareUsed = "Dome Closure",
        otdrLossDb = 0.08,
        notes = "",
        repairedAt = 1L,
        repairedBy = "Tech",
        updatedAt = 1L
    )

    @Test
    fun `resolveActiveOverlayState enforces strict single-slot mutual exclusion`() {
        val route = sampleRoute()
        val pin = samplePin()
        val repair = sampleRepair()
        val bubble = AnchorBubbleState(
            tapPoint = LatLngPoint(8.051, 126.060),
            screenPoint = PointF(120f, 320f),
            candidates = listOf(
                CorridorCandidate(
                    routeWithDetails = route,
                    snap = SnapProjection(
                        snappedPoint = LatLngPoint(8.051, 126.060),
                        distanceMeters = 4.0,
                        segmentIndex = 0,
                        segmentFraction = 0.22,
                        chainageMeters = 110.0
                    )
                )
            )
        )
        val drawing = DrawingSession(name = "Test", coreCount = "12C", colorHex = "#00E5FF", slackPercent = 3.0)
        val otdr = OtdrSession(
            route = route,
            originMode = OtdrOriginMode.START_TO_END,
            enteredDistanceMeters = 500.0,
            launchCableOffsetMeters = 0.0,
            slackPercent = 3.0,
            targetPhysicalMetersFromStart = 485.0,
            faultPoint = LatLngPoint(8.0543, 126.060),
            suspectRepairUuids = emptySet()
        )

        // Idle when empty
        assertTrue(
            resolveActiveOverlayState(
                MapInteractionMode.IDLE, listOf(route), null, null, null, null,
                null, null, null, null, null, null
            ) is ActiveOverlayState.Idle
        )

        // CorridorBubble wins over selectedRouteUuid in IDLE
        assertTrue(
            resolveActiveOverlayState(
                MapInteractionMode.IDLE, listOf(route), route.route.uuid, pin, repair, bubble,
                null, null, null, null, null, null
            ) is ActiveOverlayState.CorridorBubble
        )

        // FiberInspection resolves Repair -> Pin -> Route strictly
        assertTrue(
            resolveActiveOverlayState(
                MapInteractionMode.IDLE, listOf(route), route.route.uuid, pin, repair, null,
                null, null, null, null, null, null
            ) is ActiveOverlayState.FiberInspection.Repair
        )
        assertTrue(
            resolveActiveOverlayState(
                MapInteractionMode.IDLE, listOf(route), route.route.uuid, pin, null, null,
                null, null, null, null, null, null
            ) is ActiveOverlayState.FiberInspection.Pin
        )
        assertTrue(
            resolveActiveOverlayState(
                MapInteractionMode.IDLE, listOf(route), route.route.uuid, null, null, null,
                null, null, null, null, null, null
            ) is ActiveOverlayState.FiberInspection.Route
        )

        // OTDR takes precedence over active bubble/selection
        assertTrue(
            resolveActiveOverlayState(
                MapInteractionMode.OTDR_LOCATE, listOf(route), route.route.uuid, pin, repair, bubble,
                drawing, null, null, null, null, otdr
            ) is ActiveOverlayState.OtdrDriveMode
        )
    }

    @Test
    fun `otdr live countdown pill displays current meter mark and meters ahead to fault`() {
        val route = sampleRoute()
        val otdr = OtdrSession(
            route = route,
            originMode = OtdrOriginMode.START_TO_END,
            enteredDistanceMeters = 500.0,
            launchCableOffsetMeters = 0.0,
            slackPercent = 0.0,
            targetPhysicalMetersFromStart = 500.0,
            faultPoint = LatLngPoint(8.0545, 126.060),
            suspectRepairUuids = emptySet()
        )
        val gpsAt100m = GpsTelemetry(
            latitude = 8.0509,
            longitude = 126.0600,
            accuracyMeters = 5f,
            hasGpsFix = true
        )
        var exitClicked = false

        composeRule.setContent {
            FiberTraceTheme(darkTheme = true) {
                OtdrLiveCountdownPill(
                    otdr = otdr,
                    gps = gpsAt100m,
                    onBack = { exitClicked = true },
                    showExitButton = true
                )
            }
        }

        composeRule.onNodeWithTag("otdr_live_countdown_pill").assertIsDisplayed()
        composeRule.onNodeWithText("100 m", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("AHEAD", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("top_otdr_back_button").performClick()
        assertTrue(exitClicked)
    }

    @Test
    fun `all bottom peek docks enforce maxHeight 190dp or less`() {
        val route = sampleRoute()
        val pin = samplePin()
        val repair = sampleRepair()
        val vertices = listOf(LatLngPoint(8.050, 126.060), LatLngPoint(8.054, 126.060))
        val otdr = OtdrSession(
            route = route,
            originMode = OtdrOriginMode.START_TO_END,
            enteredDistanceMeters = 450.0,
            launchCableOffsetMeters = 0.0,
            slackPercent = 3.0,
            targetPhysicalMetersFromStart = 436.0,
            faultPoint = LatLngPoint(8.054, 126.060),
            suspectRepairUuids = emptySet()
        )

        composeRule.setContent {
            FiberTraceTheme(darkTheme = true) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    DrawingActionDock(
                        session = DrawingSession(
                            name = "Trunk A",
                            coreCount = "24C",
                            colorHex = "#00E5FF",
                            slackPercent = 3.0,
                            inputMode = DrawingInputMode.MANUAL,
                            vertices = vertices
                        ),
                        onSwitchMode = {}, onTogglePause = {}, onDropCrosshair = {},
                        onDropGps = {}, onUndo = {}, onRedo = {}, onCancel = {}, onSave = {}
                    )
                    RoadMeasureActionDock(
                        session = RoadMeasureSession(vertices = vertices),
                        onDropPinCrosshair = {}, onUseAsRoute = {}, onCycleSlack = {},
                        onCycleLoopReserve = {}, onUndo = {}, onRedo = {}, onClear = {}, onClose = {}
                    )
                    EditRouteActionDock(
                        edit = RouteEditSession(route = route.route, vertices = vertices, selectedVertexIndex = 0),
                        onSwitchToolTab = {}, onSetExtendDirection = {}, onSwitchMode = {},
                        onTogglePause = {}, onDropCrosshair = {}, onDropGps = {}, onUndo = {},
                        onRedo = {}, onSelectPrevDot = {}, onSelectNextDot = {}, onMoveHere = {},
                        onDeleteDot = {}, onFlipOrigin = {}, onCancel = {}, onSave = {}
                    )
                    EditPinActionDock(pin = pin, onMoveHere = {}, onEditDetails = {}, onCancel = {})
                    RepairPickActionDock(
                        session = RepairPickSession(),
                        onChangeType = {}, onSnapCrosshair = {}, onSnapGps = {}, onCancel = {}
                    )
                    OtdrActionDock(otdr = otdr, onCenterGps = {}, onLogRepairAtFault = {}, onExit = {})
                    RouteInspectionActionDock(
                        details = route,
                        onClose = {}, onToggleVisibility = {}, onEdit = {}, onDelete = {},
                        onOpenHistory = {}, onLaunchOtdr = {}, onShareQr = {}
                    )
                    PinInspectionActionDock(
                        pin = pin,
                        onClose = {}, onToggleVisibility = {}, onEdit = {}, onOpenPhotos = {}, onDelete = {}
                    )
                    RepairInspectionActionDock(
                        repair = repair,
                        routeName = "Trunk Alpha",
                        onClose = {}, onToggleVisibility = {}, onShareQr = {}, onOpenPhotos = {}, onDelete = {}
                    )
                }
            }
        }

        listOf(
            "drawing_bottom_hud",
            "road_measure_bottom_hud",
            "edit_route_bottom_hud",
            "edit_pin_bottom_hud",
            "repair_pick_bottom_hud",
            "otdr_drive_bottom_hud",
            "route_inspection_actions",
            "pin_inspection_actions",
            "repair_inspection_actions"
        ).forEach { tag ->
            val bounds = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
            assertTrue(
                "Expected $tag height <= 190.dp, got ${bounds.height}",
                bounds.height <= 190.dp
            )
        }
    }

    @Test
    fun `every AssetType has a unique color hex and distinct geometric shape`() {
        val entries = AssetType.entries
        val uniqueHexes = entries.map { AssetPinVisuals.colorHex(it) }.toSet()
        val uniqueColorInts = entries.map { AssetPinVisuals.colorInt(it) }.toSet()
        val uniqueShapes = entries.map { AssetPinVisuals.shapeName(it) }.toSet()

        assertEquals(entries.size, uniqueHexes.size)
        assertEquals(entries.size, uniqueColorInts.size)
        assertEquals(entries.size, uniqueShapes.size)
    }

    @Test
    fun `asset pin dialog displays distinct shape icons for all pin types and saves selection`() {
        var savedType: AssetType? = null
        var savedLoopMeters: Double? = null
        val pending = PendingPinPlacement(
            latitude = 8.052,
            longitude = 126.060,
            snappedRouteUuid = "route-1",
            snappedRouteName = "Trunk Alpha",
            chainageMeters = 250.0,
            initialAssetType = AssetType.NAP
        )

        composeRule.setContent {
            FiberTraceTheme(darkTheme = true) {
                AssetPinDialog(
                    pending = pending,
                    onDismiss = {},
                    onSave = { type, _, _, loopMeters, _ ->
                        savedType = type
                        savedLoopMeters = loopMeters
                    }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("asset_pin_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("selected_asset_pin_shape").assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ContentDescription,
                listOf("${AssetType.NAP.label} (${AssetPinVisuals.shapeName(AssetType.NAP)})")
            )
        )

        AssetType.entries.forEach { type ->
            composeRule.onNodeWithTag("asset_type_${type.name}").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("asset_shape_${type.name}", useUnmergedTree = true).assertIsDisplayed()
        }

        // Select ROUTER -> updates header icon to Router Hexagon
        composeRule.onNodeWithTag("asset_type_${AssetType.ROUTER.name}").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("selected_asset_pin_shape").performScrollTo().assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ContentDescription,
                listOf("${AssetType.ROUTER.label} (${AssetPinVisuals.shapeName(AssetType.ROUTER)})")
            )
        )

        // Select SLACK_COIL -> expands Loop Length input and saves selected type
        composeRule.onNodeWithTag("asset_type_${AssetType.SLACK_COIL.name}").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("loop_meters_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("save_pin_button").performScrollTo().performClick()

        assertEquals(AssetType.SLACK_COIL, savedType)
        assertEquals(20.0, savedLoopMeters ?: -1.0, 0.01)
    }

    @Test
    fun `inspection cards are read-only while edit docks expose Save Changes Cancel and To GPS`() {
        val route = sampleRoute()
        val originalPin = samplePin()
        val movedPin = originalPin.copy(latitude = 8.053, longitude = 126.060, chainageMeters = 330.0)
        var savedPin = false
        var gpsPinMoved = false

        composeRule.setContent {
            FiberTraceTheme(darkTheme = true) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    PinInspectionActionDock(
                        pin = originalPin,
                        onClose = {},
                        onToggleVisibility = {},
                        onEdit = {},
                        onOpenPhotos = {},
                        onDelete = {}
                    )
                    EditPinActionDock(
                        pin = movedPin,
                        originalPin = originalPin,
                        onMoveHere = {},
                        onMoveToGps = { gpsPinMoved = true },
                        onEditDetails = {},
                        onCancel = {},
                        onSaveChanges = { savedPin = true }
                    )
                }
            }
        }

        // Read-only inspection card has no standalone Move button
        composeRule.onNodeWithText("Move Here").assertDoesNotExist()
        composeRule.onNodeWithTag("pin_enter_edit_mode_button").assertIsDisplayed()

        // Edit Pin dock exposes Save Changes, Cancel, Move to GPS, Details, and live delta/coords
        composeRule.onNodeWithTag("edit_pin_details_button").assertIsDisplayed()
        composeRule.onNodeWithTag("edit_pin_move_crosshair_button").assertIsDisplayed()
        composeRule.onNodeWithTag("edit_pin_use_gps_button").performClick()
        composeRule.onNodeWithTag("save_edit_pin_button").performClick()
        composeRule.onNodeWithTag("cancel_edit_pin_button").assertIsDisplayed()

        assertTrue(gpsPinMoved)
        assertTrue(savedPin)
    }

    @Test
    fun `asset pin dialog Use My GPS updates location without wiping typed label`() {
        var savedLabel = ""
        composeRule.setContent {
            var pending by remember {
                mutableStateOf(
                    PendingPinPlacement(
                        latitude = 8.05000,
                        longitude = 126.06000,
                        snappedRouteUuid = null,
                        snappedRouteName = null,
                        chainageMeters = 0.0,
                        initialAssetType = AssetType.NAP,
                        placementId = 101L
                    )
                )
            }
            FiberTraceTheme(darkTheme = true) {
                AssetPinDialog(
                    pending = pending,
                    onDismiss = {},
                    onUseGps = {
                        pending = pending.copy(
                            latitude = 8.05500,
                            longitude = 126.06200,
                            snappedRouteUuid = "route-1",
                            snappedRouteName = "Trunk Alpha",
                            chainageMeters = 320.0
                        )
                    },
                    onSave = { _, label, _, _, _ -> savedLabel = label }
                )
            }
        }

        composeRule.onNodeWithTag("pin_label_input").performScrollTo().performTextInput("NAP-GPS-01")
        composeRule.onNodeWithTag("pin_use_gps_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("8.05500, 126.06200").assertIsDisplayed()
        composeRule.onNodeWithTag("save_pin_button").performScrollTo().performClick()
        assertEquals("NAP-GPS-01", savedLabel)
    }

    @Test
    fun `repair log sheet exposes Use My GPS button and updates snapped chainage`() {
        val route = sampleRoute()
        composeRule.setContent {
            var session by remember {
                mutableStateOf(
                    RepairPickSession(
                        repairType = RepairType.POINT_SPLICE,
                        pointA = SnapAnchor(
                            routeWithDetails = route,
                            rawPoint = LatLngPoint(8.0510, 126.0600),
                            snappedPoint = LatLngPoint(8.0510, 126.0600),
                            chainageMeters = 110.0
                        ),
                        showRepairForm = true
                    )
                )
            }
            FiberTraceTheme(darkTheme = true) {
                RepairLogSheet(
                    session = session,
                    technicianName = "Tech",
                    onDismiss = {},
                    onUseGps = {
                        session = session.copy(
                            pointA = SnapAnchor(
                                routeWithDetails = route,
                                rawPoint = LatLngPoint(8.0545, 126.0600),
                                snappedPoint = LatLngPoint(8.0545, 126.0600),
                                chainageMeters = 500.0
                            )
                        )
                    },
                    onSave = { _, _, _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithText("Snapped Chainage: 110 m").assertIsDisplayed()
        composeRule.onNodeWithTag("repair_form_use_gps_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Snapped Chainage: 500 m").assertIsDisplayed()
    }
}
