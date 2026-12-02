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
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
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
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SmallFloatingActionButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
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
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TabularMonoLarge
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

    val renderData = MapRenderData(
        routes = state.routes,
        corridorAnalysis = state.corridorAnalysis,
        pins = state.pins,
        repairs = state.repairs,
        selectedRouteUuid = state.selectedRouteUuid,
        activeDraftVertices = activeDraftVertices,
        activeDraftColorHex = activeDraftColor,
        isDrawingMode = state.mode == MapInteractionMode.DRAWING,
        isEditRouteMode = state.mode == MapInteractionMode.EDIT_ROUTE,
        editSelectedVertexIndex = state.routeEditSession?.selectedVertexIndex,
        snapTetherStart = state.repairPickSession?.tetherRawPoint,
        snapTetherEnd = state.repairPickSession?.tetherSnappedPoint,
        otdrFaultPoint = if (isOtdrLocateActive) state.otdrSession?.faultPoint else null,
        otdrSuspectRepairUuids = if (isOtdrLocateActive) state.otdrSession?.suspectRepairUuids.orEmpty() else emptySet(),
        gpsTelemetry = state.gpsTelemetry,
        showOfflineGrid = state.pmtilesHttpUrl == null
    )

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
            renderData = renderData,
            pulseProgress = pulseProgress,
            cameraCommand = state.cameraCommand,
            onMapTap = onMapTap,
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

        // Top Morphing HUD Area
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedContent(
                targetState = state.mode,
                transitionSpec = {
                    (fadeIn(tween(220)) + expandVertically(spring(dampingRatio = 0.78f)))
                        .togetherWith(fadeOut(tween(150)) + shrinkVertically())
                },
                label = "top_hud_morph"
            ) { mode ->
                when (mode) {
                    MapInteractionMode.IDLE -> IdleTopHud(
                        state = state,
                        onToggleStyle = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val next = if (state.settings.mapStyleMode == MapStyleMode.NIGHT_OUTAGE) {
                                MapStyleMode.DAY_GLARE
                            } else {
                                MapStyleMode.NIGHT_OUTAGE
                            }
                            onSetStyleMode(next)
                        },
                        onOpenManager = { onSetShowPlantManager(true) },
                        onExportQr = onExportFullPlantQr,
                        onOpenScanner = onOpenQrScanner,
                        onOpenSettings = { onSetShowMapSettings(true) }
                    )
                    MapInteractionMode.DRAWING -> DrawingTopHud(
                        state = state,
                        onSwitchMode = onSwitchDrawingMode,
                        onTogglePause = onToggleGpsPause,
                        onUndo = onUndoDot,
                        onRedo = onRedoDot,
                        onCancel = onCancelDrawing,
                        onSave = onSaveDrawing
                    )
                    MapInteractionMode.EDIT_ROUTE -> EditRouteTopBanner(state = state)
                    MapInteractionMode.EDIT_PIN -> EditPinTopHud(
                        state = state,
                        onMoveHere = onMoveEditPinToCrosshair,
                        onEditDetails = { showEditPinMetadataDialog = true },
                        onCancel = onCancelEditPin
                    )
                    MapInteractionMode.REPAIR_PICK -> RepairPickTopHud(
                        session = state.repairPickSession,
                        onChangeType = onSetRepairPickType,
                        onCancel = onCancelRepairPick
                    )
                    MapInteractionMode.OTDR_LOCATE -> OtdrDriveTopHud(
                        otdr = state.otdrSession,
                        gps = state.gpsTelemetry,
                        onLogRepairAtFault = onLogRepairAtOtdrFault,
                        onExit = onExitOtdr
                    )
                }
            }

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

        // Floating Anchor Bubble Picker when tapping a Shared Fiber Corridor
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
                val clampedX = rawX.coerceIn(24f, (boxWidthPx - bubbleWidthPx - 24f).coerceAtLeast(24f))
                val clampedY = rawY.coerceIn(
                    with(density) { 120.dp.toPx() },
                    (boxHeightPx - estHeightPx - with(density) { 100.dp.toPx() }).coerceAtLeast(130f)
                )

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
                                modifier = Modifier.size(28.dp)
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

        // Bottom Controls & Inspection Cards
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            // Left Bottom: GPS Recenter Pill
            AnimatedVisibility(
                visible = state.mode == MapInteractionMode.IDLE || state.mode == MapInteractionMode.OTDR_LOCATE,
                enter = scaleIn(spring(dampingRatio = 0.75f)) + fadeIn(),
                exit = scaleOut() + fadeOut(),
                modifier = Modifier.align(Alignment.BottomStart)
            ) {
                SmallFloatingActionButton(
                    onClick = onCenterGps,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = if (state.gpsTelemetry.hasGpsFix) OpticalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(56.dp)
                        .testTag("center_gps_button")
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = "Center on offline GPS")
                }
            }

            // Drawing Bottom Action Bar (Drop Dot / GPS Drop)
            AnimatedVisibility(
                visible = state.mode == MapInteractionMode.DRAWING && state.drawingSession != null,
                enter = slideInVertically(spring(dampingRatio = 0.78f)) { it / 2 } + fadeIn(),
                exit = slideOutVertically { it / 2 } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                val drawing = state.drawingSession
                if (drawing != null) {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 520.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (drawing.inputMode == DrawingInputMode.MANUAL) {
                            val dropInteraction = remember { MutableInteractionSource() }
                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onDropDotCrosshair()
                                },
                                interactionSource = dropInteraction,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .height(60.dp)
                                    .tactilePressScale(dropInteraction)
                                    .testTag("drop_dot_crosshair_button")
                            ) {
                                Icon(Icons.Default.AddLocationAlt, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Drop Dot @ Crosshair")
                            }
                            OutlinedButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onDropDotGps()
                                },
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier
                                    .weight(0.8f)
                                    .height(60.dp)
                                    .testTag("drop_dot_gps_button")
                            ) {
                                Icon(Icons.Default.GpsFixed, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("GPS")
                            }
                        } else {
                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onDropDotGps()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(60.dp)
                                    .testTag("force_gps_dot_button")
                            ) {
                                Icon(Icons.Default.GpsFixed, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Force Drop GPS Dot")
                            }
                        }
                    }
                }
            }

            // Mobile-Friendly Bottom Edit Route Dots HUD
            AnimatedVisibility(
                visible = state.mode == MapInteractionMode.EDIT_ROUTE && state.routeEditSession != null,
                enter = slideInVertically(spring(dampingRatio = 0.78f)) { it / 2 } + fadeIn(),
                exit = slideOutVertically { it / 2 } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                EditRouteBottomHud(
                    state = state,
                    onMoveHere = onMoveEditVertexToCrosshair,
                    onDeleteDot = onDeleteEditVertex,
                    onFlipOrigin = onFlipEditOrigin,
                    onCancel = onCancelEditRoute,
                    onSave = onSaveEditRoute
                )
            }

            // Repair Pick Bottom Bar (Snap Crosshair / Snap GPS)
            AnimatedVisibility(
                visible = state.mode == MapInteractionMode.REPAIR_PICK && state.repairPickSession?.showRepairForm == false,
                enter = slideInVertically(spring(dampingRatio = 0.78f)) { it / 2 } + fadeIn(),
                exit = slideOutVertically { it / 2 } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                val repairSession = state.repairPickSession
                if (repairSession != null) {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 520.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val snapInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSnapRepairCrosshair()
                            },
                            interactionSource = snapInteraction,
                            modifier = Modifier
                                .weight(1.3f)
                                .height(60.dp)
                                .tactilePressScale(snapInteraction)
                                .testTag("snap_repair_crosshair_button")
                        ) {
                            Icon(Icons.Default.AddLocationAlt, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            val label = if (repairSession.repairType == RepairType.REPLACED_SPAN &&
                                repairSession.pointA != null
                            ) {
                                "Snap Point B"
                            } else {
                                "Snap Crosshair"
                            }
                            Text(label)
                        }
                        OutlinedButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSnapRepairGps()
                            },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .weight(0.9f)
                                .height(60.dp)
                                .testTag("snap_repair_gps_button")
                        ) {
                            Icon(Icons.Default.GpsFixed, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Snap GPS")
                        }
                    }
                }
            }

            // Morphing Primary '+' FAB & Speed Dial Stack (IDLE only, when no inspection card covers it)
            AnimatedVisibility(
                visible = state.mode == MapInteractionMode.IDLE &&
                    state.selectedRouteUuid == null &&
                    state.selectedPin == null &&
                    state.selectedRepair == null,
                enter = scaleIn(spring(dampingRatio = 0.72f)) + fadeIn(),
                exit = scaleOut() + fadeOut(),
                modifier = Modifier.align(Alignment.BottomEnd)
            ) {
                val fabRotation by animateFloatAsState(
                    targetValue = if (fabExpanded) 45f else 0f,
                    animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                    label = "fab_rotation"
                )
                val fabCorner by animateDpAsState(
                    targetValue = if (fabExpanded) 18.dp else 28.dp,
                    animationSpec = spring(dampingRatio = 0.7f),
                    label = "fab_corner"
                )

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AnimatedVisibility(
                        visible = fabExpanded,
                        enter = fadeIn(tween(180)) + expandVertically(spring(dampingRatio = 0.72f)),
                        exit = fadeOut(tween(120)) + shrinkVertically()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SpeedDialActionPill(
                                label = "OTDR Locate",
                                icon = Icons.Default.Timeline,
                                containerColor = AlertCrimson,
                                testTag = "fab_otdr_locate",
                                onClick = {
                                    fabExpanded = false
                                    onSetShowOtdrSetup(true)
                                }
                            )
                            SpeedDialActionPill(
                                label = "Log Repair",
                                icon = Icons.Default.Build,
                                containerColor = SignalAmber,
                                testTag = "fab_log_repair",
                                onClick = {
                                    fabExpanded = false
                                    onStartRepairPick(RepairType.POINT_SPLICE)
                                }
                            )
                            SpeedDialActionPill(
                                label = "Add Fiber Loop",
                                icon = Icons.Default.Loop,
                                containerColor = Color(0xFF9D4EDD),
                                testTag = "fab_add_loop",
                                onClick = {
                                    fabExpanded = false
                                    onStartAddPin(com.example.data.db.AssetType.SLACK_COIL)
                                }
                            )
                            SpeedDialActionPill(
                                label = "Drop Asset Pin",
                                icon = Icons.Default.AddLocationAlt,
                                containerColor = FiberEmerald,
                                testTag = "fab_drop_pin",
                                onClick = {
                                    fabExpanded = false
                                    onStartAddPin(com.example.data.db.AssetType.NAP)
                                }
                            )
                            SpeedDialActionPill(
                                label = "Draw Fiber Route",
                                icon = Icons.Default.Route,
                                containerColor = OpticalCyan,
                                testTag = "fab_draw_route",
                                onClick = {
                                    fabExpanded = false
                                    onOpenRouteSetup()
                                }
                            )
                        }
                    }

                    val fabInteraction = remember { MutableInteractionSource() }
                    FloatingActionButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            fabExpanded = !fabExpanded
                        },
                        interactionSource = fabInteraction,
                        shape = RoundedCornerShape(fabCorner),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .size(62.dp)
                            .tactilePressScale(fabInteraction)
                            .testTag("primary_add_fab")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = if (fabExpanded) "Close menu" else "Open actions",
                            modifier = Modifier
                                .size(28.dp)
                                .rotate(fabRotation)
                        )
                    }
                }
            }

            // Bottom Selected Inspection Card (Route, Pin, or Repair)
            AnimatedVisibility(
                visible = state.mode == MapInteractionMode.IDLE &&
                    (state.selectedRouteUuid != null || state.selectedPin != null || state.selectedRepair != null),
                enter = slideInVertically(spring(dampingRatio = 0.75f)) { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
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
            onSaveTechnicianName = onSetTechName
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
private fun IdleTopHud(
    state: MainUiState,
    onToggleStyle: () -> Unit,
    onOpenManager: () -> Unit,
    onExportQr: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val isNight = state.settings.mapStyleMode == MapStyleMode.NIGHT_OUTAGE
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .testTag("idle_top_hud")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                Text(
                    text = "FiberTrace OSP",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${state.settings.activeMap.name} • ${state.routes.size} routes",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onToggleStyle,
                modifier = Modifier.size(48.dp).testTag("quick_theme_toggle")
            ) {
                Icon(
                    imageVector = if (isNight) Icons.Default.WbSunny else Icons.Default.DarkMode,
                    contentDescription = "Toggle Day-Glare / Night Outage",
                    tint = if (isNight) SignalAmber else MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = onOpenManager,
                modifier = Modifier.size(48.dp).testTag("open_manager_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Layers,
                    contentDescription = "Plant Manager",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = onExportQr,
                modifier = Modifier.size(48.dp).testTag("export_full_qr_button")
            ) {
                Icon(
                    imageVector = Icons.Default.QrCode2,
                    contentDescription = "Export Plant QR",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = onOpenScanner,
                modifier = Modifier.size(48.dp).testTag("scan_qr_button")
            ) {
                Icon(
                    imageVector = Icons.Default.QrCodeScanner,
                    contentDescription = "Scan Sync QR",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.size(48.dp).testTag("open_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Map Settings",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun DrawingTopHud(
    state: MainUiState,
    onSwitchMode: (DrawingInputMode) -> Unit,
    onTogglePause: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    val session = state.drawingSession ?: return
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 8.dp,
        shadowElevation = 8.dp,
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .testTag("drawing_top_hud")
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ColorSwatchDot(session.colorHex, size = 16.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("${session.name} (${session.coreCount})", style = MaterialTheme.typography.titleMedium)
                }
                Text("${session.vertices.size} dots", style = TabularMonoSmall, color = MaterialTheme.colorScheme.primary)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("PHYSICAL MAP", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    RollingOdometerText(
                        text = GeoMath.formatCompactMeters(session.physicalMeters),
                        style = TabularMonoLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("OPTICAL (+${session.slackPercent}%)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    RollingOdometerText(
                        text = GeoMath.formatCompactMeters(session.opticalMeters),
                        style = TabularMonoLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = session.inputMode == DrawingInputMode.MANUAL,
                    onClick = { onSwitchMode(DrawingInputMode.MANUAL) },
                    leadingIcon = { Icon(Icons.Default.TouchApp, contentDescription = null) },
                    label = { Text("Manual") }
                )
                FilterChip(
                    selected = session.inputMode == DrawingInputMode.GPS_DRIVE,
                    onClick = { onSwitchMode(DrawingInputMode.GPS_DRIVE) },
                    leadingIcon = { Icon(Icons.Default.DirectionsCar, contentDescription = null) },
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
                Spacer(Modifier.weight(1f))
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
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("cancel_drawing_button")
                ) { Text("Discard") }
                Button(
                    onClick = onSave,
                    modifier = Modifier.weight(1.4f).height(48.dp).testTag("save_drawing_button")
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
private fun EditRouteTopBanner(state: MainUiState) {
    val edit = state.routeEditSession ?: return
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .testTag("edit_route_top_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                ColorSwatchDot(edit.route.colorHex, size = 14.dp)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Editing Dots: ${edit.route.name}", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (edit.selectedVertexIndex != null) {
                            "Dot #${edit.selectedVertexIndex + 1} selected — tap map or Move Here"
                        } else {
                            "${edit.vertices.size} dots — tap one of your dots to move"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                GeoMath.formatCompactMeters(edit.physicalMeters),
                style = TabularMonoMedium,
                color = MaterialTheme.colorScheme.primary
            )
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
        shadowElevation = 8.dp,
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .testTag("edit_route_bottom_hud")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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
private fun EditPinTopHud(
    state: MainUiState,
    onMoveHere: () -> Unit,
    onEditDetails: () -> Unit,
    onCancel: () -> Unit
) {
    val pin = state.pinEditSession?.pin ?: return
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 8.dp,
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .testTag("edit_pin_top_hud")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Editing Pin: ${pin.label} (${pin.assetType})", style = MaterialTheme.typography.titleMedium)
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
private fun RepairPickTopHud(
    session: RepairPickSession?,
    onChangeType: (RepairType) -> Unit,
    onCancel: () -> Unit
) {
    val currentType = session?.repairType ?: RepairType.POINT_SPLICE
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 8.dp,
        shadowElevation = 8.dp,
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .testTag("repair_pick_top_hud")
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
                Text("Magnetic Snap Repair (50m)", style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = onCancel, modifier = Modifier.size(40.dp)) {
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
        }
    }
}

@Composable
private fun OtdrDriveTopHud(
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
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 8.dp,
        shadowElevation = 8.dp,
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .border(1.5.dp, AlertCrimson, RoundedCornerShape(20.dp))
            .testTag("otdr_drive_top_hud")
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ColorSwatchDot(otdr.route.route.colorHex, size = 14.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("OTDR Locate • ${otdr.route.route.name}", style = MaterialTheme.typography.titleSmall)
                }
                IconButton(onClick = onExit, modifier = Modifier.size(40.dp).testTag("exit_otdr_button")) {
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
                    .height(52.dp)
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
private fun SpeedDialActionPill(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .tactilePressScale(interactionSource)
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
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            tonalElevation = 6.dp
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = containerColor,
            contentColor = if (containerColor == AlertCrimson) Color.White else Color.Black,
            tonalElevation = 6.dp,
            modifier = Modifier.size(56.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label)
            }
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
