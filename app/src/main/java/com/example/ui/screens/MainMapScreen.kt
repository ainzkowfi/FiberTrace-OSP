package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.AssetPinEntity
import com.example.data.db.FiberRouteWithDetails
import com.example.data.db.MapStyleMode
import com.example.data.db.RepairLogEntity
import com.example.data.db.RepairType
import com.example.geo.GeoMath
import com.example.geo.LatLngPoint
import com.example.map.MapLibreCanvas
import com.example.map.MapRenderData
import com.example.ui.components.AssetPinDialog
import com.example.ui.components.ColorSwatchDot
import com.example.ui.components.ConflictReviewDialog
import com.example.ui.components.CorridorRepairPickDialog
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.EditPinMetadataDialog
import com.example.ui.components.MapSettingsSheet
import com.example.ui.components.OtdrSetupSheet
import com.example.ui.components.PlantManagerSheet
import com.example.ui.components.QrExportDialog
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.RepairHistoryModal
import com.example.ui.components.RepairLogSheet
import com.example.ui.components.RollingOdometerText
import com.example.ui.components.RouteSetupDialog
import com.example.ui.components.formatTimestamp
import com.example.ui.components.tactilePressScale
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.FiberEmerald
import com.example.ui.theme.InterFamily
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.TabularMonoSmall
import com.example.viewmodel.DrawingInputMode
import com.example.viewmodel.FeedbackTone
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MapInteractionMode
import com.example.viewmodel.OtdrSession
import com.example.viewmodel.RepairPickSession
import com.example.viewmodel.StatusFeedback
import com.example.viewmodel.VisualBurst
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun MainMapScreen(
    state: MainUiState,
    onImportPmtilesUri: (Uri) -> Unit,
    onSelectOfflineMap: (com.example.data.db.OfflineMapEntry) -> Unit,
    onDeleteOfflineMap: (com.example.data.db.OfflineMapEntry) -> Unit,
    onSetStyleMode: (MapStyleMode) -> Unit,
    onSetLabelDensity: (com.example.data.db.LabelDensity) -> Unit,
    onSetSoundEffectsEnabled: (Boolean) -> Unit = {},
    onSetTechName: (String) -> Unit,
    onCameraCenterChanged: (LatLngPoint, Double) -> Unit,
    onCameraMoving: (LatLngPoint, Double) -> Unit = { _, _ -> },
    onMapTap: (LatLngPoint, android.graphics.PointF) -> Unit,
    onCenterGps: () -> Unit,
    onOpenRouteSetup: () -> Unit,
    onOpenEditRouteDetails: (FiberRouteWithDetails) -> Unit,
    onDismissRouteSetup: () -> Unit,
    onStartDrawingRoute: (String, String, String, Double, DrawingInputMode) -> Unit,
    onSaveEditedRouteDetails: (String, String, String, String, Double) -> Unit,
    onSaveDetailsAndEditRouteDots: (String, String, String, String, Double) -> Unit,
    onSwitchDrawingMode: (DrawingInputMode) -> Unit,
    onToggleGpsPause: () -> Unit,
    onDropDotCrosshair: () -> Unit,
    onDropDotGps: () -> Unit,
    onUndoDot: () -> Unit,
    onRedoDot: () -> Unit,
    onSaveDrawing: () -> Unit,
    onCancelDrawing: () -> Unit,
    onSelectRouteFromBubble: (String) -> Unit,
    onDismissSelection: () -> Unit,
    onSetShowPlantManager: (Boolean) -> Unit,
    onSetShowMapSettings: (Boolean) -> Unit,
    onSetShowOtdrSetup: (Boolean) -> Unit,
    onSetAllVisibility: (Boolean) -> Unit,
    onToggleRouteVisibility: (String, Boolean) -> Unit,
    onTogglePinVisibility: (String, Boolean) -> Unit,
    onToggleRepairVisibility: (String, Boolean) -> Unit,
    onStartEditRoute: (FiberRouteWithDetails) -> Unit,
    onMoveEditVertexToCrosshair: () -> Unit,
    onDeleteEditVertex: () -> Unit,
    onFlipEditOrigin: () -> Unit,
    onSaveEditRoute: () -> Unit,
    onCancelEditRoute: () -> Unit,
    onStartAddPin: (com.example.data.db.AssetType) -> Unit,
    onDismissPendingPin: () -> Unit,
    onSaveNewPin: (com.example.data.db.AssetType, String, String, Double) -> Unit,
    onStartEditPin: (AssetPinEntity) -> Unit,
    onMoveEditPinToCrosshair: () -> Unit,
    onSaveEditPin: (String, String, Double) -> Unit,
    onCancelEditPin: () -> Unit,
    onRequestDeleteRoute: (com.example.data.db.FiberRouteEntity) -> Unit,
    onRequestDeletePin: (AssetPinEntity) -> Unit,
    onRequestDeleteRepair: (RepairLogEntity) -> Unit,
    onDismissDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onFocusRoute: (FiberRouteWithDetails) -> Unit,
    onOpenRepairHistory: (String?) -> Unit,
    onStartRepairPick: (RepairType) -> Unit,
    onSetRepairPickType: (RepairType) -> Unit,
    onSnapRepairCrosshair: () -> Unit,
    onSnapRepairGps: () -> Unit,
    onSelectCorridorCableForRepair: (com.example.geo.CorridorCandidate) -> Unit,
    onSaveRepairLog: (String, String, Double, String) -> Unit,
    onCancelRepairPick: () -> Unit,
    onLaunchOtdr: (FiberRouteWithDetails, com.example.viewmodel.OtdrOriginMode, AssetPinEntity?, Double, Double, Double) -> Unit,
    onLogRepairAtOtdrFault: () -> Unit,
    onExitOtdr: () -> Unit,
    onExportFullPlantQr: () -> Unit,
    onExportFullPlantFile: (Uri, Boolean) -> Unit = { _, _ -> },
    onExportRouteQr: (FiberRouteWithDetails) -> Unit,
    onExportRepairQr: (RepairLogEntity) -> Unit,
    onDismissQrExport: () -> Unit,
    onWriteExportFile: (Uri) -> Unit,
    onOpenQrScanner: () -> Unit,
    onCloseQrScanner: () -> Unit,
    onQrDetected: (String) -> Unit,
    onImportSyncFile: (Uri) -> Unit,
    onUpdateConflictChoice: (String, com.example.sync.ConflictResolutionChoice) -> Unit,
    onCancelImportPreview: () -> Unit,
    onConfirmImport: () -> Unit,
    onDismissUnsupportedSchema: () -> Unit = {},
    onDismissBanner: () -> Unit
) {
    var fabExpanded by remember { mutableStateOf(false) }
    var showEditPinMetadataDialog by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(
        state.mode,
        state.selectedRouteUuid,
        state.selectedPin,
        state.selectedRepair
    ) {
        if (state.mode != MapInteractionMode.IDLE ||
            state.selectedRouteUuid != null ||
            state.selectedPin != null ||
            state.selectedRepair != null
        ) {
            fabExpanded = false
        }
    }

    val pmtilesPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportPmtilesUri(uri)
    }

    val wispExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onWriteExportFile(uri)
    }

    val fullWispExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportFullPlantFile(uri, false)
    }

    val fullGeoJsonExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/geo+json")
    ) { uri ->
        if (uri != null) onExportFullPlantFile(uri, true)
    }

    val wispImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportSyncFile(uri)
    }

    // Auto-clear transient status banner after 3.5 seconds
    LaunchedEffect(state.statusFeedback?.id) {
        if (state.statusFeedback != null) {
            delay(3500L)
            onDismissBanner()
        }
    }

    // System Back handling for active modes/selections
    BackHandler(enabled = state.mode != MapInteractionMode.IDLE || state.selectedRouteUuid != null || state.selectedPin != null || state.selectedRepair != null || fabExpanded) {
        when {
            fabExpanded -> fabExpanded = false
            state.mode == MapInteractionMode.DRAWING -> onCancelDrawing()
            state.mode == MapInteractionMode.EDIT_ROUTE -> onCancelEditRoute()
            state.mode == MapInteractionMode.EDIT_PIN -> onCancelEditPin()
            state.mode == MapInteractionMode.REPAIR_PICK -> onCancelRepairPick()
            state.mode == MapInteractionMode.OTDR_LOCATE -> onExitOtdr()
            else -> onDismissSelection()
        }
    }

    val isOtdrLocateActive = state.mode == MapInteractionMode.OTDR_LOCATE && state.otdrSession != null
    val needsPulse = (state.mode == MapInteractionMode.DRAWING && !state.drawingSession?.vertices.isNullOrEmpty()) ||
        isOtdrLocateActive
    val pulseProgress = if (needsPulse) {
        val infinitePulse = rememberInfiniteTransition(label = "radar_pulse")
        infinitePulse.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "pulse_ring"
        ).value
    } else {
        0f
    }

    val activeDraftVertices = when (state.mode) {
        MapInteractionMode.DRAWING -> state.drawingSession?.vertices.orEmpty()
        MapInteractionMode.EDIT_ROUTE -> state.routeEditSession?.vertices.orEmpty()
        else -> emptyList()
    }
    val activeDraftColor = when (state.mode) {
        MapInteractionMode.DRAWING -> state.drawingSession?.colorHex
        MapInteractionMode.EDIT_ROUTE -> state.routeEditSession?.route?.colorHex
        else -> null
    }

    val otdrFaultPoint = if (isOtdrLocateActive) state.otdrSession?.faultPoint else null
    val otdrSuspectIds = if (isOtdrLocateActive) state.otdrSession?.suspectRepairUuids.orEmpty() else emptySet()
    val isDrawingMode = state.mode == MapInteractionMode.DRAWING
    val isEditRouteMode = state.mode == MapInteractionMode.EDIT_ROUTE
    val editSelectedIdx = state.routeEditSession?.selectedVertexIndex
    val tetherRaw = state.repairPickSession?.tetherRawPoint
    val tetherSnapped = state.repairPickSession?.tetherSnappedPoint
    val showGrid = state.pmtilesHttpUrl == null

    val renderData = remember(
        state.routes,
        state.corridorAnalysis,
        state.pins,
        state.repairs,
        state.selectedRouteUuid,
        activeDraftVertices,
        activeDraftColor,
        isDrawingMode,
        isEditRouteMode,
        editSelectedIdx,
        tetherRaw,
        tetherSnapped,
        otdrFaultPoint,
        otdrSuspectIds,
        state.gpsTelemetry,
        showGrid
    ) {
        MapRenderData(
            routes = state.routes,
            corridorAnalysis = state.corridorAnalysis,
            pins = state.pins,
            repairs = state.repairs,
            selectedRouteUuid = state.selectedRouteUuid,
            activeDraftVertices = activeDraftVertices,
            activeDraftColorHex = activeDraftColor,
            isDrawingMode = isDrawingMode,
            isEditRouteMode = isEditRouteMode,
            editSelectedVertexIndex = editSelectedIdx,
            snapTetherStart = tetherRaw,
            snapTetherEnd = tetherSnapped,
            otdrFaultPoint = otdrFaultPoint,
            otdrSuspectRepairUuids = otdrSuspectIds,
            gpsTelemetry = state.gpsTelemetry,
            showOfflineGrid = showGrid
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val boxWidthPx = with(density) { maxWidth.toPx() }
        val boxHeightPx = with(density) { maxHeight.toPx() }

        MapLibreCanvas(
            modifier = Modifier.fillMaxSize(),
            pmtilesHttpUrl = state.pmtilesHttpUrl,
            glyphsUrlTemplate = state.glyphsUrlTemplate,
            styleMode = state.settings.mapStyleMode,
            labelDensity = state.settings.labelDensity,
            initialLat = state.settings.lastCenterLat,
            initialLng = state.settings.lastCenterLng,
            initialZoom = state.settings.lastZoom,
            viewportBounds = state.viewportBounds,
            renderData = renderData,
            pulseProgress = pulseProgress,
            cameraCommand = state.cameraCommand,
            onMapTap = { latLng, screenPt ->
                if (fabExpanded) {
                    fabExpanded = false
                } else {
                    onMapTap(latLng, screenPt)
                }
            },
            onCameraCenterChanged = onCameraCenterChanged,
            onCameraMoving = onCameraMoving
        )

        // Animated Spatial Burst Ring when dropping dots, snapping fiber, or deleting
        CrosshairBurstOverlay(burst = state.visualBurst)

        // Precision Center-Screen Crosshair Reticle
        CenterCrosshairOverlay(
            isProminent = state.mode != MapInteractionMode.IDLE,
            accentColor = MaterialTheme.colorScheme.primary
        )

        // Tiny Top Plant Stats Pill + Notification Toast directly below
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TopStatsBar(state = state)

            AnimatedVisibility(
                visible = state.statusFeedback != null,
                enter = slideInVertically(spring(dampingRatio = 0.75f)) { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut()
            ) {
                val activeFeedback = state.statusFeedback
                if (activeFeedback != null) {
                    SemanticFeedbackBanner(
                        feedback = activeFeedback,
                        onDismiss = onDismissBanner
                    )
                }
            }
        }

        // Unified Bottom Stack: Flat Speed-Dial / Inspection Cards stacked ABOVE Bottom Bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Layer 1a (IDLE): 4-Action Flat Speed-Dial Grid blooming above center '+' button
            AnimatedVisibility(
                visible = state.mode == MapInteractionMode.IDLE &&
                    state.selectedRouteUuid == null &&
                    state.selectedPin == null &&
                    state.selectedRepair == null &&
                    fabExpanded,
                enter = scaleIn(
                    initialScale = 0.72f,
                    animationSpec = spring(dampingRatio = 0.65f, stiffness = 380f)
                ) + slideInVertically(
                    animationSpec = spring(dampingRatio = 0.65f, stiffness = 380f)
                ) { it / 2 } + fadeIn(tween(180)),
                exit = scaleOut(
                    targetScale = 0.78f,
                    animationSpec = tween(130)
                ) + slideOutVertically(tween(130)) { it / 3 } + fadeOut(tween(120))
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .fillMaxWidth()
                        .testTag("speed_dial_menu"),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FlatSpeedDialTile(
                            label = "OTDR Fault Locate",
                            icon = Icons.Default.Timeline,
                            accentColor = AlertCrimson,
                            testTag = "fab_otdr_locate",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                fabExpanded = false
                                onSetShowOtdrSetup(true)
                            }
                        )
                        FlatSpeedDialTile(
                            label = "Log Fiber Repair",
                            icon = Icons.Default.Build,
                            accentColor = SignalAmber,
                            testTag = "fab_log_repair",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                fabExpanded = false
                                onStartRepairPick(RepairType.POINT_SPLICE)
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FlatSpeedDialTile(
                            label = "Draw Fiber Route",
                            icon = Icons.Default.Route,
                            accentColor = OpticalCyan,
                            testTag = "fab_draw_route",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                fabExpanded = false
                                onOpenRouteSetup()
                            }
                        )
                        FlatSpeedDialTile(
                            label = "Drop Asset Pin",
                            icon = Icons.Default.AddLocationAlt,
                            accentColor = FiberEmerald,
                            testTag = "fab_drop_pin",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                fabExpanded = false
                                onStartAddPin(com.example.data.db.AssetType.NAP)
                            }
                        )
                    }
                }
            }

            // Layer 1b (OTDR_LOCATE): Quick Flat GPS Recenter button above OTDR HUD
            AnimatedVisibility(
                visible = state.mode == MapInteractionMode.OTDR_LOCATE,
                enter = fadeIn(tween(180)) + expandVertically(spring(dampingRatio = 0.78f)),
                exit = fadeOut(tween(130)) + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        contentColor = if (state.gpsTelemetry.hasGpsFix) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        tonalElevation = 0.dp,
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCenterGps()
                            }
                            .testTag("center_gps_button")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.MyLocation,
                                contentDescription = "Center on offline GPS",
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "GPS",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = InterFamily,
                                    fontSize = 9.sp,
                                    lineHeight = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Layer 2 (Upper Slot above bottom bar): Selected Route / Pin / Repair Inspection Card
            AnimatedVisibility(
                visible = state.mode == MapInteractionMode.IDLE &&
                    (state.selectedRouteUuid != null || state.selectedPin != null || state.selectedRepair != null),
                enter = slideInVertically(spring(dampingRatio = 0.75f)) { it / 2 } + fadeIn(),
                exit = slideOutVertically { it / 2 } + fadeOut()
            ) {
                val selectedRoute = state.routes.find { it.route.uuid == state.selectedRouteUuid }
                when {
                    state.selectedRepair != null -> {
                        val r = state.selectedRepair
                        val routeName = state.routes.find { it.route.uuid == r.routeUuid }?.route?.name ?: "Fiber Route"
                        RepairInspectionCard(
                            repair = r,
                            routeName = routeName,
                            onClose = onDismissSelection,
                            onToggleVisibility = { onToggleRepairVisibility(r.uuid, r.isVisible) },
                            onShareQr = { onExportRepairQr(r) },
                            onDelete = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRequestDeleteRepair(r)
                            }
                        )
                    }
                    state.selectedPin != null -> {
                        val pin = state.selectedPin
                        PinInspectionCard(
                            pin = pin,
                            onClose = onDismissSelection,
                            onToggleVisibility = { onTogglePinVisibility(pin.uuid, pin.isVisible) },
                            onEdit = { onStartEditPin(pin) },
                            onDelete = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRequestDeletePin(pin)
                            }
                        )
                    }
                    selectedRoute != null -> {
                        RouteInspectionCard(
                            details = selectedRoute,
                            onClose = onDismissSelection,
                            onToggleVisibility = { onToggleRouteVisibility(selectedRoute.route.uuid, selectedRoute.route.isVisible) },
                            onEdit = { onOpenEditRouteDetails(selectedRoute) },
                            onDelete = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRequestDeleteRoute(selectedRoute.route)
                            },
                            onOpenHistory = { onOpenRepairHistory(selectedRoute.route.uuid) },
                            onLaunchOtdr = { onSetShowOtdrSetup(true) },
                            onShareQr = { onExportRouteQr(selectedRoute) }
                        )
                    }
                }
            }

            // Layer 3 (Bottom Anchor Slot): Mode-Adaptive Mobile-Friendly Bottom HUD
            AnimatedContent(
                targetState = state.mode,
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInVertically(spring(dampingRatio = 0.78f)) { it / 3 })
                        .togetherWith(fadeOut(tween(150)) + slideOutVertically { it / 3 })
                },
                label = "bottom_hud_morph"
            ) { mode ->
                when (mode) {
                    MapInteractionMode.IDLE -> IdleBottomHud(
                        state = state,
                        fabExpanded = fabExpanded,
                        onToggleFab = { fabExpanded = !fabExpanded },
                        onSetFabExpanded = { expanded -> fabExpanded = expanded },
                        onCenterGps = {
                            fabExpanded = false
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCenterGps()
                        },
                        onToggleStyle = {
                            fabExpanded = false
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val next = if (state.settings.mapStyleMode == MapStyleMode.NIGHT_OUTAGE) {
                                MapStyleMode.DAY_GLARE
                            } else {
                                MapStyleMode.NIGHT_OUTAGE
                            }
                            onSetStyleMode(next)
                        },
                        onOpenManager = {
                            fabExpanded = false
                            onSetShowPlantManager(true)
                        },
                        onOpenSettings = {
                            fabExpanded = false
                            onSetShowMapSettings(true)
                        }
                    )
                    MapInteractionMode.DRAWING -> DrawingBottomHud(
                        state = state,
                        onSwitchMode = onSwitchDrawingMode,
                        onTogglePause = onToggleGpsPause,
                        onDropCrosshair = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDropDotCrosshair()
                        },
                        onDropGps = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDropDotGps()
                        },
                        onUndo = onUndoDot,
                        onRedo = onRedoDot,
                        onCancel = onCancelDrawing,
                        onSave = onSaveDrawing
                    )
                    MapInteractionMode.EDIT_ROUTE -> EditRouteBottomHud(
                        state = state,
                        onMoveHere = onMoveEditVertexToCrosshair,
                        onDeleteDot = onDeleteEditVertex,
                        onFlipOrigin = onFlipEditOrigin,
                        onCancel = onCancelEditRoute,
                        onSave = onSaveEditRoute
                    )
                    MapInteractionMode.EDIT_PIN -> EditPinBottomHud(
                        state = state,
                        onMoveHere = onMoveEditPinToCrosshair,
                        onEditDetails = { showEditPinMetadataDialog = true },
                        onCancel = onCancelEditPin
                    )
                    MapInteractionMode.REPAIR_PICK -> {
                        if (state.repairPickSession?.showRepairForm == false) {
                            RepairPickBottomHud(
                                session = state.repairPickSession,
                                onChangeType = onSetRepairPickType,
                                onSnapCrosshair = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSnapRepairCrosshair()
                                },
                                onSnapGps = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSnapRepairGps()
                                },
                                onCancel = onCancelRepairPick
                            )
                        }
                    }
                    MapInteractionMode.OTDR_LOCATE -> OtdrDriveBottomHud(
                        otdr = state.otdrSession,
                        gps = state.gpsTelemetry,
                        onLogRepairAtFault = onLogRepairAtOtdrFault,
                        onExit = onExitOtdr
                    )
                }
            }
        }

        // Floating Anchor Bubble Picker when tapping a Shared Fiber Corridor (clamped strictly above bottom HUD stack)
        AnimatedVisibility(
            visible = state.anchorBubble != null,
            enter = scaleIn(spring(dampingRatio = 0.7f)) + fadeIn(),
            exit = scaleOut() + fadeOut()
        ) {
            val bubble = state.anchorBubble
            if (bubble != null) {
                val bubbleWidthPx = with(density) { 276.dp.toPx() }
                val estHeightPx = with(density) { (76 + bubble.candidates.size * 64).dp.toPx() }
                val rawX = bubble.screenPoint.x - bubbleWidthPx / 2f
                val rawY = bubble.screenPoint.y - estHeightPx - with(density) { 20.dp.toPx() }
                val minTopPx = with(density) { 88.dp.toPx() }
                val bottomClearanceDp = if (
                    state.selectedRouteUuid != null ||
                    state.selectedPin != null ||
                    state.selectedRepair != null ||
                    fabExpanded
                ) {
                    292.dp
                } else {
                    200.dp
                }
                val maxTopPx = (boxHeightPx - estHeightPx - with(density) { bottomClearanceDp.toPx() })
                    .coerceAtLeast(minTopPx)
                val clampedX = rawX.coerceIn(24f, (boxWidthPx - bubbleWidthPx - 24f).coerceAtLeast(24f))
                val clampedY = rawY.coerceIn(minTopPx, maxTopPx)

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 10.dp,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                        .width(276.dp)
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                        .testTag("corridor_anchor_bubble")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Shared Corridor (${bubble.candidates.size})",
                                style = MaterialTheme.typography.titleSmall
                            )
                            IconButton(
                                onClick = onDismissSelection,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss bubble")
                            }
                        }
                        bubble.candidates.forEach { cand ->
                            val r = cand.routeWithDetails.route
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectRouteFromBubble(r.uuid) }
                                    .testTag("bubble_cable_${r.uuid}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ColorSwatchDot(r.colorHex, size = 16.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${r.name} (${r.coreCount})", style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            "@ ${GeoMath.formatCompactMeters(cand.snap.chainageMeters)}",
                                            style = TabularMonoSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (cand.routeWithDetails.repairCount > 0) {
                                        Badge(containerColor = SignalAmber) {
                                            Text("${cand.routeWithDetails.repairCount}R")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Animated Full-Screen QR Scanner Overlay (inside BoxWithConstraints for smooth transitions & flex layout)
        AnimatedVisibility(
            visible = state.showQrScanner,
            enter = slideInVertically(tween(240)) { it / 8 } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(180)) { it / 8 } + fadeOut(tween(160))
        ) {
            QrScannerDialog(
                scanProgress = state.qrScanProgress,
                onQrDetected = onQrDetected,
                onImportFileClick = { wispImportLauncher.launch(arrayOf("*/*")) },
                onDismiss = onCloseQrScanner
            )
        }
    }

    // --- Modals & Bottom Sheets ---

    if (state.showRouteSetupDialog) {
        RouteSetupDialog(
            editingRoute = state.editingRouteForDialog,
            onDismiss = onDismissRouteSetup,
            onStartDrawing = onStartDrawingRoute,
            onSaveEditedDetails = onSaveEditedRouteDetails,
            onSaveAndEditDots = onSaveDetailsAndEditRouteDots
        )
    }

    if (state.pendingPinPlacement != null) {
        AssetPinDialog(
            pending = state.pendingPinPlacement,
            onDismiss = onDismissPendingPin,
            onSave = onSaveNewPin
        )
    }

    if (showEditPinMetadataDialog && state.pinEditSession != null) {
        EditPinMetadataDialog(
            pin = state.pinEditSession.pin,
            onDismiss = { showEditPinMetadataDialog = false },
            onSave = { lbl, nts, loopM ->
                showEditPinMetadataDialog = false
                onSaveEditPin(lbl, nts, loopM)
            }
        )
    }

    if (state.showPlantManagerSheet) {
        PlantManagerSheet(
            routes = state.routes,
            pins = state.pins,
            repairs = state.repairs,
            onDismiss = { onSetShowPlantManager(false) },
            onSetAllVisibility = onSetAllVisibility,
            onToggleRouteVisibility = { onToggleRouteVisibility(it.uuid, it.isVisible) },
            onEditRoute = onOpenEditRouteDetails,
            onDeleteRoute = onRequestDeleteRoute,
            onFocusRoute = onFocusRoute,
            onShareRouteQr = onExportRouteQr,
            onOpenRepairHistory = { uuid ->
                onSetShowPlantManager(false)
                onOpenRepairHistory(uuid)
            },
            onTogglePinVisibility = { onTogglePinVisibility(it.uuid, it.isVisible) },
            onEditPin = onStartEditPin,
            onDeletePin = onRequestDeletePin,
            onToggleRepairVisibility = { onToggleRepairVisibility(it.uuid, it.isVisible) },
            onDeleteRepair = onRequestDeleteRepair,
            onShareRepairQr = onExportRepairQr
        )
    }

    if (state.repairHistoryRouteUuid != null) {
        val route = state.routes.find { it.route.uuid == state.repairHistoryRouteUuid }
        val routeRepairs = state.repairs.filter { it.routeUuid == state.repairHistoryRouteUuid }
        RepairHistoryModal(
            routeName = route?.route?.name ?: "Route",
            repairs = routeRepairs,
            onDismiss = { onOpenRepairHistory(null) },
            onShareRepairQr = onExportRepairQr
        )
    }

    if (state.showMapSettingsSheet) {
        MapSettingsSheet(
            settings = state.settings,
            availableUpdate = state.availableUpdate,
            onDismiss = { onSetShowMapSettings(false) },
            onPickPmtilesClick = { pmtilesPicker.launch(arrayOf("*/*")) },
            onSelectMap = onSelectOfflineMap,
            onDeleteMap = onDeleteOfflineMap,
            onStyleModeChange = onSetStyleMode,
            onLabelDensityChange = onSetLabelDensity,
            onSoundEffectsChange = onSetSoundEffectsEnabled,
            onSaveTechnicianName = onSetTechName,
            onExportFullPlantQr = {
                onSetShowMapSettings(false)
                onExportFullPlantQr()
            },
            onOpenQrScanner = {
                onSetShowMapSettings(false)
                onOpenQrScanner()
            },
            onExportFullPlantWispClick = {
                fullWispExportLauncher.launch("fibertrace_plant_${System.currentTimeMillis()}.wisp")
            },
            onExportFullPlantGeoJsonClick = {
                fullGeoJsonExportLauncher.launch("fibertrace_plant_${System.currentTimeMillis()}.geojson")
            },
            onImportSyncFileClick = {
                wispImportLauncher.launch(arrayOf("*/*"))
            }
        )
    }

    if (state.showOtdrSetupSheet) {
        OtdrSetupSheet(
            routes = state.routes,
            pins = state.pins,
            initialSelectedRouteUuid = state.selectedRouteUuid,
            onDismiss = { onSetShowOtdrSetup(false) },
            onLaunchOtdr = onLaunchOtdr
        )
    }

    val repairSession = state.repairPickSession
    if (repairSession?.corridorCandidates?.isNotEmpty() == true) {
        CorridorRepairPickDialog(
            candidates = repairSession.corridorCandidates,
            onSelect = onSelectCorridorCableForRepair,
            onDismiss = onCancelRepairPick
        )
    }

    if (repairSession?.showRepairForm == true) {
        RepairLogSheet(
            session = repairSession,
            technicianName = state.settings.technicianName,
            onDismiss = onCancelRepairPick,
            onSave = onSaveRepairLog
        )
    }

    if (state.deleteConfirmTarget != null) {
        DeleteConfirmDialog(
            target = state.deleteConfirmTarget,
            onDismiss = onDismissDelete,
            onConfirm = onConfirmDelete
        )
    }

    if (state.activeQrExportPackets != null) {
        QrExportDialog(
            title = state.activeQrExportTitle,
            packetSet = state.activeQrExportPackets,
            onDismiss = onDismissQrExport,
            onExportFileClick = {
                val safeName = "fibertrace_${System.currentTimeMillis()}.wisp"
                wispExportLauncher.launch(safeName)
            }
        )
    }

    if (state.importPreview != null) {
        ConflictReviewDialog(
            preview = state.importPreview,
            onUpdateChoice = onUpdateConflictChoice,
            onCancel = onCancelImportPreview,
            onConfirmImport = onConfirmImport
        )
    }

    if (state.unsupportedSchemaVersion != null) {
        AlertDialog(
            onDismissRequest = onDismissUnsupportedSchema,
            icon = {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = SignalAmber
                )
            },
            title = {
                Text("Update FiberTrace-OSP First")
            },
            text = {
                Text(
                    "The scanned sync data uses schema v${state.unsupportedSchemaVersion}, which is newer than this app supports (v${com.example.sync.QrSyncEngine.SUPPORTED_SCHEMA_VERSION}).\n\nImport was canceled so no plant records were modified. Please update FiberTrace-OSP to the latest release and scan again."
                )
            },
            confirmButton = {
                Button(
                    onClick = onDismissUnsupportedSchema,
                    modifier = Modifier.testTag("dismiss_unsupported_schema_button")
                ) {
                    Text("OK")
                }
            },
            modifier = Modifier.testTag("unsupported_schema_dialog")
        )
    }
}

@Composable
internal fun TopStatsBar(
    state: MainUiState,
    modifier: Modifier = Modifier
) {
    val routesCount = state.routes.size
    val totalLineMeters = remember(state.routes) {
        state.routes.sumOf { details ->
            GeoMath.physicalToOpticalMeters(
                details.route.totalPhysicalMeters,
                details.route.slackPercent
            ) + details.totalLoopMeters
        }
    }
    val repairsCount = state.repairs.size
    val pinsCount = state.pins.size
    val loopsCount = remember(state.pins) {
        state.pins.count { it.assetType == com.example.data.db.AssetType.SLACK_COIL.name }
    }
    val gps = state.gpsTelemetry

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 0.dp,
        shadowElevation = 3.dp,
        modifier = modifier
            .widthIn(max = 600.dp)
            .testTag("top_stats_bar")
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val linesLabel = if (totalLineMeters > 0.0) {
                "$routesCount ${if (routesCount == 1) "Line" else "Lines"} · ${GeoMath.formatCompactMeters(totalLineMeters)}"
            } else {
                "$routesCount Lines"
            }
            TopStatChip(
                icon = Icons.Default.Route,
                tint = MaterialTheme.colorScheme.primary,
                text = linesLabel,
                testTag = "stat_fiber_lines"
            )
            TopStatDivider()
            TopStatChip(
                icon = Icons.Default.Build,
                tint = MaterialTheme.colorScheme.secondary,
                text = "$repairsCount ${if (repairsCount == 1) "Repair" else "Repairs"}",
                testTag = "stat_repairs"
            )
            TopStatDivider()
            TopStatChip(
                icon = Icons.Default.Place,
                tint = MaterialTheme.colorScheme.tertiary,
                text = "$pinsCount ${if (pinsCount == 1) "Pin" else "Pins"}",
                testTag = "stat_pins"
            )
            TopStatDivider()
            TopStatChip(
                icon = Icons.Default.Loop,
                tint = MaterialTheme.colorScheme.primary,
                text = "$loopsCount ${if (loopsCount == 1) "Loop" else "Loops"}",
                testTag = "stat_loops"
            )
            TopStatDivider()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.testTag("stat_gps")
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            if (gps.hasGpsFix) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.secondary
                        )
                )
                Text(
                    text = if (gps.hasGpsFix && gps.accuracyMeters > 0f) {
                        "±${gps.accuracyMeters.roundToInt()}m"
                    } else if (gps.hasGpsFix) {
                        "GPS"
                    } else {
                        "No GPS"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.5.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun TopStatChip(
    icon: ImageVector,
    tint: Color,
    text: String,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.5.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun TopStatDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(11.dp)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    )
}

@Composable
private fun SemanticFeedbackBanner(
    feedback: StatusFeedback,
    onDismiss: () -> Unit
) {
    val (accentColor, icon) = when (feedback.tone) {
        FeedbackTone.SUCCESS -> FiberEmerald to Icons.Default.CheckCircle
        FeedbackTone.DELETE -> AlertCrimson to Icons.Default.DeleteSweep
        FeedbackTone.WARNING -> SignalAmber to Icons.Default.Warning
        FeedbackTone.ERROR -> AlertCrimson to Icons.Default.ErrorOutline
        FeedbackTone.INFO -> OpticalCyan to Icons.Default.Info
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.85f)),
        tonalElevation = 8.dp,
        shadowElevation = 8.dp,
        modifier = Modifier
            .widthIn(max = 560.dp)
            .clickable(onClick = onDismiss)
            .testTag("status_feedback_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = feedback.message,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f, fill = false)
            )
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Dismiss notification",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun CrosshairBurstOverlay(burst: VisualBurst?) {
    if (burst == null) return
    val progress = remember(burst.id) { Animatable(0f) }
    LaunchedEffect(burst.id) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
        )
    }
    val p = progress.value
    if (p >= 1f) return
    val ringColor = when (burst.tone) {
        FeedbackTone.SUCCESS -> FiberEmerald
        FeedbackTone.DELETE, FeedbackTone.ERROR -> AlertCrimson
        FeedbackTone.WARNING -> SignalAmber
        FeedbackTone.INFO -> OpticalCyan
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(96.dp)) {
            val radius = (size.minDimension * 0.16f) + (size.minDimension * 0.34f * p)
            val alpha = (1f - p).coerceIn(0f, 1f) * 0.85f
            drawCircle(
                color = ringColor.copy(alpha = alpha * 0.25f),
                radius = radius
            )
            drawCircle(
                color = ringColor.copy(alpha = alpha),
                radius = radius,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = (3.dp * (1f - p * 0.5f)).toPx())
            )
        }
    }
}

@Composable
private fun CenterCrosshairOverlay(
    isProminent: Boolean,
    accentColor: Color
) {
    val sizeDp = if (isProminent) 44.dp else 22.dp
    val alpha = if (isProminent) 0.92f else 0.45f
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(sizeDp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = size.minDimension / 2.2f
            val stroke = if (isProminent) 2.5.dp.toPx() else 1.5.dp.toPx()
            drawCircle(
                color = accentColor.copy(alpha = alpha),
                radius = r * 0.55f,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke)
            )
            drawLine(
                color = accentColor.copy(alpha = alpha),
                start = Offset(cx - r, cy),
                end = Offset(cx + r, cy),
                strokeWidth = stroke
            )
            drawLine(
                color = accentColor.copy(alpha = alpha),
                start = Offset(cx, cy - r),
                end = Offset(cx, cy + r),
                strokeWidth = stroke
            )
        }
    }
}

@Composable
internal fun IdleBottomHud(
    state: MainUiState,
    fabExpanded: Boolean,
    onToggleFab: () -> Unit,
    onSetFabExpanded: (Boolean) -> Unit,
    onCenterGps: () -> Unit,
    onToggleStyle: () -> Unit,
    onOpenManager: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val isNight = state.settings.mapStyleMode == MapStyleMode.NIGHT_OUTAGE
    val haptics = LocalHapticFeedback.current
    val fabInteraction = remember { MutableInteractionSource() }
    val isPressed by fabInteraction.collectIsPressedAsState()
    val isHovered by fabInteraction.collectIsHoveredAsState()

    var isDragging by remember { mutableStateOf(false) }
    var dragDelta by remember { mutableStateOf(Offset.Zero) }

    val springSpec = spring<Float>(dampingRatio = 0.65f, stiffness = 380f)
    val cornerSpring = spring<Dp>(dampingRatio = 0.65f, stiffness = 380f)
    val dragOffsetSpring = spring<Offset>(dampingRatio = 0.65f, stiffness = 380f)

    val upwardStretch = if (isDragging && dragDelta.y < 0f) {
        (-dragDelta.y / 140f).coerceIn(0f, 0.22f)
    } else {
        0f
    }

    val fabScaleY by animateFloatAsState(
        targetValue = when {
            isDragging -> 1f + upwardStretch
            isPressed -> 0.91f
            isHovered -> 1.07f
            fabExpanded -> 1.04f
            else -> 1f
        },
        animationSpec = springSpec,
        label = "fab_scale_y"
    )
    val fabScaleX by animateFloatAsState(
        targetValue = when {
            isDragging -> (1f - upwardStretch * 0.45f).coerceAtLeast(0.88f)
            isPressed -> 0.91f
            isHovered -> 1.07f
            fabExpanded -> 1.04f
            else -> 1f
        },
        animationSpec = springSpec,
        label = "fab_scale_x"
    )
    val fabRotation by animateFloatAsState(
        targetValue = if (fabExpanded) 45f else 0f,
        animationSpec = springSpec,
        label = "fab_rotation"
    )
    val fabCorner by animateDpAsState(
        targetValue = if (fabExpanded || isDragging) 20.dp else 32.dp,
        animationSpec = cornerSpring,
        label = "fab_corner"
    )
    val animatedDragOffset by androidx.compose.animation.core.animateOffsetAsState(
        targetValue = if (isDragging) dragDelta else Offset.Zero,
        animationSpec = dragOffsetSpring,
        label = "fab_drag_offset"
    )

    // Unclipped cradle Box allows the centered + button (-22.dp offset) to sit boldly above the flat bar
    Box(
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            tonalElevation = 0.dp,
            shadowElevation = 4.dp,
            modifier = Modifier
                .padding(top = 22.dp)
                .fillMaxWidth()
                .height(64.dp)
                .testTag("idle_bottom_hud")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomBarIconItem(
                    icon = if (isNight) Icons.Default.WbSunny else Icons.Default.DarkMode,
                    label = "Theme",
                    contentDescription = "Toggle Day-Glare / Night Outage",
                    tint = if (isNight) SignalAmber else MaterialTheme.colorScheme.onSurface,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    testTag = "quick_theme_toggle",
                    onClick = onToggleStyle,
                    modifier = Modifier.weight(1f)
                )
                BottomBarIconItem(
                    icon = Icons.Default.Layers,
                    label = "Layers",
                    contentDescription = "Plant Manager",
                    tint = MaterialTheme.colorScheme.onSurface,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    testTag = "open_manager_button",
                    onClick = onOpenManager,
                    modifier = Modifier.weight(1f)
                )

                // Cradle gap reserved under the protruding center "+" action button
                Spacer(modifier = Modifier.width(74.dp))

                BottomBarIconItem(
                    icon = Icons.Default.MyLocation,
                    label = "GPS",
                    contentDescription = "Center on offline GPS",
                    tint = if (state.gpsTelemetry.hasGpsFix) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    labelColor = if (state.gpsTelemetry.hasGpsFix) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    testTag = "center_gps_button",
                    onClick = onCenterGps,
                    modifier = Modifier.weight(1f)
                )
                BottomBarIconItem(
                    icon = Icons.Default.Settings,
                    label = "Settings",
                    contentDescription = "Settings & Team Sync",
                    tint = MaterialTheme.colorScheme.onSurface,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    testTag = "open_settings_button",
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Protruding Flat Material 3 Center "+" Action Button (docked cradle with offset(y = (-22).dp))
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 22.dp)
                .offset(y = (-22).dp)
                .graphicsLayer {
                    scaleX = fabScaleX
                    scaleY = fabScaleY
                    translationX = animatedDragOffset.x * 0.35f
                    translationY = animatedDragOffset.y * 0.45f
                }
        ) {
            val fabShape = RoundedCornerShape(fabCorner)
            Surface(
                shape = fabShape,
                color = if (fabExpanded) AlertCrimson else MaterialTheme.colorScheme.primary,
                contentColor = if (fabExpanded) Color.White else MaterialTheme.colorScheme.onPrimary,
                border = BorderStroke(2.5.dp, MaterialTheme.colorScheme.surface),
                tonalElevation = 0.dp,
                shadowElevation = if (isPressed || isHovered || isDragging) 8.dp else 5.dp,
                modifier = Modifier
                    .size(64.dp)
                    .clip(fabShape)
                    .hoverable(interactionSource = fabInteraction)
                    .pointerInput(fabExpanded) {
                        detectDragGestures(
                            onDragStart = {
                                isDragging = true
                                dragDelta = Offset.Zero
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onDragEnd = {
                                val swipeDistance = hypot(dragDelta.x, dragDelta.y)
                                val swipedUpOrRadial = !fabExpanded && (dragDelta.y < -26f || swipeDistance > 40f)
                                val swipedDownToClose = fabExpanded && dragDelta.y > 26f
                                when {
                                    swipedUpOrRadial -> {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onSetFabExpanded(true)
                                    }
                                    swipedDownToClose -> {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSetFabExpanded(false)
                                    }
                                }
                                isDragging = false
                                dragDelta = Offset.Zero
                            },
                            onDragCancel = {
                                isDragging = false
                                dragDelta = Offset.Zero
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragDelta = Offset(
                                    x = (dragDelta.x + dragAmount.x).coerceIn(-44f, 44f),
                                    y = (dragDelta.y + dragAmount.y).coerceIn(-56f, 28f)
                                )
                            }
                        )
                    }
                    .clickable(
                        interactionSource = fabInteraction,
                        indication = androidx.compose.foundation.LocalIndication.current,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleFab()
                        }
                    )
                    .testTag("primary_add_fab")
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = if (fabExpanded) "Close actions menu" else "Open quick actions",
                        modifier = Modifier
                            .size(26.dp)
                            .rotate(fabRotation)
                    )
                    Text(
                        text = if (fabExpanded) "Close" else "Add",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = InterFamily,
                            fontSize = 9.5.sp,
                            lineHeight = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomBarIconItem(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    tint: Color,
    labelColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = InterFamily,
                fontSize = 10.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DrawingBottomHud(
    state: MainUiState,
    onSwitchMode: (DrawingInputMode) -> Unit,
    onTogglePause: () -> Unit,
    onDropCrosshair: () -> Unit,
    onDropGps: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    val session = state.drawingSession ?: return
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .testTag("drawing_bottom_hud")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ColorSwatchDot(session.colorHex, size = 14.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${session.name} (${session.coreCount})",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${session.vertices.size} dots",
                    style = TabularMonoSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                IconButton(
                    onClick = onUndo,
                    enabled = session.vertices.isNotEmpty(),
                    modifier = Modifier.size(48.dp).testTag("drawing_undo_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo last dot")
                }
                IconButton(
                    onClick = onRedo,
                    enabled = session.redoStack.isNotEmpty(),
                    modifier = Modifier.size(48.dp).testTag("drawing_redo_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo dot")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("PHYSICAL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    RollingOdometerText(
                        text = GeoMath.formatCompactMeters(session.physicalMeters),
                        style = TabularMonoMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("OPTICAL (+${session.slackPercent}%)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    RollingOdometerText(
                        text = GeoMath.formatCompactMeters(session.opticalMeters),
                        style = TabularMonoMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                FilterChip(
                    selected = session.inputMode == DrawingInputMode.MANUAL,
                    onClick = { onSwitchMode(DrawingInputMode.MANUAL) },
                    leadingIcon = { Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Manual") }
                )
                FilterChip(
                    selected = session.inputMode == DrawingInputMode.GPS_DRIVE,
                    onClick = { onSwitchMode(DrawingInputMode.GPS_DRIVE) },
                    leadingIcon = { Icon(Icons.Default.DirectionsCar, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Drive") }
                )
                if (session.inputMode == DrawingInputMode.GPS_DRIVE) {
                    IconButton(onClick = onTogglePause, modifier = Modifier.size(48.dp)) {
                        Icon(
                            if (session.gpsPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = "Pause/Resume GPS Drive"
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (session.inputMode == DrawingInputMode.MANUAL) {
                    val dropInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = onDropCrosshair,
                        interactionSource = dropInteraction,
                        modifier = Modifier
                            .weight(1.45f)
                            .height(52.dp)
                            .tactilePressScale(dropInteraction)
                            .testTag("drop_dot_crosshair_button")
                    ) {
                        Icon(Icons.Default.AddLocationAlt, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Drop Dot @ Crosshair", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onDropGps,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .weight(0.75f)
                            .height(52.dp)
                            .testTag("drop_dot_gps_button")
                    ) {
                        Icon(Icons.Default.GpsFixed, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("GPS")
                    }
                } else {
                    Button(
                        onClick = onDropGps,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("force_gps_dot_button")
                    ) {
                        Icon(Icons.Default.GpsFixed, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Force Drop GPS Dot")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("cancel_drawing_button")
                ) { Text("Discard") }
                Button(
                    onClick = onSave,
                    modifier = Modifier.weight(1.35f).height(48.dp).testTag("save_drawing_button")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Save Route")
                }
            }
        }
    }
}

@Composable
private fun EditRouteBottomHud(
    state: MainUiState,
    onMoveHere: () -> Unit,
    onDeleteDot: () -> Unit,
    onFlipOrigin: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    val edit = state.routeEditSession ?: return
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .testTag("edit_route_bottom_hud")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    ColorSwatchDot(edit.route.colorHex, size = 14.dp)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Editing Dots: ${edit.route.name}",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (edit.selectedVertexIndex != null) {
                                "Dot #${edit.selectedVertexIndex + 1} selected — tap map or Move Here"
                            } else {
                                "${edit.vertices.size} dots — tap one of your dots to move"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    GeoMath.formatCompactMeters(edit.physicalMeters),
                    style = TabularMonoMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onMoveHere,
                    enabled = edit.selectedVertexIndex != null,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Move Here") }
                OutlinedButton(
                    onClick = onDeleteDot,
                    enabled = edit.selectedVertexIndex != null,
                    modifier = Modifier.weight(0.9f).height(48.dp)
                ) { Text("Del Dot") }
                OutlinedButton(
                    onClick = onFlipOrigin,
                    modifier = Modifier.weight(0.9f).height(48.dp).testTag("flip_origin_button")
                ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("0m")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(50.dp)) {
                    Text("Cancel")
                }
                Button(
                    onClick = onSave,
                    modifier = Modifier.weight(1.3f).height(50.dp).testTag("save_edit_route_button")
                ) { Text("Save Dots") }
            }
        }
    }
}

@Composable
private fun EditPinBottomHud(
    state: MainUiState,
    onMoveHere: () -> Unit,
    onEditDetails: () -> Unit,
    onCancel: () -> Unit
) {
    val pin = state.pinEditSession?.pin ?: return
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .testTag("edit_pin_bottom_hud")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column {
                Text("Editing Pin: ${pin.label} (${pin.assetType})", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Pan map crosshair to reposition, or edit label/loop details",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(0.9f).height(48.dp)) {
                    Text("Cancel")
                }
                OutlinedButton(onClick = onMoveHere, modifier = Modifier.weight(1f).height(48.dp)) {
                    Text("Move Here")
                }
                Button(onClick = onEditDetails, modifier = Modifier.weight(1.1f).height(48.dp)) {
                    Text("Save / Info")
                }
            }
        }
    }
}

@Composable
private fun RepairPickBottomHud(
    session: RepairPickSession?,
    onChangeType: (RepairType) -> Unit,
    onSnapCrosshair: () -> Unit,
    onSnapGps: () -> Unit,
    onCancel: () -> Unit
) {
    val currentType = session?.repairType ?: RepairType.POINT_SPLICE
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .testTag("repair_pick_bottom_hud")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Magnetic Snap Repair (50m)", style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = onCancel, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Cancel repair")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = currentType == RepairType.POINT_SPLICE,
                    onClick = { onChangeType(RepairType.POINT_SPLICE) },
                    label = { Text("Point Splice") },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = currentType == RepairType.REPLACED_SPAN,
                    onClick = { onChangeType(RepairType.REPLACED_SPAN) },
                    label = { Text("Replaced Span A->B") },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val snapInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onSnapCrosshair,
                    interactionSource = snapInteraction,
                    modifier = Modifier
                        .weight(1.35f)
                        .height(54.dp)
                        .tactilePressScale(snapInteraction)
                        .testTag("snap_repair_crosshair_button")
                ) {
                    Icon(Icons.Default.AddLocationAlt, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    val label = if (session?.repairType == RepairType.REPLACED_SPAN &&
                        session.pointA != null
                    ) {
                        "Snap Point B"
                    } else {
                        "Snap Crosshair"
                    }
                    Text(label)
                }
                OutlinedButton(
                    onClick = onSnapGps,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(54.dp)
                        .testTag("snap_repair_gps_button")
                ) {
                    Icon(Icons.Default.GpsFixed, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Snap GPS")
                }
            }
        }
    }
}

@Composable
private fun OtdrDriveBottomHud(
    otdr: OtdrSession?,
    gps: com.example.location.GpsTelemetry,
    onLogRepairAtFault: () -> Unit,
    onExit: () -> Unit
) {
    if (otdr == null) return
    val pts = otdr.route.vertices.map { LatLngPoint(it.latitude, it.longitude) }
    val snap = if (gps.latitude != null && gps.longitude != null) {
        GeoMath.projectPointOntoPolyline(LatLngPoint(gps.latitude, gps.longitude), pts)
    } else null

    val offRoute = snap != null && snap.distanceMeters > 60.0
    val currentChainage = snap?.chainageMeters
    val deltaMeters = currentChainage?.let { abs(otdr.targetPhysicalMetersFromStart - it) }
    val countdownText = when {
        currentChainage == null -> "TARGET @ ${GeoMath.formatCompactMeters(otdr.targetPhysicalMetersFromStart)}"
        deltaMeters != null && deltaMeters <= 12.0 -> "0 m STOP HERE"
        currentChainage < otdr.targetPhysicalMetersFromStart -> "${GeoMath.formatCompactMeters(deltaMeters ?: 0.0)} AHEAD"
        else -> "${GeoMath.formatCompactMeters(deltaMeters ?: 0.0)} PAST"
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 8.dp,
        shadowElevation = 10.dp,
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .border(1.5.dp, AlertCrimson, RoundedCornerShape(22.dp))
            .testTag("otdr_drive_bottom_hud")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    ColorSwatchDot(otdr.route.route.colorHex, size = 14.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "OTDR Locate • ${otdr.route.route.name}",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onExit, modifier = Modifier.size(48.dp).testTag("exit_otdr_button")) {
                    Icon(Icons.Default.Close, contentDescription = "Exit OTDR mode")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("CURRENT MARK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    RollingOdometerText(
                        text = currentChainage?.let { "Current: ${GeoMath.formatCompactMeters(it)}" } ?: "No GPS Fix",
                        style = TabularMonoMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("FAULT COUNTDOWN", style = MaterialTheme.typography.labelSmall, color = AlertCrimson)
                    RollingOdometerText(
                        text = countdownText,
                        style = TabularMonoMedium,
                        color = if (deltaMeters != null && deltaMeters <= 12.0) FiberEmerald else AlertCrimson
                    )
                }
            }

            if (offRoute && snap != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AlertCrimson.copy(alpha = 0.18f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = AlertCrimson)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "OFF ROUTE (${GeoMath.formatCompactMeters(snap.distanceMeters)} from corridor)",
                            style = MaterialTheme.typography.labelMedium,
                            color = AlertCrimson
                        )
                    }
                }
            }

            if (otdr.insideLoopLabel != null) {
                Text(
                    "Fault inside Loop ${otdr.insideLoopLabel} (+${GeoMath.formatCompactMeters(otdr.offsetInsideLoopMeters)} into coil)",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF9D4EDD)
                )
            } else if (otdr.passedLoopMeters > 0.0) {
                Text(
                    "Loop coils compensated: +${GeoMath.formatCompactMeters(otdr.passedLoopMeters)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (otdr.suspectRepairUuids.isNotEmpty()) {
                Text(
                    "${otdr.suspectRepairUuids.size} historical repair(s) within 100m highlighted in amber",
                    style = MaterialTheme.typography.labelSmall,
                    color = SignalAmber
                )
            }

            Button(
                onClick = onLogRepairAtFault,
                colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("log_repair_at_fault_button")
            ) {
                Icon(Icons.Default.Build, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Log Repair at Fault")
            }
        }
    }
}

@Composable
private fun FlatSpeedDialTile(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val haptics = LocalHapticFeedback.current

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.95f
            isHovered -> 1.03f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 380f),
        label = "speed_dial_tile_scale"
    )

    val shape = RoundedCornerShape(16.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = if (isHovered || isPressed) 1.5.dp else 1.dp,
            color = if (isHovered || isPressed) accentColor else MaterialTheme.colorScheme.outline
        ),
        tonalElevation = 0.dp,
        shadowElevation = if (isHovered || isPressed) 6.dp else 3.dp,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .hoverable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accentColor,
                contentColor = if (accentColor == AlertCrimson) Color.White else Color.Black,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun RouteInspectionCard(
    details: FiberRouteWithDetails,
    onClose: () -> Unit,
    onToggleVisibility: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenHistory: () -> Unit,
    onLaunchOtdr: () -> Unit,
    onShareQr: () -> Unit
) {
    val r = details.route
    val opticalMeters = GeoMath.physicalToOpticalMeters(r.totalPhysicalMeters, r.slackPercent) + details.totalLoopMeters
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        shadowElevation = 8.dp,
        modifier = Modifier
            .widthIn(max = 580.dp)
            .fillMaxWidth()
            .testTag("route_inspection_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ColorSwatchDot(r.colorHex, size = 18.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("${r.name} (${r.coreCount})", style = MaterialTheme.typography.titleMedium)
                    val loopTag = if (details.totalLoopMeters > 0.0) {
                        " (incl. +${GeoMath.formatCompactMeters(details.totalLoopMeters)} loops)"
                    } else ""
                    Text(
                        "Map: ${GeoMath.formatCompactMeters(r.totalPhysicalMeters)} • Line: ${GeoMath.formatCompactMeters(opticalMeters)}$loopTag",
                        style = TabularMonoSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp).testTag("close_inspection_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Restore all fibers")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpenHistory,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("route_repair_history_button")
                ) {
                    Icon(Icons.Default.History, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("${details.repairCount} Repairs")
                }
                Button(
                    onClick = onLaunchOtdr,
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("inspect_otdr_button")
                ) {
                    Icon(Icons.Default.Timeline, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("OTDR")
                }
                IconButton(onClick = onToggleVisibility, modifier = Modifier.size(48.dp)) {
                    Icon(
                        if (r.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = "Toggle visibility"
                    )
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit route")
                }
                IconButton(onClick = onShareQr, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.QrCode2, contentDescription = "Share route QR")
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete route", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun PinInspectionCard(
    pin: AssetPinEntity,
    onClose: () -> Unit,
    onToggleVisibility: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        modifier = Modifier
            .widthIn(max = 580.dp)
            .fillMaxWidth()
            .testTag("pin_inspection_card")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val typeEnum = com.example.data.db.AssetType.entries.find { it.name == pin.assetType }
                val typeLabel = typeEnum?.shortCode ?: pin.assetType
                Text("$typeLabel: ${pin.label}", style = MaterialTheme.typography.titleMedium)
                val loopPart = if (pin.loopMeters > 0.0) {
                    "Loop: +${GeoMath.formatCompactMeters(pin.loopMeters)} • "
                } else ""
                Text(
                    "$loopPart@ ${GeoMath.formatCompactMeters(pin.chainageMeters)} • ${pin.notes.ifBlank { "No notes" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onToggleVisibility, modifier = Modifier.size(48.dp)) {
                Icon(
                    if (pin.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = "Toggle pin visibility"
                )
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Edit, contentDescription = "Edit pin")
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Delete pin", tint = MaterialTheme.colorScheme.error)
            }
            IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close")
            }
        }
    }
}

@Composable
private fun RepairInspectionCard(
    repair: RepairLogEntity,
    routeName: String,
    onClose: () -> Unit,
    onToggleVisibility: () -> Unit,
    onShareQr: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        modifier = Modifier
            .widthIn(max = 580.dp)
            .fillMaxWidth()
            .testTag("repair_inspection_card")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("$routeName Repair", style = MaterialTheme.typography.titleMedium)
                Text(
                    "${repair.cause} • ${repair.hardwareUsed} (${repair.otdrLossDb} dB)",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "@ ${GeoMath.formatCompactMeters(repair.startChainageMeters)} • ${formatTimestamp(repair.repairedAt)}",
                    style = TabularMonoSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(onClick = onShareQr, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.QrCode2, contentDescription = "Share repair QR")
            }
            IconButton(onClick = onToggleVisibility, modifier = Modifier.size(48.dp)) {
                Icon(
                    if (repair.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = "Toggle repair visibility"
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Delete repair", tint = MaterialTheme.colorScheme.error)
            }
            IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close")
            }
        }
    }
}
