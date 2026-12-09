package com.example.viewmodel

import android.app.Application
import android.graphics.PointF
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ainzkowfi.fibertrace.BuildConfig
import com.example.audio.SoundCue
import com.example.audio.SoundEffectsManager
import com.example.data.db.AppDatabase
import com.example.data.db.AssetPinEntity
import com.example.data.db.AssetType
import com.example.data.db.DatabaseProvider
import com.example.data.db.FiberPlantRepository
import com.example.data.db.FiberRouteEntity
import com.example.data.db.FiberRouteWithDetails
import com.example.data.db.FiberVertexEntity
import com.example.data.db.LabelDensity
import com.example.data.db.MapStyleMode
import com.example.data.db.OfflineMapEntry
import com.example.data.db.OfflineMapSourceType
import com.example.data.db.PreferencesRepository
import com.example.data.db.DefaultPhilippinesMap
import com.example.data.db.PHILIPPINES_PMTILES_FILENAME
import com.example.data.db.RepairLogEntity
import com.example.data.db.RepairType
import com.example.data.db.ServiceAreaBounds
import com.example.data.db.ServiceAreaConfig
import com.example.data.db.UserSettings
import com.example.geo.CorridorAnalysisResult
import com.example.geo.CorridorCandidate
import com.example.geo.CorridorEngine
import com.example.geo.GeoMath
import com.example.geo.LatLngPoint
import com.example.geo.RoadNetworkRouter
import com.example.geo.RoadRouteResult
import com.example.geo.SmartGpsDriveFilter
import com.example.location.GpsTelemetry
import com.example.location.OfflineLocationTracker
import com.example.map.LocalPmTilesServer
import com.example.map.MapCameraCommand
import com.example.map.MapViewportBounds
import com.example.map.PmTilesMetadata
import com.example.media.OfflinePhotoStorage
import com.example.media.PhotoAttachmentCodec
import com.example.sync.ConflictDetector
import com.example.sync.ConflictResolutionChoice
import com.example.sync.GeoJsonSyncConverter
import com.example.sync.ImportPreview
import com.example.sync.MultiFrameQrAssembler
import com.example.sync.QrPacketSet
import com.example.sync.QrScanProgress
import com.example.sync.QrSyncEngine
import com.example.sync.SyncBundle
import com.example.sync.SyncDecodeResult
import com.example.update.AppUpdateInfo
import com.example.update.UpdateCheckResult
import com.example.update.UpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.abs

enum class MapInteractionMode {
    IDLE,
    DRAWING,
    ROAD_MEASURE,
    EDIT_ROUTE,
    EDIT_PIN,
    REPAIR_PICK,
    OTDR_LOCATE
}

enum class DrawingInputMode {
    MANUAL,
    AUTO_ROAD,
    GPS_DRIVE
}

enum class OtdrOriginMode(val label: String) {
    START_TO_END("Start -> End (0m)"),
    END_TO_START("End -> Start (Reverse)"),
    FROM_PIN("From Existing Pin")
}

data class DrawingSession(
    val routeUuid: String = UUID.randomUUID().toString(),
    val name: String,
    val coreCount: String,
    val colorHex: String,
    val slackPercent: Double,
    val inputMode: DrawingInputMode = DrawingInputMode.MANUAL,
    val gpsPaused: Boolean = false,
    val vertices: List<LatLngPoint> = emptyList(),
    val redoStack: List<LatLngPoint> = emptyList(),
    val undoBatchSizes: List<Int> = emptyList(),
    val redoBatchSizes: List<Int> = emptyList(),
    val gpsFilterState: SmartGpsDriveFilter.BufferState = SmartGpsDriveFilter.BufferState(),
    val lastGpsDropPoint: LatLngPoint? = null,
    val lastGpsDropBearing: Double? = null
) {
    val physicalMeters: Double get() = GeoMath.polylineLengthMeters(vertices)
    val opticalMeters: Double get() = GeoMath.physicalToOpticalMeters(physicalMeters, slackPercent)
}

data class RoadMeasureSession(
    val sessionUuid: String = UUID.randomUUID().toString(),
    val vertices: List<LatLngPoint> = emptyList(),
    val pinnedAnchors: List<LatLngPoint> = emptyList(),
    val redoStack: List<LatLngPoint> = emptyList(),
    val redoAnchors: List<LatLngPoint> = emptyList(),
    val undoBatchSizes: List<Int> = emptyList(),
    val redoBatchSizes: List<Int> = emptyList(),
    val slackPercent: Double = 3.0,
    val loopReserveMeters: Double = 0.0,
    val poleSpacingMeters: Double = 50.0
) {
    val roadMeters: Double get() = GeoMath.polylineLengthMeters(vertices)
    val fiberWithSagMeters: Double get() = GeoMath.physicalToOpticalMeters(roadMeters, slackPercent)
    val sagExtraMeters: Double get() = (fiberWithSagMeters - roadMeters).coerceAtLeast(0.0)
    val totalFiberNeededMeters: Double get() = fiberWithSagMeters + loopReserveMeters
    val estimatedSpans: Int
        get() = if (roadMeters <= 0.5) 0 else kotlin.math.ceil(roadMeters / poleSpacingMeters).toInt()
    val estimatedPoles: Int
        get() = if (estimatedSpans == 0) 0 else estimatedSpans + 1
}

enum class EditRouteToolTab {
    ADJUST_DOTS,
    EXTEND_LINE
}

enum class ExtendDirection {
    FROM_END,
    FROM_START
}

data class RouteEditSnapshot(
    val vertices: List<LatLngPoint>,
    val selectedVertexIndex: Int?,
    val vertexOriginals: Map<Int, LatLngPoint> = emptyMap()
)

data class RouteEditSession(
    val route: FiberRouteEntity,
    val vertices: List<LatLngPoint>,
    val selectedVertexIndex: Int? = null,
    val toolTab: EditRouteToolTab = EditRouteToolTab.ADJUST_DOTS,
    val extendDirection: ExtendDirection = ExtendDirection.FROM_END,
    val inputMode: DrawingInputMode = DrawingInputMode.MANUAL,
    val gpsPaused: Boolean = false,
    val gpsFilterState: SmartGpsDriveFilter.BufferState = SmartGpsDriveFilter.BufferState(),
    val lastGpsDropPoint: LatLngPoint? = null,
    val lastGpsDropBearing: Double? = null,
    val preDragSnapshot: RouteEditSnapshot? = null,
    val isDraggingVertex: Boolean = false,
    val undoHistory: List<RouteEditSnapshot> = emptyList(),
    val redoHistory: List<RouteEditSnapshot> = emptyList(),
    val originalVertices: List<LatLngPoint> = vertices,
    val vertexOriginals: Map<Int, LatLngPoint> = emptyMap()
) {
    val physicalMeters: Double get() = GeoMath.polylineLengthMeters(vertices)
    val opticalMeters: Double get() = GeoMath.physicalToOpticalMeters(physicalMeters, route.slackPercent)
    val vertexChainages: List<Double> get() = GeoMath.cumulativeChainages(vertices)
    val selectedChainageMeters: Double?
        get() = selectedVertexIndex?.let { vertexChainages.getOrNull(it) }
    val ghostMoves: List<Pair<LatLngPoint, LatLngPoint>>
        get() = vertexOriginals.mapNotNull { (idx, orig) ->
            vertices.getOrNull(idx)?.let { candidate -> orig to candidate }
        }
}

data class PinEditSession(
    val pin: AssetPinEntity,
    val originalPin: AssetPinEntity = pin
) {
    val hasMoved: Boolean
        get() = GeoMath.haversineMeters(
            originalPin.latitude,
            originalPin.longitude,
            pin.latitude,
            pin.longitude
        ) > 0.05
}

data class SnapAnchor(
    val routeWithDetails: FiberRouteWithDetails,
    val rawPoint: LatLngPoint,
    val snappedPoint: LatLngPoint,
    val chainageMeters: Double
)

data class RepairPickSession(
    val repairType: RepairType = RepairType.POINT_SPLICE,
    val pointA: SnapAnchor? = null,
    val pointB: SnapAnchor? = null,
    val awaitingCorridorPickForPoint: LatLngPoint? = null,
    val corridorCandidates: List<CorridorCandidate> = emptyList(),
    val tetherRawPoint: LatLngPoint? = null,
    val tetherSnappedPoint: LatLngPoint? = null,
    val showRepairForm: Boolean = false
)

data class OtdrSession(
    val route: FiberRouteWithDetails,
    val originMode: OtdrOriginMode,
    val originPinLabel: String? = null,
    val originChainageMeters: Double = 0.0,
    val enteredDistanceMeters: Double,
    val launchCableOffsetMeters: Double,
    val slackPercent: Double,
    val targetPhysicalMetersFromStart: Double,
    val faultPoint: LatLngPoint,
    val suspectRepairUuids: Set<String>,
    val passedLoopMeters: Double = 0.0,
    val insideLoopLabel: String? = null,
    val offsetInsideLoopMeters: Double = 0.0
)

data class AnchorBubbleState(
    val tapPoint: LatLngPoint,
    val screenPoint: PointF,
    val candidates: List<CorridorCandidate>
)

sealed interface DeleteConfirmTarget {
    data class Route(
        val uuid: String,
        val label: String,
        val coreCount: String,
        val vertexCount: Int,
        val physicalMeters: Double,
        val totalLoopMeters: Double,
        val pinPreviews: List<String>,
        val repairPreviews: List<String>
    ) : DeleteConfirmTarget
    data class Pin(val uuid: String, val label: String) : DeleteConfirmTarget
    data class Repair(val uuid: String, val label: String) : DeleteConfirmTarget
}

data class PendingPinPlacement(
    val latitude: Double,
    val longitude: Double,
    val snappedRouteUuid: String?,
    val snappedRouteName: String?,
    val chainageMeters: Double,
    val initialAssetType: AssetType = AssetType.NAP,
    val placementId: Long = System.nanoTime()
)

enum class FeedbackTone {
    INFO,
    SUCCESS,
    WARNING,
    DELETE,
    ERROR
}

data class StatusFeedback(
    val message: String,
    val tone: FeedbackTone = FeedbackTone.INFO,
    val id: Long = System.nanoTime()
)

data class VisualBurst(
    val id: Long,
    val tone: FeedbackTone
)

sealed interface ActiveOverlayState {
    data object Idle : ActiveOverlayState
    data class CorridorBubble(val bubble: AnchorBubbleState) : ActiveOverlayState
    sealed interface FiberInspection : ActiveOverlayState {
        data class Route(val details: FiberRouteWithDetails) : FiberInspection
        data class Pin(val pin: AssetPinEntity) : FiberInspection
        data class Repair(val repair: RepairLogEntity, val routeName: String) : FiberInspection
    }
    sealed interface DrawingHud : ActiveOverlayState {
        data class DrawRoute(val session: DrawingSession) : DrawingHud
        data class RoadMeasure(val session: RoadMeasureSession) : DrawingHud
        data class EditRoute(val session: RouteEditSession) : DrawingHud
        data class EditPin(val session: PinEditSession) : DrawingHud
    }
    data class OtdrDriveMode(val session: OtdrSession) : ActiveOverlayState
    data class SnapRepairSheet(val session: RepairPickSession) : ActiveOverlayState
}

internal fun resolveActiveOverlayState(
    mode: MapInteractionMode,
    routes: List<FiberRouteWithDetails>,
    selectedRouteUuid: String?,
    selectedPin: AssetPinEntity?,
    selectedRepair: RepairLogEntity?,
    anchorBubble: AnchorBubbleState?,
    drawingSession: DrawingSession?,
    roadMeasureSession: RoadMeasureSession?,
    routeEditSession: RouteEditSession?,
    pinEditSession: PinEditSession?,
    repairPickSession: RepairPickSession?,
    otdrSession: OtdrSession?
): ActiveOverlayState = when {
    mode == MapInteractionMode.OTDR_LOCATE && otdrSession != null ->
        ActiveOverlayState.OtdrDriveMode(otdrSession)
    mode == MapInteractionMode.REPAIR_PICK && repairPickSession != null ->
        ActiveOverlayState.SnapRepairSheet(repairPickSession)
    mode == MapInteractionMode.DRAWING && drawingSession != null ->
        ActiveOverlayState.DrawingHud.DrawRoute(drawingSession)
    mode == MapInteractionMode.ROAD_MEASURE && roadMeasureSession != null ->
        ActiveOverlayState.DrawingHud.RoadMeasure(roadMeasureSession)
    mode == MapInteractionMode.EDIT_ROUTE && routeEditSession != null ->
        ActiveOverlayState.DrawingHud.EditRoute(routeEditSession)
    mode == MapInteractionMode.EDIT_PIN && pinEditSession != null ->
        ActiveOverlayState.DrawingHud.EditPin(pinEditSession)
    anchorBubble != null ->
        ActiveOverlayState.CorridorBubble(anchorBubble)
    selectedRepair != null -> {
        val routeName = routes.find { it.route.uuid == selectedRepair.routeUuid }?.route?.name ?: "Fiber Route"
        ActiveOverlayState.FiberInspection.Repair(selectedRepair, routeName)
    }
    selectedPin != null ->
        ActiveOverlayState.FiberInspection.Pin(selectedPin)
    selectedRouteUuid != null -> {
        val route = routes.find { it.route.uuid == selectedRouteUuid }
        if (route != null) ActiveOverlayState.FiberInspection.Route(route) else ActiveOverlayState.Idle
    }
    else -> ActiveOverlayState.Idle
}

private val DefaultPhilippinesViewportBounds: MapViewportBounds = PmTilesMetadata(
    minZoom = 4,
    maxZoom = 11,
    minLat = 4.5,
    minLng = 116.8,
    maxLat = 21.2,
    maxLng = 126.7,
    centerZoom = DefaultPhilippinesMap.centerZoom,
    centerLat = DefaultPhilippinesMap.centerLat,
    centerLng = DefaultPhilippinesMap.centerLng,
    fileSizeBytes = DefaultPhilippinesMap.fileSizeBytes
).toViewportBounds()

data class MainUiState(
    val settings: UserSettings = UserSettings(),
    val pmtilesHttpUrl: String? = null,
    val tilesUrlTemplate: String? = null,
    val activeMapMetadata: PmTilesMetadata? = null,
    val glyphsUrlTemplate: String? = null,
    val routes: List<FiberRouteWithDetails> = emptyList(),
    val pins: List<AssetPinEntity> = emptyList(),
    val repairs: List<RepairLogEntity> = emptyList(),
    val corridorAnalysis: CorridorAnalysisResult = CorridorAnalysisResult(emptyList(), emptyList(), emptyList()),
    val mode: MapInteractionMode = MapInteractionMode.IDLE,
    val selectedRouteUuid: String? = null,
    val selectedPin: AssetPinEntity? = null,
    val selectedRepair: RepairLogEntity? = null,
    val anchorBubble: AnchorBubbleState? = null,
    val drawingSession: DrawingSession? = null,
    val roadMeasureSession: RoadMeasureSession? = null,
    val routeEditSession: RouteEditSession? = null,
    val pinEditSession: PinEditSession? = null,
    val repairPickSession: RepairPickSession? = null,
    val otdrSession: OtdrSession? = null,
    val gpsTelemetry: GpsTelemetry = GpsTelemetry(),
    val cameraCenter: LatLngPoint = LatLngPoint(DefaultPhilippinesMap.centerLat, DefaultPhilippinesMap.centerLng),
    val cameraZoom: Double = DefaultPhilippinesMap.centerZoom.toDouble(),
    val showServiceAreaOutline: Boolean = false,
    val viewportBounds: MapViewportBounds = DefaultPhilippinesViewportBounds,
    val cameraCommand: MapCameraCommand? = null,
    val showRouteSetupDialog: Boolean = false,
    val editingRouteForDialog: FiberRouteWithDetails? = null,
    val showPlantManagerSheet: Boolean = false,
    val showMapSettingsSheet: Boolean = false,
    val showServiceAreaPrompt: Boolean = false,
    val showOtdrSetupSheet: Boolean = false,
    val repairHistoryRouteUuid: String? = null,
    val pendingPinPlacement: PendingPinPlacement? = null,
    val deleteConfirmTarget: DeleteConfirmTarget? = null,
    val activeQrExportPackets: QrPacketSet? = null,
    val activeQrExportTitle: String = "",
    val activeQrExportBundle: SyncBundle? = null,
    val showQrScanner: Boolean = false,
    val qrScanProgress: QrScanProgress = QrScanProgress(),
    val unsupportedSchemaVersion: Int? = null,
    val importPreview: ImportPreview? = null,
    val availableUpdate: AppUpdateInfo? = null,
    val isCheckingForUpdates: Boolean = false,
    val updateCheckStatusMessage: String? = null,
    val statusFeedback: StatusFeedback? = null,
    val visualBurst: VisualBurst? = null,
    val activeOverlayState: ActiveOverlayState = ActiveOverlayState.Idle
)

class FiberPlantViewModel(application: Application) : AndroidViewModel(application) {

    private val db: AppDatabase = DatabaseProvider.get(application)
    private val repository = FiberPlantRepository(db.fiberDao())
    private val preferencesRepository = PreferencesRepository(application)
    private val locationTracker = OfflineLocationTracker(application)
    private val pmtilesServer = LocalPmTilesServer(application)
    private val qrAssembler = MultiFrameQrAssembler()
    private val soundEffects = SoundEffectsManager()
    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private var cameraCmdCounter = 1L
    private var feedbackCounter = 1L
    private var burstCounter = 1L
    private var lastLoadedMapId: String? = null
    private var startupServiceAreaHandled = false
    @Volatile
    private var isGpsFollowing = false
    @Volatile
    private var lastOutOfBoundsWarnMs = 0L

    @Volatile
    private var latestCameraCenter: LatLngPoint =
        LatLngPoint(DefaultPhilippinesMap.centerLat, DefaultPhilippinesMap.centerLng)
    @Volatile
    private var latestCameraZoom: Double = DefaultPhilippinesMap.centerZoom.toDouble()
    @Volatile
    private var latestVisibleBounds: ServiceAreaBounds? = null

    private fun feedback(message: String, tone: FeedbackTone = FeedbackTone.INFO): StatusFeedback {
        feedbackCounter++
        return StatusFeedback(message = message, tone = tone, id = feedbackCounter)
    }

    private fun nextBurst(tone: FeedbackTone): VisualBurst {
        burstCounter++
        return VisualBurst(id = burstCounter, tone = tone)
    }

    private data class TransientState(
        val mode: MapInteractionMode = MapInteractionMode.IDLE,
        val pmtilesHttpUrl: String? = null,
        val tilesUrlTemplate: String? = null,
        val activeMapMetadata: PmTilesMetadata? = null,
        val glyphsUrlTemplate: String? = null,
        val selectedRouteUuid: String? = null,
        val selectedPin: AssetPinEntity? = null,
        val selectedRepair: RepairLogEntity? = null,
        val anchorBubble: AnchorBubbleState? = null,
        val drawingSession: DrawingSession? = null,
        val roadMeasureSession: RoadMeasureSession? = null,
        val pendingMeasureVerticesForNewRoute: List<LatLngPoint>? = null,
        val routeEditSession: RouteEditSession? = null,
        val pinEditSession: PinEditSession? = null,
        val repairPickSession: RepairPickSession? = null,
        val otdrSession: OtdrSession? = null,
        val cameraCenter: LatLngPoint = LatLngPoint(DefaultPhilippinesMap.centerLat, DefaultPhilippinesMap.centerLng),
        val cameraZoom: Double = DefaultPhilippinesMap.centerZoom.toDouble(),
        val showServiceAreaOutline: Boolean = false,
        val viewportBounds: MapViewportBounds = DefaultPhilippinesViewportBounds,
        val cameraCommand: MapCameraCommand? = null,
        val showRouteSetupDialog: Boolean = false,
        val editingRouteForDialog: FiberRouteWithDetails? = null,
        val showPlantManagerSheet: Boolean = false,
        val showMapSettingsSheet: Boolean = false,
        val showServiceAreaPrompt: Boolean = false,
        val showOtdrSetupSheet: Boolean = false,
        val repairHistoryRouteUuid: String? = null,
        val pendingPinPlacement: PendingPinPlacement? = null,
        val deleteConfirmTarget: DeleteConfirmTarget? = null,
        val activeQrExportPackets: QrPacketSet? = null,
        val activeQrExportTitle: String = "",
        val activeQrExportBundle: SyncBundle? = null,
        val showQrScanner: Boolean = false,
        val qrScanProgress: QrScanProgress = QrScanProgress(),
        val unsupportedSchemaVersion: Int? = null,
        val importPreview: ImportPreview? = null,
        val availableUpdate: AppUpdateInfo? = null,
        val isCheckingForUpdates: Boolean = false,
        val updateCheckStatusMessage: String? = null,
        val statusFeedback: StatusFeedback? = null,
        val visualBurst: VisualBurst? = null
    )

    private val transient = MutableStateFlow(TransientState())

    private val routesWithCorridorsFlow = repository.activeRoutesWithDetails.map { routes ->
        val visibleRoutes = routes.filter { it.route.isVisible }
        routes to CorridorEngine.analyzeCorridors(visibleRoutes)
    }

    val uiState: StateFlow<MainUiState> = combine(
        preferencesRepository.settingsFlow,
        routesWithCorridorsFlow,
        repository.activePins,
        repository.activeRepairs,
        combine(locationTracker.telemetry, transient) { gps, t -> gps to t }
    ) { settings, (routes, corridorAnalysis), pins, repairs, (gps, t) ->
        MainUiState(
            settings = settings,
            pmtilesHttpUrl = t.pmtilesHttpUrl,
            tilesUrlTemplate = t.tilesUrlTemplate,
            activeMapMetadata = t.activeMapMetadata,
            glyphsUrlTemplate = t.glyphsUrlTemplate,
            routes = routes,
            pins = pins,
            repairs = repairs,
            corridorAnalysis = corridorAnalysis,
            mode = t.mode,
            selectedRouteUuid = t.selectedRouteUuid,
            selectedPin = t.selectedPin,
            selectedRepair = t.selectedRepair,
            anchorBubble = t.anchorBubble,
            drawingSession = t.drawingSession,
            roadMeasureSession = t.roadMeasureSession,
            routeEditSession = t.routeEditSession,
            pinEditSession = t.pinEditSession,
            repairPickSession = t.repairPickSession,
            otdrSession = t.otdrSession,
            gpsTelemetry = gps,
            cameraCenter = t.cameraCenter,
            cameraZoom = t.cameraZoom,
            showServiceAreaOutline = t.showServiceAreaOutline,
            viewportBounds = t.viewportBounds,
            cameraCommand = t.cameraCommand,
            showRouteSetupDialog = t.showRouteSetupDialog,
            editingRouteForDialog = t.editingRouteForDialog,
            showPlantManagerSheet = t.showPlantManagerSheet,
            showMapSettingsSheet = t.showMapSettingsSheet,
            showServiceAreaPrompt = t.showServiceAreaPrompt,
            showOtdrSetupSheet = t.showOtdrSetupSheet,
            repairHistoryRouteUuid = t.repairHistoryRouteUuid,
            pendingPinPlacement = t.pendingPinPlacement,
            deleteConfirmTarget = t.deleteConfirmTarget,
            activeQrExportPackets = t.activeQrExportPackets,
            activeQrExportTitle = t.activeQrExportTitle,
            activeQrExportBundle = t.activeQrExportBundle,
            showQrScanner = t.showQrScanner,
            qrScanProgress = t.qrScanProgress,
            unsupportedSchemaVersion = t.unsupportedSchemaVersion,
            importPreview = t.importPreview,
            availableUpdate = t.availableUpdate,
            isCheckingForUpdates = t.isCheckingForUpdates,
            updateCheckStatusMessage = t.updateCheckStatusMessage,
            statusFeedback = t.statusFeedback,
            visualBurst = t.visualBurst,
            activeOverlayState = resolveActiveOverlayState(
                mode = t.mode,
                routes = routes,
                selectedRouteUuid = t.selectedRouteUuid,
                selectedPin = t.selectedPin,
                selectedRepair = t.selectedRepair,
                anchorBubble = t.anchorBubble,
                drawingSession = t.drawingSession,
                roadMeasureSession = t.roadMeasureSession,
                routeEditSession = t.routeEditSession,
                pinEditSession = t.pinEditSession,
                repairPickSession = t.repairPickSession,
                otdrSession = t.otdrSession
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState()
    )

    init {
        viewModelScope.launch {
            preferencesRepository.settingsFlow.collect { settings ->
                soundEffects.enabled = settings.soundEffectsEnabled
                val svcArea = settings.serviceArea
                val isFirstEmit = !startupServiceAreaHandled
                if (isFirstEmit) {
                    startupServiceAreaHandled = true
                    if (svcArea.isConfigured) {
                        latestCameraCenter = LatLngPoint(svcArea.centerLat, svcArea.centerLng)
                        latestCameraZoom = svcArea.zoomLevel
                        snapCameraToServiceArea(svcArea, animated = false, showToast = false)
                    } else if (!svcArea.promptDismissed) {
                        transient.value = transient.value.copy(showServiceAreaPrompt = true)
                    }
                }
                val shouldShowAreaBox = GeoMath.shouldShowServiceAreaOutline(
                    config = svcArea,
                    cameraCenter = latestCameraCenter,
                    cameraZoom = latestCameraZoom
                )
                if (shouldShowAreaBox != transient.value.showServiceAreaOutline) {
                    transient.value = transient.value.copy(showServiceAreaOutline = shouldShowAreaBox)
                }
                val activeMap = settings.activeMap
                if (activeMap.id != lastLoadedMapId) {
                    lastLoadedMapId = activeMap.id
                    val targetLat = if (isFirstEmit && svcArea.isConfigured) svcArea.centerLat else settings.lastCenterLat
                    val targetLng = if (isFirstEmit && svcArea.isConfigured) svcArea.centerLng else settings.lastCenterLng
                    val targetZoom = if (isFirstEmit && svcArea.isConfigured) svcArea.zoomLevel else settings.lastZoom
                    mountOfflineMap(
                        entry = activeMap,
                        moveCameraToBounds = false,
                        savedLat = targetLat,
                        savedLng = targetLng,
                        savedZoom = targetZoom,
                        serviceAreaForStartup = if (isFirstEmit) svcArea else null
                    )
                }
            }
        }
        viewModelScope.launch {
            locationTracker.telemetry.collect { gps ->
                handleGpsDriveUpdate(gps)
            }
        }
        viewModelScope.launch {
            when (val res = UpdateChecker.checkForUpdateDetailed()) {
                is UpdateCheckResult.UpdateAvailable -> {
                    transient.value = transient.value.copy(
                        availableUpdate = res.info,
                        updateCheckStatusMessage = "Update v${res.info.latestVersion} available"
                    )
                }
                is UpdateCheckResult.UpToDate -> {
                    transient.value = transient.value.copy(
                        updateCheckStatusMessage = "Up to date (v${BuildConfig.VERSION_NAME})"
                    )
                }
                UpdateCheckResult.NetworkUnavailable -> Unit
            }
        }
    }

    fun checkForUpdatesNow() {
        if (transient.value.isCheckingForUpdates) return
        soundEffects.play(SoundCue.TAP_TICK)
        transient.value = transient.value.copy(
            isCheckingForUpdates = true,
            updateCheckStatusMessage = "Checking for updates..."
        )
        viewModelScope.launch {
            when (val res = UpdateChecker.checkForUpdateDetailed()) {
                is UpdateCheckResult.UpdateAvailable -> {
                    soundEffects.play(SoundCue.SUCCESS_SAVE)
                    transient.value = transient.value.copy(
                        isCheckingForUpdates = false,
                        availableUpdate = res.info,
                        updateCheckStatusMessage = "Update v${res.info.latestVersion} available",
                        statusFeedback = feedback("Update v${res.info.latestVersion} is available", FeedbackTone.INFO)
                    )
                }
                is UpdateCheckResult.UpToDate -> {
                    transient.value = transient.value.copy(
                        isCheckingForUpdates = false,
                        availableUpdate = null,
                        updateCheckStatusMessage = "You're up to date on v${BuildConfig.VERSION_NAME}",
                        statusFeedback = feedback("FiberTrace-OSP v${BuildConfig.VERSION_NAME} is up to date", FeedbackTone.SUCCESS)
                    )
                }
                UpdateCheckResult.NetworkUnavailable -> {
                    transient.value = transient.value.copy(
                        isCheckingForUpdates = false,
                        updateCheckStatusMessage = "Offline — connect to internet to check updates",
                        statusFeedback = feedback("Offline — could not check for updates", FeedbackTone.WARNING)
                    )
                }
            }
        }
    }

    fun onUserCameraGestureStarted() {
        isGpsFollowing = false
    }

    fun onLocationPermissionGranted() {
        locationTracker.start()
    }

    override fun onCleared() {
        super.onCleared()
        locationTracker.stop()
        pmtilesServer.stop()
        soundEffects.release()
    }

    // --- PMTiles & Map Settings ---

    fun importPmtilesMap(uri: Uri) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            runCatching {
                val meta = pmtilesServer.inspectUri(uri)
                val displayName = resolveDisplayName(uri) ?: "Imported Map.pmtiles"
                val entry = OfflineMapEntry(
                    id = UUID.randomUUID().toString(),
                    name = displayName.removeSuffix(".pmtiles"),
                    sourceType = OfflineMapSourceType.SAF_URI,
                    uriOrAssetPath = uri.toString(),
                    fileSizeBytes = meta.fileSizeBytes,
                    centerLat = meta.centerLat,
                    centerLng = meta.centerLng,
                    centerZoom = meta.centerZoom,
                    isBuiltIn = false
                )
                lastLoadedMapId = entry.id
                preferencesRepository.addAndActivateMap(entry)
                mountOfflineMap(entry, moveCameraToBounds = true)
                soundEffects.play(SoundCue.SUCCESS_SAVE)
            }.onFailure { err ->
                soundEffects.play(SoundCue.ERROR_ALERT)
                transient.value = transient.value.copy(
                    statusFeedback = feedback("PMTiles import failed: ${err.message ?: "Invalid file"}", FeedbackTone.ERROR)
                )
            }
        }
    }

    fun installPhilippinesMapFromUri(uri: Uri) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            var persistedUriOk = false
            try {
                ctx.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
                persistedUriOk = true
            } catch (_: SecurityException) {
                persistedUriOk = false
            }

            runCatching {
                val entry: OfflineMapEntry
                if (persistedUriOk) {
                    val meta = pmtilesServer.inspectUri(uri)
                    entry = DefaultPhilippinesMap.copy(
                        sourceType = OfflineMapSourceType.SAF_URI,
                        uriOrAssetPath = uri.toString(),
                        fileSizeBytes = meta.fileSizeBytes,
                        centerLat = meta.centerLat,
                        centerLng = meta.centerLng,
                        centerZoom = meta.centerZoom.coerceIn(5, 8)
                    )
                } else {
                    transient.value = transient.value.copy(
                        statusFeedback = feedback("Copying philippines.pmtiles to offline storage...", FeedbackTone.INFO)
                    )
                    val copiedFile = pmtilesServer.copyUriToLocalFile(uri, PHILIPPINES_PMTILES_FILENAME)
                    val meta = pmtilesServer.inspectUri(uri)
                    entry = DefaultPhilippinesMap.copy(
                        sourceType = OfflineMapSourceType.LOCAL_FILE,
                        uriOrAssetPath = copiedFile.absolutePath,
                        fileSizeBytes = copiedFile.length(),
                        centerLat = meta.centerLat,
                        centerLng = meta.centerLng,
                        centerZoom = meta.centerZoom.coerceIn(5, 8)
                    )
                }

                lastLoadedMapId = entry.id
                preferencesRepository.installOrActivatePhilippinesMap(entry)
                val svcArea = uiState.value.settings.serviceArea
                mountOfflineMap(
                    entry = entry,
                    moveCameraToBounds = !svcArea.isConfigured,
                    savedLat = if (svcArea.isConfigured) svcArea.centerLat else entry.centerLat,
                    savedLng = if (svcArea.isConfigured) svcArea.centerLng else entry.centerLng,
                    savedZoom = if (svcArea.isConfigured) svcArea.zoomLevel else entry.centerZoom.toDouble(),
                    serviceAreaForStartup = svcArea.takeIf { it.isConfigured }
                )
                soundEffects.play(SoundCue.SUCCESS_SAVE)
            }.onFailure { err ->
                soundEffects.play(SoundCue.ERROR_ALERT)
                transient.value = transient.value.copy(
                    statusFeedback = feedback(
                        "Failed to load philippines.pmtiles: ${err.message ?: "Invalid file"}",
                        FeedbackTone.ERROR
                    )
                )
            }
        }
    }

    fun selectOfflineMap(entry: OfflineMapEntry) {
        viewModelScope.launch {
            soundEffects.play(SoundCue.TAP_TICK)
            lastLoadedMapId = entry.id
            preferencesRepository.setActiveMap(entry.id)
            mountOfflineMap(entry, moveCameraToBounds = true)
        }
    }

    fun deleteOfflineMap(entry: OfflineMapEntry) {
        viewModelScope.launch {
            val currentCount = uiState.value.settings.offlineMaps.size
            if (currentCount <= 1) {
                soundEffects.play(SoundCue.ERROR_ALERT)
                transient.value = transient.value.copy(
                    statusFeedback = feedback("Cannot delete the last offline map", FeedbackTone.WARNING)
                )
                return@launch
            }
            val nextActive = preferencesRepository.deleteMapIfAllowed(entry.id) ?: return@launch
            soundEffects.play(SoundCue.DELETE_CONFIRMED)
            if (nextActive.id != lastLoadedMapId) {
                lastLoadedMapId = nextActive.id
                mountOfflineMap(nextActive, moveCameraToBounds = true)
            }
            transient.value = transient.value.copy(
                statusFeedback = feedback("Removed map: ${entry.name}", FeedbackTone.DELETE)
            )
        }
    }

    private suspend fun mountOfflineMap(
        entry: OfflineMapEntry,
        moveCameraToBounds: Boolean,
        savedLat: Double = latestCameraCenter.latitude,
        savedLng: Double = latestCameraCenter.longitude,
        savedZoom: Double = latestCameraZoom,
        serviceAreaForStartup: ServiceAreaConfig? = null
    ) {
        runCatching {
            val routeToken = "${entry.id}_${System.currentTimeMillis()}.pmtiles"
            val meta = when (entry.sourceType) {
                OfflineMapSourceType.ASSET -> pmtilesServer.startWithAsset(entry.uriOrAssetPath, routeToken)
                OfflineMapSourceType.LOCAL_FILE -> pmtilesServer.startWithLocalFile(File(entry.uriOrAssetPath), routeToken)
                OfflineMapSourceType.SAF_URI -> pmtilesServer.startWithUri(Uri.parse(entry.uriOrAssetPath), routeToken)
            }
            val httpUrl = pmtilesServer.getActivePmtilesUrl()
            val tilesUrl = pmtilesServer.getTilesUrlTemplate()
            val glyphsUrl = pmtilesServer.getGlyphsUrlTemplate()
            val bounds = meta.toViewportBounds()

            val snapToServiceArea = !moveCameraToBounds &&
                serviceAreaForStartup?.isConfigured == true &&
                bounds.contains(serviceAreaForStartup.centerLat, serviceAreaForStartup.centerLng)

            val zoomOutOfRange = savedZoom < bounds.minZoom || savedZoom > bounds.maxZoom
            val shouldRecenter = moveCameraToBounds || snapToServiceArea || !bounds.contains(savedLat, savedLng)
            val resolvedLat = when {
                snapToServiceArea -> serviceAreaForStartup!!.centerLat.coerceIn(bounds.minLat, bounds.maxLat)
                shouldRecenter -> meta.centerLat.coerceIn(bounds.minLat, bounds.maxLat)
                else -> savedLat.coerceIn(bounds.minLat, bounds.maxLat)
            }
            val resolvedLng = when {
                snapToServiceArea -> serviceAreaForStartup!!.centerLng.coerceIn(bounds.minLng, bounds.maxLng)
                shouldRecenter -> meta.centerLng.coerceIn(bounds.minLng, bounds.maxLng)
                else -> savedLng.coerceIn(bounds.minLng, bounds.maxLng)
            }
            val resolvedZoom = when {
                snapToServiceArea -> serviceAreaForStartup!!.zoomLevel.coerceIn(bounds.minZoom, bounds.maxZoom)
                shouldRecenter -> {
                    val defaultMinCenterZoom = if (bounds.minZoom <= 5.5) 5.5 else 9.0
                    meta.centerZoom.toDouble().coerceAtLeast(maxOf(bounds.minZoom, defaultMinCenterZoom)).coerceAtMost(bounds.maxZoom)
                }
                else -> savedZoom.coerceIn(bounds.minZoom, bounds.maxZoom)
            }

            latestCameraCenter = LatLngPoint(resolvedLat, resolvedLng)
            latestCameraZoom = resolvedZoom

            transient.value = transient.value.copy(
                pmtilesHttpUrl = httpUrl,
                tilesUrlTemplate = tilesUrl,
                activeMapMetadata = meta,
                glyphsUrlTemplate = glyphsUrl,
                viewportBounds = bounds,
                cameraCenter = latestCameraCenter,
                cameraZoom = resolvedZoom,
                statusFeedback = feedback("Loaded map: ${entry.name}", FeedbackTone.SUCCESS)
            )
            if (snapToServiceArea && serviceAreaForStartup != null) {
                snapCameraToServiceArea(serviceAreaForStartup, animated = false, showToast = false)
            } else if ((shouldRecenter || zoomOutOfRange) && abs(resolvedLat) > 0.001 && abs(resolvedLng) > 0.001) {
                issueCameraMove(resolvedLat, resolvedLng, resolvedZoom)
                preferencesRepository.setLastCamera(resolvedLat, resolvedLng, resolvedZoom)
            }
        }.onFailure { err ->
            if (entry.id != DefaultPhilippinesMap.id) {
                lastLoadedMapId = DefaultPhilippinesMap.id
                preferencesRepository.setActiveMap(DefaultPhilippinesMap.id)
                mountOfflineMap(
                    entry = DefaultPhilippinesMap,
                    moveCameraToBounds = true
                )
                return
            }
            soundEffects.play(SoundCue.ERROR_ALERT)
            transient.value = transient.value.copy(
                statusFeedback = feedback("PMTiles load failed: ${err.message ?: "Invalid file"}", FeedbackTone.ERROR)
            )
        }
    }

    fun setMapStyleMode(mode: MapStyleMode) {
        soundEffects.play(SoundCue.TAP_TICK)
        viewModelScope.launch { preferencesRepository.setMapStyleMode(mode) }
        transient.value = transient.value.copy(
            statusFeedback = feedback("Theme: ${mode.label}", FeedbackTone.INFO)
        )
    }

    fun setLabelDensity(density: LabelDensity) {
        soundEffects.play(SoundCue.TAP_TICK)
        viewModelScope.launch { preferencesRepository.setLabelDensity(density) }
        transient.value = transient.value.copy(
            statusFeedback = feedback("Labels: ${density.label}", FeedbackTone.INFO)
        )
    }

    fun setSoundEffectsEnabled(enabled: Boolean) {
        soundEffects.enabled = enabled
        viewModelScope.launch { preferencesRepository.setSoundEffectsEnabled(enabled) }
        if (enabled) {
            soundEffects.play(SoundCue.SUCCESS_SAVE)
        }
        transient.value = transient.value.copy(
            statusFeedback = feedback(
                if (enabled) "Sound effects enabled" else "Sound effects muted",
                if (enabled) FeedbackTone.SUCCESS else FeedbackTone.INFO
            )
        )
    }

    fun setTechnicianName(name: String) {
        soundEffects.play(SoundCue.SUCCESS_SAVE)
        viewModelScope.launch { preferencesRepository.setTechnicianName(name) }
    }

    fun onCameraMoving(center: LatLngPoint, zoom: Double) {
        latestCameraCenter = center
        latestCameraZoom = zoom
        val shouldShow = GeoMath.shouldShowServiceAreaOutline(
            config = uiState.value.settings.serviceArea,
            cameraCenter = center,
            cameraZoom = zoom
        )
        if (shouldShow != transient.value.showServiceAreaOutline) {
            transient.value = transient.value.copy(showServiceAreaOutline = shouldShow)
        }
    }

    fun onCameraBoundsChanged(bounds: ServiceAreaBounds) {
        if (bounds.isValid) {
            latestVisibleBounds = bounds
        }
    }

    fun onCameraCenterChanged(center: LatLngPoint, zoom: Double) {
        latestCameraCenter = center
        latestCameraZoom = zoom
        val shouldShow = GeoMath.shouldShowServiceAreaOutline(
            config = uiState.value.settings.serviceArea,
            cameraCenter = center,
            cameraZoom = zoom
        )
        transient.value = transient.value.copy(
            cameraCenter = center,
            cameraZoom = zoom,
            showServiceAreaOutline = shouldShow
        )
        viewModelScope.launch {
            preferencesRepository.setLastCamera(center.latitude, center.longitude, zoom)
        }
    }

    private suspend fun autoExpandServiceAreaIfNeeded(points: List<LatLngPoint>) {
        if (points.isEmpty()) return
        val currentArea = preferencesRepository.settingsFlow.first().serviceArea
        val expanded = GeoMath.expandServiceAreaIfNeeded(
            config = currentArea,
            points = points,
            minZoom = uiState.value.viewportBounds.minZoom
        ) ?: return
        preferencesRepository.saveServiceArea(expanded)
    }

    // --- Home Service Area Configuration & Snap ---

    fun saveServiceAreaFromCurrentView(areaNameInput: String) {
        val center = latestCameraCenter
        val zoom = latestCameraZoom.coerceIn(5.0, 20.0)
        val bounds = latestVisibleBounds ?: GeoMath.estimateBoundsAround(center, zoom).let {
            ServiceAreaBounds(it.north, it.south, it.east, it.west)
        }
        val currentOutline = uiState.value.settings.serviceArea.showBoundaryOutline
        val cleanName = areaNameInput.trim().ifEmpty { "My Service Area" }
        val config = ServiceAreaConfig(
            isConfigured = true,
            areaName = cleanName,
            centerLat = center.latitude,
            centerLng = center.longitude,
            zoomLevel = zoom,
            bounds = bounds,
            showBoundaryOutline = currentOutline,
            promptDismissed = true
        )
        viewModelScope.launch {
            preferencesRepository.saveServiceArea(config)
            soundEffects.play(SoundCue.SUCCESS_SAVE)
            transient.value = transient.value.copy(
                showServiceAreaPrompt = false,
                statusFeedback = feedback("Home Service Area set: $cleanName", FeedbackTone.SUCCESS),
                visualBurst = nextBurst(FeedbackTone.SUCCESS)
            )
        }
    }

    fun saveServiceAreaAutoFitRoutes(areaNameInput: String) {
        val routePoints = uiState.value.routes.flatMap { details ->
            details.vertices.map { LatLngPoint(it.latitude, it.longitude) }
        }
        if (routePoints.isEmpty()) {
            soundEffects.play(SoundCue.ERROR_ALERT)
            transient.value = transient.value.copy(
                statusFeedback = feedback(
                    "No saved fiber routes found yet — pan map or draw a route first",
                    FeedbackTone.WARNING
                )
            )
            return
        }
        val box = GeoMath.computeBoundsForPoints(
            points = routePoints,
            paddingFraction = 0.18,
            minHalfSpanDeg = 0.004,
            minZoom = uiState.value.viewportBounds.minZoom,
            maxZoom = 16.5
        ) ?: return
        val currentOutline = uiState.value.settings.serviceArea.showBoundaryOutline
        val cleanName = areaNameInput.trim().ifEmpty { "My Service Area" }
        val config = ServiceAreaConfig(
            isConfigured = true,
            areaName = cleanName,
            centerLat = box.centerLat,
            centerLng = box.centerLng,
            zoomLevel = box.estimatedZoom,
            bounds = ServiceAreaBounds(
                north = box.north,
                south = box.south,
                east = box.east,
                west = box.west
            ),
            showBoundaryOutline = currentOutline,
            promptDismissed = true
        )
        viewModelScope.launch {
            preferencesRepository.saveServiceArea(config)
            preferencesRepository.setLastCamera(config.centerLat, config.centerLng, config.zoomLevel)
            snapCameraToServiceArea(config, animated = true, showToast = false)
            soundEffects.play(SoundCue.SUCCESS_SAVE)
            transient.value = transient.value.copy(
                showServiceAreaPrompt = false,
                statusFeedback = feedback(
                    "Home Service Area fitted to ${uiState.value.routes.size} routes: $cleanName",
                    FeedbackTone.SUCCESS
                ),
                visualBurst = nextBurst(FeedbackTone.SUCCESS)
            )
        }
    }

    fun saveServiceAreaFromGps(areaNameInput: String) {
        resolveGpsAndSnap(autoZoom = 15.0, respectServiceAreaBounds = false) { pt, _ ->
            val box = GeoMath.estimateBoundsAround(pt, zoomLevel = 15.0)
            val currentOutline = uiState.value.settings.serviceArea.showBoundaryOutline
            val cleanName = areaNameInput.trim().ifEmpty { "My Service Area" }
            val config = ServiceAreaConfig(
                isConfigured = true,
                areaName = cleanName,
                centerLat = pt.latitude,
                centerLng = pt.longitude,
                zoomLevel = 15.0,
                bounds = ServiceAreaBounds(
                    north = box.north,
                    south = box.south,
                    east = box.east,
                    west = box.west
                ),
                showBoundaryOutline = currentOutline,
                promptDismissed = true
            )
            viewModelScope.launch {
                preferencesRepository.saveServiceArea(config)
                preferencesRepository.setLastCamera(config.centerLat, config.centerLng, config.zoomLevel)
                soundEffects.play(SoundCue.SUCCESS_SAVE)
                transient.value = transient.value.copy(
                    showServiceAreaPrompt = false,
                    statusFeedback = feedback(
                        "Home Service Area centered on GPS (z15): $cleanName",
                        FeedbackTone.SUCCESS
                    ),
                    visualBurst = nextBurst(FeedbackTone.SUCCESS)
                )
            }
        }
    }

    fun snapToHomeServiceArea() {
        val svcArea = uiState.value.settings.serviceArea
        if (!svcArea.isConfigured) {
            soundEffects.play(SoundCue.TAP_TICK)
            transient.value = transient.value.copy(
                showServiceAreaPrompt = true,
                statusFeedback = feedback("Set up your Home Service Area first", FeedbackTone.INFO)
            )
            return
        }
        snapCameraToServiceArea(svcArea, animated = true, showToast = true)
    }

    fun setServiceAreaBoundaryVisible(visible: Boolean) {
        soundEffects.play(SoundCue.TAP_TICK)
        viewModelScope.launch {
            preferencesRepository.setServiceAreaOutlineVisible(visible)
        }
    }

    fun setServiceAreaName(name: String) {
        viewModelScope.launch {
            preferencesRepository.setServiceAreaName(name)
        }
    }

    fun dismissServiceAreaPrompt() {
        viewModelScope.launch {
            preferencesRepository.dismissServiceAreaPrompt()
            transient.value = transient.value.copy(showServiceAreaPrompt = false)
        }
    }

    fun clearServiceArea() {
        soundEffects.play(SoundCue.DELETE_CONFIRMED)
        viewModelScope.launch {
            preferencesRepository.clearServiceArea()
            transient.value = transient.value.copy(
                statusFeedback = feedback("Cleared Home Service Area", FeedbackTone.DELETE)
            )
        }
    }

    private fun snapCameraToServiceArea(
        config: ServiceAreaConfig,
        animated: Boolean,
        showToast: Boolean
    ) {
        cameraCmdCounter++
        transient.value = transient.value.copy(
            cameraCenter = LatLngPoint(config.centerLat, config.centerLng),
            cameraZoom = config.zoomLevel,
            cameraCommand = MapCameraCommand(
                id = cameraCmdCounter,
                latitude = config.centerLat,
                longitude = config.centerLng,
                zoom = config.zoomLevel,
                fitBounds = config.bounds.takeIf { it.isValid },
                animated = animated
            ),
            statusFeedback = if (showToast) {
                feedback("Snapped to ${config.areaName}", FeedbackTone.INFO)
            } else {
                transient.value.statusFeedback
            }
        )
        if (animated) {
            soundEffects.play(SoundCue.TAP_TICK)
        }
    }

    fun centerOnGps() {
        isGpsFollowing = true
        resolveGpsAndSnap(autoZoom = maxOf(latestCameraZoom, 16.5), respectServiceAreaBounds = true) { rawPt, _, wasClamped ->
            soundEffects.play(if (wasClamped) SoundCue.ERROR_ALERT else SoundCue.TAP_TICK)
            val msg = if (wasClamped) {
                "GPS outside Service Area bounds"
            } else {
                "Centered on GPS (${String.format(java.util.Locale.US, "%.5f, %.5f", rawPt.latitude, rawPt.longitude)})"
            }
            transient.value = transient.value.copy(
                statusFeedback = feedback(
                    msg,
                    if (wasClamped) FeedbackTone.WARNING else FeedbackTone.INFO
                )
            )
        }
    }

    private fun resolveGpsAndSnap(
        autoZoom: Double = maxOf(latestCameraZoom, 16.5),
        respectServiceAreaBounds: Boolean = true,
        onResolved: (LatLngPoint, GpsTelemetry) -> Unit
    ) {
        resolveGpsAndSnap(autoZoom, respectServiceAreaBounds) { rawPt, tel, _ ->
            onResolved(rawPt, tel)
        }
    }

    private fun resolveGpsAndSnap(
        autoZoom: Double = maxOf(latestCameraZoom, 16.5),
        respectServiceAreaBounds: Boolean = true,
        onResolved: (rawPoint: LatLngPoint, telemetry: GpsTelemetry, wasClampedByBounds: Boolean) -> Unit
    ) {
        fun handleResolvedPoint(rawPt: LatLngPoint, telemetry: GpsTelemetry) {
            val svcArea = uiState.value.settings.serviceArea
            val clamped = if (respectServiceAreaBounds) {
                GeoMath.clampPointToServiceArea(rawPt, svcArea)
            } else {
                GeoMath.ClampedGpsTarget(rawPt, wasClampedByServiceArea = false)
            }
            issueCameraMove(clamped.target.latitude, clamped.target.longitude, autoZoom)
            if (clamped.wasClampedByServiceArea) {
                lastOutOfBoundsWarnMs = System.currentTimeMillis()
                transient.value = transient.value.copy(
                    statusFeedback = feedback("GPS outside Service Area bounds", FeedbackTone.WARNING)
                )
            }
            onResolved(rawPt, telemetry, clamped.wasClampedByServiceArea)
        }

        val current = uiState.value.gpsTelemetry
        if (current.latitude != null && current.longitude != null) {
            handleResolvedPoint(LatLngPoint(current.latitude, current.longitude), current)
            return
        }

        locationTracker.refreshBestKnownLocation { refreshed ->
            viewModelScope.launch {
                val lat = refreshed.latitude
                val lng = refreshed.longitude
                if (lat != null && lng != null) {
                    handleResolvedPoint(LatLngPoint(lat, lng), refreshed)
                } else {
                    soundEffects.play(SoundCue.ERROR_ALERT)
                    transient.value = transient.value.copy(
                        statusFeedback = feedback("Waiting for GPS satellite fix...", FeedbackTone.WARNING)
                    )
                }
            }
        }
    }

    fun focusOnRoute(routeDetails: FiberRouteWithDetails) {
        val first = routeDetails.vertices.firstOrNull() ?: return
        soundEffects.play(SoundCue.TAP_TICK)
        issueCameraMove(first.latitude, first.longitude, 15.8)
        transient.value = transient.value.copy(
            selectedRouteUuid = routeDetails.route.uuid,
            selectedPin = null,
            selectedRepair = null,
            anchorBubble = null,
            showPlantManagerSheet = false
        )
    }

    fun focusOnPin(pin: AssetPinEntity) {
        soundEffects.play(SoundCue.TAP_TICK)
        issueCameraMove(pin.latitude, pin.longitude, maxOf(latestCameraZoom, 16.5))
        transient.value = transient.value.copy(
            selectedPin = pin,
            selectedRouteUuid = null,
            selectedRepair = null,
            anchorBubble = null,
            showPlantManagerSheet = false
        )
    }

    fun focusOnRepair(repair: RepairLogEntity) {
        soundEffects.play(SoundCue.TAP_TICK)
        issueCameraMove(repair.startLat, repair.startLng, maxOf(latestCameraZoom, 16.5))
        transient.value = transient.value.copy(
            selectedRepair = repair,
            selectedPin = null,
            selectedRouteUuid = null,
            anchorBubble = null,
            showPlantManagerSheet = false
        )
    }

    fun zoomBy(delta: Double) {
        soundEffects.play(SoundCue.TAP_TICK)
        cameraCmdCounter++
        transient.value = transient.value.copy(
            cameraCommand = MapCameraCommand(cameraCmdCounter, zoomDelta = delta)
        )
    }

    private fun issueCameraMove(lat: Double, lng: Double, zoom: Double? = null) {
        cameraCmdCounter++
        transient.value = transient.value.copy(
            cameraCommand = MapCameraCommand(cameraCmdCounter, lat, lng, zoom)
        )
    }

    fun dismissBanner() {
        transient.value = transient.value.copy(statusFeedback = null)
    }

    // --- Dialog / Sheet Toggles ---

    fun openRouteSetupDialog() {
        transient.value = transient.value.copy(
            showRouteSetupDialog = true,
            editingRouteForDialog = null,
            pendingMeasureVerticesForNewRoute = null,
            showPlantManagerSheet = false,
            showMapSettingsSheet = false,
            showOtdrSetupSheet = false,
            repairHistoryRouteUuid = null,
            anchorBubble = null
        )
    }

    fun openEditRouteDetailsDialog(details: FiberRouteWithDetails) {
        soundEffects.play(SoundCue.TAP_TICK)
        transient.value = transient.value.copy(
            showRouteSetupDialog = true,
            editingRouteForDialog = details,
            pendingMeasureVerticesForNewRoute = null,
            showPlantManagerSheet = false,
            anchorBubble = null
        )
    }

    fun dismissRouteSetupDialog() {
        transient.value = transient.value.copy(
            showRouteSetupDialog = false,
            editingRouteForDialog = null,
            pendingMeasureVerticesForNewRoute = null
        )
    }

    fun saveEditedRouteDetails(
        routeUuid: String,
        name: String,
        coreCount: String,
        colorHex: String,
        slackPercent: Double
    ) {
        persistEditedRouteDetails(routeUuid, name, coreCount, colorHex, slackPercent, thenEditDots = false)
    }

    fun saveDetailsAndEditRouteDots(
        routeUuid: String,
        name: String,
        coreCount: String,
        colorHex: String,
        slackPercent: Double
    ) {
        persistEditedRouteDetails(routeUuid, name, coreCount, colorHex, slackPercent, thenEditDots = true)
    }

    private fun persistEditedRouteDetails(
        routeUuid: String,
        name: String,
        coreCount: String,
        colorHex: String,
        slackPercent: Double,
        thenEditDots: Boolean
    ) {
        val current = uiState.value.routes.find { it.route.uuid == routeUuid }
            ?: transient.value.editingRouteForDialog
            ?: return
        val tech = uiState.value.settings.technicianName
        val cleanName = name.trim().ifEmpty { current.route.name }
        val updatedRoute = current.route.copy(
            name = cleanName,
            coreCount = coreCount,
            colorHex = colorHex,
            slackPercent = slackPercent.coerceIn(0.0, 25.0),
            updatedAt = System.currentTimeMillis(),
            updatedBy = tech
        )
        val activeEdit = transient.value.routeEditSession
        if (transient.value.mode == MapInteractionMode.EDIT_ROUTE &&
            activeEdit != null &&
            activeEdit.route.uuid == routeUuid &&
            !thenEditDots
        ) {
            soundEffects.play(SoundCue.TAP_TICK)
            transient.value = transient.value.copy(
                showRouteSetupDialog = false,
                editingRouteForDialog = null,
                routeEditSession = activeEdit.copy(route = updatedRoute),
                statusFeedback = feedback("Details staged for $cleanName — tap Save to apply", FeedbackTone.INFO)
            )
            return
        }
        viewModelScope.launch {
            repository.saveRoute(updatedRoute, current.vertices)
            val updatedDetails = current.copy(route = updatedRoute)
            if (thenEditDots) {
                transient.value = transient.value.copy(
                    showRouteSetupDialog = false,
                    editingRouteForDialog = null
                )
                startEditRoute(updatedDetails)
            } else {
                soundEffects.play(SoundCue.SUCCESS_SAVE)
                transient.value = transient.value.copy(
                    showRouteSetupDialog = false,
                    editingRouteForDialog = null,
                    selectedRouteUuid = updatedRoute.uuid,
                    statusFeedback = feedback("Updated details for $cleanName", FeedbackTone.SUCCESS),
                    visualBurst = nextBurst(FeedbackTone.SUCCESS)
                )
            }
        }
    }

    fun setShowPlantManager(show: Boolean) {
        transient.value = if (show) {
            transient.value.copy(
                showPlantManagerSheet = true,
                showMapSettingsSheet = false,
                showOtdrSetupSheet = false,
                showRouteSetupDialog = false,
                repairHistoryRouteUuid = null,
                anchorBubble = null
            )
        } else {
            transient.value.copy(showPlantManagerSheet = false)
        }
    }

    fun setShowMapSettings(show: Boolean) {
        transient.value = if (show) {
            transient.value.copy(
                showMapSettingsSheet = true,
                showPlantManagerSheet = false,
                showOtdrSetupSheet = false,
                showRouteSetupDialog = false,
                repairHistoryRouteUuid = null,
                anchorBubble = null
            )
        } else {
            transient.value.copy(showMapSettingsSheet = false)
        }
    }

    fun setShowOtdrSetup(show: Boolean) {
        transient.value = if (show) {
            transient.value.copy(
                showOtdrSetupSheet = true,
                showPlantManagerSheet = false,
                showMapSettingsSheet = false,
                showRouteSetupDialog = false,
                repairHistoryRouteUuid = null,
                anchorBubble = null
            )
        } else {
            transient.value.copy(showOtdrSetupSheet = false)
        }
    }

    fun openRepairHistory(routeUuid: String?) {
        transient.value = if (routeUuid != null) {
            transient.value.copy(
                repairHistoryRouteUuid = routeUuid,
                showPlantManagerSheet = false,
                showMapSettingsSheet = false,
                showOtdrSetupSheet = false,
                showRouteSetupDialog = false,
                anchorBubble = null
            )
        } else {
            transient.value.copy(repairHistoryRouteUuid = null)
        }
    }

    // --- Drawing Mode ---

    fun startDrawingRoute(
        name: String,
        coreCount: String,
        colorHex: String,
        slackPercent: Double,
        inputMode: DrawingInputMode
    ) {
        val cleanName = name.trim().ifEmpty { "Trunk-${(100..999).random()}" }
        val prefillVertices = transient.value.pendingMeasureVerticesForNewRoute.orEmpty()
        soundEffects.play(SoundCue.TAP_TICK)
        transient.value = transient.value.copy(
            mode = MapInteractionMode.DRAWING,
            showRouteSetupDialog = false,
            selectedRouteUuid = null,
            selectedPin = null,
            selectedRepair = null,
            anchorBubble = null,
            roadMeasureSession = null,
            pendingMeasureVerticesForNewRoute = null,
            drawingSession = DrawingSession(
                name = cleanName,
                coreCount = coreCount,
                colorHex = colorHex,
                slackPercent = slackPercent.coerceIn(0.0, 25.0),
                inputMode = if (prefillVertices.isNotEmpty()) DrawingInputMode.AUTO_ROAD else inputMode,
                vertices = prefillVertices,
                undoBatchSizes = if (prefillVertices.isNotEmpty()) listOf(prefillVertices.size) else emptyList(),
                gpsFilterState = SmartGpsDriveFilter.BufferState(prefixVertices = prefillVertices)
            ),
            statusFeedback = feedback(
                if (prefillVertices.isNotEmpty()) {
                    "Loaded ${prefillVertices.size} measured road dots into $cleanName"
                } else {
                    when (inputMode) {
                        DrawingInputMode.MANUAL -> "Aim crosshair & press Drop Dot, or use GPS Dot"
                        DrawingInputMode.AUTO_ROAD -> "Auto-Road: aim Point A, then Point B @ Crosshair"
                        DrawingInputMode.GPS_DRIVE -> "GPS Drive active (5m min move • 2.5m RDP filter)"
                    }
                },
                FeedbackTone.INFO
            )
        )
    }

    fun switchDrawingInputMode(inputMode: DrawingInputMode) {
        val session = transient.value.drawingSession ?: return
        soundEffects.play(SoundCue.TAP_TICK)
        val committedSession = session.copy(
            inputMode = inputMode,
            gpsFilterState = SmartGpsDriveFilter.BufferState(
                prefixVertices = session.vertices,
                rawBuffer = emptyList(),
                lastAcceptedPoint = null
            )
        )
        transient.value = transient.value.copy(
            drawingSession = committedSession,
            statusFeedback = feedback(
                when (inputMode) {
                    DrawingInputMode.MANUAL -> "Switched to Manual Dot Placement"
                    DrawingInputMode.AUTO_ROAD -> if (session.vertices.isEmpty()) {
                        "Auto-Road: aim Point A @ Crosshair, then Point B"
                    } else {
                        "Auto-Road: aim Point B ahead & press Trace Road"
                    }
                    DrawingInputMode.GPS_DRIVE -> "GPS Drive Auto-Record (5m move • 2.5m RDP)"
                },
                FeedbackTone.INFO
            )
        )
    }

    fun toggleGpsDrivePause() {
        val session = transient.value.drawingSession ?: return
        soundEffects.play(SoundCue.TAP_TICK)
        transient.value = transient.value.copy(
            drawingSession = session.copy(gpsPaused = !session.gpsPaused)
        )
    }

    fun dropDotAtCrosshair(roadPolylines: List<List<LatLngPoint>> = emptyList()) {
        val session = transient.value.drawingSession ?: return
        if (session.inputMode == DrawingInputMode.AUTO_ROAD) {
            handleAutoRoadTarget(latestCameraCenter, roadPolylines)
        } else {
            appendDrawingVertex(latestCameraCenter)
        }
    }

    fun dropDotAtGps() {
        resolveGpsAndSnap { pt, _ ->
            appendDrawingVertex(pt)
        }
    }

    fun handleAutoRoadTarget(
        target: LatLngPoint,
        roadPolylines: List<List<LatLngPoint>>
    ) {
        val session = transient.value.drawingSession ?: return
        if (session.vertices.isEmpty()) {
            val snap = RoadNetworkRouter.snapSinglePoint(target, roadPolylines)
            val chosen = if (snap.isSnapped) snap.point else target
            soundEffects.play(SoundCue.DROP_DOT)
            if (!snap.isSnapped) {
                _toastEvents.tryEmit("No road within 40m — placed Point A off-road")
            }
            transient.value = transient.value.copy(
                drawingSession = session.copy(
                    vertices = listOf(chosen),
                    redoStack = emptyList(),
                    undoBatchSizes = listOf(1),
                    redoBatchSizes = emptyList(),
                    gpsFilterState = SmartGpsDriveFilter.BufferState(prefixVertices = listOf(chosen))
                ),
                statusFeedback = feedback(
                    if (snap.isSnapped) "Point A locked on road — aim Point B @ Crosshair"
                    else "Point A placed off-road — aim Point B @ Crosshair",
                    FeedbackTone.INFO
                ),
                visualBurst = nextBurst(FeedbackTone.INFO)
            )
            return
        }

        val pointA = session.vertices.last()
        val expectedRouteUuid = session.routeUuid
        val expectedCount = session.vertices.size

        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                RoadNetworkRouter.findShortestPath(
                    pointA = pointA,
                    pointB = target,
                    roadPolylines = roadPolylines
                )
            }
            val latest = transient.value.drawingSession ?: return@launch
            if (transient.value.mode != MapInteractionMode.DRAWING ||
                latest.routeUuid != expectedRouteUuid ||
                latest.vertices.size != expectedCount
            ) {
                return@launch
            }

            when (result) {
                is RoadRouteResult.RoadPath -> {
                    val rawBatch = result.points
                        .dropWhile { GeoMath.haversineMeters(it, pointA) < GeoMath.MIN_DOT_SPACING_METERS }
                        .ifEmpty { listOf(result.snappedEnd) }
                    val toAppend = GeoMath.filterNonOverlappingBatch(rawBatch, latest.vertices)
                    if (toAppend.isEmpty()) {
                        soundEffects.play(SoundCue.ERROR_ALERT)
                        transient.value = transient.value.copy(
                            statusFeedback = feedback("Target overlaps an existing dot (<2m) — aim farther", FeedbackTone.WARNING)
                        )
                        return@launch
                    }
                    val nextVertices = latest.vertices + toAppend
                    soundEffects.play(SoundCue.DROP_DOT)
                    transient.value = transient.value.copy(
                        drawingSession = latest.copy(
                            vertices = nextVertices,
                            redoStack = emptyList(),
                            undoBatchSizes = latest.undoBatchSizes + toAppend.size,
                            redoBatchSizes = emptyList(),
                            gpsFilterState = SmartGpsDriveFilter.BufferState(prefixVertices = nextVertices)
                        ),
                        statusFeedback = feedback(
                            "Road traced +${toAppend.size} dots (${GeoMath.formatCompactMeters(result.pathMeters)})",
                            FeedbackTone.SUCCESS
                        ),
                        visualBurst = nextBurst(FeedbackTone.SUCCESS)
                    )
                }
                is RoadRouteResult.FallbackStraight -> {
                    if (GeoMath.isTooCloseToExisting(target, latest.vertices)) {
                        soundEffects.play(SoundCue.ERROR_ALERT)
                        transient.value = transient.value.copy(
                            statusFeedback = feedback("Dot too close (<2m) to existing dot", FeedbackTone.WARNING)
                        )
                        return@launch
                    }
                    val nextVertices = latest.vertices + target
                    soundEffects.play(SoundCue.DROP_DOT)
                    _toastEvents.tryEmit(result.reason)
                    transient.value = transient.value.copy(
                        drawingSession = latest.copy(
                            vertices = nextVertices,
                            redoStack = emptyList(),
                            undoBatchSizes = latest.undoBatchSizes + 1,
                            redoBatchSizes = emptyList(),
                            gpsFilterState = SmartGpsDriveFilter.BufferState(prefixVertices = nextVertices)
                        ),
                        statusFeedback = feedback(result.reason, FeedbackTone.WARNING),
                        visualBurst = nextBurst(FeedbackTone.WARNING)
                    )
                }
            }
        }
    }

    private fun handleGpsDriveUpdate(gps: GpsTelemetry) {
        val t = transient.value
        val lat = gps.latitude ?: return
        val lng = gps.longitude ?: return
        val currentPt = LatLngPoint(lat, lng)

        // Clamp live GPS Follow Me camera target strictly inside configured Service Area bounds
        if (isGpsFollowing) {
            val svcArea = uiState.value.settings.serviceArea
            val clamped = GeoMath.clampPointToServiceArea(currentPt, svcArea)
            issueCameraMove(clamped.target.latitude, clamped.target.longitude)
            if (clamped.wasClampedByServiceArea) {
                val now = System.currentTimeMillis()
                if (now - lastOutOfBoundsWarnMs > 15_000L) {
                    lastOutOfBoundsWarnMs = now
                    transient.value = transient.value.copy(
                        statusFeedback = feedback("GPS outside Service Area bounds", FeedbackTone.WARNING)
                    )
                }
            }
        }

        if (t.mode == MapInteractionMode.DRAWING) {
            val session = t.drawingSession ?: return
            if (session.inputMode != DrawingInputMode.GPS_DRIVE || session.gpsPaused) return

            val currentFilter = if (session.gpsFilterState.prefixVertices.isEmpty() &&
                session.gpsFilterState.rawBuffer.isEmpty() &&
                session.vertices.isNotEmpty()
            ) {
                SmartGpsDriveFilter.BufferState(
                    prefixVertices = session.vertices,
                    lastAcceptedPoint = session.lastGpsDropPoint
                )
            } else {
                session.gpsFilterState
            }

            if (GeoMath.isTooCloseToExisting(currentPt, session.vertices)) return
            val (nextFilter, accepted) = SmartGpsDriveFilter.step(currentFilter, currentPt)
            if (!accepted) return

            val nextVertices = nextFilter.allVertices
            val newBearing = session.lastGpsDropPoint?.let { GeoMath.bearingDegrees(it, currentPt) }
                ?: gps.effectiveBearing.toDouble()
            soundEffects.play(SoundCue.DROP_DOT)
            transient.value = transient.value.copy(
                drawingSession = session.copy(
                    vertices = nextVertices,
                    redoStack = emptyList(),
                    undoBatchSizes = List(nextVertices.size) { 1 },
                    redoBatchSizes = emptyList(),
                    gpsFilterState = nextFilter,
                    lastGpsDropPoint = currentPt,
                    lastGpsDropBearing = newBearing
                ),
                visualBurst = nextBurst(FeedbackTone.INFO)
            )
            return
        }

        if (t.mode == MapInteractionMode.EDIT_ROUTE) {
            val edit = t.routeEditSession ?: return
            if (edit.toolTab != EditRouteToolTab.EXTEND_LINE ||
                edit.inputMode != DrawingInputMode.GPS_DRIVE ||
                edit.gpsPaused
            ) return

            val isPrepend = edit.extendDirection == ExtendDirection.FROM_START
            val currentFilter = if (edit.gpsFilterState.prefixVertices.isEmpty() &&
                edit.gpsFilterState.rawBuffer.isEmpty() &&
                edit.vertices.isNotEmpty()
            ) {
                SmartGpsDriveFilter.BufferState(
                    prefixVertices = edit.vertices,
                    lastAcceptedPoint = edit.lastGpsDropPoint,
                    isPrepend = isPrepend
                )
            } else if (edit.gpsFilterState.isPrepend != isPrepend) {
                SmartGpsDriveFilter.BufferState(
                    prefixVertices = edit.vertices,
                    lastAcceptedPoint = edit.lastGpsDropPoint,
                    isPrepend = isPrepend
                )
            } else {
                edit.gpsFilterState
            }

            if (GeoMath.isTooCloseToExisting(currentPt, edit.vertices)) return
            val (nextFilter, accepted) = SmartGpsDriveFilter.step(currentFilter, currentPt)
            if (!accepted) return

            val snapshot = RouteEditSnapshot(edit.vertices, edit.selectedVertexIndex, edit.vertexOriginals)
            val nextVertices = nextFilter.allVertices
            val deltaCount = (nextVertices.size - edit.vertices.size).coerceAtLeast(0)
            val shiftedOriginals = if (isPrepend && deltaCount > 0) {
                edit.vertexOriginals.entries.associate { (k, v) -> (k + deltaCount) to v }
            } else edit.vertexOriginals
            val newBearing = edit.lastGpsDropPoint?.let { GeoMath.bearingDegrees(it, currentPt) }
                ?: gps.effectiveBearing.toDouble()
            soundEffects.play(SoundCue.DROP_DOT)
            transient.value = transient.value.copy(
                routeEditSession = edit.copy(
                    vertices = nextVertices,
                    selectedVertexIndex = if (isPrepend) 0 else nextVertices.lastIndex,
                    gpsFilterState = nextFilter,
                    lastGpsDropPoint = currentPt,
                    lastGpsDropBearing = newBearing,
                    undoHistory = (edit.undoHistory + snapshot).takeLast(50),
                    redoHistory = emptyList(),
                    vertexOriginals = shiftedOriginals
                ),
                visualBurst = nextBurst(FeedbackTone.INFO)
            )
        }
    }

    private fun appendDrawingVertex(pt: LatLngPoint) {
        val session = transient.value.drawingSession ?: return
        if (GeoMath.isTooCloseToExisting(pt, session.vertices)) {
            soundEffects.play(SoundCue.ERROR_ALERT)
            transient.value = transient.value.copy(
                statusFeedback = feedback("Dot too close (<2m) to existing dot — move crosshair", FeedbackTone.WARNING)
            )
            return
        }
        val nextVertices = session.vertices + pt
        soundEffects.play(SoundCue.DROP_DOT)
        transient.value = transient.value.copy(
            drawingSession = session.copy(
                vertices = nextVertices,
                redoStack = emptyList(),
                undoBatchSizes = session.undoBatchSizes + 1,
                redoBatchSizes = emptyList(),
                gpsFilterState = SmartGpsDriveFilter.BufferState(prefixVertices = nextVertices),
                lastGpsDropPoint = if (session.inputMode == DrawingInputMode.GPS_DRIVE) pt else session.lastGpsDropPoint
            ),
            visualBurst = nextBurst(FeedbackTone.INFO)
        )
    }

    fun undoDrawingDot() {
        val session = transient.value.drawingSession ?: return
        if (session.vertices.isEmpty()) return
        soundEffects.play(SoundCue.UNDO_STEP)
        val batchSize = (session.undoBatchSizes.lastOrNull() ?: 1).coerceIn(1, session.vertices.size)
        val removedBatch = session.vertices.takeLast(batchSize)
        val remaining = session.vertices.dropLast(batchSize)
        transient.value = transient.value.copy(
            drawingSession = session.copy(
                vertices = remaining,
                redoStack = session.redoStack + removedBatch,
                undoBatchSizes = session.undoBatchSizes.dropLast(1),
                redoBatchSizes = session.redoBatchSizes + batchSize,
                gpsFilterState = SmartGpsDriveFilter.BufferState(prefixVertices = remaining),
                lastGpsDropPoint = remaining.lastOrNull()
            )
        )
    }

    fun redoDrawingDot() {
        val session = transient.value.drawingSession ?: return
        if (session.redoStack.isEmpty()) return
        soundEffects.play(SoundCue.DROP_DOT)
        val batchSize = (session.redoBatchSizes.lastOrNull() ?: 1).coerceIn(1, session.redoStack.size)
        val restoredBatch = session.redoStack.takeLast(batchSize)
        val nextVertices = session.vertices + restoredBatch
        transient.value = transient.value.copy(
            drawingSession = session.copy(
                vertices = nextVertices,
                redoStack = session.redoStack.dropLast(batchSize),
                undoBatchSizes = session.undoBatchSizes + batchSize,
                redoBatchSizes = session.redoBatchSizes.dropLast(1),
                gpsFilterState = SmartGpsDriveFilter.BufferState(prefixVertices = nextVertices),
                lastGpsDropPoint = nextVertices.lastOrNull()
            ),
            visualBurst = nextBurst(FeedbackTone.INFO)
        )
    }

    fun saveDrawingRoute() {
        val session = transient.value.drawingSession ?: return
        if (session.vertices.size < 2) {
            soundEffects.play(SoundCue.ERROR_ALERT)
            transient.value = transient.value.copy(
                statusFeedback = feedback("Place at least 2 dots to save route", FeedbackTone.WARNING)
            )
            return
        }
        val tech = uiState.value.settings.technicianName
        val now = System.currentTimeMillis()
        val route = FiberRouteEntity(
            uuid = session.routeUuid,
            name = session.name,
            coreCount = session.coreCount,
            colorHex = session.colorHex,
            slackPercent = session.slackPercent,
            totalPhysicalMeters = session.physicalMeters,
            isVisible = true,
            updatedAt = now,
            updatedBy = tech,
            isDeleted = false
        )
        val vertices = session.vertices.mapIndexed { idx, pt ->
            FiberVertexEntity(
                uuid = UUID.randomUUID().toString(),
                routeUuid = route.uuid,
                orderIndex = idx,
                latitude = pt.latitude,
                longitude = pt.longitude
            )
        }
        viewModelScope.launch {
            repository.saveRoute(route, vertices)
            autoExpandServiceAreaIfNeeded(session.vertices)
            soundEffects.play(SoundCue.SUCCESS_SAVE)
            transient.value = transient.value.copy(
                mode = MapInteractionMode.IDLE,
                drawingSession = null,
                selectedRouteUuid = route.uuid,
                statusFeedback = feedback(
                    "Saved ${route.name} (${GeoMath.formatCompactMeters(route.totalPhysicalMeters)})",
                    FeedbackTone.SUCCESS
                ),
                visualBurst = nextBurst(FeedbackTone.SUCCESS)
            )
        }
    }

    fun cancelDrawingRoute() {
        soundEffects.play(SoundCue.UNDO_STEP)
        transient.value = transient.value.copy(
            mode = MapInteractionMode.IDLE,
            drawingSession = null
        )
    }

    // --- Separate Auto-Road Distance Pin & Resource Calculator ---

    fun startRoadMeasureMode() {
        soundEffects.play(SoundCue.TAP_TICK)
        transient.value = transient.value.copy(
            mode = MapInteractionMode.ROAD_MEASURE,
            selectedRouteUuid = null,
            selectedPin = null,
            selectedRepair = null,
            anchorBubble = null,
            drawingSession = null,
            pendingMeasureVerticesForNewRoute = null,
            roadMeasureSession = RoadMeasureSession(slackPercent = 3.0),
            statusFeedback = feedback("Road Measure: aim Pin A & press Drop Pin @ Crosshair", FeedbackTone.INFO)
        )
    }

    fun exitRoadMeasureMode() {
        soundEffects.play(SoundCue.UNDO_STEP)
        transient.value = transient.value.copy(
            mode = MapInteractionMode.IDLE,
            roadMeasureSession = null
        )
    }

    fun dropRoadMeasurePinAtCrosshair(roadPolylines: List<List<LatLngPoint>> = emptyList()) {
        if (transient.value.mode != MapInteractionMode.ROAD_MEASURE) return
        handleRoadMeasureTarget(latestCameraCenter, roadPolylines)
    }

    fun handleRoadMeasureTarget(
        target: LatLngPoint,
        roadPolylines: List<List<LatLngPoint>>
    ) {
        val session = transient.value.roadMeasureSession ?: return
        if (session.vertices.isEmpty()) {
            val snap = RoadNetworkRouter.snapSinglePoint(target, roadPolylines)
            val chosen = if (snap.isSnapped) snap.point else target
            soundEffects.play(SoundCue.DROP_DOT)
            if (!snap.isSnapped) {
                _toastEvents.tryEmit("No road within 40m — placed Pin A off-road")
            }
            transient.value = transient.value.copy(
                roadMeasureSession = session.copy(
                    vertices = listOf(chosen),
                    pinnedAnchors = listOf(chosen),
                    redoStack = emptyList(),
                    redoAnchors = emptyList(),
                    undoBatchSizes = listOf(1),
                    redoBatchSizes = emptyList()
                ),
                statusFeedback = feedback(
                    if (snap.isSnapped) "Pin A locked — aim Pin B ahead @ Crosshair"
                    else "Pin A placed off-road — aim Pin B @ Crosshair",
                    FeedbackTone.INFO
                ),
                visualBurst = nextBurst(FeedbackTone.INFO)
            )
            return
        }

        val pointA = session.vertices.last()
        val expectedUuid = session.sessionUuid
        val expectedCount = session.vertices.size

        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                RoadNetworkRouter.findShortestPath(
                    pointA = pointA,
                    pointB = target,
                    roadPolylines = roadPolylines
                )
            }
            val latest = transient.value.roadMeasureSession ?: return@launch
            if (transient.value.mode != MapInteractionMode.ROAD_MEASURE ||
                latest.sessionUuid != expectedUuid ||
                latest.vertices.size != expectedCount
            ) {
                return@launch
            }

            when (result) {
                is RoadRouteResult.RoadPath -> {
                    val rawBatch = result.points
                        .dropWhile { GeoMath.haversineMeters(it, pointA) < GeoMath.MIN_DOT_SPACING_METERS }
                        .ifEmpty { listOf(result.snappedEnd) }
                    val toAppend = GeoMath.filterNonOverlappingBatch(rawBatch, latest.vertices)
                    if (toAppend.isEmpty()) {
                        soundEffects.play(SoundCue.ERROR_ALERT)
                        transient.value = transient.value.copy(
                            statusFeedback = feedback("Pin B overlaps an existing dot (<2m) — aim farther", FeedbackTone.WARNING)
                        )
                        return@launch
                    }
                    val updated = latest.copy(
                        vertices = latest.vertices + toAppend,
                        pinnedAnchors = latest.pinnedAnchors + toAppend.last(),
                        redoStack = emptyList(),
                        redoAnchors = emptyList(),
                        undoBatchSizes = latest.undoBatchSizes + toAppend.size,
                        redoBatchSizes = emptyList()
                    )
                    soundEffects.play(SoundCue.DROP_DOT)
                    transient.value = transient.value.copy(
                        roadMeasureSession = updated,
                        statusFeedback = feedback(
                            "Need ${GeoMath.formatCompactMeters(updated.totalFiberNeededMeters)} fiber (+${updated.slackPercent.toInt()}% sag)",
                            FeedbackTone.SUCCESS
                        ),
                        visualBurst = nextBurst(FeedbackTone.SUCCESS)
                    )
                }
                is RoadRouteResult.FallbackStraight -> {
                    if (GeoMath.isTooCloseToExisting(target, latest.vertices)) {
                        soundEffects.play(SoundCue.ERROR_ALERT)
                        transient.value = transient.value.copy(
                            statusFeedback = feedback("Pin too close (<2m) to existing dot", FeedbackTone.WARNING)
                        )
                        return@launch
                    }
                    val updated = latest.copy(
                        vertices = latest.vertices + target,
                        pinnedAnchors = latest.pinnedAnchors + target,
                        redoStack = emptyList(),
                        redoAnchors = emptyList(),
                        undoBatchSizes = latest.undoBatchSizes + 1,
                        redoBatchSizes = emptyList()
                    )
                    soundEffects.play(SoundCue.DROP_DOT)
                    _toastEvents.tryEmit(result.reason)
                    transient.value = transient.value.copy(
                        roadMeasureSession = updated,
                        statusFeedback = feedback(result.reason, FeedbackTone.WARNING),
                        visualBurst = nextBurst(FeedbackTone.WARNING)
                    )
                }
            }
        }
    }

    fun undoRoadMeasurePin() {
        val session = transient.value.roadMeasureSession ?: return
        if (session.vertices.isEmpty()) return
        soundEffects.play(SoundCue.UNDO_STEP)
        val batchSize = (session.undoBatchSizes.lastOrNull() ?: 1).coerceIn(1, session.vertices.size)
        val removedVerts = session.vertices.takeLast(batchSize)
        val removedAnchor = session.pinnedAnchors.lastOrNull()
        transient.value = transient.value.copy(
            roadMeasureSession = session.copy(
                vertices = session.vertices.dropLast(batchSize),
                pinnedAnchors = if (session.pinnedAnchors.isNotEmpty()) session.pinnedAnchors.dropLast(1) else emptyList(),
                redoStack = session.redoStack + removedVerts,
                redoAnchors = if (removedAnchor != null) session.redoAnchors + removedAnchor else session.redoAnchors,
                undoBatchSizes = session.undoBatchSizes.dropLast(1),
                redoBatchSizes = session.redoBatchSizes + batchSize
            )
        )
    }

    fun redoRoadMeasurePin() {
        val session = transient.value.roadMeasureSession ?: return
        if (session.redoStack.isEmpty()) return
        soundEffects.play(SoundCue.DROP_DOT)
        val batchSize = (session.redoBatchSizes.lastOrNull() ?: 1).coerceIn(1, session.redoStack.size)
        val restoredVerts = session.redoStack.takeLast(batchSize)
        val restoredAnchor = session.redoAnchors.lastOrNull() ?: restoredVerts.last()
        transient.value = transient.value.copy(
            roadMeasureSession = session.copy(
                vertices = session.vertices + restoredVerts,
                pinnedAnchors = session.pinnedAnchors + restoredAnchor,
                redoStack = session.redoStack.dropLast(batchSize),
                redoAnchors = if (session.redoAnchors.isNotEmpty()) session.redoAnchors.dropLast(1) else emptyList(),
                undoBatchSizes = session.undoBatchSizes + batchSize,
                redoBatchSizes = session.redoBatchSizes.dropLast(1)
            ),
            visualBurst = nextBurst(FeedbackTone.INFO)
        )
    }

    fun clearRoadMeasurePins() {
        val session = transient.value.roadMeasureSession ?: return
        soundEffects.play(SoundCue.UNDO_STEP)
        transient.value = transient.value.copy(
            roadMeasureSession = session.copy(
                vertices = emptyList(),
                pinnedAnchors = emptyList(),
                redoStack = emptyList(),
                redoAnchors = emptyList(),
                undoBatchSizes = emptyList(),
                redoBatchSizes = emptyList()
            ),
            statusFeedback = feedback("Cleared road measurement", FeedbackTone.INFO)
        )
    }

    fun cycleRoadMeasureSlack() {
        val session = transient.value.roadMeasureSession ?: return
        soundEffects.play(SoundCue.TAP_TICK)
        val nextSlack = when {
            session.slackPercent < 2.0 -> 3.0
            session.slackPercent < 4.5 -> 5.0
            else -> 0.0
        }
        transient.value = transient.value.copy(
            roadMeasureSession = session.copy(slackPercent = nextSlack)
        )
    }

    fun cycleRoadMeasureLoopReserve() {
        val session = transient.value.roadMeasureSession ?: return
        soundEffects.play(SoundCue.TAP_TICK)
        val nextReserve = when {
            session.loopReserveMeters < 10.0 -> 20.0
            session.loopReserveMeters < 35.0 -> 50.0
            session.loopReserveMeters < 75.0 -> 100.0
            else -> 0.0
        }
        transient.value = transient.value.copy(
            roadMeasureSession = session.copy(loopReserveMeters = nextReserve)
        )
    }

    fun convertMeasuredRoadToNewRoute() {
        val session = transient.value.roadMeasureSession ?: return
        if (session.vertices.size < 2) {
            soundEffects.play(SoundCue.ERROR_ALERT)
            transient.value = transient.value.copy(
                statusFeedback = feedback("Measure at least 2 road pins first", FeedbackTone.WARNING)
            )
            return
        }
        soundEffects.play(SoundCue.TAP_TICK)
        transient.value = transient.value.copy(
            showRouteSetupDialog = true,
            editingRouteForDialog = null,
            pendingMeasureVerticesForNewRoute = session.vertices
        )
    }

    // --- Map Tap Handling ---

    fun onMapTap(
        tap: LatLngPoint,
        screenPoint: PointF,
        roadPolylinesProvider: ((LatLngPoint, LatLngPoint) -> List<List<LatLngPoint>>)? = null
    ) {
        val state = uiState.value
        when (state.mode) {
            MapInteractionMode.IDLE -> handleIdleMapTap(tap, screenPoint, state)
            MapInteractionMode.EDIT_ROUTE -> handleEditRouteMapTap(tap, roadPolylinesProvider)
            // In other active modes, keep explicit crosshair & GPS HUD buttons as the source of truth
            MapInteractionMode.DRAWING,
            MapInteractionMode.ROAD_MEASURE,
            MapInteractionMode.EDIT_PIN,
            MapInteractionMode.REPAIR_PICK,
            MapInteractionMode.OTDR_LOCATE -> Unit
        }
    }

    private fun handleIdleMapTap(tap: LatLngPoint, screenPoint: PointF, state: MainUiState) {
        // Dynamic tap tolerance scaled slightly by zoom
        val tapToleranceMeters = (45.0 * (15.0 / latestCameraZoom.coerceIn(10.0, 19.0))).coerceIn(18.0, 90.0)

        // If already isolated on a single route, check tapping X / background or pins/repairs on that route
        if (state.selectedRouteUuid != null) {
            val repairHit = state.repairs
                .filter { it.isVisible && it.routeUuid == state.selectedRouteUuid }
                .minByOrNull { GeoMath.haversineMeters(tap, LatLngPoint(it.startLat, it.startLng)) }
            if (repairHit != null &&
                GeoMath.haversineMeters(tap, LatLngPoint(repairHit.startLat, repairHit.startLng)) <= tapToleranceMeters
            ) {
                transient.value = transient.value.copy(selectedRepair = repairHit, selectedPin = null)
                return
            }

            val pinHit = state.pins
                .filter { it.isVisible && it.routeUuid == state.selectedRouteUuid }
                .minByOrNull { GeoMath.haversineMeters(tap, LatLngPoint(it.latitude, it.longitude)) }
            if (pinHit != null &&
                GeoMath.haversineMeters(tap, LatLngPoint(pinHit.latitude, pinHit.longitude)) <= tapToleranceMeters
            ) {
                transient.value = transient.value.copy(selectedPin = pinHit, selectedRepair = null)
                return
            }

            // Dismiss anchor bubble if tapping elsewhere
            transient.value = transient.value.copy(anchorBubble = null)
            return
        }

        // Check visible asset pins first
        val nearestPin = state.pins
            .filter { it.isVisible }
            .minByOrNull { GeoMath.haversineMeters(tap, LatLngPoint(it.latitude, it.longitude)) }
        if (nearestPin != null &&
            GeoMath.haversineMeters(tap, LatLngPoint(nearestPin.latitude, nearestPin.longitude)) <= tapToleranceMeters * 0.7
        ) {
            transient.value = transient.value.copy(
                selectedPin = nearestPin,
                selectedRepair = null,
                anchorBubble = null
            )
            return
        }

        // Check visible repair markers
        val nearestRepair = state.repairs
            .filter { it.isVisible }
            .minByOrNull { GeoMath.haversineMeters(tap, LatLngPoint(it.startLat, it.startLng)) }
        if (nearestRepair != null &&
            GeoMath.haversineMeters(tap, LatLngPoint(nearestRepair.startLat, nearestRepair.startLng)) <= tapToleranceMeters * 0.7
        ) {
            transient.value = transient.value.copy(
                selectedRepair = nearestRepair,
                selectedPin = null,
                anchorBubble = null
            )
            return
        }

        // Query visible routes / shared corridors near tap
        val visibleRoutes = state.routes.filter { it.route.isVisible }
        val candidates = CorridorEngine.queryRoutesAtPoint(tap, visibleRoutes, maxRadiusMeters = tapToleranceMeters)
        when {
            candidates.size >= 2 -> {
                transient.value = transient.value.copy(
                    anchorBubble = AnchorBubbleState(tap, screenPoint, candidates),
                    selectedPin = null,
                    selectedRepair = null
                )
            }
            candidates.size == 1 -> {
                val chosen = candidates.first()
                transient.value = transient.value.copy(
                    selectedRouteUuid = chosen.routeWithDetails.route.uuid,
                    selectedPin = null,
                    selectedRepair = null,
                    anchorBubble = null
                )
            }
            else -> {
                transient.value = transient.value.copy(
                    anchorBubble = null,
                    selectedPin = null,
                    selectedRepair = null
                )
            }
        }
    }

    // --- Selection & Visibility ---

    fun selectRouteFromCorridorBubble(routeUuid: String) {
        transient.value = transient.value.copy(
            selectedRouteUuid = routeUuid,
            selectedPin = null,
            selectedRepair = null,
            anchorBubble = null
        )
    }

    fun dismissSelection() {
        transient.value = transient.value.copy(
            selectedRouteUuid = null,
            selectedPin = null,
            selectedRepair = null,
            anchorBubble = null
        )
    }

    fun toggleRouteVisibility(routeUuid: String, currentVisible: Boolean) {
        viewModelScope.launch {
            repository.setRouteVisibility(routeUuid, !currentVisible)
            if (currentVisible && transient.value.selectedRouteUuid == routeUuid) {
                transient.value = transient.value.copy(selectedRouteUuid = null)
            }
        }
    }

    fun togglePinVisibility(pinUuid: String, currentVisible: Boolean) {
        viewModelScope.launch {
            repository.setPinVisibility(pinUuid, !currentVisible)
            if (currentVisible && transient.value.selectedPin?.uuid == pinUuid) {
                transient.value = transient.value.copy(selectedPin = null)
            }
        }
    }

    fun toggleRepairVisibility(repairUuid: String, currentVisible: Boolean) {
        viewModelScope.launch {
            repository.setRepairVisibility(repairUuid, !currentVisible)
            if (currentVisible && transient.value.selectedRepair?.uuid == repairUuid) {
                transient.value = transient.value.copy(selectedRepair = null)
            }
        }
    }

    fun setAllVisibility(visible: Boolean) {
        viewModelScope.launch {
            repository.setAllVisibility(visible)
            if (!visible) {
                transient.value = transient.value.copy(
                    selectedRouteUuid = null,
                    selectedPin = null,
                    selectedRepair = null,
                    anchorBubble = null
                )
            }
        }
    }

    // --- Isolated Edit Mode (Adjust Dots + Extend From Start/End) ---

    fun startEditRoute(details: FiberRouteWithDetails) {
        soundEffects.play(SoundCue.TAP_TICK)
        val initialVerts = details.vertices.map { LatLngPoint(it.latitude, it.longitude) }
        transient.value = transient.value.copy(
            mode = MapInteractionMode.EDIT_ROUTE,
            selectedRouteUuid = details.route.uuid,
            selectedPin = null,
            selectedRepair = null,
            anchorBubble = null,
            showPlantManagerSheet = false,
            routeEditSession = RouteEditSession(
                route = details.route,
                vertices = initialVerts,
                selectedVertexIndex = if (initialVerts.isNotEmpty()) 0 else null,
                toolTab = EditRouteToolTab.ADJUST_DOTS,
                extendDirection = ExtendDirection.FROM_END,
                inputMode = DrawingInputMode.MANUAL,
                gpsFilterState = SmartGpsDriveFilter.BufferState(prefixVertices = initialVerts),
                originalVertices = initialVerts,
                vertexOriginals = emptyMap()
            ),
            statusFeedback = feedback("Drag dot, aim + To GPS/Crosshair, or edit details", FeedbackTone.INFO)
        )
    }

    fun switchEditRouteToolTab(toolTab: EditRouteToolTab) {
        val edit = transient.value.routeEditSession ?: return
        if (edit.toolTab == toolTab) return
        soundEffects.play(SoundCue.TAP_TICK)
        val isPrepend = edit.extendDirection == ExtendDirection.FROM_START
        val nextSel = when (toolTab) {
            EditRouteToolTab.ADJUST_DOTS -> edit.selectedVertexIndex ?: if (edit.vertices.isNotEmpty()) 0 else null
            EditRouteToolTab.EXTEND_LINE -> if (edit.vertices.isEmpty()) null else if (isPrepend) 0 else edit.vertices.lastIndex
        }
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(
                toolTab = toolTab,
                selectedVertexIndex = nextSel,
                preDragSnapshot = null,
                isDraggingVertex = false,
                gpsFilterState = SmartGpsDriveFilter.BufferState(
                    prefixVertices = edit.vertices,
                    isPrepend = isPrepend
                ),
                lastGpsDropPoint = null
            ),
            statusFeedback = feedback(
                when (toolTab) {
                    EditRouteToolTab.ADJUST_DOTS -> "Adjust Dots: drag selected dot, tap + to split, or Snap Here"
                    EditRouteToolTab.EXTEND_LINE -> if (isPrepend) {
                        "Extend from Start (0m Origin): tap map, Crosshair, or GPS"
                    } else {
                        "Extend from End (Tail): tap map, Crosshair, or GPS"
                    }
                },
                FeedbackTone.INFO
            )
        )
    }

    fun setEditExtendDirection(direction: ExtendDirection) {
        val edit = transient.value.routeEditSession ?: return
        if (edit.extendDirection == direction) return
        soundEffects.play(SoundCue.TAP_TICK)
        val isPrepend = direction == ExtendDirection.FROM_START
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(
                extendDirection = direction,
                selectedVertexIndex = if (edit.vertices.isEmpty()) null else if (isPrepend) 0 else edit.vertices.lastIndex,
                gpsFilterState = SmartGpsDriveFilter.BufferState(
                    prefixVertices = edit.vertices,
                    isPrepend = isPrepend
                ),
                lastGpsDropPoint = null
            ),
            statusFeedback = feedback(
                if (isPrepend) {
                    "Extending from Dot #0 (0m Origin) — new dots become 0m"
                } else {
                    "Extending from End (Tail) — new dots append to end"
                },
                FeedbackTone.INFO
            )
        )
    }

    fun switchEditRouteInputMode(inputMode: DrawingInputMode) {
        val edit = transient.value.routeEditSession ?: return
        soundEffects.play(SoundCue.TAP_TICK)
        val isPrepend = edit.extendDirection == ExtendDirection.FROM_START
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(
                inputMode = inputMode,
                gpsFilterState = SmartGpsDriveFilter.BufferState(
                    prefixVertices = edit.vertices,
                    rawBuffer = emptyList(),
                    lastAcceptedPoint = null,
                    isPrepend = isPrepend
                )
            ),
            statusFeedback = feedback(
                when (inputMode) {
                    DrawingInputMode.MANUAL -> "Extend Mode: Manual (tap map or Drop @ Crosshair)"
                    DrawingInputMode.AUTO_ROAD -> "Extend Mode: Auto-Road (tap road or Trace @ Crosshair)"
                    DrawingInputMode.GPS_DRIVE -> "Extend Mode: GPS Drive Auto-Record (5m move • 2.5m RDP)"
                },
                FeedbackTone.INFO
            )
        )
    }

    fun toggleEditGpsDrivePause() {
        val edit = transient.value.routeEditSession ?: return
        soundEffects.play(SoundCue.TAP_TICK)
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(gpsPaused = !edit.gpsPaused)
        )
    }

    private fun handleEditRouteMapTap(
        tap: LatLngPoint,
        roadPolylinesProvider: ((LatLngPoint, LatLngPoint) -> List<List<LatLngPoint>>)?
    ) {
        val edit = transient.value.routeEditSession ?: return
        if (edit.toolTab == EditRouteToolTab.EXTEND_LINE) {
            if (edit.inputMode == DrawingInputMode.AUTO_ROAD) {
                val anchor = if (edit.extendDirection == ExtendDirection.FROM_START) {
                    edit.vertices.firstOrNull()
                } else {
                    edit.vertices.lastOrNull()
                }
                val roads = if (anchor != null) {
                    roadPolylinesProvider?.invoke(anchor, tap).orEmpty()
                } else {
                    roadPolylinesProvider?.invoke(tap, tap).orEmpty()
                }
                handleEditAutoRoadTarget(tap, roads)
            } else {
                addEditVertexInExtendDirection(tap)
            }
            return
        }

        // Fallback spatial selection in ADJUST_DOTS when pixel hit callback was not invoked directly
        val tapToleranceMeters = (32.0 * (15.0 / latestCameraZoom.coerceIn(10.0, 19.0))).coerceIn(10.0, 75.0)
        var bestVertexIdx = -1
        var bestVertexDist = Double.MAX_VALUE
        edit.vertices.forEachIndexed { idx, pt ->
            val d = GeoMath.haversineMeters(tap, pt)
            if (d < bestVertexDist) {
                bestVertexDist = d
                bestVertexIdx = idx
            }
        }
        if (bestVertexIdx >= 0 && bestVertexDist <= tapToleranceMeters) {
            selectEditVertexAt(bestVertexIdx)
            return
        }

        var bestMidAfter = -1
        var bestMidDist = Double.MAX_VALUE
        for (i in 0 until edit.vertices.lastIndex) {
            val mid = GeoMath.midpointLatLng(edit.vertices[i], edit.vertices[i + 1])
            val d = GeoMath.haversineMeters(tap, mid)
            if (d < bestMidDist) {
                bestMidDist = d
                bestMidAfter = i
            }
        }
        if (bestMidAfter >= 0 && bestMidDist <= tapToleranceMeters * 0.85) {
            insertEditMidpoint(bestMidAfter)
        }
    }

    fun selectEditVertexAt(index: Int) {
        val edit = transient.value.routeEditSession ?: return
        if (index !in edit.vertices.indices) return
        soundEffects.play(SoundCue.TAP_TICK)
        val chainages = edit.vertexChainages
        val mark = if (index == 0) "0m Origin" else GeoMath.formatCompactMeters(chainages.getOrElse(index) { 0.0 })
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(
                selectedVertexIndex = index,
                preDragSnapshot = null,
                isDraggingVertex = false
            ),
            statusFeedback = feedback("Selected Dot #$index • $mark", FeedbackTone.INFO)
        )
    }

    fun insertEditMidpoint(afterIndex: Int) {
        val edit = transient.value.routeEditSession ?: return
        if (afterIndex !in 0 until edit.vertices.lastIndex) return
        val a = edit.vertices[afterIndex]
        val b = edit.vertices[afterIndex + 1]
        if (GeoMath.haversineMeters(a, b) < 1.5) {
            soundEffects.play(SoundCue.ERROR_ALERT)
            transient.value = transient.value.copy(
                statusFeedback = feedback("Segment too short (<1.5m) to insert a dot", FeedbackTone.WARNING)
            )
            return
        }
        val mid = GeoMath.midpointLatLng(a, b)
        val snapshot = RouteEditSnapshot(edit.vertices, edit.selectedVertexIndex, edit.vertexOriginals)
        val updated = edit.vertices.toMutableList().apply { add(afterIndex + 1, mid) }
        val newIdx = afterIndex + 1
        val shiftedOriginals = edit.vertexOriginals.entries.associate { (k, v) ->
            (if (k > afterIndex) k + 1 else k) to v
        }
        val isPrepend = edit.extendDirection == ExtendDirection.FROM_START
        soundEffects.play(SoundCue.DROP_DOT)
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(
                vertices = updated,
                selectedVertexIndex = newIdx,
                gpsFilterState = SmartGpsDriveFilter.BufferState(prefixVertices = updated, isPrepend = isPrepend),
                undoHistory = (edit.undoHistory + snapshot).takeLast(50),
                redoHistory = emptyList(),
                vertexOriginals = shiftedOriginals
            ),
            statusFeedback = feedback("Inserted Dot #$newIdx between #$afterIndex and #${afterIndex + 1}", FeedbackTone.SUCCESS),
            visualBurst = nextBurst(FeedbackTone.INFO)
        )
    }

    fun startDraggingEditVertex(index: Int) {
        val edit = transient.value.routeEditSession ?: return
        if (edit.toolTab != EditRouteToolTab.ADJUST_DOTS || index !in edit.vertices.indices) return
        val snapshot = RouteEditSnapshot(edit.vertices, edit.selectedVertexIndex, edit.vertexOriginals)
        val nextOriginals = edit.vertexOriginals.toMutableMap()
        if (!nextOriginals.containsKey(index)) {
            nextOriginals[index] = edit.vertices[index]
        }
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(
                selectedVertexIndex = index,
                preDragSnapshot = snapshot,
                isDraggingVertex = true,
                vertexOriginals = nextOriginals
            )
        )
    }

    fun previewDragEditVertex(point: LatLngPoint) {
        val edit = transient.value.routeEditSession ?: return
        if (!edit.isDraggingVertex) return
        val idx = edit.selectedVertexIndex ?: return
        if (idx !in edit.vertices.indices) return
        val updated = edit.vertices.toMutableList()
        updated[idx] = point
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(vertices = updated)
        )
    }

    fun finishDragEditVertex(cancelled: Boolean = false) {
        val edit = transient.value.routeEditSession ?: return
        val snap = edit.preDragSnapshot
        val idx = edit.selectedVertexIndex
        if (!edit.isDraggingVertex || snap == null || idx == null || idx !in edit.vertices.indices) {
            if (edit.isDraggingVertex || edit.preDragSnapshot != null) {
                transient.value = transient.value.copy(
                    routeEditSession = edit.copy(preDragSnapshot = null, isDraggingVertex = false)
                )
            }
            return
        }
        val isPrepend = edit.extendDirection == ExtendDirection.FROM_START
        if (cancelled) {
            transient.value = transient.value.copy(
                routeEditSession = edit.copy(
                    vertices = snap.vertices,
                    selectedVertexIndex = snap.selectedVertexIndex,
                    preDragSnapshot = null,
                    isDraggingVertex = false,
                    gpsFilterState = SmartGpsDriveFilter.BufferState(prefixVertices = snap.vertices, isPrepend = isPrepend),
                    vertexOriginals = snap.vertexOriginals
                )
            )
            return
        }

        val movedPt = edit.vertices[idx]
        if (GeoMath.isTooCloseToExisting(movedPt, edit.vertices, ignoreIndex = idx)) {
            soundEffects.play(SoundCue.ERROR_ALERT)
            transient.value = transient.value.copy(
                routeEditSession = edit.copy(
                    vertices = snap.vertices,
                    selectedVertexIndex = idx,
                    preDragSnapshot = null,
                    isDraggingVertex = false,
                    gpsFilterState = SmartGpsDriveFilter.BufferState(prefixVertices = snap.vertices, isPrepend = isPrepend),
                    vertexOriginals = snap.vertexOriginals
                ),
                statusFeedback = feedback("Dot too close (<2m) to another dot — reverted", FeedbackTone.WARNING)
            )
            return
        }

        val movedDistance = GeoMath.haversineMeters(snap.vertices[idx], movedPt)
        if (movedDistance < 0.05) {
            transient.value = transient.value.copy(
                routeEditSession = edit.copy(
                    vertices = snap.vertices,
                    preDragSnapshot = null,
                    isDraggingVertex = false,
                    vertexOriginals = snap.vertexOriginals
                )
            )
            return
        }

        soundEffects.play(SoundCue.DROP_DOT)
        val chainageText = if (idx == 0) {
            "0m Origin"
        } else {
            GeoMath.formatCompactMeters(edit.vertexChainages.getOrElse(idx) { 0.0 })
        }
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(
                preDragSnapshot = null,
                isDraggingVertex = false,
                gpsFilterState = SmartGpsDriveFilter.BufferState(prefixVertices = edit.vertices, isPrepend = isPrepend),
                undoHistory = (edit.undoHistory + snap).takeLast(50),
                redoHistory = emptyList()
            ),
            statusFeedback = feedback("Moved Dot #$idx • $chainageText", FeedbackTone.SUCCESS),
            visualBurst = nextBurst(FeedbackTone.INFO)
        )
    }

    fun dropEditDotAtCrosshair(roadPolylines: List<List<LatLngPoint>> = emptyList()) {
        val edit = transient.value.routeEditSession ?: return
        if (edit.inputMode == DrawingInputMode.AUTO_ROAD) {
            handleEditAutoRoadTarget(latestCameraCenter, roadPolylines)
        } else {
            addEditVertexInExtendDirection(latestCameraCenter)
        }
    }

    fun dropEditDotAtGps() {
        resolveGpsAndSnap { pt, _ ->
            addEditVertexInExtendDirection(pt)
        }
    }

    private fun addEditVertexInExtendDirection(pt: LatLngPoint) {
        val edit = transient.value.routeEditSession ?: return
        if (GeoMath.isTooCloseToExisting(pt, edit.vertices)) {
            soundEffects.play(SoundCue.ERROR_ALERT)
            transient.value = transient.value.copy(
                statusFeedback = feedback("Dot too close (<2m) to existing dot — move target", FeedbackTone.WARNING)
            )
            return
        }
        val isPrepend = edit.extendDirection == ExtendDirection.FROM_START
        val snapshot = RouteEditSnapshot(edit.vertices, edit.selectedVertexIndex, edit.vertexOriginals)
        val nextVertices = if (isPrepend) listOf(pt) + edit.vertices else edit.vertices + pt
        val shiftedOriginals = if (isPrepend) {
            edit.vertexOriginals.entries.associate { (k, v) -> (k + 1) to v }
        } else edit.vertexOriginals
        val nextSel = if (isPrepend) 0 else nextVertices.lastIndex
        soundEffects.play(SoundCue.DROP_DOT)
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(
                vertices = nextVertices,
                selectedVertexIndex = nextSel,
                gpsFilterState = SmartGpsDriveFilter.BufferState(
                    prefixVertices = nextVertices,
                    isPrepend = isPrepend
                ),
                lastGpsDropPoint = if (edit.inputMode == DrawingInputMode.GPS_DRIVE) pt else edit.lastGpsDropPoint,
                undoHistory = (edit.undoHistory + snapshot).takeLast(50),
                redoHistory = emptyList(),
                vertexOriginals = shiftedOriginals
            ),
            statusFeedback = if (isPrepend) {
                feedback("Prepended new Dot #0 (0m Origin) • ${GeoMath.formatCompactMeters(GeoMath.polylineLengthMeters(nextVertices))}", FeedbackTone.SUCCESS)
            } else {
                feedback("Appended Dot #$nextSel • ${GeoMath.formatCompactMeters(GeoMath.polylineLengthMeters(nextVertices))}", FeedbackTone.SUCCESS)
            },
            visualBurst = nextBurst(FeedbackTone.INFO)
        )
    }

    private fun handleEditAutoRoadTarget(
        target: LatLngPoint,
        roadPolylines: List<List<LatLngPoint>>
    ) {
        val edit = transient.value.routeEditSession ?: return
        val direction = edit.extendDirection
        val isPrepend = direction == ExtendDirection.FROM_START

        if (edit.vertices.isEmpty()) {
            val snap = RoadNetworkRouter.snapSinglePoint(target, roadPolylines)
            val chosen = if (snap.isSnapped) snap.point else target
            val snapshot = RouteEditSnapshot(edit.vertices, edit.selectedVertexIndex)
            soundEffects.play(SoundCue.DROP_DOT)
            transient.value = transient.value.copy(
                routeEditSession = edit.copy(
                    vertices = listOf(chosen),
                    selectedVertexIndex = 0,
                    gpsFilterState = SmartGpsDriveFilter.BufferState(
                        prefixVertices = listOf(chosen),
                        isPrepend = isPrepend
                    ),
                    undoHistory = (edit.undoHistory + snapshot).takeLast(50),
                    redoHistory = emptyList()
                ),
                visualBurst = nextBurst(FeedbackTone.INFO)
            )
            return
        }

        val anchor = if (isPrepend) edit.vertices.first() else edit.vertices.last()
        val expectedUuid = edit.route.uuid
        val expectedCount = edit.vertices.size

        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                if (isPrepend) {
                    RoadNetworkRouter.findShortestPath(
                        pointA = target,
                        pointB = anchor,
                        roadPolylines = roadPolylines
                    )
                } else {
                    RoadNetworkRouter.findShortestPath(
                        pointA = anchor,
                        pointB = target,
                        roadPolylines = roadPolylines
                    )
                }
            }
            val latest = transient.value.routeEditSession ?: return@launch
            if (transient.value.mode != MapInteractionMode.EDIT_ROUTE ||
                latest.route.uuid != expectedUuid ||
                latest.vertices.size != expectedCount ||
                latest.extendDirection != direction
            ) {
                return@launch
            }

            when (result) {
                is RoadRouteResult.RoadPath -> {
                    val toInsert = if (isPrepend) {
                        val rawBatch = result.points
                            .dropLastWhile { GeoMath.haversineMeters(it, anchor) < GeoMath.MIN_DOT_SPACING_METERS }
                            .ifEmpty { listOf(result.snappedStart) }
                        GeoMath.filterNonOverlappingBatch(rawBatch, latest.vertices)
                    } else {
                        val rawBatch = result.points
                            .dropWhile { GeoMath.haversineMeters(it, anchor) < GeoMath.MIN_DOT_SPACING_METERS }
                            .ifEmpty { listOf(result.snappedEnd) }
                        GeoMath.filterNonOverlappingBatch(rawBatch, latest.vertices)
                    }
                    if (toInsert.isEmpty()) {
                        soundEffects.play(SoundCue.ERROR_ALERT)
                        transient.value = transient.value.copy(
                            statusFeedback = feedback("Target overlaps an existing dot (<2m)", FeedbackTone.WARNING)
                        )
                        return@launch
                    }
                    val snapshot = RouteEditSnapshot(latest.vertices, latest.selectedVertexIndex, latest.vertexOriginals)
                    val nextVertices = if (isPrepend) toInsert + latest.vertices else latest.vertices + toInsert
                    val shiftedOriginals = if (isPrepend) {
                        latest.vertexOriginals.entries.associate { (k, v) -> (k + toInsert.size) to v }
                    } else latest.vertexOriginals
                    val nextSel = if (isPrepend) 0 else nextVertices.lastIndex
                    soundEffects.play(SoundCue.DROP_DOT)
                    transient.value = transient.value.copy(
                        routeEditSession = latest.copy(
                            vertices = nextVertices,
                            selectedVertexIndex = nextSel,
                            gpsFilterState = SmartGpsDriveFilter.BufferState(
                                prefixVertices = nextVertices,
                                isPrepend = isPrepend
                            ),
                            undoHistory = (latest.undoHistory + snapshot).takeLast(50),
                            redoHistory = emptyList(),
                            vertexOriginals = shiftedOriginals
                        ),
                        statusFeedback = feedback(
                            if (isPrepend) {
                                "Prepended +${toInsert.size} road dots to 0m Origin (${GeoMath.formatCompactMeters(result.pathMeters)})"
                            } else {
                                "Road traced +${toInsert.size} dots (${GeoMath.formatCompactMeters(result.pathMeters)})"
                            },
                            FeedbackTone.SUCCESS
                        ),
                        visualBurst = nextBurst(FeedbackTone.SUCCESS)
                    )
                }
                is RoadRouteResult.FallbackStraight -> {
                    if (GeoMath.isTooCloseToExisting(target, latest.vertices)) {
                        soundEffects.play(SoundCue.ERROR_ALERT)
                        transient.value = transient.value.copy(
                            statusFeedback = feedback("Dot too close (<2m) to existing dot", FeedbackTone.WARNING)
                        )
                        return@launch
                    }
                    val snapshot = RouteEditSnapshot(latest.vertices, latest.selectedVertexIndex, latest.vertexOriginals)
                    val nextVertices = if (isPrepend) listOf(target) + latest.vertices else latest.vertices + target
                    val shiftedOriginals = if (isPrepend) {
                        latest.vertexOriginals.entries.associate { (k, v) -> (k + 1) to v }
                    } else latest.vertexOriginals
                    val nextSel = if (isPrepend) 0 else nextVertices.lastIndex
                    soundEffects.play(SoundCue.DROP_DOT)
                    _toastEvents.tryEmit(result.reason)
                    transient.value = transient.value.copy(
                        routeEditSession = latest.copy(
                            vertices = nextVertices,
                            selectedVertexIndex = nextSel,
                            gpsFilterState = SmartGpsDriveFilter.BufferState(
                                prefixVertices = nextVertices,
                                isPrepend = isPrepend
                            ),
                            undoHistory = (latest.undoHistory + snapshot).takeLast(50),
                            redoHistory = emptyList(),
                            vertexOriginals = shiftedOriginals
                        ),
                        statusFeedback = feedback(result.reason, FeedbackTone.WARNING),
                        visualBurst = nextBurst(FeedbackTone.WARNING)
                    )
                }
            }
        }
    }

    fun undoEditDot() {
        val edit = transient.value.routeEditSession ?: return
        val prev = edit.undoHistory.lastOrNull() ?: return
        val redoSnap = RouteEditSnapshot(edit.vertices, edit.selectedVertexIndex, edit.vertexOriginals)
        val isPrepend = edit.extendDirection == ExtendDirection.FROM_START
        soundEffects.play(SoundCue.UNDO_STEP)
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(
                vertices = prev.vertices,
                selectedVertexIndex = prev.selectedVertexIndex,
                preDragSnapshot = null,
                isDraggingVertex = false,
                gpsFilterState = SmartGpsDriveFilter.BufferState(
                    prefixVertices = prev.vertices,
                    isPrepend = isPrepend
                ),
                undoHistory = edit.undoHistory.dropLast(1),
                redoHistory = (edit.redoHistory + redoSnap).takeLast(50),
                vertexOriginals = prev.vertexOriginals
            )
        )
    }

    fun redoEditDot() {
        val edit = transient.value.routeEditSession ?: return
        val next = edit.redoHistory.lastOrNull() ?: return
        val undoSnap = RouteEditSnapshot(edit.vertices, edit.selectedVertexIndex, edit.vertexOriginals)
        val isPrepend = edit.extendDirection == ExtendDirection.FROM_START
        soundEffects.play(SoundCue.DROP_DOT)
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(
                vertices = next.vertices,
                selectedVertexIndex = next.selectedVertexIndex,
                preDragSnapshot = null,
                isDraggingVertex = false,
                gpsFilterState = SmartGpsDriveFilter.BufferState(
                    prefixVertices = next.vertices,
                    isPrepend = isPrepend
                ),
                undoHistory = (edit.undoHistory + undoSnap).takeLast(50),
                redoHistory = edit.redoHistory.dropLast(1),
                vertexOriginals = next.vertexOriginals
            ),
            visualBurst = nextBurst(FeedbackTone.INFO)
        )
    }

    fun selectPreviousEditVertex() {
        val edit = transient.value.routeEditSession ?: return
        if (edit.vertices.isEmpty()) return
        soundEffects.play(SoundCue.TAP_TICK)
        val nextIdx = when (val cur = edit.selectedVertexIndex) {
            null -> edit.vertices.lastIndex
            0 -> edit.vertices.lastIndex
            else -> cur - 1
        }
        val pt = edit.vertices[nextIdx]
        issueCameraMove(pt.latitude, pt.longitude)
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(selectedVertexIndex = nextIdx)
        )
    }

    fun selectNextEditVertex() {
        val edit = transient.value.routeEditSession ?: return
        if (edit.vertices.isEmpty()) return
        soundEffects.play(SoundCue.TAP_TICK)
        val nextIdx = when (val cur = edit.selectedVertexIndex) {
            null -> 0
            edit.vertices.lastIndex -> 0
            else -> cur + 1
        }
        val pt = edit.vertices[nextIdx]
        issueCameraMove(pt.latitude, pt.longitude)
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(selectedVertexIndex = nextIdx)
        )
    }

    fun clearSelectedEditVertex() {
        val edit = transient.value.routeEditSession ?: return
        if (edit.selectedVertexIndex == null) return
        soundEffects.play(SoundCue.TAP_TICK)
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(selectedVertexIndex = null)
        )
    }

    fun moveSelectedEditVertexToCrosshair() {
        repositionSelectedEditVertex(latestCameraCenter, sourceLabel = "crosshair")
    }

    fun moveSelectedEditVertexToGps() {
        resolveGpsAndSnap { pt, _ ->
            repositionSelectedEditVertex(pt, sourceLabel = "GPS")
        }
    }

    private fun repositionSelectedEditVertex(target: LatLngPoint, sourceLabel: String) {
        val edit = transient.value.routeEditSession ?: return
        val idx = edit.selectedVertexIndex ?: return
        if (GeoMath.isTooCloseToExisting(target, edit.vertices, ignoreIndex = idx)) {
            soundEffects.play(SoundCue.ERROR_ALERT)
            transient.value = transient.value.copy(
                statusFeedback = feedback("Dot too close (<2m) to another dot — move $sourceLabel", FeedbackTone.WARNING)
            )
            return
        }
        soundEffects.play(SoundCue.DROP_DOT)
        val snapshot = RouteEditSnapshot(edit.vertices, edit.selectedVertexIndex, edit.vertexOriginals)
        val nextOriginals = edit.vertexOriginals.toMutableMap()
        if (!nextOriginals.containsKey(idx)) {
            nextOriginals[idx] = edit.vertices[idx]
        }
        val updated = edit.vertices.toMutableList()
        updated[idx] = target
        val isPrepend = edit.extendDirection == ExtendDirection.FROM_START
        val updatedSession = edit.copy(
            vertices = updated,
            gpsFilterState = SmartGpsDriveFilter.BufferState(prefixVertices = updated, isPrepend = isPrepend),
            undoHistory = (edit.undoHistory + snapshot).takeLast(50),
            redoHistory = emptyList(),
            vertexOriginals = nextOriginals
        )
        val chainageText = if (idx == 0) {
            "0m Origin"
        } else {
            GeoMath.formatCompactMeters(updatedSession.vertexChainages.getOrElse(idx) { 0.0 })
        }
        transient.value = transient.value.copy(
            routeEditSession = updatedSession,
            statusFeedback = feedback("Moved Dot #$idx to $sourceLabel • $chainageText", FeedbackTone.SUCCESS),
            visualBurst = nextBurst(FeedbackTone.INFO)
        )
    }

    fun deleteSelectedEditVertex() {
        val edit = transient.value.routeEditSession ?: return
        val idx = edit.selectedVertexIndex ?: return
        if (edit.vertices.size <= 2) {
            soundEffects.play(SoundCue.ERROR_ALERT)
            transient.value = transient.value.copy(
                statusFeedback = feedback("Route must keep at least 2 dots", FeedbackTone.WARNING)
            )
            return
        }
        soundEffects.play(SoundCue.UNDO_STEP)
        val snapshot = RouteEditSnapshot(edit.vertices, edit.selectedVertexIndex, edit.vertexOriginals)
        val updated = edit.vertices.toMutableList().apply { removeAt(idx) }
        val shiftedOriginals = edit.vertexOriginals
            .filterKeys { it != idx }
            .entries
            .associate { (k, v) -> (if (k > idx) k - 1 else k) to v }
        val nextSel = idx.coerceAtMost(updated.lastIndex)
        val isPrepend = edit.extendDirection == ExtendDirection.FROM_START
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(
                vertices = updated,
                selectedVertexIndex = nextSel,
                gpsFilterState = SmartGpsDriveFilter.BufferState(prefixVertices = updated, isPrepend = isPrepend),
                undoHistory = (edit.undoHistory + snapshot).takeLast(50),
                redoHistory = emptyList(),
                vertexOriginals = shiftedOriginals
            ),
            statusFeedback = feedback(
                if (idx == 0) "Deleted Dot #0 — Dot #0 shifted to new 0m Origin"
                else "Deleted Dot #$idx",
                FeedbackTone.DELETE
            )
        )
    }

    fun flipEditRouteOrigin() {
        val edit = transient.value.routeEditSession ?: return
        soundEffects.play(SoundCue.TAP_TICK)
        val snapshot = RouteEditSnapshot(edit.vertices, edit.selectedVertexIndex, edit.vertexOriginals)
        val reversed = edit.vertices.reversed()
        val mappedSel = edit.selectedVertexIndex?.let { reversed.lastIndex - it }
        val mappedOriginals = edit.vertexOriginals.entries.associate { (k, v) ->
            (reversed.lastIndex - k) to v
        }.filterKeys { it in reversed.indices }
        val isPrepend = edit.extendDirection == ExtendDirection.FROM_START
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(
                vertices = reversed,
                selectedVertexIndex = mappedSel,
                gpsFilterState = SmartGpsDriveFilter.BufferState(prefixVertices = reversed, isPrepend = isPrepend),
                undoHistory = (edit.undoHistory + snapshot).takeLast(50),
                redoHistory = emptyList(),
                originalVertices = edit.originalVertices.reversed(),
                vertexOriginals = mappedOriginals
            ),
            statusFeedback = feedback("Flipped 0m origin direction", FeedbackTone.INFO)
        )
    }

    fun saveEditRoute() {
        val edit = transient.value.routeEditSession ?: return
        val tech = uiState.value.settings.technicianName
        val updatedRoute = edit.route.copy(
            totalPhysicalMeters = edit.physicalMeters,
            updatedAt = System.currentTimeMillis(),
            updatedBy = tech
        )
        val updatedVerts = edit.vertices.mapIndexed { idx, pt ->
            FiberVertexEntity(
                uuid = UUID.randomUUID().toString(),
                routeUuid = updatedRoute.uuid,
                orderIndex = idx,
                latitude = pt.latitude,
                longitude = pt.longitude
            )
        }
        viewModelScope.launch {
            repository.saveRoute(updatedRoute, updatedVerts)
            autoExpandServiceAreaIfNeeded(edit.vertices)
            soundEffects.play(SoundCue.SUCCESS_SAVE)
            transient.value = transient.value.copy(
                mode = MapInteractionMode.IDLE,
                routeEditSession = null,
                selectedRouteUuid = updatedRoute.uuid,
                statusFeedback = feedback("Updated ${updatedRoute.name}", FeedbackTone.SUCCESS),
                visualBurst = nextBurst(FeedbackTone.SUCCESS)
            )
        }
    }

    fun cancelEditRoute() {
        soundEffects.play(SoundCue.UNDO_STEP)
        transient.value = transient.value.copy(
            mode = MapInteractionMode.IDLE,
            routeEditSession = null
        )
    }

    // --- Asset Pin Placement & Isolated Pin Edit ---

    fun startAddAssetPinAtCrosshair(defaultAssetType: AssetType = AssetType.NAP) {
        val center = latestCameraCenter
        val visibleRoutes = uiState.value.routes.filter { it.route.isVisible }
        val snap = CorridorEngine.queryRoutesAtPoint(center, visibleRoutes, maxRadiusMeters = 50.0).firstOrNull()
        soundEffects.play(if (snap != null) SoundCue.SNAP_LOCK else SoundCue.DROP_DOT)
        transient.value = transient.value.copy(
            pendingPinPlacement = PendingPinPlacement(
                latitude = snap?.snap?.snappedPoint?.latitude ?: center.latitude,
                longitude = snap?.snap?.snappedPoint?.longitude ?: center.longitude,
                snappedRouteUuid = snap?.routeWithDetails?.route?.uuid,
                snappedRouteName = snap?.routeWithDetails?.route?.name,
                chainageMeters = snap?.snap?.chainageMeters ?: 0.0,
                initialAssetType = defaultAssetType
            ),
            anchorBubble = null,
            visualBurst = nextBurst(if (snap != null) FeedbackTone.SUCCESS else FeedbackTone.INFO)
        )
    }

    fun movePendingPinToGps() {
        val currentPending = transient.value.pendingPinPlacement ?: return
        resolveGpsAndSnap { gpsPt, _ ->
            val visibleRoutes = uiState.value.routes.filter { it.route.isVisible }
            val snap = CorridorEngine.queryRoutesAtPoint(gpsPt, visibleRoutes, maxRadiusMeters = 50.0).firstOrNull()
            soundEffects.play(if (snap != null) SoundCue.SNAP_LOCK else SoundCue.DROP_DOT)
            transient.value = transient.value.copy(
                pendingPinPlacement = currentPending.copy(
                    latitude = snap?.snap?.snappedPoint?.latitude ?: gpsPt.latitude,
                    longitude = snap?.snap?.snappedPoint?.longitude ?: gpsPt.longitude,
                    snappedRouteUuid = snap?.routeWithDetails?.route?.uuid,
                    snappedRouteName = snap?.routeWithDetails?.route?.name,
                    chainageMeters = snap?.snap?.chainageMeters ?: 0.0
                ),
                visualBurst = nextBurst(if (snap != null) FeedbackTone.SUCCESS else FeedbackTone.INFO)
            )
        }
    }

    fun dismissPendingPinPlacement() {
        transient.value = transient.value.copy(pendingPinPlacement = null)
    }

    fun saveNewAssetPin(
        assetType: AssetType,
        label: String,
        notes: String,
        loopMeters: Double = 0.0,
        photoPaths: List<String> = emptyList()
    ) {
        val pending = transient.value.pendingPinPlacement ?: return
        val tech = uiState.value.settings.technicianName
        val cleanLabel = label.trim().ifEmpty { "${assetType.shortCode}-${(10..99).random()}" }
        val effectiveLoopMeters = if (assetType == AssetType.SLACK_COIL) loopMeters.coerceAtLeast(0.0) else 0.0
        val encodedPhotos = PhotoAttachmentCodec.encode(photoPaths)
        val pin = AssetPinEntity(
            uuid = UUID.randomUUID().toString(),
            routeUuid = pending.snappedRouteUuid,
            assetType = assetType.name,
            label = cleanLabel,
            chainageMeters = pending.chainageMeters,
            latitude = pending.latitude,
            longitude = pending.longitude,
            notes = notes.trim(),
            loopMeters = effectiveLoopMeters,
            isVisible = true,
            updatedAt = System.currentTimeMillis(),
            updatedBy = tech,
            isDeleted = false,
            photoPaths = encodedPhotos
        )
        viewModelScope.launch {
            repository.upsertPin(pin)
            soundEffects.play(SoundCue.SUCCESS_SAVE)
            val loopInfo = if (effectiveLoopMeters > 0.0) " (+${GeoMath.formatCompactMeters(effectiveLoopMeters)})" else ""
            transient.value = transient.value.copy(
                pendingPinPlacement = null,
                selectedPin = pin,
                statusFeedback = feedback("Saved ${assetType.shortCode} pin: $cleanLabel$loopInfo", FeedbackTone.SUCCESS),
                visualBurst = nextBurst(FeedbackTone.SUCCESS)
            )
        }
    }

    fun startEditPin(pin: AssetPinEntity) {
        soundEffects.play(SoundCue.TAP_TICK)
        transient.value = transient.value.copy(
            mode = MapInteractionMode.EDIT_PIN,
            selectedPin = pin,
            selectedRouteUuid = pin.routeUuid,
            selectedRepair = null,
            showPlantManagerSheet = false,
            pinEditSession = PinEditSession(pin = pin, originalPin = pin),
            statusFeedback = feedback("Aim crosshair or tap To GPS to preview moving ${pin.label}", FeedbackTone.INFO)
        )
    }

    fun moveEditingPinToCrosshair() {
        repositionEditingPin(latestCameraCenter, sourceLabel = "crosshair")
    }

    fun moveEditingPinToGps() {
        resolveGpsAndSnap { gpsPt, _ ->
            repositionEditingPin(gpsPt, sourceLabel = "GPS")
        }
    }

    private fun repositionEditingPin(target: LatLngPoint, sourceLabel: String = "crosshair") {
        val session = transient.value.pinEditSession ?: return
        val visibleRoutes = uiState.value.routes.filter { it.route.isVisible }
        val snap = CorridorEngine.queryRoutesAtPoint(target, visibleRoutes, maxRadiusMeters = 50.0).firstOrNull()
        soundEffects.play(if (snap != null) SoundCue.SNAP_LOCK else SoundCue.DROP_DOT)
        val updated = session.pin.copy(
            latitude = snap?.snap?.snappedPoint?.latitude ?: target.latitude,
            longitude = snap?.snap?.snappedPoint?.longitude ?: target.longitude,
            routeUuid = snap?.routeWithDetails?.route?.uuid ?: session.pin.routeUuid,
            chainageMeters = snap?.snap?.chainageMeters ?: session.pin.chainageMeters
        )
        transient.value = transient.value.copy(
            pinEditSession = session.copy(pin = updated),
            selectedPin = updated,
            statusFeedback = feedback(
                "Previewing ${updated.label} @ $sourceLabel (${GeoMath.formatCompactMeters(updated.chainageMeters)}) — tap Save Changes",
                FeedbackTone.INFO
            ),
            visualBurst = nextBurst(FeedbackTone.INFO)
        )
    }

    fun updateEditingPinDetails(
        label: String,
        notes: String,
        loopMeters: Double = 0.0,
        photoPaths: List<String>? = null
    ) {
        val session = transient.value.pinEditSession ?: return
        val effectiveLoop = if (session.pin.assetType == AssetType.SLACK_COIL.name) {
            loopMeters.coerceAtLeast(0.0)
        } else 0.0
        val encodedPhotos = if (photoPaths != null) PhotoAttachmentCodec.encode(photoPaths) else session.pin.photoPaths
        val staged = session.pin.copy(
            label = label.trim().ifEmpty { session.pin.label },
            notes = notes.trim(),
            loopMeters = effectiveLoop,
            photoPaths = encodedPhotos
        )
        soundEffects.play(SoundCue.TAP_TICK)
        transient.value = transient.value.copy(
            pinEditSession = session.copy(pin = staged),
            selectedPin = staged,
            statusFeedback = feedback("Details staged for ${staged.label} — tap Save Changes to apply", FeedbackTone.INFO)
        )
    }

    fun commitEditPin() {
        val session = transient.value.pinEditSession ?: return
        val tech = uiState.value.settings.technicianName
        val oldPhotoIds = PhotoAttachmentCodec.decode(session.originalPin.photoPaths)
        val newPhotoIds = PhotoAttachmentCodec.decode(session.pin.photoPaths)
        val removedIds = oldPhotoIds.filterNot { it in newPhotoIds }
        val saved = session.pin.copy(
            updatedAt = System.currentTimeMillis(),
            updatedBy = tech
        )
        viewModelScope.launch {
            if (removedIds.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    removedIds.forEach { OfflinePhotoStorage.deletePhotoFile(getApplication(), it) }
                }
            }
            repository.upsertPin(saved)
            soundEffects.play(SoundCue.SUCCESS_SAVE)
            transient.value = transient.value.copy(
                mode = MapInteractionMode.IDLE,
                pinEditSession = null,
                selectedPin = saved,
                statusFeedback = feedback("Saved changes to ${saved.label}", FeedbackTone.SUCCESS),
                visualBurst = nextBurst(FeedbackTone.SUCCESS)
            )
        }
    }

    fun saveEditPin(
        label: String,
        notes: String,
        loopMeters: Double = 0.0,
        photoPaths: List<String>? = null
    ) {
        val session = transient.value.pinEditSession ?: return
        val tech = uiState.value.settings.technicianName
        val effectiveLoop = if (session.pin.assetType == AssetType.SLACK_COIL.name) {
            loopMeters.coerceAtLeast(0.0)
        } else {
            0.0
        }
        val oldPhotoIds = PhotoAttachmentCodec.decode(session.originalPin.photoPaths)
        val encodedPhotos = if (photoPaths != null) PhotoAttachmentCodec.encode(photoPaths) else session.pin.photoPaths
        val newPhotoIds = PhotoAttachmentCodec.decode(encodedPhotos)
        val removedIds = oldPhotoIds.filterNot { it in newPhotoIds }

        val saved = session.pin.copy(
            label = label.trim().ifEmpty { session.pin.label },
            notes = notes.trim(),
            loopMeters = effectiveLoop,
            updatedAt = System.currentTimeMillis(),
            updatedBy = tech,
            photoPaths = encodedPhotos
        )
        viewModelScope.launch {
            if (removedIds.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    removedIds.forEach { OfflinePhotoStorage.deletePhotoFile(getApplication(), it) }
                }
            }
            repository.upsertPin(saved)
            soundEffects.play(SoundCue.SUCCESS_SAVE)
            transient.value = transient.value.copy(
                mode = MapInteractionMode.IDLE,
                pinEditSession = null,
                selectedPin = saved,
                statusFeedback = feedback("Updated ${saved.label}", FeedbackTone.SUCCESS),
                visualBurst = nextBurst(FeedbackTone.SUCCESS)
            )
        }
    }

    fun updatePinPhotos(pin: AssetPinEntity, photoPaths: List<String>) {
        val tech = uiState.value.settings.technicianName
        val oldIds = PhotoAttachmentCodec.decode(pin.photoPaths)
        val encoded = PhotoAttachmentCodec.encode(photoPaths)
        val removedIds = oldIds.filterNot { it in photoPaths }
        val updated = pin.copy(
            photoPaths = encoded,
            updatedAt = System.currentTimeMillis(),
            updatedBy = tech
        )
        viewModelScope.launch {
            if (removedIds.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    removedIds.forEach { OfflinePhotoStorage.deletePhotoFile(getApplication(), it) }
                }
            }
            repository.upsertPin(updated)
            val cur = transient.value
            transient.value = cur.copy(
                selectedPin = if (cur.selectedPin?.uuid == updated.uuid) updated else cur.selectedPin,
                pinEditSession = if (cur.pinEditSession?.pin?.uuid == updated.uuid) {
                    cur.pinEditSession.copy(pin = updated, originalPin = updated)
                } else {
                    cur.pinEditSession
                }
            )
        }
    }

    fun updateRepairPhotos(repair: RepairLogEntity, photoPaths: List<String>) {
        val oldIds = PhotoAttachmentCodec.decode(repair.photoPaths)
        val encoded = PhotoAttachmentCodec.encode(photoPaths)
        val removedIds = oldIds.filterNot { it in photoPaths }
        val updated = repair.copy(
            photoPaths = encoded,
            updatedAt = System.currentTimeMillis()
        )
        viewModelScope.launch {
            if (removedIds.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    removedIds.forEach { OfflinePhotoStorage.deletePhotoFile(getApplication(), it) }
                }
            }
            repository.upsertRepair(updated)
            val cur = transient.value
            transient.value = cur.copy(
                selectedRepair = if (cur.selectedRepair?.uuid == updated.uuid) updated else cur.selectedRepair
            )
        }
    }

    fun cancelEditPin() {
        soundEffects.play(SoundCue.UNDO_STEP)
        val orig = transient.value.pinEditSession?.originalPin
        transient.value = transient.value.copy(
            mode = MapInteractionMode.IDLE,
            pinEditSession = null,
            selectedPin = orig ?: transient.value.selectedPin
        )
    }

    // --- Soft Delete with Confirmation ---

    fun requestDeleteRoute(route: FiberRouteEntity) {
        soundEffects.play(SoundCue.DELETE_WARNING)
        val state = uiState.value
        val routeDetails = state.routes.find { it.route.uuid == route.uuid }
        val linkedPins = state.pins.filter { it.routeUuid == route.uuid }
        val linkedRepairs = state.repairs.filter { it.routeUuid == route.uuid }
        val pinPreviews = linkedPins.map { pin ->
            val type = AssetType.entries.find { it.name == pin.assetType } ?: AssetType.NAP
            val loopExtra = if (type == AssetType.SLACK_COIL && pin.loopMeters > 0.0) {
                " (+${GeoMath.formatCompactMeters(pin.loopMeters)})"
            } else ""
            "${type.shortCode}: ${pin.label}$loopExtra @ ${GeoMath.formatCompactMeters(pin.chainageMeters)}"
        }
        val repairPreviews = linkedRepairs.map { rep ->
            "${rep.cause} (${rep.hardwareUsed}) @ ${GeoMath.formatCompactMeters(rep.startChainageMeters)}"
        }
        transient.value = transient.value.copy(
            deleteConfirmTarget = DeleteConfirmTarget.Route(
                uuid = route.uuid,
                label = route.name,
                coreCount = route.coreCount,
                vertexCount = routeDetails?.vertices?.size ?: 0,
                physicalMeters = route.totalPhysicalMeters,
                totalLoopMeters = routeDetails?.totalLoopMeters ?: 0.0,
                pinPreviews = pinPreviews,
                repairPreviews = repairPreviews
            )
        )
    }

    fun requestDeletePin(pin: AssetPinEntity) {
        soundEffects.play(SoundCue.DELETE_WARNING)
        transient.value = transient.value.copy(
            deleteConfirmTarget = DeleteConfirmTarget.Pin(pin.uuid, pin.label)
        )
    }

    fun requestDeleteRepair(repair: RepairLogEntity) {
        soundEffects.play(SoundCue.DELETE_WARNING)
        transient.value = transient.value.copy(
            deleteConfirmTarget = DeleteConfirmTarget.Repair(
                repair.uuid,
                "Repair @ ${GeoMath.formatCompactMeters(repair.startChainageMeters)}"
            )
        )
    }

    fun dismissDeleteConfirmation() {
        transient.value = transient.value.copy(deleteConfirmTarget = null)
    }

    fun confirmDelete() {
        val target = transient.value.deleteConfirmTarget ?: return
        val tech = uiState.value.settings.technicianName
        viewModelScope.launch {
            when (target) {
                is DeleteConfirmTarget.Route -> {
                    repository.softDeleteRoute(target.uuid, tech)
                    soundEffects.play(SoundCue.DELETE_CONFIRMED)
                    val cur = transient.value
                    val extraCount = target.pinPreviews.size + target.repairPreviews.size
                    val msg = if (extraCount > 0) {
                        "Deleted ${target.label} + ${target.pinPreviews.size} pins & ${target.repairPreviews.size} repairs"
                    } else {
                        "Deleted route ${target.label}"
                    }
                    transient.value = cur.copy(
                        deleteConfirmTarget = null,
                        selectedRouteUuid = if (cur.selectedRouteUuid == target.uuid) null else cur.selectedRouteUuid,
                        selectedPin = if (cur.selectedPin?.routeUuid == target.uuid) null else cur.selectedPin,
                        selectedRepair = if (cur.selectedRepair?.routeUuid == target.uuid) null else cur.selectedRepair,
                        anchorBubble = null,
                        statusFeedback = feedback(msg, FeedbackTone.DELETE),
                        visualBurst = nextBurst(FeedbackTone.DELETE)
                    )
                }
                is DeleteConfirmTarget.Pin -> {
                    repository.softDeletePin(target.uuid, tech)
                    soundEffects.play(SoundCue.DELETE_CONFIRMED)
                    transient.value = transient.value.copy(
                        deleteConfirmTarget = null,
                        selectedPin = null,
                        statusFeedback = feedback("Deleted pin ${target.label}", FeedbackTone.DELETE),
                        visualBurst = nextBurst(FeedbackTone.DELETE)
                    )
                }
                is DeleteConfirmTarget.Repair -> {
                    repository.softDeleteRepair(target.uuid, tech)
                    soundEffects.play(SoundCue.DELETE_CONFIRMED)
                    transient.value = transient.value.copy(
                        deleteConfirmTarget = null,
                        selectedRepair = null,
                        statusFeedback = feedback("Deleted repair log", FeedbackTone.DELETE),
                        visualBurst = nextBurst(FeedbackTone.DELETE)
                    )
                }
            }
        }
    }

    // --- Magnetic Snap-to-Fiber & Repair Logging ---

    fun startRepairPickMode(repairType: RepairType = RepairType.POINT_SPLICE) {
        soundEffects.play(SoundCue.TAP_TICK)
        transient.value = transient.value.copy(
            mode = MapInteractionMode.REPAIR_PICK,
            selectedPin = null,
            selectedRepair = null,
            anchorBubble = null,
            repairPickSession = RepairPickSession(repairType = repairType),
            statusFeedback = feedback("Aim crosshair near fiber (50m snap) or press Snap GPS", FeedbackTone.INFO)
        )
    }

    fun setRepairPickType(repairType: RepairType) {
        val session = transient.value.repairPickSession ?: return
        soundEffects.play(SoundCue.TAP_TICK)
        transient.value = transient.value.copy(
            repairPickSession = RepairPickSession(repairType = repairType)
        )
    }

    fun snapRepairAtCrosshair() {
        handleRepairPickTap(latestCameraCenter)
    }

    fun snapRepairAtGps() {
        resolveGpsAndSnap { pt, _ ->
            handleRepairPickTap(pt)
        }
    }

    fun reprojectRepairPickToGps() {
        val session = transient.value.repairPickSession ?: return
        val activePointA = session.pointA ?: return
        resolveGpsAndSnap { gpsPt, _ ->
            val currentSession = transient.value.repairPickSession ?: return@resolveGpsAndSnap
            val candidates = CorridorEngine.queryRoutesAtPoint(
                gpsPt,
                listOf(activePointA.routeWithDetails),
                maxRadiusMeters = 50.0
            ).ifEmpty {
                val visibleRoutes = uiState.value.routes.filter { it.route.isVisible }
                CorridorEngine.queryRoutesAtPoint(gpsPt, visibleRoutes, maxRadiusMeters = 50.0)
            }
            val match = candidates.firstOrNull()
            if (match == null) {
                soundEffects.play(SoundCue.ERROR_ALERT)
                transient.value = transient.value.copy(
                    statusFeedback = feedback("GPS location is >50m from visible fiber line", FeedbackTone.WARNING)
                )
                return@resolveGpsAndSnap
            }
            val anchor = SnapAnchor(
                routeWithDetails = match.routeWithDetails,
                rawPoint = gpsPt,
                snappedPoint = match.snap.snappedPoint,
                chainageMeters = match.snap.chainageMeters
            )
            soundEffects.play(SoundCue.SNAP_LOCK)
            val updated = if (currentSession.repairType == RepairType.REPLACED_SPAN && currentSession.pointB != null) {
                currentSession.copy(
                    pointB = anchor,
                    tetherRawPoint = gpsPt,
                    tetherSnappedPoint = anchor.snappedPoint
                )
            } else {
                currentSession.copy(
                    pointA = anchor,
                    tetherRawPoint = gpsPt,
                    tetherSnappedPoint = anchor.snappedPoint
                )
            }
            transient.value = transient.value.copy(
                selectedRouteUuid = match.routeWithDetails.route.uuid,
                repairPickSession = updated,
                statusFeedback = feedback(
                    "Snapped GPS @ ${GeoMath.formatCompactMeters(anchor.chainageMeters)}",
                    FeedbackTone.SUCCESS
                ),
                visualBurst = nextBurst(FeedbackTone.SUCCESS)
            )
        }
    }

    private fun handleRepairPickTap(rawPoint: LatLngPoint) {
        val session = transient.value.repairPickSession ?: return
        val visibleRoutes = uiState.value.routes.filter { it.route.isVisible }

        // If snapping Point B of a span, lock onto the same route as Point A
        val candidates = if (session.pointA != null) {
            CorridorEngine.queryRoutesAtPoint(
                rawPoint,
                listOf(session.pointA.routeWithDetails),
                maxRadiusMeters = 50.0
            )
        } else {
            CorridorEngine.queryRoutesAtPoint(rawPoint, visibleRoutes, maxRadiusMeters = 50.0)
        }

        if (candidates.isEmpty()) {
            soundEffects.play(SoundCue.ERROR_ALERT)
            transient.value = transient.value.copy(
                statusFeedback = feedback("No visible fiber within 50m snap radius", FeedbackTone.WARNING),
                visualBurst = nextBurst(FeedbackTone.ERROR)
            )
            return
        }

        if (candidates.size > 1 && session.pointA == null) {
            soundEffects.play(SoundCue.TAP_TICK)
            // Corridor disambiguation prompt
            transient.value = transient.value.copy(
                repairPickSession = session.copy(
                    awaitingCorridorPickForPoint = rawPoint,
                    corridorCandidates = candidates,
                    tetherRawPoint = rawPoint,
                    tetherSnappedPoint = candidates.first().snap.snappedPoint
                )
            )
            return
        }

        applySnappedCandidateToRepairSession(candidates.first(), rawPoint)
    }

    fun selectCorridorCableForRepair(candidate: CorridorCandidate) {
        val session = transient.value.repairPickSession ?: return
        val raw = session.awaitingCorridorPickForPoint ?: return
        applySnappedCandidateToRepairSession(candidate, raw)
    }

    private fun applySnappedCandidateToRepairSession(candidate: CorridorCandidate, rawPoint: LatLngPoint) {
        val session = transient.value.repairPickSession ?: return
        soundEffects.play(SoundCue.SNAP_LOCK)
        val anchor = SnapAnchor(
            routeWithDetails = candidate.routeWithDetails,
            rawPoint = rawPoint,
            snappedPoint = candidate.snap.snappedPoint,
            chainageMeters = candidate.snap.chainageMeters
        )
        if (session.repairType == RepairType.POINT_SPLICE) {
            transient.value = transient.value.copy(
                selectedRouteUuid = candidate.routeWithDetails.route.uuid,
                repairPickSession = session.copy(
                    pointA = anchor,
                    awaitingCorridorPickForPoint = null,
                    corridorCandidates = emptyList(),
                    tetherRawPoint = rawPoint,
                    tetherSnappedPoint = anchor.snappedPoint,
                    showRepairForm = true
                ),
                visualBurst = nextBurst(FeedbackTone.SUCCESS)
            )
        } else {
            if (session.pointA == null) {
                transient.value = transient.value.copy(
                    selectedRouteUuid = candidate.routeWithDetails.route.uuid,
                    repairPickSession = session.copy(
                        pointA = anchor,
                        awaitingCorridorPickForPoint = null,
                        corridorCandidates = emptyList(),
                        tetherRawPoint = rawPoint,
                        tetherSnappedPoint = anchor.snappedPoint
                    ),
                    statusFeedback = feedback(
                        "Point A locked @ ${GeoMath.formatCompactMeters(anchor.chainageMeters)} — now pick Point B",
                        FeedbackTone.SUCCESS
                    ),
                    visualBurst = nextBurst(FeedbackTone.SUCCESS)
                )
            } else {
                transient.value = transient.value.copy(
                    repairPickSession = session.copy(
                        pointB = anchor,
                        awaitingCorridorPickForPoint = null,
                        corridorCandidates = emptyList(),
                        tetherRawPoint = rawPoint,
                        tetherSnappedPoint = anchor.snappedPoint,
                        showRepairForm = true
                    ),
                    visualBurst = nextBurst(FeedbackTone.SUCCESS)
                )
            }
        }
    }

    fun saveRepairLog(
        cause: String,
        hardwareUsed: String,
        otdrLossDb: Double,
        notes: String,
        photoPaths: List<String> = emptyList()
    ) {
        val session = transient.value.repairPickSession ?: return
        val pA = session.pointA ?: return
        val pB = session.pointB
        val tech = uiState.value.settings.technicianName
        val now = System.currentTimeMillis()

        val startC = if (pB != null) minOf(pA.chainageMeters, pB.chainageMeters) else pA.chainageMeters
        val endC = if (pB != null) maxOf(pA.chainageMeters, pB.chainageMeters) else null
        val startPt = if (pB != null && pB.chainageMeters < pA.chainageMeters) pB.snappedPoint else pA.snappedPoint
        val endPt = if (pB != null && pB.chainageMeters < pA.chainageMeters) pA.snappedPoint else pB?.snappedPoint
        val encodedPhotos = PhotoAttachmentCodec.encode(photoPaths)

        val repair = RepairLogEntity(
            uuid = UUID.randomUUID().toString(),
            routeUuid = pA.routeWithDetails.route.uuid,
            repairType = session.repairType.name,
            startChainageMeters = startC,
            endChainageMeters = endC,
            startLat = startPt.latitude,
            startLng = startPt.longitude,
            endLat = endPt?.latitude,
            endLng = endPt?.longitude,
            cause = cause,
            hardwareUsed = hardwareUsed,
            otdrLossDb = otdrLossDb,
            notes = notes.trim(),
            repairedAt = now,
            repairedBy = tech,
            isVisible = true,
            updatedAt = now,
            isDeleted = false,
            photoPaths = encodedPhotos
        )

        viewModelScope.launch {
            repository.upsertRepair(repair)
            soundEffects.play(SoundCue.SUCCESS_SAVE)
            transient.value = transient.value.copy(
                mode = MapInteractionMode.IDLE,
                repairPickSession = null,
                otdrSession = null,
                selectedRouteUuid = pA.routeWithDetails.route.uuid,
                selectedRepair = repair,
                statusFeedback = feedback("Logged ${session.repairType.label}", FeedbackTone.SUCCESS),
                visualBurst = nextBurst(FeedbackTone.SUCCESS)
            )
        }
    }

    fun cancelRepairPick() {
        soundEffects.play(SoundCue.UNDO_STEP)
        transient.value = transient.value.copy(
            mode = MapInteractionMode.IDLE,
            repairPickSession = null,
            otdrSession = null
        )
    }

    // --- OTDR Fault Locate & Live Drive-to-Fault HUD ---

    fun launchOtdrLocate(
        route: FiberRouteWithDetails,
        originMode: OtdrOriginMode,
        originPin: AssetPinEntity?,
        enteredDistanceMeters: Double,
        slackPercent: Double,
        launchCableOffsetMeters: Double
    ) {
        val pts = route.vertices.map { LatLngPoint(it.latitude, it.longitude) }
        if (pts.size < 2) {
            soundEffects.play(SoundCue.ERROR_ALERT)
            transient.value = transient.value.copy(
                statusFeedback = feedback("Route needs at least 2 vertices", FeedbackTone.WARNING)
            )
            return
        }
        val netOpticalMeters = (enteredDistanceMeters - launchCableOffsetMeters).coerceAtLeast(0.0)
        val totalPhysical = GeoMath.polylineLengthMeters(pts)
        val routeLoops = uiState.value.pins
            .filter {
                !it.isDeleted &&
                    it.routeUuid == route.route.uuid &&
                    it.assetType == AssetType.SLACK_COIL.name &&
                    it.loopMeters > 0.0
            }
            .map {
                GeoMath.LoopMarker(
                    label = it.label,
                    chainageMeters = it.chainageMeters,
                    loopMeters = it.loopMeters
                )
            }

        val originChainage = when (originMode) {
            OtdrOriginMode.START_TO_END -> 0.0
            OtdrOriginMode.END_TO_START -> totalPhysical
            OtdrOriginMode.FROM_PIN -> (originPin?.chainageMeters ?: 0.0).coerceIn(0.0, totalPhysical)
        }
        val directionSign = if (originMode == OtdrOriginMode.END_TO_START) -1 else 1

        val resolution = GeoMath.resolveOtdrTargetWithLoops(
            totalPhysicalMeters = totalPhysical,
            slackPercent = slackPercent,
            originChainageMeters = originChainage,
            directionSign = directionSign,
            otdrOpticalMeters = netOpticalMeters,
            loops = routeLoops
        )
        val targetPhysicalFromStart = resolution.targetPhysicalMetersFromStart

        val interpolated = GeoMath.interpolateAtDistance(pts, targetPhysicalFromStart) ?: return
        val suspectIds = uiState.value.repairs
            .filter { it.routeUuid == route.route.uuid }
            .filter { repair ->
                abs(repair.startChainageMeters - targetPhysicalFromStart) <= 100.0 ||
                    (repair.endChainageMeters != null && abs(repair.endChainageMeters - targetPhysicalFromStart) <= 100.0)
            }
            .map { it.uuid }
            .toSet()

        soundEffects.play(SoundCue.SNAP_LOCK)
        val statusMsg = when {
            suspectIds.isNotEmpty() ->
                feedback("OTDR Target locked — ${suspectIds.size} historical repair(s) within 100m!", FeedbackTone.WARNING)
            resolution.insideLoopLabel != null ->
                feedback(
                    "Fault inside Loop ${resolution.insideLoopLabel} (+${GeoMath.formatCompactMeters(resolution.offsetInsideLoopMeters)} into coil)",
                    FeedbackTone.WARNING
                )
            resolution.passedLoopMeters > 0.0 ->
                feedback(
                    "OTDR Target @ ${GeoMath.formatCompactMeters(targetPhysicalFromStart)} (accounted ${GeoMath.formatCompactMeters(resolution.passedLoopMeters)} loops)",
                    FeedbackTone.SUCCESS
                )
            else ->
                feedback("OTDR Target locked @ ${GeoMath.formatCompactMeters(targetPhysicalFromStart)}", FeedbackTone.SUCCESS)
        }

        transient.value = transient.value.copy(
            mode = MapInteractionMode.OTDR_LOCATE,
            showOtdrSetupSheet = false,
            selectedRouteUuid = route.route.uuid,
            selectedPin = null,
            selectedRepair = null,
            anchorBubble = null,
            otdrSession = OtdrSession(
                route = route,
                originMode = originMode,
                originPinLabel = originPin?.label,
                originChainageMeters = originChainage,
                enteredDistanceMeters = enteredDistanceMeters,
                launchCableOffsetMeters = launchCableOffsetMeters,
                slackPercent = slackPercent,
                targetPhysicalMetersFromStart = targetPhysicalFromStart,
                faultPoint = interpolated.point,
                suspectRepairUuids = suspectIds,
                passedLoopMeters = resolution.passedLoopMeters,
                insideLoopLabel = resolution.insideLoopLabel,
                offsetInsideLoopMeters = resolution.offsetInsideLoopMeters
            ),
            statusFeedback = statusMsg,
            visualBurst = nextBurst(FeedbackTone.WARNING)
        )
        issueCameraMove(interpolated.point.latitude, interpolated.point.longitude, 16.5)
    }

    fun logRepairAtOtdrFault() {
        val otdr = transient.value.otdrSession ?: return
        soundEffects.play(SoundCue.TAP_TICK)
        val anchor = SnapAnchor(
            routeWithDetails = otdr.route,
            rawPoint = otdr.faultPoint,
            snappedPoint = otdr.faultPoint,
            chainageMeters = otdr.targetPhysicalMetersFromStart
        )
        transient.value = transient.value.copy(
            mode = MapInteractionMode.REPAIR_PICK,
            repairPickSession = RepairPickSession(
                repairType = RepairType.POINT_SPLICE,
                pointA = anchor,
                tetherRawPoint = otdr.faultPoint,
                tetherSnappedPoint = otdr.faultPoint,
                showRepairForm = true
            )
        )
    }

    fun exitOtdrLocate() {
        soundEffects.play(SoundCue.UNDO_STEP)
        transient.value = transient.value.copy(
            mode = MapInteractionMode.IDLE,
            otdrSession = null,
            selectedRouteUuid = null
        )
    }

    // --- QR Sync & File Export / Import ---

    private suspend fun buildFullPlantBundle(): SyncBundle = withContext(Dispatchers.IO) {
        SyncBundle(
            schemaVersion = QrSyncEngine.SUPPORTED_SCHEMA_VERSION,
            appVersionCode = BuildConfig.VERSION_CODE,
            exportedAt = System.currentTimeMillis(),
            exportedBy = uiState.value.settings.technicianName,
            scopeLabel = "Full Fiber Plant",
            routes = repository.getAllRoutesIncludingDeleted(),
            vertices = repository.getAllVerticesOnce(),
            pins = repository.getAllPinsIncludingDeleted(),
            repairs = repository.getAllRepairsIncludingDeleted()
        )
    }

    fun exportFullPlantQr() {
        viewModelScope.launch {
            val bundle = buildFullPlantBundle()
            val packets = QrSyncEngine.encodeToQrPackets(bundle)
            transient.value = transient.value.copy(
                activeQrExportPackets = packets,
                activeQrExportTitle = "Full Fiber Plant Sync",
                activeQrExportBundle = bundle
            )
        }
    }

    fun exportFullPlantFileToUri(uri: Uri, asGeoJson: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val bundle = buildFullPlantBundle()
                val payload = if (asGeoJson) {
                    GeoJsonSyncConverter.exportToGeoJson(bundle)
                } else {
                    QrSyncEngine.toJson(bundle)
                }
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(payload.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                soundEffects.play(SoundCue.SUCCESS_SAVE)
                val extLabel = if (asGeoJson) ".geojson" else ".wisp"
                transient.value = transient.value.copy(
                    statusFeedback = feedback("Exported full plant $extLabel backup", FeedbackTone.SUCCESS)
                )
            }.onFailure { err ->
                soundEffects.play(SoundCue.ERROR_ALERT)
                transient.value = transient.value.copy(
                    statusFeedback = feedback("Backup export failed: ${err.message}", FeedbackTone.ERROR)
                )
            }
        }
    }

    fun exportSingleRouteQr(details: FiberRouteWithDetails) {
        viewModelScope.launch {
            val pins = uiState.value.pins.filter { it.routeUuid == details.route.uuid }
            val repairs = uiState.value.repairs.filter { it.routeUuid == details.route.uuid }
            val bundle = SyncBundle(
                schemaVersion = QrSyncEngine.SUPPORTED_SCHEMA_VERSION,
                appVersionCode = BuildConfig.VERSION_CODE,
                exportedAt = System.currentTimeMillis(),
                exportedBy = uiState.value.settings.technicianName,
                scopeLabel = details.route.name,
                routes = listOf(details.route),
                vertices = details.vertices,
                pins = pins,
                repairs = repairs
            )
            val packets = QrSyncEngine.encodeToQrPackets(bundle)
            transient.value = transient.value.copy(
                activeQrExportPackets = packets,
                activeQrExportTitle = "Route: ${details.route.name}",
                activeQrExportBundle = bundle
            )
        }
    }

    fun exportSingleRepairQr(repair: RepairLogEntity) {
        viewModelScope.launch {
            val route = uiState.value.routes.find { it.route.uuid == repair.routeUuid }
            val bundle = SyncBundle(
                schemaVersion = QrSyncEngine.SUPPORTED_SCHEMA_VERSION,
                appVersionCode = BuildConfig.VERSION_CODE,
                exportedAt = System.currentTimeMillis(),
                exportedBy = uiState.value.settings.technicianName,
                scopeLabel = "Repair @ ${GeoMath.formatCompactMeters(repair.startChainageMeters)}",
                routes = listOfNotNull(route?.route),
                vertices = route?.vertices.orEmpty(),
                pins = emptyList(),
                repairs = listOf(repair)
            )
            val packets = QrSyncEngine.encodeToQrPackets(bundle)
            transient.value = transient.value.copy(
                activeQrExportPackets = packets,
                activeQrExportTitle = "Repair Log Share",
                activeQrExportBundle = bundle
            )
        }
    }

    fun dismissQrExport() {
        transient.value = transient.value.copy(
            activeQrExportPackets = null,
            activeQrExportBundle = null
        )
    }

    fun writeExportBundleToUri(uri: Uri) {
        val bundle = transient.value.activeQrExportBundle ?: return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val json = QrSyncEngine.toJson(bundle)
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                soundEffects.play(SoundCue.SUCCESS_SAVE)
                transient.value = transient.value.copy(
                    statusFeedback = feedback("Exported .wisp sync file", FeedbackTone.SUCCESS)
                )
            }.onFailure { err ->
                soundEffects.play(SoundCue.ERROR_ALERT)
                transient.value = transient.value.copy(
                    statusFeedback = feedback("File export failed: ${err.message}", FeedbackTone.ERROR)
                )
            }
        }
    }

    fun openQrScanner() {
        qrAssembler.reset()
        soundEffects.play(SoundCue.TAP_TICK)
        transient.value = transient.value.copy(
            showQrScanner = true,
            qrScanProgress = QrScanProgress()
        )
    }

    fun closeQrScanner() {
        qrAssembler.reset()
        transient.value = transient.value.copy(showQrScanner = false)
    }

    fun onQrCodeDetected(rawValue: String) {
        val progress = qrAssembler.ingestFrame(rawValue)
        transient.value = transient.value.copy(qrScanProgress = progress)
        if (progress.unsupportedSchemaVersion != null) {
            soundEffects.play(SoundCue.ERROR_ALERT)
            qrAssembler.reset()
            transient.value = transient.value.copy(
                showQrScanner = false,
                unsupportedSchemaVersion = progress.unsupportedSchemaVersion
            )
            return
        }
        val completed = progress.completedBundle
        if (completed != null) {
            soundEffects.play(SoundCue.SNAP_LOCK)
            qrAssembler.reset()
            transient.value = transient.value.copy(showQrScanner = false)
            prepareImportPreview(completed)
        }
    }

    fun importSyncFileFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val json = runCatching {
                getApplication<Application>().contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()
            val techActor = uiState.value.settings.technicianName
            when (val decoded = json?.let { GeoJsonSyncConverter.decodeGeoJsonOrWisp(it, techActor) }) {
                is SyncDecodeResult.Success -> {
                    soundEffects.play(SoundCue.SNAP_LOCK)
                    transient.value = transient.value.copy(showQrScanner = false)
                    prepareImportPreview(decoded.bundle)
                }
                is SyncDecodeResult.UnsupportedSchema -> {
                    soundEffects.play(SoundCue.ERROR_ALERT)
                    qrAssembler.reset()
                    transient.value = transient.value.copy(
                        showQrScanner = false,
                        unsupportedSchemaVersion = decoded.incomingSchemaVersion
                    )
                }
                is SyncDecodeResult.Invalid, null -> {
                    soundEffects.play(SoundCue.ERROR_ALERT)
                    transient.value = transient.value.copy(
                        statusFeedback = feedback("Invalid .wisp / GeoJSON sync file", FeedbackTone.ERROR)
                    )
                }
            }
        }
    }

    fun dismissUnsupportedSchemaDialog() {
        transient.value = transient.value.copy(unsupportedSchemaVersion = null)
    }

    private fun prepareImportPreview(bundle: SyncBundle) {
        viewModelScope.launch {
            val preview = withContext(Dispatchers.IO) {
                ConflictDetector.analyzeIncomingBundle(bundle, repository)
            }
            transient.value = transient.value.copy(importPreview = preview)
        }
    }

    fun updateConflictChoice(conflictId: String, choice: ConflictResolutionChoice) {
        val preview = transient.value.importPreview ?: return
        val updated = preview.conflicts.map { item ->
            if (item.id == conflictId) item.copy(choice = choice) else item
        }
        transient.value = transient.value.copy(
            importPreview = preview.copy(conflicts = updated)
        )
    }

    fun cancelImportPreview() {
        soundEffects.play(SoundCue.UNDO_STEP)
        transient.value = transient.value.copy(importPreview = null)
    }

    fun confirmAndApplyImport() {
        val preview = transient.value.importPreview ?: return
        val tech = uiState.value.settings.technicianName
        viewModelScope.launch {
            val importedRoutePoints = withContext(Dispatchers.IO) {
                val (routesToSave, pinsToSave, repairsToSave) =
                    ConflictDetector.resolveConflictsAndBuildMutations(preview, tech)
                repository.applySyncImport(routesToSave, pinsToSave, repairsToSave)
                routesToSave.flatMap { (_, verts) ->
                    verts.map { LatLngPoint(it.latitude, it.longitude) }
                }
            }
            autoExpandServiceAreaIfNeeded(importedRoutePoints)
            soundEffects.play(SoundCue.SUCCESS_SAVE)
            transient.value = transient.value.copy(
                importPreview = null,
                statusFeedback = feedback("Synced ${preview.bundle.scopeLabel} successfully", FeedbackTone.SUCCESS),
                visualBurst = nextBurst(FeedbackTone.SUCCESS)
            )
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        val resolver = getApplication<Application>().contentResolver
        return resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    }
}
