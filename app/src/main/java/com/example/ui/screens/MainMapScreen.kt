package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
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
import com.example.data.db.ServiceAreaBounds
import com.example.geo.GeoMath
import com.example.geo.LatLngPoint
import com.example.map.MapLibreCanvas
import com.example.map.MapRenderData
import com.example.map.MapRoadFeatureProvider
import com.example.ui.components.AssetPinDialog
import com.example.ui.components.ColorSwatchDot
import com.example.ui.components.ConflictReviewDialog
import com.example.ui.components.CorridorRepairPickDialog
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.DrawingActionDock
import com.example.ui.components.EditPinActionDock
import com.example.ui.components.EditPinMetadataDialog
import com.example.ui.components.EditRouteActionDock
import com.example.ui.components.MapSettingsSheet
import com.example.media.PhotoAttachmentCodec
import com.example.ui.components.OtdrActionDock
import com.example.ui.components.OtdrSetupSheet
import com.example.ui.components.PhotoAttachmentsDialog
import com.example.ui.components.PinInspectionActionDock
import com.example.ui.components.PlantManagerSheet
import com.example.ui.components.QrExportDialog
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.RepairHistoryModal
import com.example.ui.components.RepairInspectionActionDock
import com.example.ui.components.RepairLogSheet
import com.example.ui.components.RepairPickActionDock
import com.example.ui.components.RoadMeasureActionDock
import com.example.ui.components.RouteInspectionActionDock
import com.example.ui.components.RouteSetupDialog
import com.example.ui.components.TopDrawingInfoCard
import com.example.ui.components.TopEditPinInfoCard
import com.example.ui.components.TopEditRouteInfoCard
import com.example.ui.components.TopOtdrInfoCard
import com.example.ui.components.TopPinInspectionInfoCard
import com.example.ui.components.TopRepairInspectionInfoCard
import com.example.ui.components.TopRepairPickInfoCard
import com.example.ui.components.TopRoadMeasureInfoCard
import com.example.ui.components.TopRouteInspectionInfoCard
import com.example.ui.components.TopStatDetailModal
import com.example.ui.components.TopStatModalKind
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.FiberEmerald
import com.example.ui.theme.InterFamily
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TabularMonoSmall
import com.example.viewmodel.DrawingInputMode
import com.example.viewmodel.EditRouteToolTab
import com.example.viewmodel.ExtendDirection
import com.example.viewmodel.FeedbackTone
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MapInteractionMode
import com.example.viewmodel.StatusFeedback
import com.example.viewmodel.VisualBurst
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun MainMapScreen(
    state: MainUiState,
    toastEvents: Flow<String> = emptyFlow(),
    onImportPmtilesUri: (Uri) -> Unit,
    onInstallPhilippinesPmtilesUri: (Uri) -> Unit = {},
    onSelectOfflineMap: (com.example.data.db.OfflineMapEntry) -> Unit,
    onDeleteOfflineMap: (com.example.data.db.OfflineMapEntry) -> Unit,
    onSetStyleMode: (MapStyleMode) -> Unit,
    onSetLabelDensity: (com.example.data.db.LabelDensity) -> Unit,
    onSetSoundEffectsEnabled: (Boolean) -> Unit = {},
    onSetTechName: (String) -> Unit,
    onCameraCenterChanged: (LatLngPoint, Double) -> Unit,
    onCameraMoving: (LatLngPoint, Double) -> Unit = { _, _ -> },
    onCameraBoundsChanged: (ServiceAreaBounds) -> Unit = {},
    onSnapToHomeServiceArea: () -> Unit = {},
    onUseCurrentViewServiceArea: (String) -> Unit = {},
    onAutoFitRoutesServiceArea: (String) -> Unit = {},
    onUseGpsServiceArea: (String) -> Unit = {},
    onSaveServiceAreaName: (String) -> Unit = {},
    onToggleServiceAreaOutline: (Boolean) -> Unit = {},
    onDismissServiceAreaPrompt: () -> Unit = {},
    onClearServiceArea: () -> Unit = {},
    onMapTap: (LatLngPoint, android.graphics.PointF, ((LatLngPoint, LatLngPoint) -> List<List<LatLngPoint>>)?) -> Unit,
    onCenterGps: () -> Unit,
    onOpenRouteSetup: () -> Unit,
    onOpenEditRouteDetails: (FiberRouteWithDetails) -> Unit,
    onDismissRouteSetup: () -> Unit,
    onStartDrawingRoute: (String, String, String, Double, DrawingInputMode) -> Unit,
    onSaveEditedRouteDetails: (String, String, String, String, Double) -> Unit,
    onSaveDetailsAndEditRouteDots: (String, String, String, String, Double) -> Unit,
    onSwitchDrawingMode: (DrawingInputMode) -> Unit,
    onToggleGpsPause: () -> Unit,
    onDropDotCrosshair: (List<List<LatLngPoint>>) -> Unit,
    onDropDotGps: () -> Unit,
    onUndoDot: () -> Unit,
    onRedoDot: () -> Unit,
    onSaveDrawing: () -> Unit,
    onCancelDrawing: () -> Unit,
    onStartRoadMeasure: () -> Unit = {},
    onDropRoadMeasureCrosshair: (List<List<LatLngPoint>>) -> Unit = {},
    onConvertMeasuredToRoute: () -> Unit = {},
    onCycleMeasureSlack: () -> Unit = {},
    onCycleMeasureLoopReserve: () -> Unit = {},
    onUndoRoadMeasure: () -> Unit = {},
    onRedoRoadMeasure: () -> Unit = {},
    onClearRoadMeasure: () -> Unit = {},
    onExitRoadMeasure: () -> Unit = {},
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
    onSwitchEditRouteToolTab: (EditRouteToolTab) -> Unit = {},
    onSetEditExtendDirection: (ExtendDirection) -> Unit = {},
    onSwitchEditRouteMode: (DrawingInputMode) -> Unit = {},
    onToggleEditGpsPause: () -> Unit = {},
    onDropEditDotCrosshair: (List<List<LatLngPoint>>) -> Unit = {},
    onDropEditDotGps: () -> Unit = {},
    onUndoEditDot: () -> Unit = {},
    onRedoEditDot: () -> Unit = {},
    onSelectEditVertexAt: (Int) -> Unit = {},
    onInsertEditMidpoint: (Int) -> Unit = {},
    onStartDraggingEditVertex: (Int) -> Unit = {},
    onPreviewDragEditVertex: (LatLngPoint) -> Unit = {},
    onFinishDragEditVertex: (Boolean) -> Unit = {},
    onSelectPrevEditVertex: () -> Unit = {},
    onSelectNextEditVertex: () -> Unit = {},
    onMoveEditVertexToCrosshair: () -> Unit,
    onDeleteEditVertex: () -> Unit,
    onFlipEditOrigin: () -> Unit,
    onSaveEditRoute: () -> Unit,
    onCancelEditRoute: () -> Unit,
    onStartAddPin: (com.example.data.db.AssetType) -> Unit,
    onDismissPendingPin: () -> Unit,
    onSaveNewPin: (com.example.data.db.AssetType, String, String, Double, List<String>) -> Unit,
    onStartEditPin: (AssetPinEntity) -> Unit,
    onMoveEditPinToCrosshair: () -> Unit,
    onSaveEditPin: (String, String, Double, List<String>) -> Unit,
    onUpdatePinPhotos: (AssetPinEntity, List<String>) -> Unit = { _, _ -> },
    onCancelEditPin: () -> Unit,
    onRequestDeleteRoute: (com.example.data.db.FiberRouteEntity) -> Unit,
    onRequestDeletePin: (AssetPinEntity) -> Unit,
    onRequestDeleteRepair: (RepairLogEntity) -> Unit,
    onDismissDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onFocusRoute: (FiberRouteWithDetails) -> Unit,
    onFocusPin: (AssetPinEntity) -> Unit = {},
    onFocusRepair: (RepairLogEntity) -> Unit = {},
    onOpenRepairHistory: (String?) -> Unit,
    onStartRepairPick: (RepairType) -> Unit,
    onSetRepairPickType: (RepairType) -> Unit,
    onSnapRepairCrosshair: () -> Unit,
    onSnapRepairGps: () -> Unit,
    onSelectCorridorCableForRepair: (com.example.geo.CorridorCandidate) -> Unit,
    onSaveRepairLog: (String, String, Double, String, List<String>) -> Unit,
    onUpdateRepairPhotos: (RepairLogEntity, List<String>) -> Unit = { _, _ -> },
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
    var activeStatModal by remember { mutableStateOf<TopStatModalKind?>(null) }
    var showEditPinMetadataDialog by remember { mutableStateOf(false) }
    var photoModalPinUuid by remember { mutableStateOf<String?>(null) }
    var photoModalRepairUuid by remember { mutableStateOf<String?>(null) }
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val roadFeatureProvider = remember { MapRoadFeatureProvider() }

    LaunchedEffect(toastEvents) {
        toastEvents.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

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

    val philippinesPmtilesPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onInstallPhilippinesPmtilesUri(uri)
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

    // System Back handling for active modals/modes/selections
    BackHandler(enabled = activeStatModal != null || state.mode != MapInteractionMode.IDLE || state.selectedRouteUuid != null || state.selectedPin != null || state.selectedRepair != null || fabExpanded) {
        when {
            activeStatModal != null -> activeStatModal = null
            fabExpanded -> fabExpanded = false
            state.mode == MapInteractionMode.DRAWING -> onCancelDrawing()
            state.mode == MapInteractionMode.ROAD_MEASURE -> onExitRoadMeasure()
            state.mode == MapInteractionMode.EDIT_ROUTE -> onCancelEditRoute()
            state.mode == MapInteractionMode.EDIT_PIN -> onCancelEditPin()
            state.mode == MapInteractionMode.REPAIR_PICK -> onCancelRepairPick()
            state.mode == MapInteractionMode.OTDR_LOCATE -> onExitOtdr()
            else -> onDismissSelection()
        }
    }

    val isOtdrLocateActive = state.mode == MapInteractionMode.OTDR_LOCATE && state.otdrSession != null
    val isEditExtendPulse = state.mode == MapInteractionMode.EDIT_ROUTE &&
        state.routeEditSession?.toolTab == EditRouteToolTab.EXTEND_LINE &&
        !state.routeEditSession?.vertices.isNullOrEmpty()
    val needsPulse = (state.mode == MapInteractionMode.DRAWING && !state.drawingSession?.vertices.isNullOrEmpty()) ||
        (state.mode == MapInteractionMode.ROAD_MEASURE && !state.roadMeasureSession?.vertices.isNullOrEmpty()) ||
        isEditExtendPulse ||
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
        MapInteractionMode.ROAD_MEASURE -> state.roadMeasureSession?.vertices.orEmpty()
        MapInteractionMode.EDIT_ROUTE -> state.routeEditSession?.vertices.orEmpty()
        else -> emptyList()
    }
    val activeDraftColor = when (state.mode) {
        MapInteractionMode.DRAWING -> state.drawingSession?.colorHex
        MapInteractionMode.ROAD_MEASURE -> "#FFB300"
        MapInteractionMode.EDIT_ROUTE -> state.routeEditSession?.route?.colorHex
        else -> null
    }

    val otdrFaultPoint = if (isOtdrLocateActive) state.otdrSession?.faultPoint else null
    val otdrSuspectIds = if (isOtdrLocateActive) state.otdrSession?.suspectRepairUuids.orEmpty() else emptySet()
    val isDrawingMode = state.mode == MapInteractionMode.DRAWING || state.mode == MapInteractionMode.ROAD_MEASURE
    val isEditRouteMode = state.mode == MapInteractionMode.EDIT_ROUTE
    val editSelectedIdx = state.routeEditSession?.selectedVertexIndex
    val showEditMidpoints = isEditRouteMode && state.routeEditSession?.toolTab == EditRouteToolTab.ADJUST_DOTS
    val showExtendPulseHalo = isEditRouteMode && state.routeEditSession?.toolTab == EditRouteToolTab.EXTEND_LINE
    val extendFromStartOrigin = showExtendPulseHalo &&
        state.routeEditSession?.extendDirection == ExtendDirection.FROM_START
    val tetherRaw = state.repairPickSession?.tetherRawPoint
    val tetherSnapped = state.repairPickSession?.tetherSnappedPoint
    val showGrid = true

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
        showEditMidpoints,
        showExtendPulseHalo,
        extendFromStartOrigin,
        tetherRaw,
        tetherSnapped,
        otdrFaultPoint,
        otdrSuspectIds,
        state.gpsTelemetry,
        showGrid,
        state.settings.serviceArea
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
            showEditMidpoints = showEditMidpoints,
            showExtendPulseHalo = showExtendPulseHalo,
            extendFromStartOrigin = extendFromStartOrigin,
            snapTetherStart = tetherRaw,
            snapTetherEnd = tetherSnapped,
            otdrFaultPoint = otdrFaultPoint,
            otdrSuspectRepairUuids = otdrSuspectIds,
            gpsTelemetry = state.gpsTelemetry,
            showOfflineGrid = showGrid,
            serviceAreaConfig = state.settings.serviceArea
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val availableHeight = maxHeight
        val boxWidthPx = with(density) { maxWidth.toPx() }
        val boxHeightPx = with(density) { maxHeight.toPx() }

        MapLibreCanvas(
            modifier = Modifier.fillMaxSize(),
            pmtilesHttpUrl = state.pmtilesHttpUrl,
            tilesUrlTemplate = state.tilesUrlTemplate,
            mapMetadata = state.activeMapMetadata,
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
            roadFeatureProvider = roadFeatureProvider,
            onMapTap = { latLng, screenPt ->
                if (fabExpanded) {
                    fabExpanded = false
                } else {
                    onMapTap(latLng, screenPt) { a, b ->
                        roadFeatureProvider.queryRoadsBetween(a, b)
                    }
                }
            },
            onEditVertexTapped = onSelectEditVertexAt,
            onEditMidpointTapped = onInsertEditMidpoint,
            onEditVertexDragStart = onStartDraggingEditVertex,
            onEditVertexDragMove = onPreviewDragEditVertex,
            onEditVertexDragEnd = onFinishDragEditVertex,
            onCameraCenterChanged = onCameraCenterChanged,
            onCameraMoving = onCameraMoving,
            onCameraBoundsChanged = onCameraBoundsChanged
        )

        // Animated Spatial Burst Ring when dropping dots, snapping fiber, or deleting
        CrosshairBurstOverlay(burst = state.visualBurst)

        // Precision Center-Screen Crosshair Reticle
        CenterCrosshairOverlay(
            isProminent = state.mode != MapInteractionMode.IDLE,
            accentColor = MaterialTheme.colorScheme.primary
        )

        val layoutDirection = LocalLayoutDirection.current
        val safeDrawingPadding = WindowInsets.safeDrawing.asPaddingValues()

        // Subtle Material 3 gradient edge scrims so status bar & phone bottom navbar stay legible over live tiles
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.80f),
                            MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.25f)
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsBottomHeight(WindowInsets.navigationBars)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.25f),
                            MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.85f)
                        )
                    )
                )
        )

        // TOP FLOATING AREA: Pure Read-Only Stats, Titles, Distances, Dot Counts & Notifications
        val selectedRoute = state.routes.find { it.route.uuid == state.selectedRouteUuid }
        val topCardKey: String = when (state.mode) {
            MapInteractionMode.IDLE -> when {
                state.selectedRepair != null -> "INSPECT_REPAIR_${state.selectedRepair.uuid}"
                state.selectedPin != null -> "INSPECT_PIN_${state.selectedPin.uuid}"
                selectedRoute != null -> "INSPECT_ROUTE_${selectedRoute.route.uuid}"
                else -> "IDLE_STATS"
            }
            MapInteractionMode.DRAWING -> "DRAWING"
            MapInteractionMode.ROAD_MEASURE -> "ROAD_MEASURE"
            MapInteractionMode.EDIT_ROUTE -> "EDIT_ROUTE"
            MapInteractionMode.EDIT_PIN -> "EDIT_PIN"
            MapInteractionMode.REPAIR_PICK -> "REPAIR_PICK"
            MapInteractionMode.OTDR_LOCATE -> "OTDR_LOCATE"
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AnimatedContent(
                targetState = topCardKey,
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInVertically(spring(dampingRatio = 0.78f)) { -it / 3 })
                        .togetherWith(fadeOut(tween(150)) + slideOutVertically { -it / 3 })
                },
                label = "top_floating_info_morph"
            ) { _ ->
                when (state.mode) {
                    MapInteractionMode.IDLE -> when {
                        state.selectedRepair != null -> {
                            val r = state.selectedRepair
                            val routeName = state.routes.find { it.route.uuid == r.routeUuid }?.route?.name ?: "Fiber Route"
                            TopRepairInspectionInfoCard(
                                repair = r,
                                routeName = routeName,
                                onClose = onDismissSelection
                            )
                        }
                        state.selectedPin != null -> {
                            TopPinInspectionInfoCard(
                                pin = state.selectedPin,
                                onClose = onDismissSelection
                            )
                        }
                        selectedRoute != null -> {
                            TopRouteInspectionInfoCard(
                                details = selectedRoute,
                                onClose = onDismissSelection
                            )
                        }
                        else -> TopStatsBar(
                            state = state,
                            onStatClick = { kind -> activeStatModal = kind }
                        )
                    }
                    MapInteractionMode.DRAWING -> state.drawingSession?.let {
                        TopDrawingInfoCard(session = it, onBack = onCancelDrawing)
                    }
                    MapInteractionMode.ROAD_MEASURE -> state.roadMeasureSession?.let {
                        TopRoadMeasureInfoCard(session = it, onBack = onExitRoadMeasure)
                    }
                    MapInteractionMode.EDIT_ROUTE -> state.routeEditSession?.let {
                        TopEditRouteInfoCard(edit = it, onBack = onCancelEditRoute)
                    }
                    MapInteractionMode.EDIT_PIN -> state.pinEditSession?.pin?.let {
                        TopEditPinInfoCard(pin = it, onBack = onCancelEditPin)
                    }
                    MapInteractionMode.REPAIR_PICK -> if (state.repairPickSession?.showRepairForm == false) {
                        TopRepairPickInfoCard(session = state.repairPickSession, onBack = onCancelRepairPick)
                    }
                    MapInteractionMode.OTDR_LOCATE -> state.otdrSession?.let {
                        TopOtdrInfoCard(otdr = it, gps = state.gpsTelemetry, onBack = onExitOtdr)
                    }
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

        // BOTTOM FLOATING AREA: Actions Only (Primary -> Secondary -> Miscellaneous Hierarchy)
        val bottomSlotKey: String = when (state.mode) {
            MapInteractionMode.IDLE -> when {
                state.selectedRepair != null -> "BOTTOM_REPAIR_ACTIONS"
                state.selectedPin != null -> "BOTTOM_PIN_ACTIONS"
                selectedRoute != null -> "BOTTOM_ROUTE_ACTIONS"
                else -> "BOTTOM_IDLE"
            }
            MapInteractionMode.DRAWING -> "BOTTOM_DRAWING"
            MapInteractionMode.ROAD_MEASURE -> "BOTTOM_ROAD_MEASURE"
            MapInteractionMode.EDIT_ROUTE -> "BOTTOM_EDIT_ROUTE"
            MapInteractionMode.EDIT_PIN -> "BOTTOM_EDIT_PIN"
            MapInteractionMode.REPAIR_PICK -> "BOTTOM_REPAIR_PICK"
            MapInteractionMode.OTDR_LOCATE -> "BOTTOM_OTDR"
        }

        val showSpeedDial = state.mode == MapInteractionMode.IDLE &&
            state.selectedRouteUuid == null &&
            state.selectedPin == null &&
            state.selectedRepair == null &&
            fabExpanded

        // Fading backdrop dim scrim so everything except the Add actions menu & center FAB dims smoothly
        AnimatedVisibility(
            visible = showSpeedDial,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(180))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { fabExpanded = false }
                    )
                    .testTag("speed_dial_dim_scrim")
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.navigationBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Action Flat Speed-Dial Grid blooming above center '+' button in pure IDLE
            AnimatedVisibility(
                visible = showSpeedDial,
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
                        .heightIn(max = (availableHeight * 0.55f).coerceAtLeast(220.dp))
                        .verticalScroll(rememberScrollState())
                        .testTag("speed_dial_menu"),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    FlatSpeedDialTile(
                        label = "Road Measure (+Sag & Span)",
                        icon = Icons.Default.Straighten,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        testTag = "fab_road_measure",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            fabExpanded = false
                            onStartRoadMeasure()
                        }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FlatSpeedDialTile(
                            label = "OTDR Locate",
                            icon = Icons.Default.Timeline,
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            testTag = "fab_otdr_locate",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                fabExpanded = false
                                onSetShowOtdrSetup(true)
                            }
                        )
                        FlatSpeedDialTile(
                            label = "Log Repair",
                            icon = Icons.Default.Build,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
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
                            label = "Draw Route",
                            icon = Icons.Default.Route,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            testTag = "fab_draw_route",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                fabExpanded = false
                                onOpenRouteSetup()
                            }
                        )
                        FlatSpeedDialTile(
                            label = "Drop Pin",
                            icon = Icons.Default.AddLocationAlt,
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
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

            // Floating Quick Home Service Area Icon Button positioned near GPS Center control
            val showHomeQuickButton = state.mode == MapInteractionMode.IDLE &&
                state.selectedRouteUuid == null &&
                state.selectedPin == null &&
                state.selectedRepair == null &&
                !fabExpanded
            AnimatedVisibility(
                visible = showHomeQuickButton,
                enter = scaleIn(spring(dampingRatio = 0.72f)) + fadeIn(tween(180)),
                exit = scaleOut(tween(120)) + fadeOut(tween(120)),
                modifier = Modifier.align(Alignment.End)
            ) {
                val hasHomeArea = state.settings.serviceArea.isConfigured
                Surface(
                    shape = CircleShape,
                    color = if (hasHomeArea) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (hasHomeArea) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    border = BorderStroke(
                        0.8.dp,
                        if (hasHomeArea) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                        }
                    ),
                    tonalElevation = 6.dp,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSnapToHomeServiceArea()
                        }
                        .testTag("home_service_area_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Home,
                            contentDescription = if (hasHomeArea) {
                                "Snap to ${state.settings.serviceArea.areaName}"
                            } else {
                                "Set Home Service Area"
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Bottom Action Anchor Slot
            AnimatedContent(
                targetState = bottomSlotKey,
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInVertically(spring(dampingRatio = 0.78f)) { it / 3 })
                        .togetherWith(fadeOut(tween(150)) + slideOutVertically { it / 3 })
                },
                label = "bottom_hud_morph"
            ) { _ ->
                when (state.mode) {
                    MapInteractionMode.IDLE -> when {
                        state.selectedRepair != null -> {
                            val r = state.selectedRepair
                            RepairInspectionActionDock(
                                repair = r,
                                onClose = onDismissSelection,
                                onToggleVisibility = { onToggleRepairVisibility(r.uuid, r.isVisible) },
                                onShareQr = { onExportRepairQr(r) },
                                onOpenPhotos = { photoModalRepairUuid = r.uuid },
                                onDelete = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onRequestDeleteRepair(r)
                                }
                            )
                        }
                        state.selectedPin != null -> {
                            val pin = state.selectedPin
                            PinInspectionActionDock(
                                pin = pin,
                                onClose = onDismissSelection,
                                onToggleVisibility = { onTogglePinVisibility(pin.uuid, pin.isVisible) },
                                onEdit = { onStartEditPin(pin) },
                                onOpenPhotos = { photoModalPinUuid = pin.uuid },
                                onDelete = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onRequestDeletePin(pin)
                                }
                            )
                        }
                        selectedRoute != null -> {
                            RouteInspectionActionDock(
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
                        else -> IdleBottomHud(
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
                    }
                    MapInteractionMode.DRAWING -> state.drawingSession?.let { session ->
                        DrawingActionDock(
                            session = session,
                            onSwitchMode = onSwitchDrawingMode,
                            onTogglePause = onToggleGpsPause,
                            onDropCrosshair = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                val roads = if (session.inputMode == DrawingInputMode.AUTO_ROAD) {
                                    val pointA = session.vertices.lastOrNull() ?: state.cameraCenter
                                    roadFeatureProvider.queryRoadsBetween(pointA, state.cameraCenter)
                                } else {
                                    emptyList()
                                }
                                onDropDotCrosshair(roads)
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
                    }
                    MapInteractionMode.ROAD_MEASURE -> state.roadMeasureSession?.let { session ->
                        RoadMeasureActionDock(
                            session = session,
                            onDropPinCrosshair = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                val pointA = session.vertices.lastOrNull() ?: state.cameraCenter
                                val roads = roadFeatureProvider.queryRoadsBetween(pointA, state.cameraCenter)
                                onDropRoadMeasureCrosshair(roads)
                            },
                            onUseAsRoute = onConvertMeasuredToRoute,
                            onCycleSlack = onCycleMeasureSlack,
                            onCycleLoopReserve = onCycleMeasureLoopReserve,
                            onUndo = onUndoRoadMeasure,
                            onRedo = onRedoRoadMeasure,
                            onClear = onClearRoadMeasure,
                            onClose = onExitRoadMeasure
                        )
                    }
                    MapInteractionMode.EDIT_ROUTE -> state.routeEditSession?.let { edit ->
                        EditRouteActionDock(
                            edit = edit,
                            onSwitchToolTab = onSwitchEditRouteToolTab,
                            onSetExtendDirection = onSetEditExtendDirection,
                            onSwitchMode = onSwitchEditRouteMode,
                            onTogglePause = onToggleEditGpsPause,
                            onDropCrosshair = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                val roads = if (edit.inputMode == DrawingInputMode.AUTO_ROAD) {
                                    val anchor = if (edit.extendDirection == ExtendDirection.FROM_START) {
                                        edit.vertices.firstOrNull()
                                    } else {
                                        edit.vertices.lastOrNull()
                                    } ?: state.cameraCenter
                                    roadFeatureProvider.queryRoadsBetween(anchor, state.cameraCenter)
                                } else {
                                    emptyList()
                                }
                                onDropEditDotCrosshair(roads)
                            },
                            onDropGps = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onDropEditDotGps()
                            },
                            onUndo = onUndoEditDot,
                            onRedo = onRedoEditDot,
                            onSelectPrevDot = onSelectPrevEditVertex,
                            onSelectNextDot = onSelectNextEditVertex,
                            onMoveHere = onMoveEditVertexToCrosshair,
                            onDeleteDot = onDeleteEditVertex,
                            onFlipOrigin = onFlipEditOrigin,
                            onCancel = onCancelEditRoute,
                            onSave = onSaveEditRoute
                        )
                    }
                    MapInteractionMode.EDIT_PIN -> if (state.pinEditSession != null) {
                        EditPinActionDock(
                            onMoveHere = onMoveEditPinToCrosshair,
                            onEditDetails = { showEditPinMetadataDialog = true },
                            onCancel = onCancelEditPin
                        )
                    }
                    MapInteractionMode.REPAIR_PICK -> {
                        if (state.repairPickSession?.showRepairForm == false) {
                            RepairPickActionDock(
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
                    MapInteractionMode.OTDR_LOCATE -> if (state.otdrSession != null) {
                        OtdrActionDock(
                            onCenterGps = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCenterGps()
                            },
                            onLogRepairAtFault = onLogRepairAtOtdrFault,
                            onExit = onExitOtdr
                        )
                    }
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
                val safeTopPx = with(density) { safeDrawingPadding.calculateTopPadding().toPx() }
                val safeBottomPx = with(density) { safeDrawingPadding.calculateBottomPadding().toPx() }
                val safeLeftPx = with(density) { safeDrawingPadding.calculateLeftPadding(layoutDirection).toPx() }
                val safeRightPx = with(density) { safeDrawingPadding.calculateRightPadding(layoutDirection).toPx() }
                val minTopPx = safeTopPx + with(density) { 74.dp.toPx() }
                val bottomClearanceDp = if (
                    state.selectedRouteUuid != null ||
                    state.selectedPin != null ||
                    state.selectedRepair != null ||
                    fabExpanded
                ) {
                    240.dp
                } else {
                    150.dp
                }
                val maxTopPx = (boxHeightPx - safeBottomPx - estHeightPx - with(density) { bottomClearanceDp.toPx() })
                    .coerceAtLeast(minTopPx)
                val minX = safeLeftPx + with(density) { 12.dp.toPx() }
                val maxX = (boxWidthPx - safeRightPx - bubbleWidthPx - with(density) { 12.dp.toPx() })
                    .coerceAtLeast(minX)
                val clampedX = rawX.coerceIn(minX, maxX)
                val clampedY = rawY.coerceIn(minTopPx, maxTopPx)

                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 6.dp,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                        .width(284.dp)
                        .testTag("corridor_anchor_bubble")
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
                            Text(
                                "Shared Corridor (${bubble.candidates.size})",
                                style = MaterialTheme.typography.titleSmall
                            )
                            IconButton(
                                onClick = onDismissSelection,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss bubble", modifier = Modifier.size(18.dp))
                            }
                        }
                        bubble.candidates.forEach { cand ->
                            val r = cand.routeWithDetails.route
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectRouteFromBubble(r.uuid) }
                                    .testTag("bubble_cable_${r.uuid}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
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
                                        Badge(
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        ) {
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

    val openStatKind = activeStatModal
    if (openStatKind != null) {
        TopStatDetailModal(
            kind = openStatKind,
            state = state,
            onDismiss = { activeStatModal = null },
            onFocusRoute = onFocusRoute,
            onFocusPin = onFocusPin,
            onFocusRepair = onFocusRepair,
            onCenterGps = onCenterGps,
            onOpenPlantManager = { onSetShowPlantManager(true) }
        )
    }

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
            onSave = { lbl, nts, loopM, photos ->
                showEditPinMetadataDialog = false
                onSaveEditPin(lbl, nts, loopM, photos)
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
            onOpenPinPhotos = { photoModalPinUuid = it.uuid },
            onDeletePin = onRequestDeletePin,
            onToggleRepairVisibility = { onToggleRepairVisibility(it.uuid, it.isVisible) },
            onDeleteRepair = onRequestDeleteRepair,
            onOpenRepairPhotos = { photoModalRepairUuid = it.uuid },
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
            onShareRepairQr = onExportRepairQr,
            onOpenRepairPhotos = { photoModalRepairUuid = it.uuid }
        )
    }

    if (state.showMapSettingsSheet) {
        MapSettingsSheet(
            settings = state.settings,
            availableUpdate = state.availableUpdate,
            onDismiss = { onSetShowMapSettings(false) },
            onPickPmtilesClick = { pmtilesPicker.launch(arrayOf("*/*")) },
            onInstallPhilippinesPmtilesClick = { philippinesPmtilesPicker.launch(arrayOf("*/*")) },
            onSelectMap = onSelectOfflineMap,
            onDeleteMap = onDeleteOfflineMap,
            onUseCurrentViewServiceArea = onUseCurrentViewServiceArea,
            onAutoFitRoutesServiceArea = onAutoFitRoutesServiceArea,
            onUseGpsServiceArea = onUseGpsServiceArea,
            onSnapToServiceArea = onSnapToHomeServiceArea,
            onSaveServiceAreaName = onSaveServiceAreaName,
            onToggleServiceAreaOutline = onToggleServiceAreaOutline,
            onClearServiceArea = onClearServiceArea,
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

    if (state.showServiceAreaPrompt && !state.showMapSettingsSheet && state.mode == MapInteractionMode.IDLE) {
        ServiceAreaSetupPromptDialog(
            initialName = state.settings.serviceArea.areaName,
            hasSavedRoutes = state.routes.isNotEmpty(),
            onUseCurrentView = onUseCurrentViewServiceArea,
            onAutoFitRoutes = onAutoFitRoutesServiceArea,
            onUseGpsLocation = onUseGpsServiceArea,
            onOpenSettings = {
                onDismissServiceAreaPrompt()
                onSetShowMapSettings(true)
            },
            onDismiss = onDismissServiceAreaPrompt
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
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            },
            title = {
                Text("Update Required")
            },
            text = {
                Text(
                    "Backup uses schema v${state.unsupportedSchemaVersion} (app supports v${com.example.sync.QrSyncEngine.SUPPORTED_SCHEMA_VERSION}). Update FiberTrace-OSP to import it."
                )
            },
            confirmButton = {
                Button(
                    onClick = onDismissUnsupportedSchema,
                    shape = CircleShape,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("dismiss_unsupported_schema_button")
                ) {
                    Text("OK")
                }
            },
            modifier = Modifier.testTag("unsupported_schema_dialog")
        )
    }

    val activePhotoPin = photoModalPinUuid?.let { id ->
        state.pins.find { it.uuid == id } ?: state.selectedPin?.takeIf { it.uuid == id }
    }
    if (activePhotoPin != null) {
        PhotoAttachmentsDialog(
            title = "${activePhotoPin.label} Photos",
            photoIds = PhotoAttachmentCodec.decode(activePhotoPin.photoPaths),
            onDismiss = { photoModalPinUuid = null },
            onSavePhotos = { updated -> onUpdatePinPhotos(activePhotoPin, updated) }
        )
    }

    val activePhotoRepair = photoModalRepairUuid?.let { id ->
        state.repairs.find { it.uuid == id } ?: state.selectedRepair?.takeIf { it.uuid == id }
    }
    if (activePhotoRepair != null) {
        val repairRouteName = state.routes.find { it.route.uuid == activePhotoRepair.routeUuid }?.route?.name ?: "Repair"
        PhotoAttachmentsDialog(
            title = "$repairRouteName Repair Photos",
            photoIds = PhotoAttachmentCodec.decode(activePhotoRepair.photoPaths),
            onDismiss = { photoModalRepairUuid = null },
            onSavePhotos = { updated -> onUpdateRepairPhotos(activePhotoRepair, updated) }
        )
    }
}

@Composable
internal fun TopStatsBar(
    state: MainUiState,
    onStatClick: (TopStatModalKind) -> Unit = {},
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
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        modifier = modifier
            .widthIn(max = 600.dp)
            .testTag("top_stats_bar")
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val linesLabel = if (totalLineMeters > 0.0) {
                "$routesCount ${if (routesCount == 1) "Line" else "Lines"} · ${GeoMath.formatCompactMeters(totalLineMeters)}"
            } else {
                "$routesCount Lines"
            }
            TopStatChip(
                icon = Icons.Default.Route,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                text = linesLabel,
                testTag = "stat_fiber_lines",
                onClick = { onStatClick(TopStatModalKind.LINES) }
            )
            TopStatChip(
                icon = Icons.Default.Build,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                text = "$repairsCount ${if (repairsCount == 1) "Repair" else "Repairs"}",
                testTag = "stat_repairs",
                onClick = { onStatClick(TopStatModalKind.REPAIRS) }
            )
            TopStatChip(
                icon = Icons.Default.Place,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                text = "$pinsCount ${if (pinsCount == 1) "Pin" else "Pins"}",
                testTag = "stat_pins",
                onClick = { onStatClick(TopStatModalKind.PINS) }
            )
            TopStatChip(
                icon = Icons.Default.Loop,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                text = "$loopsCount ${if (loopsCount == 1) "Loop" else "Loops"}",
                testTag = "stat_loops",
                onClick = { onStatClick(TopStatModalKind.LOOPS) }
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .clickable { onStatClick(TopStatModalKind.GPS) }
                    .testTag("stat_gps")
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (gps.hasGpsFix) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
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
                            color = if (gps.hasGpsFix) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopStatChip(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    text: String,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Surface(
            shape = CircleShape,
            color = containerColor,
            contentColor = contentColor
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = text,
                    tint = contentColor,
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
                    color = contentColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SemanticFeedbackBanner(
    feedback: StatusFeedback,
    onDismiss: () -> Unit
) {
    val (containerColor, contentColor, icon) = when (feedback.tone) {
        FeedbackTone.SUCCESS -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            Icons.Default.CheckCircle
        )
        FeedbackTone.DELETE -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Default.DeleteSweep
        )
        FeedbackTone.WARNING -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            Icons.Default.Warning
        )
        FeedbackTone.ERROR -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Default.ErrorOutline
        )
        FeedbackTone.INFO -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Default.Info
        )
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        contentColor = contentColor,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        modifier = Modifier
            .widthIn(max = 560.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onDismiss)
            .testTag("status_feedback_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = feedback.message,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                modifier = Modifier.weight(1f, fill = false)
            )
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Dismiss notification",
                tint = contentColor.copy(alpha = 0.78f),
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
        targetValue = if (fabExpanded || isDragging) 28.dp else 18.dp,
        animationSpec = cornerSpring,
        label = "fab_corner"
    )
    val animatedDragOffset by androidx.compose.animation.core.animateOffsetAsState(
        targetValue = if (isDragging) dragDelta else Offset.Zero,
        animationSpec = dragOffsetSpring,
        label = "fab_drag_offset"
    )

    val barDimAlpha by animateFloatAsState(
        targetValue = if (fabExpanded) 0.28f else 1f,
        animationSpec = tween(durationMillis = 220),
        label = "idle_bar_dim_alpha"
    )

    // Material 3 Floating Navigation Dock + Protruding M3 FloatingActionButton
    BoxWithConstraints(
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
    ) {
        val compactBar = maxWidth < 360.dp
        val cradleWidth = if (compactBar) 66.dp else 76.dp
        val barHorizontalPadding = if (compactBar) 4.dp else 10.dp

        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            tonalElevation = 4.dp,
            shadowElevation = if (fabExpanded) 2.dp else 8.dp,
            modifier = Modifier
                .padding(top = 22.dp)
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .graphicsLayer { alpha = barDimAlpha }
                .testTag("idle_bottom_hud")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = barHorizontalPadding, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomBarIconItem(
                    icon = if (isNight) Icons.Default.WbSunny else Icons.Default.DarkMode,
                    label = "Theme",
                    contentDescription = "Toggle Day-Glare / Night Outage",
                    tint = if (isNight) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                    indicatorColor = if (isNight) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)
                    },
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
                    indicatorColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    testTag = "open_manager_button",
                    onClick = onOpenManager,
                    modifier = Modifier.weight(1f)
                )

                // Cradle gap reserved under the centered M3 FloatingActionButton
                Spacer(modifier = Modifier.width(cradleWidth))

                BottomBarIconItem(
                    icon = Icons.Default.MyLocation,
                    label = "GPS",
                    contentDescription = "Center on offline GPS",
                    tint = if (state.gpsTelemetry.hasGpsFix) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    indicatorColor = if (state.gpsTelemetry.hasGpsFix) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)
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
                    indicatorColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    testTag = "open_settings_button",
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Protruding Material 3 Center FloatingActionButton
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
                color = if (fabExpanded) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                contentColor = if (fabExpanded) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                },
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.surfaceContainerLowest),
                tonalElevation = 6.dp,
                shadowElevation = if (isPressed || isHovered || isDragging) 10.dp else 6.dp,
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
                            fontSize = 10.sp,
                            lineHeight = 11.sp,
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
    indicatorColor: Color,
    labelColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 4.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .widthIn(min = 38.dp, max = 52.dp)
                .fillMaxWidth(0.85f)
                .height(28.dp)
                .clip(CircleShape)
                .background(indicatorColor)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = InterFamily,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = labelColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FlatSpeedDialTile(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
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

    val shape = CircleShape
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        tonalElevation = 6.dp,
        shadowElevation = if (isHovered || isPressed) 12.dp else 9.dp,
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
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = containerColor,
                contentColor = contentColor,
                modifier = Modifier.size(38.dp)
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
private fun ServiceAreaSetupPromptDialog(
    initialName: String,
    hasSavedRoutes: Boolean,
    onUseCurrentView: (String) -> Unit,
    onAutoFitRoutes: (String) -> Unit,
    onUseGpsLocation: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    var areaName by remember(initialName) {
        mutableStateOf(if (initialName == "My Service Area") "" else initialName)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(52.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Home,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        },
        title = { Text("Set Home Service Area") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Choose your team's operating zone so FiberTrace-OSP snaps straight to your coverage area on launch instead of zooming out across the entire Philippines.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = areaName,
                    onValueChange = { areaName = it },
                    label = { Text("Service Area Name") },
                    placeholder = { Text("e.g. Trento Service Area") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("prompt_service_area_name_input")
                )
                FilledTonalButton(
                    onClick = { onUseCurrentView(areaName) },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("prompt_use_current_view_button")
                ) {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Use Current Map View", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { onAutoFitRoutes(areaName) },
                    enabled = hasSavedRoutes,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("prompt_autofit_routes_button")
                ) {
                    Icon(Icons.Default.Route, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (hasSavedRoutes) "Auto-Fit My Fiber Routes" else "Auto-Fit Routes (Draw First)",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = { onUseGpsLocation(areaName) },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("prompt_use_gps_button")
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Use Current GPS Location", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onOpenSettings,
                modifier = Modifier.heightIn(min = 48.dp).testTag("prompt_open_settings_button")
            ) {
                Text("Settings")
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp).testTag("prompt_dismiss_service_area_button")
            ) {
                Text("Later")
            }
        },
        modifier = Modifier.testTag("service_area_setup_prompt_dialog")
    )
}
