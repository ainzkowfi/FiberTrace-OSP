package com.example.viewmodel

import android.app.Application
import android.graphics.PointF
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.data.db.DefaultAgusanDelSurMap
import com.example.data.db.RepairLogEntity
import com.example.data.db.RepairType
import com.example.data.db.UserSettings
import com.example.geo.CorridorAnalysisResult
import com.example.geo.CorridorCandidate
import com.example.geo.CorridorEngine
import com.example.geo.GeoMath
import com.example.geo.LatLngPoint
import com.example.location.GpsTelemetry
import com.example.location.OfflineLocationTracker
import com.example.map.LocalPmTilesServer
import com.example.map.MapCameraCommand
import com.example.sync.ConflictDetector
import com.example.sync.ConflictResolutionChoice
import com.example.sync.ImportPreview
import com.example.sync.MultiFrameQrAssembler
import com.example.sync.QrPacketSet
import com.example.sync.QrScanProgress
import com.example.sync.QrSyncEngine
import com.example.sync.SyncBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.abs

enum class MapInteractionMode {
    IDLE,
    DRAWING,
    EDIT_ROUTE,
    EDIT_PIN,
    REPAIR_PICK,
    OTDR_LOCATE
}

enum class DrawingInputMode {
    MANUAL,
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
    val lastGpsDropPoint: LatLngPoint? = null,
    val lastGpsDropBearing: Double? = null
) {
    val physicalMeters: Double get() = GeoMath.polylineLengthMeters(vertices)
    val opticalMeters: Double get() = GeoMath.physicalToOpticalMeters(physicalMeters, slackPercent)
}

data class RouteEditSession(
    val route: FiberRouteEntity,
    val vertices: List<LatLngPoint>,
    val selectedVertexIndex: Int? = null
) {
    val physicalMeters: Double get() = GeoMath.polylineLengthMeters(vertices)
}

data class PinEditSession(
    val pin: AssetPinEntity
)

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
    val suspectRepairUuids: Set<String>
)

data class AnchorBubbleState(
    val tapPoint: LatLngPoint,
    val screenPoint: PointF,
    val candidates: List<CorridorCandidate>
)

sealed interface DeleteConfirmTarget {
    data class Route(val uuid: String, val label: String) : DeleteConfirmTarget
    data class Pin(val uuid: String, val label: String) : DeleteConfirmTarget
    data class Repair(val uuid: String, val label: String) : DeleteConfirmTarget
}

data class PendingPinPlacement(
    val latitude: Double,
    val longitude: Double,
    val snappedRouteUuid: String?,
    val snappedRouteName: String?,
    val chainageMeters: Double
)

data class MainUiState(
    val settings: UserSettings = UserSettings(),
    val pmtilesHttpUrl: String? = null,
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
    val routeEditSession: RouteEditSession? = null,
    val pinEditSession: PinEditSession? = null,
    val repairPickSession: RepairPickSession? = null,
    val otdrSession: OtdrSession? = null,
    val gpsTelemetry: GpsTelemetry = GpsTelemetry(),
    val cameraCenter: LatLngPoint = LatLngPoint(DefaultAgusanDelSurMap.centerLat, DefaultAgusanDelSurMap.centerLng),
    val cameraZoom: Double = 9.5,
    val cameraCommand: MapCameraCommand? = null,
    val showRouteSetupDialog: Boolean = false,
    val showPlantManagerSheet: Boolean = false,
    val showMapSettingsSheet: Boolean = false,
    val showOtdrSetupSheet: Boolean = false,
    val repairHistoryRouteUuid: String? = null,
    val pendingPinPlacement: PendingPinPlacement? = null,
    val deleteConfirmTarget: DeleteConfirmTarget? = null,
    val activeQrExportPackets: QrPacketSet? = null,
    val activeQrExportTitle: String = "",
    val activeQrExportBundle: SyncBundle? = null,
    val showQrScanner: Boolean = false,
    val qrScanProgress: QrScanProgress = QrScanProgress(),
    val importPreview: ImportPreview? = null,
    val statusBannerMessage: String? = null
)

class FiberPlantViewModel(application: Application) : AndroidViewModel(application) {

    private val db: AppDatabase = DatabaseProvider.get(application)
    private val repository = FiberPlantRepository(db.fiberDao())
    private val preferencesRepository = PreferencesRepository(application)
    private val locationTracker = OfflineLocationTracker(application)
    private val pmtilesServer = LocalPmTilesServer(application)
    private val qrAssembler = MultiFrameQrAssembler()

    private var cameraCmdCounter = 1L
    private var lastLoadedMapId: String? = null

    private data class TransientState(
        val mode: MapInteractionMode = MapInteractionMode.IDLE,
        val pmtilesHttpUrl: String? = null,
        val selectedRouteUuid: String? = null,
        val selectedPin: AssetPinEntity? = null,
        val selectedRepair: RepairLogEntity? = null,
        val anchorBubble: AnchorBubbleState? = null,
        val drawingSession: DrawingSession? = null,
        val routeEditSession: RouteEditSession? = null,
        val pinEditSession: PinEditSession? = null,
        val repairPickSession: RepairPickSession? = null,
        val otdrSession: OtdrSession? = null,
        val cameraCenter: LatLngPoint = LatLngPoint(DefaultAgusanDelSurMap.centerLat, DefaultAgusanDelSurMap.centerLng),
        val cameraZoom: Double = 9.5,
        val cameraCommand: MapCameraCommand? = null,
        val showRouteSetupDialog: Boolean = false,
        val showPlantManagerSheet: Boolean = false,
        val showMapSettingsSheet: Boolean = false,
        val showOtdrSetupSheet: Boolean = false,
        val repairHistoryRouteUuid: String? = null,
        val pendingPinPlacement: PendingPinPlacement? = null,
        val deleteConfirmTarget: DeleteConfirmTarget? = null,
        val activeQrExportPackets: QrPacketSet? = null,
        val activeQrExportTitle: String = "",
        val activeQrExportBundle: SyncBundle? = null,
        val showQrScanner: Boolean = false,
        val qrScanProgress: QrScanProgress = QrScanProgress(),
        val importPreview: ImportPreview? = null,
        val statusBannerMessage: String? = null
    )

    private val transient = MutableStateFlow(TransientState())

    val uiState: StateFlow<MainUiState> = combine(
        preferencesRepository.settingsFlow,
        repository.activeRoutesWithDetails,
        repository.activePins,
        repository.activeRepairs,
        combine(locationTracker.telemetry, transient) { gps, t -> gps to t }
    ) { settings, routes, pins, repairs, (gps, t) ->
        val visibleRoutes = routes.filter { it.route.isVisible }
        val corridorAnalysis = CorridorEngine.analyzeCorridors(visibleRoutes)
        MainUiState(
            settings = settings,
            pmtilesHttpUrl = t.pmtilesHttpUrl,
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
            routeEditSession = t.routeEditSession,
            pinEditSession = t.pinEditSession,
            repairPickSession = t.repairPickSession,
            otdrSession = t.otdrSession,
            gpsTelemetry = gps,
            cameraCenter = t.cameraCenter,
            cameraZoom = t.cameraZoom,
            cameraCommand = t.cameraCommand,
            showRouteSetupDialog = t.showRouteSetupDialog,
            showPlantManagerSheet = t.showPlantManagerSheet,
            showMapSettingsSheet = t.showMapSettingsSheet,
            showOtdrSetupSheet = t.showOtdrSetupSheet,
            repairHistoryRouteUuid = t.repairHistoryRouteUuid,
            pendingPinPlacement = t.pendingPinPlacement,
            deleteConfirmTarget = t.deleteConfirmTarget,
            activeQrExportPackets = t.activeQrExportPackets,
            activeQrExportTitle = t.activeQrExportTitle,
            activeQrExportBundle = t.activeQrExportBundle,
            showQrScanner = t.showQrScanner,
            qrScanProgress = t.qrScanProgress,
            importPreview = t.importPreview,
            statusBannerMessage = t.statusBannerMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState()
    )

    init {
        viewModelScope.launch {
            preferencesRepository.settingsFlow.collect { settings ->
                val activeMap = settings.activeMap
                if (activeMap.id != lastLoadedMapId) {
                    lastLoadedMapId = activeMap.id
                    mountOfflineMap(activeMap, moveCameraToBounds = false)
                }
            }
        }
        viewModelScope.launch {
            locationTracker.telemetry.collect { gps ->
                handleGpsDriveUpdate(gps)
            }
        }
    }

    fun onLocationPermissionGranted() {
        locationTracker.start()
    }

    override fun onCleared() {
        super.onCleared()
        locationTracker.stop()
        pmtilesServer.stop()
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
            }.onFailure { err ->
                transient.value = transient.value.copy(
                    statusBannerMessage = "PMTiles import failed: ${err.message ?: "Invalid file"}"
                )
            }
        }
    }

    fun selectOfflineMap(entry: OfflineMapEntry) {
        viewModelScope.launch {
            lastLoadedMapId = entry.id
            preferencesRepository.setActiveMap(entry.id)
            mountOfflineMap(entry, moveCameraToBounds = true)
        }
    }

    fun deleteOfflineMap(entry: OfflineMapEntry) {
        viewModelScope.launch {
            val currentCount = uiState.value.settings.offlineMaps.size
            if (currentCount <= 1) {
                transient.value = transient.value.copy(
                    statusBannerMessage = "Cannot delete the last offline map"
                )
                return@launch
            }
            val nextActive = preferencesRepository.deleteMapIfAllowed(entry.id) ?: return@launch
            if (nextActive.id != lastLoadedMapId) {
                lastLoadedMapId = nextActive.id
                mountOfflineMap(nextActive, moveCameraToBounds = true)
            }
            transient.value = transient.value.copy(
                statusBannerMessage = "Removed ${entry.name}"
            )
        }
    }

    private suspend fun mountOfflineMap(entry: OfflineMapEntry, moveCameraToBounds: Boolean) {
        runCatching {
            val routeToken = "${entry.id}_${System.currentTimeMillis()}.pmtiles"
            val meta = when (entry.sourceType) {
                OfflineMapSourceType.ASSET -> pmtilesServer.startWithAsset(entry.uriOrAssetPath, routeToken)
                OfflineMapSourceType.SAF_URI -> pmtilesServer.startWithUri(Uri.parse(entry.uriOrAssetPath), routeToken)
            }
            val httpUrl = pmtilesServer.getActivePmtilesUrl()
            transient.value = transient.value.copy(
                pmtilesHttpUrl = httpUrl,
                statusBannerMessage = "Loaded map: ${entry.name}"
            )
            if (moveCameraToBounds && abs(meta.centerLat) > 0.001 && abs(meta.centerLng) > 0.001) {
                issueCameraMove(meta.centerLat, meta.centerLng, meta.centerZoom.toDouble())
            }
        }.onFailure { err ->
            transient.value = transient.value.copy(
                statusBannerMessage = "PMTiles load failed: ${err.message ?: "Invalid file"}"
            )
        }
    }

    fun setMapStyleMode(mode: MapStyleMode) {
        viewModelScope.launch { preferencesRepository.setMapStyleMode(mode) }
    }

    fun setLabelDensity(density: LabelDensity) {
        viewModelScope.launch { preferencesRepository.setLabelDensity(density) }
    }

    fun setTechnicianName(name: String) {
        viewModelScope.launch { preferencesRepository.setTechnicianName(name) }
    }

    fun onCameraCenterChanged(center: LatLngPoint, zoom: Double) {
        transient.value = transient.value.copy(cameraCenter = center, cameraZoom = zoom)
        viewModelScope.launch {
            preferencesRepository.setLastCamera(center.latitude, center.longitude, zoom)
        }
    }

    fun centerOnGps() {
        val gps = uiState.value.gpsTelemetry
        if (gps.latitude != null && gps.longitude != null) {
            issueCameraMove(gps.latitude, gps.longitude, 16.5)
        } else {
            transient.value = transient.value.copy(statusBannerMessage = "Waiting for GPS satellite fix...")
        }
    }

    fun focusOnRoute(routeDetails: FiberRouteWithDetails) {
        val first = routeDetails.vertices.firstOrNull() ?: return
        issueCameraMove(first.latitude, first.longitude, 15.8)
        transient.value = transient.value.copy(
            selectedRouteUuid = routeDetails.route.uuid,
            selectedPin = null,
            selectedRepair = null,
            anchorBubble = null,
            showPlantManagerSheet = false
        )
    }

    private fun issueCameraMove(lat: Double, lng: Double, zoom: Double? = null) {
        cameraCmdCounter++
        transient.value = transient.value.copy(
            cameraCommand = MapCameraCommand(cameraCmdCounter, lat, lng, zoom)
        )
    }

    fun dismissBanner() {
        transient.value = transient.value.copy(statusBannerMessage = null)
    }

    // --- Dialog / Sheet Toggles ---

    fun openRouteSetupDialog() {
        transient.value = transient.value.copy(showRouteSetupDialog = true, anchorBubble = null)
    }

    fun dismissRouteSetupDialog() {
        transient.value = transient.value.copy(showRouteSetupDialog = false)
    }

    fun setShowPlantManager(show: Boolean) {
        transient.value = transient.value.copy(showPlantManagerSheet = show)
    }

    fun setShowMapSettings(show: Boolean) {
        transient.value = transient.value.copy(showMapSettingsSheet = show)
    }

    fun setShowOtdrSetup(show: Boolean) {
        transient.value = transient.value.copy(showOtdrSetupSheet = show)
    }

    fun openRepairHistory(routeUuid: String?) {
        transient.value = transient.value.copy(repairHistoryRouteUuid = routeUuid)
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
        transient.value = transient.value.copy(
            mode = MapInteractionMode.DRAWING,
            showRouteSetupDialog = false,
            selectedRouteUuid = null,
            selectedPin = null,
            selectedRepair = null,
            anchorBubble = null,
            drawingSession = DrawingSession(
                name = cleanName,
                coreCount = coreCount,
                colorHex = colorHex,
                slackPercent = slackPercent.coerceIn(0.0, 25.0),
                inputMode = inputMode
            ),
            statusBannerMessage = if (inputMode == DrawingInputMode.MANUAL) {
                "Tap map or Drop Dot button to place poles"
            } else {
                "GPS Drive Recording active (10m / 15° auto-dot)"
            }
        )
    }

    fun switchDrawingInputMode(inputMode: DrawingInputMode) {
        val session = transient.value.drawingSession ?: return
        transient.value = transient.value.copy(
            drawingSession = session.copy(inputMode = inputMode),
            statusBannerMessage = if (inputMode == DrawingInputMode.GPS_DRIVE) {
                "Switched to GPS Drive Auto-Record"
            } else {
                "Switched to Manual Dot Placement"
            }
        )
    }

    fun toggleGpsDrivePause() {
        val session = transient.value.drawingSession ?: return
        transient.value = transient.value.copy(
            drawingSession = session.copy(gpsPaused = !session.gpsPaused)
        )
    }

    fun dropDotAtCrosshair() {
        val center = transient.value.cameraCenter
        appendDrawingVertex(center)
    }

    fun dropDotAtGps() {
        val gps = uiState.value.gpsTelemetry
        if (gps.latitude != null && gps.longitude != null) {
            appendDrawingVertex(LatLngPoint(gps.latitude, gps.longitude))
        } else {
            transient.value = transient.value.copy(statusBannerMessage = "No GPS fix available")
        }
    }

    private fun handleGpsDriveUpdate(gps: GpsTelemetry) {
        val t = transient.value
        if (t.mode != MapInteractionMode.DRAWING) return
        val session = t.drawingSession ?: return
        if (session.inputMode != DrawingInputMode.GPS_DRIVE || session.gpsPaused) return
        val lat = gps.latitude ?: return
        val lng = gps.longitude ?: return
        val currentPt = LatLngPoint(lat, lng)

        val lastPt = session.lastGpsDropPoint
        if (lastPt == null) {
            transient.value = t.copy(
                drawingSession = session.copy(
                    vertices = session.vertices + currentPt,
                    redoStack = emptyList(),
                    lastGpsDropPoint = currentPt,
                    lastGpsDropBearing = gps.effectiveBearing.toDouble()
                )
            )
            return
        }

        val dist = GeoMath.haversineMeters(lastPt, currentPt)
        val newBearing = GeoMath.bearingDegrees(lastPt, currentPt)
        val bearingDelta = session.lastGpsDropBearing?.let { GeoMath.angleDiffDegrees(it, newBearing) } ?: 0.0

        if (dist >= 10.0 || (dist >= 3.0 && bearingDelta > 15.0)) {
            transient.value = t.copy(
                drawingSession = session.copy(
                    vertices = session.vertices + currentPt,
                    redoStack = emptyList(),
                    lastGpsDropPoint = currentPt,
                    lastGpsDropBearing = newBearing
                )
            )
        }
    }

    private fun appendDrawingVertex(pt: LatLngPoint) {
        val session = transient.value.drawingSession ?: return
        transient.value = transient.value.copy(
            drawingSession = session.copy(
                vertices = session.vertices + pt,
                redoStack = emptyList()
            )
        )
    }

    fun undoDrawingDot() {
        val session = transient.value.drawingSession ?: return
        if (session.vertices.isEmpty()) return
        val removed = session.vertices.last()
        transient.value = transient.value.copy(
            drawingSession = session.copy(
                vertices = session.vertices.dropLast(1),
                redoStack = session.redoStack + removed
            )
        )
    }

    fun redoDrawingDot() {
        val session = transient.value.drawingSession ?: return
        if (session.redoStack.isEmpty()) return
        val restored = session.redoStack.last()
        transient.value = transient.value.copy(
            drawingSession = session.copy(
                vertices = session.vertices + restored,
                redoStack = session.redoStack.dropLast(1)
            )
        )
    }

    fun saveDrawingRoute() {
        val session = transient.value.drawingSession ?: return
        if (session.vertices.size < 2) {
            transient.value = transient.value.copy(statusBannerMessage = "Place at least 2 dots to save route")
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
            transient.value = transient.value.copy(
                mode = MapInteractionMode.IDLE,
                drawingSession = null,
                selectedRouteUuid = route.uuid,
                statusBannerMessage = "Saved ${route.name} (${GeoMath.formatCompactMeters(route.totalPhysicalMeters)})"
            )
        }
    }

    fun cancelDrawingRoute() {
        transient.value = transient.value.copy(
            mode = MapInteractionMode.IDLE,
            drawingSession = null
        )
    }

    // --- Map Tap Handling ---

    fun onMapTap(tap: LatLngPoint, screenPoint: PointF) {
        val state = uiState.value
        when (state.mode) {
            MapInteractionMode.IDLE -> handleIdleMapTap(tap, screenPoint, state)
            MapInteractionMode.DRAWING -> handleDrawingMapTap(tap)
            MapInteractionMode.EDIT_ROUTE -> handleEditRouteTap(tap)
            MapInteractionMode.EDIT_PIN -> handleEditPinTap(tap)
            MapInteractionMode.REPAIR_PICK -> handleRepairPickTap(tap)
            MapInteractionMode.OTDR_LOCATE -> {
                // During OTDR Locate, map taps remain non-destructive; allow tapping nearby repairs/pins? Keep isolated!
            }
        }
    }

    private fun handleIdleMapTap(tap: LatLngPoint, screenPoint: PointF, state: MainUiState) {
        // Dynamic tap tolerance scaled slightly by zoom
        val tapToleranceMeters = (45.0 * (15.0 / state.cameraZoom.coerceIn(10.0, 19.0))).coerceIn(18.0, 90.0)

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

    /**
     * Strict "Last-Dot Only" Tap-Undo Rule:
     * Only the most recently placed dot (orderIndex == lastIndex) responds to a map tap as Undo.
     * Tapping any earlier dot (0 to N-2) is strictly ignored during drawing.
     */
    private fun handleDrawingMapTap(tap: LatLngPoint) {
        val session = transient.value.drawingSession ?: return
        if (session.inputMode != DrawingInputMode.MANUAL) return

        val hitRadius = (24.0 * (15.5 / transient.value.cameraZoom.coerceIn(10.0, 19.0))).coerceIn(10.0, 50.0)
        val verts = session.vertices
        if (verts.isNotEmpty()) {
            val lastIdx = verts.lastIndex
            val distToLast = GeoMath.haversineMeters(tap, verts[lastIdx])
            if (distToLast <= hitRadius) {
                undoDrawingDot()
                return
            }
            // Strictly ignore taps on any earlier vertex (0 .. lastIndex - 1)
            val tappedEarlier = (0 until lastIdx).any { idx ->
                GeoMath.haversineMeters(tap, verts[idx]) <= hitRadius
            }
            if (tappedEarlier) {
                transient.value = transient.value.copy(
                    statusBannerMessage = "Earlier pole locked — only last dot can tap-undo"
                )
                return
            }
        }
        appendDrawingVertex(tap)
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

    // --- Isolated Edit Mode ---

    fun startEditRoute(details: FiberRouteWithDetails) {
        transient.value = transient.value.copy(
            mode = MapInteractionMode.EDIT_ROUTE,
            selectedRouteUuid = details.route.uuid,
            selectedPin = null,
            selectedRepair = null,
            anchorBubble = null,
            showPlantManagerSheet = false,
            routeEditSession = RouteEditSession(
                route = details.route,
                vertices = details.vertices.map { LatLngPoint(it.latitude, it.longitude) },
                selectedVertexIndex = null
            ),
            statusBannerMessage = "Isolated Edit: tap dot to select, tap + midpoint to insert"
        )
    }

    private fun handleEditRouteTap(tap: LatLngPoint) {
        val edit = transient.value.routeEditSession ?: return
        val hitRadius = (24.0 * (15.5 / transient.value.cameraZoom.coerceIn(10.0, 19.0))).coerceIn(10.0, 50.0)

        // 1. Check if tapping an existing vertex dot
        val vertexIdx = edit.vertices.indexOfFirst { GeoMath.haversineMeters(tap, it) <= hitRadius }
        if (vertexIdx >= 0) {
            val newSel = if (edit.selectedVertexIndex == vertexIdx) null else vertexIdx
            transient.value = transient.value.copy(
                routeEditSession = edit.copy(selectedVertexIndex = newSel)
            )
            return
        }

        // 2. If a vertex is selected, tapping map moves that vertex there
        if (edit.selectedVertexIndex != null) {
            val updated = edit.vertices.toMutableList()
            updated[edit.selectedVertexIndex] = tap
            transient.value = transient.value.copy(
                routeEditSession = edit.copy(vertices = updated)
            )
            return
        }

        // 3. Check if tapping a midpoint '+' dot to insert a new vertex
        for (i in 0 until edit.vertices.lastIndex) {
            val mid = LatLngPoint(
                (edit.vertices[i].latitude + edit.vertices[i + 1].latitude) / 2.0,
                (edit.vertices[i].longitude + edit.vertices[i + 1].longitude) / 2.0
            )
            if (GeoMath.haversineMeters(tap, mid) <= hitRadius) {
                val updated = edit.vertices.toMutableList()
                updated.add(i + 1, mid)
                transient.value = transient.value.copy(
                    routeEditSession = edit.copy(
                        vertices = updated,
                        selectedVertexIndex = i + 1
                    ),
                    statusBannerMessage = "Inserted midpoint vertex #${i + 2}"
                )
                return
            }
        }
    }

    fun moveSelectedEditVertexToCrosshair() {
        val edit = transient.value.routeEditSession ?: return
        val idx = edit.selectedVertexIndex ?: return
        val updated = edit.vertices.toMutableList()
        updated[idx] = transient.value.cameraCenter
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(vertices = updated)
        )
    }

    fun deleteSelectedEditVertex() {
        val edit = transient.value.routeEditSession ?: return
        val idx = edit.selectedVertexIndex ?: return
        if (edit.vertices.size <= 2) {
            transient.value = transient.value.copy(statusBannerMessage = "Route must keep at least 2 dots")
            return
        }
        val updated = edit.vertices.toMutableList().apply { removeAt(idx) }
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(vertices = updated, selectedVertexIndex = null)
        )
    }

    fun flipEditRouteOrigin() {
        val edit = transient.value.routeEditSession ?: return
        transient.value = transient.value.copy(
            routeEditSession = edit.copy(
                vertices = edit.vertices.reversed(),
                selectedVertexIndex = null
            ),
            statusBannerMessage = "Flipped 0m origin direction"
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
            transient.value = transient.value.copy(
                mode = MapInteractionMode.IDLE,
                routeEditSession = null,
                selectedRouteUuid = updatedRoute.uuid,
                statusBannerMessage = "Updated ${updatedRoute.name}"
            )
        }
    }

    fun cancelEditRoute() {
        transient.value = transient.value.copy(
            mode = MapInteractionMode.IDLE,
            routeEditSession = null
        )
    }

    // --- Asset Pin Placement & Isolated Pin Edit ---

    fun startAddAssetPinAtCrosshair() {
        val center = transient.value.cameraCenter
        val visibleRoutes = uiState.value.routes.filter { it.route.isVisible }
        val snap = CorridorEngine.queryRoutesAtPoint(center, visibleRoutes, maxRadiusMeters = 50.0).firstOrNull()
        transient.value = transient.value.copy(
            pendingPinPlacement = PendingPinPlacement(
                latitude = snap?.snap?.snappedPoint?.latitude ?: center.latitude,
                longitude = snap?.snap?.snappedPoint?.longitude ?: center.longitude,
                snappedRouteUuid = snap?.routeWithDetails?.route?.uuid,
                snappedRouteName = snap?.routeWithDetails?.route?.name,
                chainageMeters = snap?.snap?.chainageMeters ?: 0.0
            ),
            anchorBubble = null
        )
    }

    fun dismissPendingPinPlacement() {
        transient.value = transient.value.copy(pendingPinPlacement = null)
    }

    fun saveNewAssetPin(assetType: AssetType, label: String, notes: String) {
        val pending = transient.value.pendingPinPlacement ?: return
        val tech = uiState.value.settings.technicianName
        val cleanLabel = label.trim().ifEmpty { "${assetType.shortCode}-${(10..99).random()}" }
        val pin = AssetPinEntity(
            uuid = UUID.randomUUID().toString(),
            routeUuid = pending.snappedRouteUuid,
            assetType = assetType.name,
            label = cleanLabel,
            chainageMeters = pending.chainageMeters,
            latitude = pending.latitude,
            longitude = pending.longitude,
            notes = notes.trim(),
            isVisible = true,
            updatedAt = System.currentTimeMillis(),
            updatedBy = tech,
            isDeleted = false
        )
        viewModelScope.launch {
            repository.upsertPin(pin)
            transient.value = transient.value.copy(
                pendingPinPlacement = null,
                selectedPin = pin,
                statusBannerMessage = "Saved ${assetType.shortCode} pin: $cleanLabel"
            )
        }
    }

    fun startEditPin(pin: AssetPinEntity) {
        transient.value = transient.value.copy(
            mode = MapInteractionMode.EDIT_PIN,
            selectedPin = pin,
            selectedRouteUuid = pin.routeUuid,
            selectedRepair = null,
            showPlantManagerSheet = false,
            pinEditSession = PinEditSession(pin),
            statusBannerMessage = "Tap map or Move Pin Here to reposition ${pin.label}"
        )
    }

    private fun handleEditPinTap(tap: LatLngPoint) {
        repositionEditingPin(tap)
    }

    fun moveEditingPinToCrosshair() {
        repositionEditingPin(transient.value.cameraCenter)
    }

    private fun repositionEditingPin(target: LatLngPoint) {
        val session = transient.value.pinEditSession ?: return
        val visibleRoutes = uiState.value.routes.filter { it.route.isVisible }
        val snap = CorridorEngine.queryRoutesAtPoint(target, visibleRoutes, maxRadiusMeters = 50.0).firstOrNull()
        val updated = session.pin.copy(
            latitude = snap?.snap?.snappedPoint?.latitude ?: target.latitude,
            longitude = snap?.snap?.snappedPoint?.longitude ?: target.longitude,
            routeUuid = snap?.routeWithDetails?.route?.uuid ?: session.pin.routeUuid,
            chainageMeters = snap?.snap?.chainageMeters ?: session.pin.chainageMeters
        )
        transient.value = transient.value.copy(
            pinEditSession = session.copy(pin = updated),
            selectedPin = updated
        )
    }

    fun saveEditPin(label: String, notes: String) {
        val session = transient.value.pinEditSession ?: return
        val tech = uiState.value.settings.technicianName
        val saved = session.pin.copy(
            label = label.trim().ifEmpty { session.pin.label },
            notes = notes.trim(),
            updatedAt = System.currentTimeMillis(),
            updatedBy = tech
        )
        viewModelScope.launch {
            repository.upsertPin(saved)
            transient.value = transient.value.copy(
                mode = MapInteractionMode.IDLE,
                pinEditSession = null,
                selectedPin = saved,
                statusBannerMessage = "Updated ${saved.label}"
            )
        }
    }

    fun cancelEditPin() {
        transient.value = transient.value.copy(
            mode = MapInteractionMode.IDLE,
            pinEditSession = null
        )
    }

    // --- Soft Delete with Confirmation ---

    fun requestDeleteRoute(route: FiberRouteEntity) {
        transient.value = transient.value.copy(
            deleteConfirmTarget = DeleteConfirmTarget.Route(route.uuid, route.name)
        )
    }

    fun requestDeletePin(pin: AssetPinEntity) {
        transient.value = transient.value.copy(
            deleteConfirmTarget = DeleteConfirmTarget.Pin(pin.uuid, pin.label)
        )
    }

    fun requestDeleteRepair(repair: RepairLogEntity) {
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
                    transient.value = transient.value.copy(
                        deleteConfirmTarget = null,
                        selectedRouteUuid = if (transient.value.selectedRouteUuid == target.uuid) null else transient.value.selectedRouteUuid,
                        statusBannerMessage = "Deleted route ${target.label}"
                    )
                }
                is DeleteConfirmTarget.Pin -> {
                    repository.softDeletePin(target.uuid, tech)
                    transient.value = transient.value.copy(
                        deleteConfirmTarget = null,
                        selectedPin = null,
                        statusBannerMessage = "Deleted pin ${target.label}"
                    )
                }
                is DeleteConfirmTarget.Repair -> {
                    repository.softDeleteRepair(target.uuid, tech)
                    transient.value = transient.value.copy(
                        deleteConfirmTarget = null,
                        selectedRepair = null,
                        statusBannerMessage = "Deleted repair log"
                    )
                }
            }
        }
    }

    // --- Magnetic Snap-to-Fiber & Repair Logging ---

    fun startRepairPickMode(repairType: RepairType = RepairType.POINT_SPLICE) {
        transient.value = transient.value.copy(
            mode = MapInteractionMode.REPAIR_PICK,
            selectedPin = null,
            selectedRepair = null,
            anchorBubble = null,
            repairPickSession = RepairPickSession(repairType = repairType),
            statusBannerMessage = "Tap fiber (50m magnetic snap) or use Crosshair/GPS"
        )
    }

    fun setRepairPickType(repairType: RepairType) {
        val session = transient.value.repairPickSession ?: return
        transient.value = transient.value.copy(
            repairPickSession = RepairPickSession(repairType = repairType)
        )
    }

    fun snapRepairAtCrosshair() {
        handleRepairPickTap(transient.value.cameraCenter)
    }

    fun snapRepairAtGps() {
        val gps = uiState.value.gpsTelemetry
        if (gps.latitude != null && gps.longitude != null) {
            handleRepairPickTap(LatLngPoint(gps.latitude, gps.longitude))
        } else {
            transient.value = transient.value.copy(statusBannerMessage = "Waiting for GPS fix")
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
            transient.value = transient.value.copy(
                statusBannerMessage = "No visible fiber within 50m snap radius"
            )
            return
        }

        if (candidates.size > 1 && session.pointA == null) {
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
                )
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
                    statusBannerMessage = "Point A locked @ ${GeoMath.formatCompactMeters(anchor.chainageMeters)} — now pick Point B"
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
                    )
                )
            }
        }
    }

    fun saveRepairLog(
        cause: String,
        hardwareUsed: String,
        otdrLossDb: Double,
        notes: String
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
            isDeleted = false
        )

        viewModelScope.launch {
            repository.upsertRepair(repair)
            transient.value = transient.value.copy(
                mode = MapInteractionMode.IDLE,
                repairPickSession = null,
                otdrSession = null,
                selectedRouteUuid = pA.routeWithDetails.route.uuid,
                selectedRepair = repair,
                statusBannerMessage = "Logged ${session.repairType.label}"
            )
        }
    }

    fun cancelRepairPick() {
        transient.value = transient.value.copy(
            mode = MapInteractionMode.IDLE,
            repairPickSession = null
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
            transient.value = transient.value.copy(statusBannerMessage = "Route needs at least 2 vertices")
            return
        }
        val netOpticalMeters = (enteredDistanceMeters - launchCableOffsetMeters).coerceAtLeast(0.0)
        val netPhysicalMeters = GeoMath.opticalToPhysicalMeters(netOpticalMeters, slackPercent)
        val totalPhysical = GeoMath.polylineLengthMeters(pts)

        val (originChainage, targetPhysicalFromStart) = when (originMode) {
            OtdrOriginMode.START_TO_END -> 0.0 to netPhysicalMeters.coerceIn(0.0, totalPhysical)
            OtdrOriginMode.END_TO_START -> totalPhysical to (totalPhysical - netPhysicalMeters).coerceIn(0.0, totalPhysical)
            OtdrOriginMode.FROM_PIN -> {
                val pinC = originPin?.chainageMeters ?: 0.0
                pinC to (pinC + netPhysicalMeters).coerceIn(0.0, totalPhysical)
            }
        }

        val interpolated = GeoMath.interpolateAtDistance(pts, targetPhysicalFromStart) ?: return
        val suspectIds = uiState.value.repairs
            .filter { it.routeUuid == route.route.uuid }
            .filter { repair ->
                abs(repair.startChainageMeters - targetPhysicalFromStart) <= 100.0 ||
                    (repair.endChainageMeters != null && abs(repair.endChainageMeters - targetPhysicalFromStart) <= 100.0)
            }
            .map { it.uuid }
            .toSet()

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
                suspectRepairUuids = suspectIds
            ),
            statusBannerMessage = if (suspectIds.isNotEmpty()) {
                "OTDR Target locked — ${suspectIds.size} historical repair(s) within 100m!"
            } else {
                "OTDR Target locked @ ${GeoMath.formatCompactMeters(targetPhysicalFromStart)}"
            }
        )
        issueCameraMove(interpolated.point.latitude, interpolated.point.longitude, 16.5)
    }

    fun logRepairAtOtdrFault() {
        val otdr = transient.value.otdrSession ?: return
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
        transient.value = transient.value.copy(
            mode = MapInteractionMode.IDLE,
            otdrSession = null,
            selectedRouteUuid = null
        )
    }

    // --- QR Sync & File Export / Import ---

    fun exportFullPlantQr() {
        viewModelScope.launch {
            val bundle = withContext(Dispatchers.IO) {
                SyncBundle(
                    exportedAt = System.currentTimeMillis(),
                    exportedBy = uiState.value.settings.technicianName,
                    scopeLabel = "Full Fiber Plant",
                    routes = repository.getAllRoutesIncludingDeleted(),
                    vertices = repository.getAllVerticesOnce(),
                    pins = repository.getAllPinsIncludingDeleted(),
                    repairs = repository.getAllRepairsIncludingDeleted()
                )
            }
            val packets = QrSyncEngine.encodeToQrPackets(bundle)
            transient.value = transient.value.copy(
                activeQrExportPackets = packets,
                activeQrExportTitle = "Full Fiber Plant Sync",
                activeQrExportBundle = bundle
            )
        }
    }

    fun exportSingleRouteQr(details: FiberRouteWithDetails) {
        viewModelScope.launch {
            val pins = uiState.value.pins.filter { it.routeUuid == details.route.uuid }
            val repairs = uiState.value.repairs.filter { it.routeUuid == details.route.uuid }
            val bundle = SyncBundle(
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
                transient.value = transient.value.copy(
                    statusBannerMessage = "Exported .wisp sync file"
                )
            }.onFailure { err ->
                transient.value = transient.value.copy(
                    statusBannerMessage = "File export failed: ${err.message}"
                )
            }
        }
    }

    fun openQrScanner() {
        qrAssembler.reset()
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
        val completed = progress.completedBundle
        if (completed != null) {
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
            val bundle = json?.let { QrSyncEngine.fromJson(it) }
            if (bundle == null) {
                transient.value = transient.value.copy(
                    statusBannerMessage = "Invalid .wisp / .json sync file"
                )
            } else {
                transient.value = transient.value.copy(showQrScanner = false)
                prepareImportPreview(bundle)
            }
        }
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
        transient.value = transient.value.copy(importPreview = null)
    }

    fun confirmAndApplyImport() {
        val preview = transient.value.importPreview ?: return
        val tech = uiState.value.settings.technicianName
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val (routesToSave, pinsToSave, repairsToSave) =
                    ConflictDetector.resolveConflictsAndBuildMutations(preview, tech)
                repository.applySyncImport(routesToSave, pinsToSave, repairsToSave)
            }
            transient.value = transient.value.copy(
                importPreview = null,
                statusBannerMessage = "Synced ${preview.bundle.scopeLabel} successfully"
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
