package com.example.map

import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.db.AssetPinEntity
import com.example.data.db.AssetType
import com.example.data.db.FiberRouteWithDetails
import com.example.data.db.LabelDensity
import com.example.data.db.MapStyleMode
import com.example.data.db.RepairLogEntity
import com.example.data.db.RepairType
import com.example.data.db.ServiceAreaBounds
import com.example.data.db.ServiceAreaConfig
import com.example.geo.CorridorAnalysisResult
import com.example.geo.GeoMath
import com.example.geo.LatLngPoint
import com.example.location.GpsTelemetry
import com.example.ui.components.AssetPinVisuals
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.module.http.HttpRequestUtil
import org.maplibre.android.net.ConnectivityReceiver
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.TransitionOptions
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillOpacity
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconOpacity
import org.maplibre.android.style.layers.PropertyFactory.iconRotate
import org.maplibre.android.style.layers.PropertyFactory.iconRotationAlignment
import org.maplibre.android.style.layers.PropertyFactory.iconSize
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.textAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textField
import org.maplibre.android.style.layers.PropertyFactory.textFont
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloWidth
import org.maplibre.android.style.layers.PropertyFactory.textIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.textOffset
import org.maplibre.android.style.layers.PropertyFactory.textOpacity
import org.maplibre.android.style.layers.PropertyFactory.textRadialOffset
import org.maplibre.android.style.layers.PropertyFactory.textSize
import org.maplibre.android.style.layers.PropertyFactory.textVariableAnchor
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.VectorSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.MultiLineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

data class MapCameraCommand(
    val id: Long,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val zoom: Double? = null,
    val zoomDelta: Double? = null,
    val fitBounds: ServiceAreaBounds? = null,
    val animated: Boolean = true
)

data class MapRenderData(
    val routes: List<FiberRouteWithDetails>,
    val corridorAnalysis: CorridorAnalysisResult,
    val pins: List<AssetPinEntity>,
    val repairs: List<RepairLogEntity>,
    val selectedRouteUuid: String?,
    val activeDraftVertices: List<LatLngPoint>,
    val originalDraftVertices: List<LatLngPoint> = emptyList(),
    val draftGhostMoves: List<Pair<LatLngPoint, LatLngPoint>> = emptyList(),
    val activeDraftColorHex: String?,
    val isDrawingMode: Boolean,
    val isCrosshairTargetMode: Boolean = false,
    val isEditRouteMode: Boolean,
    val editSelectedVertexIndex: Int?,
    val showEditMidpoints: Boolean = false,
    val showExtendPulseHalo: Boolean = false,
    val extendFromStartOrigin: Boolean = false,
    val editingPinOriginal: AssetPinEntity? = null,
    val editingPinCandidate: AssetPinEntity? = null,
    val snapTetherStart: LatLngPoint?,
    val snapTetherEnd: LatLngPoint?,
    val otdrFaultPoint: LatLngPoint?,
    val otdrSuspectRepairUuids: Set<String>,
    val gpsTelemetry: GpsTelemetry,
    val showOfflineGrid: Boolean,
    val serviceAreaConfig: ServiceAreaConfig? = null,
    val showServiceAreaOutline: Boolean = false
)

private object LayerIds {
    const val SRC_GRID = "ft-src-grid"
    const val LYR_GRID = "ft-lyr-grid"

    const val SRC_SERVICE_AREA_FILL = "ft-src-service-area-fill"
    const val LYR_SERVICE_AREA_FILL = "ft-lyr-service-area-fill"
    const val SRC_SERVICE_AREA_LINE = "ft-src-service-area-line"
    const val LYR_SERVICE_AREA_LINE = "ft-lyr-service-area-line"
    const val LYR_SERVICE_AREA_LABEL = "ft-lyr-service-area-label"

    const val SRC_REPAIR_SPANS = "ft-src-repair-spans"
    const val LYR_REPAIR_SPANS_GLOW = "ft-lyr-repair-spans-glow"
    const val LYR_REPAIR_SPANS_DASH = "ft-lyr-repair-spans-dash"

    const val SRC_SOLO_CASING = "ft-src-solo-casing"
    const val LYR_SOLO_CASING = "ft-lyr-solo-casing"
    const val SRC_SOLO_LINES = "ft-src-solo-lines"
    const val LYR_SOLO_LINES = "ft-lyr-solo-lines"

    const val SRC_CORRIDOR_CASING = "ft-src-corridor-casing"
    const val LYR_CORRIDOR_CASING = "ft-lyr-corridor-casing"
    const val SRC_CORRIDOR_SEGMENTS = "ft-src-corridor-segments"
    const val LYR_CORRIDOR_SEGMENTS = "ft-lyr-corridor-segments"
    const val SRC_CORRIDOR_JUNCTIONS = "ft-src-corridor-junctions"
    const val LYR_CORRIDOR_JUNCTIONS = "ft-lyr-corridor-junctions"
    const val SRC_CORRIDOR_BADGES = "ft-src-corridor-badges"
    const val LYR_CORRIDOR_BADGE_BG = "ft-lyr-corridor-badge-bg"
    const val LYR_CORRIDOR_BADGE_TXT = "ft-lyr-corridor-badge-txt"

    const val SRC_REPAIR_POINTS = "ft-src-repair-points"
    const val LYR_REPAIR_POINTS = "ft-lyr-repair-points"
    const val LYR_REPAIR_SUSPECT = "ft-lyr-repair-suspect"

    const val SRC_EDIT_GHOST_CONNECTORS = "ft-src-edit-ghost-connectors"
    const val LYR_EDIT_GHOST_CONNECTORS = "ft-lyr-edit-ghost-connectors"
    const val SRC_EDIT_GHOST_DOTS = "ft-src-edit-ghost-dots"
    const val LYR_EDIT_GHOST_DOTS = "ft-lyr-edit-ghost-dots"
    const val SRC_EDIT_GHOST_PIN = "ft-src-edit-ghost-pin"
    const val LYR_EDIT_GHOST_PIN = "ft-lyr-edit-ghost-pin"

    const val SRC_PINS = "ft-src-pins"
    const val LYR_PIN_CIRCLES = "ft-lyr-pin-circles"
    const val LYR_PIN_LABELS = "ft-lyr-pin-labels"

    const val SRC_DRAFT_LINE = "ft-src-draft-line"
    const val LYR_DRAFT_LINE = "ft-lyr-draft-line"
    const val SRC_DRAFT_MIDPOINTS = "ft-src-draft-midpoints"
    const val LYR_DRAFT_MIDPOINTS = "ft-lyr-draft-midpoints"
    const val LYR_DRAFT_MIDPOINTS_PLUS = "ft-lyr-draft-midpoints-plus"
    const val SRC_DRAFT_SELECTION_RING = "ft-src-draft-selection-ring"
    const val LYR_DRAFT_SELECTION_RING = "ft-lyr-draft-selection-ring"
    const val SRC_DRAFT_DOTS = "ft-src-draft-dots"
    const val LYR_DRAFT_DOTS = "ft-lyr-draft-dots"
    const val SRC_TAIL_HALO = "ft-src-tail-halo"
    const val LYR_TAIL_HALO = "ft-lyr-tail-halo"

    const val SRC_SNAP_TETHER = "ft-src-snap-tether"
    const val LYR_SNAP_TETHER = "ft-lyr-snap-tether"

    const val SRC_OTDR_FAULT = "ft-src-otdr-fault"
    const val LYR_OTDR_HALO = "ft-lyr-otdr-halo"
    const val LYR_OTDR_CORE = "ft-lyr-otdr-core"
    const val LYR_OTDR_LABEL = "ft-lyr-otdr-label"

    const val SRC_GPS_PUCK = "ft-src-gps-puck"
    const val LYR_GPS_HALO = "ft-lyr-gps-halo"
    const val LYR_GPS_DOT = "ft-lyr-gps-dot"
}

private val ROAD_RENDER_LAYER_IDS = arrayOf(
    "pm-roads-major",
    "pm-roads-medium",
    "pm-roads-minor",
    "roads-major",
    "roads-minor"
)

class MapRoadFeatureProvider {
    internal var queryFn: ((LatLngPoint, LatLngPoint) -> List<List<LatLngPoint>>)? = null

    fun queryRoadsBetween(a: LatLngPoint, b: LatLngPoint): List<List<LatLngPoint>> =
        queryFn?.invoke(a, b).orEmpty()
}

@Composable
fun MapLibreCanvas(
    modifier: Modifier = Modifier,
    pmtilesHttpUrl: String?,
    tilesUrlTemplate: String? = null,
    mapMetadata: PmTilesMetadata? = null,
    glyphsUrlTemplate: String?,
    styleMode: MapStyleMode,
    labelDensity: LabelDensity,
    initialLat: Double,
    initialLng: Double,
    initialZoom: Double,
    viewportBounds: MapViewportBounds? = null,
    renderData: MapRenderData,
    pulseProgress: Float,
    cameraCommand: MapCameraCommand?,
    roadFeatureProvider: MapRoadFeatureProvider? = null,
    onMapTap: (LatLngPoint, PointF) -> Unit,
    onEditVertexTapped: (Int) -> Unit = {},
    onEditMidpointTapped: (Int) -> Unit = {},
    onEditVertexDragStart: (Int) -> Unit = {},
    onEditVertexDragMove: (LatLngPoint) -> Unit = {},
    onEditVertexDragEnd: (Boolean) -> Unit = {},
    onCameraCenterChanged: (LatLngPoint, Double) -> Unit,
    onCameraMoving: (LatLngPoint, Double) -> Unit = { _, _ -> },
    onCameraBoundsChanged: (ServiceAreaBounds) -> Unit = {},
    onCameraGestureActiveChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    remember(context) {
        MapLibre.getInstance(context)
        ConnectivityReceiver.instance(context).setConnected(true)
        MapLibre.setConnected(true)
        HttpRequestUtil.setPrintRequestUrlOnFailure(true)
    }

    val latestOnMapTap by rememberUpdatedState(onMapTap)
    val latestOnEditVertexTapped by rememberUpdatedState(onEditVertexTapped)
    val latestOnEditMidpointTapped by rememberUpdatedState(onEditMidpointTapped)
    val latestOnEditVertexDragStart by rememberUpdatedState(onEditVertexDragStart)
    val latestOnEditVertexDragMove by rememberUpdatedState(onEditVertexDragMove)
    val latestOnEditVertexDragEnd by rememberUpdatedState(onEditVertexDragEnd)
    val latestOnCameraChanged by rememberUpdatedState(onCameraCenterChanged)
    val latestOnCameraMoving by rememberUpdatedState(onCameraMoving)
    val latestOnCameraBoundsChanged by rememberUpdatedState(onCameraBoundsChanged)
    val latestOnCameraGestureActiveChanged by rememberUpdatedState(onCameraGestureActiveChanged)
    val latestRenderData by rememberUpdatedState(renderData)
    val latestPulseProgress by rememberUpdatedState(pulseProgress)
    val latestViewportBounds by rememberUpdatedState(viewportBounds)
    val latestHasTileSource by rememberUpdatedState(
        !tilesUrlTemplate.isNullOrBlank() || !pmtilesHttpUrl.isNullOrBlank()
    )

    var mapInstance by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var styleRetryNonce by remember { mutableStateOf(0) }

    val mapView = remember {
        MapLibre.getInstance(context)
        ConnectivityReceiver.instance(context).setConnected(true)
        MapLibre.setConnected(true)
        val options = MapLibreMapOptions.createFromAttributes(context, null).apply {
            textureMode(false)
            crossSourceCollisions(false)
            setPrefetchZoomDelta(2)
        }
        MouseAwareMapView(context, options).apply {
            onCreate(null)
            addOnDidFailLoadingMapListener { errorMsg ->
                android.util.Log.e("FiberTraceMap", "MapLibre load error: $errorMsg")
                post {
                    ConnectivityReceiver.instance(context).setConnected(true)
                    MapLibre.setConnected(true)
                    if (latestHasTileSource && styleRetryNonce < 3) {
                        styleRetryNonce += 1
                    }
                }
            }
        }
    }

    val lifecycleTracker = remember(mapView) {
        object {
            var isStarted = false
            var isResumed = false
            var isDestroyed = false
            var isAttached = false

            fun handleStart() {
                if (!isDestroyed && isAttached && !isStarted) {
                    mapView.onStart()
                    isStarted = true
                }
            }

            fun handleResume() {
                if (!isDestroyed && isAttached) {
                    handleStart()
                    if (!isResumed) {
                        mapView.onResume()
                        isResumed = true
                    }
                }
            }

            fun handlePause() {
                if (!isDestroyed && isResumed) {
                    mapView.onPause()
                    isResumed = false
                }
            }

            fun handleStop() {
                if (!isDestroyed) {
                    handlePause()
                    if (isStarted) {
                        mapView.onStop()
                        isStarted = false
                    }
                }
            }

            fun destroyOnce() {
                if (!isDestroyed) {
                    handleStop()
                    isDestroyed = true
                    mapInstance = null
                    styleReady = false
                    mapView.onDestroy()
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                lifecycleTracker.isAttached = true
                val state = lifecycleOwner.lifecycle.currentState
                if (state.isAtLeast(Lifecycle.State.STARTED)) {
                    lifecycleTracker.handleStart()
                }
                if (state.isAtLeast(Lifecycle.State.RESUMED)) {
                    lifecycleTracker.handleResume()
                }
            }

            override fun onViewDetachedFromWindow(v: View) {
                lifecycleTracker.handleStop()
                lifecycleTracker.isAttached = false
            }
        }
        mapView.addOnAttachStateChangeListener(attachListener)
        if (mapView.isAttachedToWindow) {
            attachListener.onViewAttachedToWindow(mapView)
        }

        val lowMemoryCallbacks = object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                if (!lifecycleTracker.isDestroyed && level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
                    mapView.onLowMemory()
                }
            }

            override fun onConfigurationChanged(newConfig: Configuration) = Unit

            @Deprecated("Deprecated in Java")
            override fun onLowMemory() {
                if (!lifecycleTracker.isDestroyed) {
                    mapView.onLowMemory()
                }
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    ConnectivityReceiver.instance(context).setConnected(true)
                    MapLibre.setConnected(true)
                    lifecycleTracker.handleStart()
                }
                Lifecycle.Event.ON_RESUME -> {
                    ConnectivityReceiver.instance(context).setConnected(true)
                    MapLibre.setConnected(true)
                    lifecycleTracker.handleResume()
                }
                Lifecycle.Event.ON_PAUSE -> lifecycleTracker.handlePause()
                Lifecycle.Event.ON_STOP -> lifecycleTracker.handleStop()
                Lifecycle.Event.ON_DESTROY -> lifecycleTracker.destroyOnce()
                else -> Unit
            }
        }

        context.registerComponentCallbacks(lowMemoryCallbacks)
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.removeOnAttachStateChangeListener(attachListener)
            runCatching { context.unregisterComponentCallbacks(lowMemoryCallbacks) }
            lifecycleTracker.handleStop()
            lifecycleTracker.isAttached = false
        }
    }

    // Reset retry counter when tile endpoints legitimately change
    LaunchedEffect(pmtilesHttpUrl, tilesUrlTemplate) {
        styleRetryNonce = 0
    }

    // Apply style cleanly when tile URLs, glyphs URL, theme mode, or label density changes
    LaunchedEffect(mapInstance, pmtilesHttpUrl, tilesUrlTemplate, mapMetadata, glyphsUrlTemplate, styleMode, labelDensity, styleRetryNonce) {
        val map = mapInstance ?: return@LaunchedEffect
        val hasVectorTiles = !tilesUrlTemplate.isNullOrBlank() || !pmtilesHttpUrl.isNullOrBlank()
        if (!hasVectorTiles) {
            // Avoid double-loading an empty vector-less style while the local PMTiles server
            // mounts during cold startup. Only apply grid fallback if server is still absent.
            kotlinx.coroutines.delay(500L)
        } else if (styleRetryNonce > 0) {
            kotlinx.coroutines.delay(350L)
        }
        ConnectivityReceiver.instance(context).setConnected(true)
        MapLibre.setConnected(true)
        styleReady = false
        val styleJson = MapStyleBuilder.buildStyleJson(
            pmtilesHttpUrl = pmtilesHttpUrl,
            glyphsUrlTemplate = glyphsUrlTemplate,
            styleMode = styleMode,
            labelDensity = labelDensity,
            tilesUrlTemplate = tilesUrlTemplate,
            sourceMetadata = mapMetadata
        )
        map.setStyle(Style.Builder().fromJson(styleJson)) { style ->
            style.transition = TransitionOptions(380L, 0L, true)
            ensureOverlaySourcesAndLayers(style, styleMode)
            pushRenderDataToStyle(style, latestRenderData)
            updatePulseLayers(style, latestPulseProgress, latestRenderData)
            styleReady = true
            map.triggerRepaint()
            mapView.invalidate()
        }
    }

    // Apply active PMTiles + Home Service Area camera target bounds and min/max zoom constraints
    LaunchedEffect(mapInstance, viewportBounds, renderData.serviceAreaConfig) {
        val map = mapInstance ?: return@LaunchedEffect
        val bounds = viewportBounds ?: return@LaunchedEffect
        val effectiveBounds = GeoMath.resolveEffectiveCameraBounds(
            viewportSouth = bounds.minLat,
            viewportWest = bounds.minLng,
            viewportNorth = bounds.maxLat,
            viewportEast = bounds.maxLng,
            serviceArea = renderData.serviceAreaConfig
        )
        val latLngBounds = LatLngBounds.Builder()
            .include(LatLng(effectiveBounds.south, effectiveBounds.west))
            .include(LatLng(effectiveBounds.north, effectiveBounds.east))
            .build()
        map.setLatLngBoundsForCameraTarget(latLngBounds)
        map.setMinZoomPreference(bounds.minZoom)
        map.setMaxZoomPreference(bounds.maxZoom)

        val pos = map.cameraPosition
        val currentTarget = pos.target
        if (currentTarget != null) {
            val clampedLat = currentTarget.latitude.coerceIn(effectiveBounds.south, effectiveBounds.north)
            val clampedLng = currentTarget.longitude.coerceIn(effectiveBounds.west, effectiveBounds.east)
            val clampedZoom = pos.zoom.coerceIn(bounds.minZoom, bounds.maxZoom)
            if (clampedLat != currentTarget.latitude ||
                clampedLng != currentTarget.longitude ||
                clampedZoom != pos.zoom
            ) {
                map.moveCamera(
                    CameraUpdateFactory.newLatLngZoom(
                        LatLng(clampedLat, clampedLng),
                        clampedZoom
                    )
                )
            }
        }
    }

    // Push plant geometry & selection changes ONLY when renderData actually changes (never at 60fps pulse)
    LaunchedEffect(mapInstance, styleReady, renderData) {
        if (!styleReady) return@LaunchedEffect
        val style = mapInstance?.style ?: return@LaunchedEffect
        pushRenderDataToStyle(style, renderData)
        updatePulseLayers(style, latestPulseProgress, renderData)
    }

    // Animate pulse halo CircleLayer uniforms cleanly on GL without rebuilding GeoJSON sources
    LaunchedEffect(
        mapInstance,
        styleReady,
        pulseProgress,
        renderData.isDrawingMode,
        renderData.showExtendPulseHalo,
        renderData.extendFromStartOrigin,
        renderData.activeDraftVertices,
        renderData.otdrFaultPoint,
        renderData.otdrSuspectRepairUuids
    ) {
        if (!styleReady) return@LaunchedEffect
        val style = mapInstance?.style ?: return@LaunchedEffect
        updatePulseLayers(style, pulseProgress, renderData)
    }

    // Execute explicit camera move commands (Service Area snap, GPS, PMTiles file bounds, OTDR fault, or +/- zoom)
    LaunchedEffect(mapInstance, cameraCommand?.id) {
        val cmd = cameraCommand ?: return@LaunchedEffect
        val map = mapInstance ?: return@LaunchedEffect
        val minZ = latestViewportBounds?.minZoom ?: 5.0
        val maxZ = latestViewportBounds?.maxZoom ?: 20.0
        if (cmd.zoomDelta != null) {
            val targetZoom = (map.cameraPosition.zoom + cmd.zoomDelta).coerceIn(minZ, maxZ)
            map.animateCamera(CameraUpdateFactory.zoomTo(targetZoom), 220)
        } else if (cmd.fitBounds != null && cmd.fitBounds.isValid) {
            val b = cmd.fitBounds
            val vp = latestViewportBounds
            val safeSouth = vp?.let { b.south.coerceIn(it.minLat, it.maxLat) } ?: b.south
            val safeNorth = vp?.let { b.north.coerceIn(it.minLat, it.maxLat) } ?: b.north
            val safeWest = vp?.let { b.west.coerceIn(it.minLng, it.maxLng) } ?: b.west
            val safeEast = vp?.let { b.east.coerceIn(it.minLng, it.maxLng) } ?: b.east
            val canFitBounds = mapView.width > 0 && mapView.height > 0 &&
                (safeNorth - safeSouth) > 0.0005 && (safeEast - safeWest) > 0.0005
            val update = if (canFitBounds) {
                val latLngBounds = LatLngBounds.Builder()
                    .include(LatLng(safeSouth, safeWest))
                    .include(LatLng(safeNorth, safeEast))
                    .build()
                val padPx = (24f * context.resources.displayMetrics.density).toInt()
                CameraUpdateFactory.newLatLngBounds(latLngBounds, padPx)
            } else {
                val cLat = cmd.latitude ?: b.centerLat()
                val cLng = cmd.longitude ?: b.centerLng()
                val targetZoom = (cmd.zoom ?: 13.5).coerceIn(minZ, maxZ)
                CameraUpdateFactory.newLatLngZoom(LatLng(cLat, cLng), targetZoom)
            }
            if (cmd.animated) {
                map.animateCamera(update, 450)
            } else {
                map.moveCamera(update)
            }
        } else if (cmd.latitude != null && cmd.longitude != null) {
            val effBounds = latestViewportBounds?.let { vp ->
                GeoMath.resolveEffectiveCameraBounds(
                    viewportSouth = vp.minLat,
                    viewportWest = vp.minLng,
                    viewportNorth = vp.maxLat,
                    viewportEast = vp.maxLng,
                    serviceArea = latestRenderData.serviceAreaConfig
                )
            }
            val clampedLat = effBounds?.let { cmd.latitude.coerceIn(it.south, it.north) } ?: cmd.latitude
            val clampedLng = effBounds?.let { cmd.longitude.coerceIn(it.west, it.east) } ?: cmd.longitude
            val target = LatLng(clampedLat, clampedLng)
            val targetZoom = cmd.zoom?.coerceIn(minZ, maxZ)
            val update = if (targetZoom != null) {
                CameraUpdateFactory.newLatLngZoom(target, targetZoom)
            } else {
                CameraUpdateFactory.newLatLng(target)
            }
            if (cmd.animated) {
                map.animateCamera(update, 450)
            } else {
                map.moveCamera(update)
            }
        }
    }

    LaunchedEffect(mapInstance, mapView, roadFeatureProvider) {
        val map = mapInstance ?: return@LaunchedEffect
        roadFeatureProvider?.queryFn = { ptA, ptB ->
            queryVectorRoadPolylines(map, mapView, ptA, ptB)
        }
    }

    AndroidView(
        modifier = modifier.pointerInput(mapInstance, mapView) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.type == PointerEventType.Scroll) {
                        val map = mapInstance ?: continue
                        val now = android.os.SystemClock.uptimeMillis()
                        if (now - mapView.lastWheelHandledEventTime < 35L) continue
                        val change = event.changes.firstOrNull() ?: continue
                        val scrollY = -change.scrollDelta.y
                        if (scrollY == 0f || scrollY.isNaN()) continue
                        val minZ = latestViewportBounds?.minZoom ?: 5.0
                        val maxZ = latestViewportBounds?.maxZoom ?: 20.0
                        val clampedDelta = MouseInputHelper.resolveWheelZoomStep(
                            vScroll = scrollY,
                            scrollFallback = 0f,
                            currentZoom = map.cameraPosition.zoom,
                            minZoom = minZ,
                            maxZoom = maxZ
                        ) ?: continue
                        val focus = android.graphics.Point(
                            kotlin.math.round(change.position.x).toInt().coerceIn(0, mapView.width.coerceAtLeast(1)),
                            kotlin.math.round(change.position.y).toInt().coerceIn(0, mapView.height.coerceAtLeast(1))
                        )
                        map.moveCamera(CameraUpdateFactory.zoomBy(clampedDelta, focus))
                        change.consume()
                    }
                }
            }
        },
        factory = {
            mapView.isFocusable = true
            mapView.isFocusableInTouchMode = true

            val touchSlopPx = android.view.ViewConfiguration.get(context).scaledTouchSlop.toFloat()
            val hitRadiusPx = 30f * context.resources.displayMetrics.density
            var dragCandidateIdx = -1
            var dragStarted = false
            var dragDownX = 0f
            var dragDownY = 0f
            var dragOffsetX = 0f
            var dragOffsetY = 0f

            var isSecondaryMouseActive = false
            var secondaryDownX = 0f
            var secondaryDownY = 0f
            var secondaryLastY = 0f
            var secondaryMoved = false

            var isMiddleMouseActive = false
            var middleDownX = 0f
            var middleDownY = 0f
            var middleLastX = 0f
            var middleLastY = 0f
            var middleMoved = false

            var isPrimaryMousePanning = false
            var primaryMouseDownX = 0f
            var primaryMouseDownY = 0f

            mapView.onGenericMotionHandler = { event ->
                if (MouseInputHelper.isMouseWheelScrollEvent(event)) {
                    val map = mapInstance
                    if (map != null) {
                        val vScroll = event.getAxisValue(android.view.MotionEvent.AXIS_VSCROLL)
                        val scrollFallback = event.getAxisValue(android.view.MotionEvent.AXIS_SCROLL)
                        val minZ = latestViewportBounds?.minZoom ?: 5.0
                        val maxZ = latestViewportBounds?.maxZoom ?: 20.0
                        val clampedDelta = MouseInputHelper.resolveWheelZoomStep(
                            vScroll = vScroll,
                            scrollFallback = scrollFallback,
                            currentZoom = map.cameraPosition.zoom,
                            minZoom = minZ,
                            maxZoom = maxZ
                        )
                        if (clampedDelta != null) {
                            val focus = android.graphics.Point(
                                kotlin.math.round(event.x).toInt().coerceIn(0, mapView.width.coerceAtLeast(1)),
                                kotlin.math.round(event.y).toInt().coerceIn(0, mapView.height.coerceAtLeast(1))
                            )
                            map.moveCamera(CameraUpdateFactory.zoomBy(clampedDelta, focus))
                        }
                        true
                    } else {
                        false
                    }
                } else {
                    false
                }
            }

            mapView.onResolvePointerIconType = { hoverX, hoverY ->
                val map = mapInstance
                val rd = latestRenderData
                when {
                    dragStarted || isSecondaryMouseActive || isMiddleMouseActive || isPrimaryMousePanning ->
                        android.view.PointerIcon.TYPE_GRABBING
                    rd.isEditRouteMode && rd.showEditMidpoints && map != null && hoverX >= 0f && hoverY >= 0f -> {
                        val selIdx = rd.editSelectedVertexIndex
                        val selPt = selIdx?.let { rd.activeDraftVertices.getOrNull(it) }
                        val overSelected = selPt?.let {
                            val loc = map.projection.toScreenLocation(LatLng(it.latitude, it.longitude))
                            hypot(hoverX - loc.x, hoverY - loc.y) <= hitRadiusPx
                        } == true
                        if (overSelected) {
                            android.view.PointerIcon.TYPE_GRAB
                        } else {
                            val overAnyDot = rd.activeDraftVertices.any { pt ->
                                val loc = map.projection.toScreenLocation(LatLng(pt.latitude, pt.longitude))
                                hypot(hoverX - loc.x, hoverY - loc.y) <= 28f * mapView.resources.displayMetrics.density
                            }
                            if (overAnyDot) android.view.PointerIcon.TYPE_HAND else android.view.PointerIcon.TYPE_ARROW
                        }
                    }
                    rd.isDrawingMode || rd.isCrosshairTargetMode || (rd.isEditRouteMode && !rd.showEditMidpoints) ->
                        android.view.PointerIcon.TYPE_CROSSHAIR
                    else -> android.view.PointerIcon.TYPE_ARROW
                }
            }

            fun resetDragState(view: View) {
                dragCandidateIdx = -1
                dragStarted = false
                view.parent?.requestDisallowInterceptTouchEvent(false)
            }

            fun resetSecondaryAndMiddleState(view: View) {
                isSecondaryMouseActive = false
                secondaryMoved = false
                isMiddleMouseActive = false
                middleMoved = false
                isPrimaryMousePanning = false
                view.parent?.requestDisallowInterceptTouchEvent(false)
            }

            mapView.setOnTouchListener { view, event ->
                val map = mapInstance ?: return@setOnTouchListener false
                val isMouseEvent = MouseInputHelper.isMousePointerEvent(event)

                // Handle non-primary mouse buttons as desktop touch alternatives:
                // - Right-click tap: Zoom out -1.0 at cursor (replaces 2-finger tap)
                // - Right-click drag: Smooth camera tilt/pitch (replaces 2-finger vertical drag)
                // - Middle-click tap: Reset tilt to 0° (or zoom in +1.0 if flat)
                // - Middle-click drag: Pan map cleanly
                if (isMouseEvent && (isSecondaryMouseActive || isMiddleMouseActive || MouseInputHelper.isNonPrimaryMouseButtonPressed(event))) {
                    when (event.actionMasked) {
                        android.view.MotionEvent.ACTION_DOWN -> {
                            view.parent?.requestDisallowInterceptTouchEvent(true)
                            if ((event.buttonState and android.view.MotionEvent.BUTTON_SECONDARY) != 0) {
                                isSecondaryMouseActive = true
                                secondaryDownX = event.x
                                secondaryDownY = event.y
                                secondaryLastY = event.y
                                secondaryMoved = false
                                return@setOnTouchListener true
                            }
                            if ((event.buttonState and android.view.MotionEvent.BUTTON_TERTIARY) != 0) {
                                isMiddleMouseActive = true
                                middleDownX = event.x
                                middleDownY = event.y
                                middleLastX = event.x
                                middleLastY = event.y
                                middleMoved = false
                                return@setOnTouchListener true
                            }
                        }
                        android.view.MotionEvent.ACTION_MOVE -> {
                            if (isSecondaryMouseActive) {
                                if (!secondaryMoved && hypot(event.x - secondaryDownX, event.y - secondaryDownY) >= touchSlopPx) {
                                    secondaryMoved = true
                                }
                                if (secondaryMoved) {
                                    val dy = event.y - secondaryLastY
                                    val nextTilt = MouseInputHelper.calculateNextTiltDegrees(
                                        deltaY = dy,
                                        currentTilt = map.cameraPosition.tilt
                                    )
                                    map.moveCamera(CameraUpdateFactory.tiltTo(nextTilt))
                                }
                                secondaryLastY = event.y
                                return@setOnTouchListener true
                            }
                            if (isMiddleMouseActive) {
                                if (!middleMoved && hypot(event.x - middleDownX, event.y - middleDownY) >= touchSlopPx) {
                                    middleMoved = true
                                }
                                if (middleMoved && view.width > 0 && view.height > 0) {
                                    val dx = event.x - middleLastX
                                    val dy = event.y - middleLastY
                                    val centerPt = PointF(view.width / 2f - dx, view.height / 2f - dy)
                                    val nextLatLng = map.projection.fromScreenLocation(centerPt)
                                    map.moveCamera(CameraUpdateFactory.newLatLng(nextLatLng))
                                }
                                middleLastX = event.x
                                middleLastY = event.y
                                return@setOnTouchListener true
                            }
                        }
                        android.view.MotionEvent.ACTION_UP -> {
                            val wasSec = isSecondaryMouseActive
                            val secDragged = secondaryMoved
                            val wasMid = isMiddleMouseActive
                            val midDragged = middleMoved
                            resetSecondaryAndMiddleState(view)
                            val minZ = latestViewportBounds?.minZoom ?: 5.0
                            val maxZ = latestViewportBounds?.maxZoom ?: 20.0
                            val focus = android.graphics.Point(
                                kotlin.math.round(event.x).toInt(),
                                kotlin.math.round(event.y).toInt()
                            )
                            if (wasSec) {
                                if (!secDragged) {
                                    val delta = MouseInputHelper.resolveQuickZoomStep(
                                        step = -1.0,
                                        currentZoom = map.cameraPosition.zoom,
                                        minZoom = minZ,
                                        maxZoom = maxZ
                                    )
                                    if (delta != null) {
                                        map.animateCamera(CameraUpdateFactory.zoomBy(delta, focus), 180)
                                    }
                                }
                                return@setOnTouchListener true
                            }
                            if (wasMid) {
                                if (!midDragged) {
                                    if (map.cameraPosition.tilt > 1.0) {
                                        map.animateCamera(CameraUpdateFactory.tiltTo(0.0), 200)
                                    } else {
                                        val delta = MouseInputHelper.resolveQuickZoomStep(
                                            step = 1.0,
                                            currentZoom = map.cameraPosition.zoom,
                                            minZoom = minZ,
                                            maxZoom = maxZ
                                        )
                                        if (delta != null) {
                                            map.animateCamera(CameraUpdateFactory.zoomBy(delta, focus), 180)
                                        }
                                    }
                                }
                                return@setOnTouchListener true
                            }
                        }
                        android.view.MotionEvent.ACTION_CANCEL -> {
                            if (isSecondaryMouseActive || isMiddleMouseActive) {
                                resetSecondaryAndMiddleState(view)
                                return@setOnTouchListener true
                            }
                        }
                    }
                }

                // Track left-button mouse pan state purely for grabbing cursor feedback while letting MapLibre pan natively
                if (isMouseEvent) {
                    when (event.actionMasked) {
                        android.view.MotionEvent.ACTION_DOWN -> {
                            primaryMouseDownX = event.x
                            primaryMouseDownY = event.y
                            isPrimaryMousePanning = false
                        }
                        android.view.MotionEvent.ACTION_MOVE -> {
                            if (!isPrimaryMousePanning && hypot(event.x - primaryMouseDownX, event.y - primaryMouseDownY) >= touchSlopPx) {
                                isPrimaryMousePanning = true
                            }
                        }
                        android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                            isPrimaryMousePanning = false
                        }
                    }
                }

                val rd = latestRenderData
                if (!rd.isEditRouteMode || !rd.showEditMidpoints) {
                    if (dragCandidateIdx >= 0) {
                        if (dragStarted) latestOnEditVertexDragEnd(true)
                        resetDragState(view)
                    }
                    return@setOnTouchListener false
                }

                when (event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        val selIdx = rd.editSelectedVertexIndex
                        val selPt = selIdx?.let { rd.activeDraftVertices.getOrNull(it) }
                        if (selIdx != null && selPt != null && event.pointerCount == 1) {
                            val loc = map.projection.toScreenLocation(LatLng(selPt.latitude, selPt.longitude))
                            val dist = hypot(event.x - loc.x, event.y - loc.y)
                            if (dist <= hitRadiusPx) {
                                dragCandidateIdx = selIdx
                                dragStarted = false
                                dragDownX = event.x
                                dragDownY = event.y
                                dragOffsetX = loc.x - event.x
                                dragOffsetY = loc.y - event.y
                                view.parent?.requestDisallowInterceptTouchEvent(true)
                                return@setOnTouchListener true
                            }
                        }
                        false
                    }
                    android.view.MotionEvent.ACTION_POINTER_DOWN -> {
                        if (dragCandidateIdx >= 0) {
                            if (dragStarted) latestOnEditVertexDragEnd(true)
                            resetDragState(view)
                        }
                        false
                    }
                    android.view.MotionEvent.ACTION_MOVE -> {
                        if (dragCandidateIdx < 0) return@setOnTouchListener false
                        if (event.pointerCount > 1) {
                            if (dragStarted) latestOnEditVertexDragEnd(true)
                            resetDragState(view)
                            return@setOnTouchListener false
                        }
                        if (!dragStarted && hypot(event.x - dragDownX, event.y - dragDownY) >= touchSlopPx) {
                            dragStarted = true
                            latestOnEditVertexDragStart(dragCandidateIdx)
                        }
                        if (dragStarted) {
                            val geo = map.projection.fromScreenLocation(
                                PointF(event.x + dragOffsetX, event.y + dragOffsetY)
                            )
                            latestOnEditVertexDragMove(LatLngPoint(geo.latitude, geo.longitude))
                        }
                        true
                    }
                    android.view.MotionEvent.ACTION_UP -> {
                        if (dragCandidateIdx < 0) return@setOnTouchListener false
                        val idx = dragCandidateIdx
                        val wasDragging = dragStarted
                        resetDragState(view)
                        if (wasDragging) {
                            latestOnEditVertexDragEnd(false)
                        } else {
                            latestOnEditVertexTapped(idx)
                        }
                        true
                    }
                    android.view.MotionEvent.ACTION_CANCEL -> {
                        if (dragCandidateIdx < 0) return@setOnTouchListener false
                        val wasDragging = dragStarted
                        resetDragState(view)
                        if (wasDragging) {
                            latestOnEditVertexDragEnd(true)
                        }
                        true
                    }
                    else -> false
                }
            }

            mapView.getMapAsync { map ->
                val bounds = latestViewportBounds
                val minZ = bounds?.minZoom ?: 5.0
                val maxZ = bounds?.maxZoom ?: 20.0
                map.uiSettings.apply {
                    isAttributionEnabled = false
                    isLogoEnabled = false
                    isCompassEnabled = false
                    isZoomGesturesEnabled = true
                    isScrollGesturesEnabled = true
                    isDoubleTapGesturesEnabled = true
                    isQuickZoomGesturesEnabled = true
                    isRotateGesturesEnabled = false
                    isTiltGesturesEnabled = true
                }
                map.setMinZoomPreference(minZ)
                map.setMaxZoomPreference(maxZ)
                val initialEffBounds = if (bounds != null) {
                    GeoMath.resolveEffectiveCameraBounds(
                        viewportSouth = bounds.minLat,
                        viewportWest = bounds.minLng,
                        viewportNorth = bounds.maxLat,
                        viewportEast = bounds.maxLng,
                        serviceArea = latestRenderData.serviceAreaConfig
                    )
                } else {
                    latestRenderData.serviceAreaConfig?.takeIf { it.isConfigured && it.bounds.isValid }?.bounds
                }
                if (initialEffBounds != null) {
                    map.setLatLngBoundsForCameraTarget(
                        LatLngBounds.Builder()
                            .include(LatLng(initialEffBounds.south, initialEffBounds.west))
                            .include(LatLng(initialEffBounds.north, initialEffBounds.east))
                            .build()
                    )
                }
                val startLat = initialEffBounds?.let { initialLat.coerceIn(it.south, it.north) } ?: initialLat
                val startLng = initialEffBounds?.let { initialLng.coerceIn(it.west, it.east) } ?: initialLng
                val startZoom = initialZoom.coerceIn(minZ, maxZ)
                map.cameraPosition = CameraPosition.Builder()
                    .target(LatLng(startLat, startLng))
                    .zoom(startZoom)
                    .bearing(0.0)
                    .build()

                map.addOnMapClickListener { latLng ->
                    val screenPt = map.projection.toScreenLocation(latLng)
                    val rd = latestRenderData
                    if (rd.isEditRouteMode && rd.showEditMidpoints && rd.activeDraftVertices.isNotEmpty()) {
                        val density = mapView.resources.displayMetrics.density
                        val vertexHitPx = 28f * density
                        val midpointHitPx = 24f * density

                        var bestVIdx = -1
                        var bestVDist = Float.MAX_VALUE
                        rd.activeDraftVertices.forEachIndexed { idx, pt ->
                            val loc = map.projection.toScreenLocation(LatLng(pt.latitude, pt.longitude))
                            val d = hypot(screenPt.x - loc.x, screenPt.y - loc.y)
                            if (d < bestVDist) {
                                bestVDist = d
                                bestVIdx = idx
                            }
                        }
                        if (bestVIdx >= 0 && bestVDist <= vertexHitPx) {
                            latestOnEditVertexTapped(bestVIdx)
                            return@addOnMapClickListener true
                        }

                        var bestMIdx = -1
                        var bestMDist = Float.MAX_VALUE
                        for (i in 0 until rd.activeDraftVertices.lastIndex) {
                            val a = rd.activeDraftVertices[i]
                            val b = rd.activeDraftVertices[i + 1]
                            if (GeoMath.haversineMeters(a, b) < 1.5) continue
                            val mid = GeoMath.midpointLatLng(a, b)
                            val loc = map.projection.toScreenLocation(LatLng(mid.latitude, mid.longitude))
                            val d = hypot(screenPt.x - loc.x, screenPt.y - loc.y)
                            if (d < bestMDist) {
                                bestMDist = d
                                bestMIdx = i
                            }
                        }
                        if (bestMIdx >= 0 && bestMDist <= midpointHitPx) {
                            latestOnEditMidpointTapped(bestMIdx)
                            return@addOnMapClickListener true
                        }
                    }
                    latestOnMapTap(LatLngPoint(latLng.latitude, latLng.longitude), screenPt)
                    true
                }

                map.addOnCameraMoveStartedListener { reason ->
                    if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                        latestOnCameraGestureActiveChanged(true)
                    }
                }

                map.addOnCameraMoveListener {
                    val pos = map.cameraPosition
                    val target = pos.target ?: return@addOnCameraMoveListener
                    latestOnCameraMoving(LatLngPoint(target.latitude, target.longitude), pos.zoom)
                }

                map.addOnCameraIdleListener {
                    latestOnCameraGestureActiveChanged(false)
                    val pos = map.cameraPosition
                    val target = pos.target ?: return@addOnCameraIdleListener
                    latestOnCameraChanged(LatLngPoint(target.latitude, target.longitude), pos.zoom)
                    if (mapView.width > 0 && mapView.height > 0) {
                        val region = runCatching { map.projection.visibleRegion.latLngBounds }.getOrNull()
                        if (region != null) {
                            val visBounds = ServiceAreaBounds(
                                north = region.latitudeNorth,
                                south = region.latitudeSouth,
                                east = region.longitudeEast,
                                west = region.longitudeWest
                            )
                            if (visBounds.isValid && (visBounds.north - visBounds.south) > 0.0001) {
                                latestOnCameraBoundsChanged(visBounds)
                            }
                        }
                    }
                }

                if (!lifecycleTracker.isDestroyed) {
                    mapInstance = map
                }
            }
            mapView
        },
        onRelease = {
            roadFeatureProvider?.queryFn = null
            lifecycleTracker.destroyOnce()
        }
    )
}

private fun queryVectorRoadPolylines(
    map: MapLibreMap,
    mapView: MapView,
    pointA: LatLngPoint,
    pointB: LatLngPoint
): List<List<LatLngPoint>> {
    val features = mutableListOf<Feature>()
    val viewW = mapView.width.toFloat()
    val viewH = mapView.height.toFloat()
    if (viewW > 1f && viewH > 1f) {
        val screenA = map.projection.toScreenLocation(LatLng(pointA.latitude, pointA.longitude))
        val screenB = map.projection.toScreenLocation(LatLng(pointB.latitude, pointB.longitude))
        val spanPx = hypot(screenB.x - screenA.x, screenB.y - screenA.y)
        val padPx = maxOf(180f, spanPx * 0.45f)
        val rect = RectF(
            (minOf(screenA.x, screenB.x) - padPx).coerceIn(0f, viewW),
            (minOf(screenA.y, screenB.y) - padPx).coerceIn(0f, viewH),
            (maxOf(screenA.x, screenB.x) + padPx).coerceIn(0f, viewW),
            (maxOf(screenA.y, screenB.y) + padPx).coerceIn(0f, viewH)
        )
        runCatching {
            features.addAll(map.queryRenderedFeatures(rect, *ROAD_RENDER_LAYER_IDS))
        }
    }

    // Supplement with underlying vector tile source features in loaded tiles (covers minor roads at lower zooms)
    runCatching {
        val vectorSource = map.style?.getSourceAs<VectorSource>("offline_pmtiles")
        if (vectorSource != null) {
            features.addAll(vectorSource.querySourceFeatures(arrayOf("roads", "transportation"), null))
        }
    }

    if (features.isEmpty()) return emptyList()

    val polylines = mutableListOf<List<LatLngPoint>>()
    for (feature in features) {
        val kind = runCatching {
            if (feature.hasProperty("kind")) feature.getStringProperty("kind") else null
        }.getOrNull()
        val roadClass = runCatching {
            if (feature.hasProperty("class")) feature.getStringProperty("class") else null
        }.getOrNull()
        if (kind == "rail" || kind == "ferry" || roadClass == "rail" || roadClass == "ferry") {
            continue
        }
        when (val geom = feature.geometry()) {
            is LineString -> {
                val pts = geom.coordinates().map { LatLngPoint(it.latitude(), it.longitude()) }
                if (pts.size >= 2) polylines.add(pts)
            }
            is MultiLineString -> {
                geom.coordinates().forEach { line ->
                    val pts = line.map { LatLngPoint(it.latitude(), it.longitude()) }
                    if (pts.size >= 2) polylines.add(pts)
                }
            }
        }
    }
    return polylines
}

private fun ensureOverlaySourcesAndLayers(style: Style, styleMode: MapStyleMode) {
    val isNight = styleMode == MapStyleMode.NIGHT_OUTAGE
    val casingColor = if (isNight) "#0B111E" else "#FFFFFF"
    val gridColor = if (isNight) "#1E293B" else "#CBD5E1"
    val labelColor = if (isNight) "#F8FAFC" else "#0F172A"
    val haloColor = if (isNight) "#0B111E" else "#FFFFFF"

    fun addEmptySource(id: String) {
        if (style.getSource(id) == null) {
            style.addSource(GeoJsonSource(id, FeatureCollection.fromFeatures(emptyArray())))
        }
    }

    listOf(
        LayerIds.SRC_GRID,
        LayerIds.SRC_SERVICE_AREA_FILL,
        LayerIds.SRC_SERVICE_AREA_LINE,
        LayerIds.SRC_REPAIR_SPANS,
        LayerIds.SRC_SOLO_CASING,
        LayerIds.SRC_SOLO_LINES,
        LayerIds.SRC_CORRIDOR_CASING,
        LayerIds.SRC_CORRIDOR_SEGMENTS,
        LayerIds.SRC_CORRIDOR_JUNCTIONS,
        LayerIds.SRC_CORRIDOR_BADGES,
        LayerIds.SRC_REPAIR_POINTS,
        LayerIds.SRC_EDIT_GHOST_CONNECTORS,
        LayerIds.SRC_EDIT_GHOST_DOTS,
        LayerIds.SRC_EDIT_GHOST_PIN,
        LayerIds.SRC_PINS,
        LayerIds.SRC_DRAFT_LINE,
        LayerIds.SRC_DRAFT_MIDPOINTS,
        LayerIds.SRC_DRAFT_SELECTION_RING,
        LayerIds.SRC_DRAFT_DOTS,
        LayerIds.SRC_TAIL_HALO,
        LayerIds.SRC_SNAP_TETHER,
        LayerIds.SRC_OTDR_FAULT,
        LayerIds.SRC_GPS_PUCK
    ).forEach(::addEmptySource)

    val dataFade = TransitionOptions(340L, 0L)
    registerOverlaySymbolBitmaps(style)

    if (style.getLayer(LayerIds.LYR_GRID) == null) {
        val hasEarthBase = style.getLayer("earth-base") != null
        val gridLayer = LineLayer(LayerIds.LYR_GRID, LayerIds.SRC_GRID).apply {
            setProperties(
                lineColor(gridColor),
                lineWidth(1f),
                lineOpacity(if (hasEarthBase) 0.24f else 0.55f)
            )
            lineOpacityTransition = dataFade
        }
        if (hasEarthBase) {
            style.addLayerBelow(gridLayer, "earth-base")
        } else {
            style.addLayer(gridLayer)
        }
    }

    if (style.getLayer(LayerIds.LYR_SERVICE_AREA_FILL) == null) {
        style.addLayer(
            FillLayer(LayerIds.LYR_SERVICE_AREA_FILL, LayerIds.SRC_SERVICE_AREA_FILL).apply {
                setProperties(
                    fillColor(if (isNight) "#38BDF8" else "#0284C7"),
                    fillOpacity(if (isNight) 0.05f else 0.06f)
                )
                fillOpacityTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_SERVICE_AREA_LINE) == null) {
        style.addLayer(
            LineLayer(LayerIds.LYR_SERVICE_AREA_LINE, LayerIds.SRC_SERVICE_AREA_LINE).apply {
                setProperties(
                    lineColor(if (isNight) "#38BDF8" else "#0284C7"),
                    lineWidth(2.0f),
                    lineOpacity(0.75f),
                    lineDasharray(arrayOf(4.0f, 3.0f)),
                    lineCap(Property.LINE_CAP_ROUND),
                    lineJoin(Property.LINE_JOIN_ROUND)
                )
                lineOpacityTransition = dataFade
            }
        )
    }

    // Replaced-span highlights are placed UNDER the fiber line so the underlying cable color remains clearly visible
    if (style.getLayer(LayerIds.LYR_REPAIR_SPANS_GLOW) == null) {
        style.addLayer(
            LineLayer(LayerIds.LYR_REPAIR_SPANS_GLOW, LayerIds.SRC_REPAIR_SPANS).apply {
                setProperties(
                    lineColor("#FFB300"),
                    lineWidth(12f),
                    lineOpacity(0.28f),
                    lineCap(Property.LINE_CAP_BUTT)
                )
                lineOpacityTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_REPAIR_SPANS_DASH) == null) {
        style.addLayer(
            LineLayer(LayerIds.LYR_REPAIR_SPANS_DASH, LayerIds.SRC_REPAIR_SPANS).apply {
                setProperties(
                    lineColor("#FF3D57"),
                    lineWidth(8.5f),
                    lineDasharray(arrayOf(2.0f, 1.5f)),
                    lineCap(Property.LINE_CAP_BUTT)
                )
                lineOpacityTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_SOLO_CASING) == null) {
        style.addLayer(
            LineLayer(LayerIds.LYR_SOLO_CASING, LayerIds.SRC_SOLO_CASING).apply {
                setProperties(
                    lineColor(Expression.get("color")),
                    lineWidth(Expression.get("width")),
                    lineOpacity(Expression.get("opacity")),
                    lineCap(Property.LINE_CAP_ROUND),
                    lineJoin(Property.LINE_JOIN_ROUND)
                )
                lineOpacityTransition = dataFade
                lineWidthTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_SOLO_LINES) == null) {
        style.addLayer(
            LineLayer(LayerIds.LYR_SOLO_LINES, LayerIds.SRC_SOLO_LINES).apply {
                setProperties(
                    lineColor(Expression.get("color")),
                    lineWidth(Expression.get("width")),
                    lineOpacity(Expression.get("opacity")),
                    lineCap(Property.LINE_CAP_ROUND),
                    lineJoin(Property.LINE_JOIN_ROUND)
                )
                lineOpacityTransition = dataFade
                lineColorTransition = dataFade
                lineWidthTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_CORRIDOR_CASING) == null) {
        style.addLayer(
            LineLayer(LayerIds.LYR_CORRIDOR_CASING, LayerIds.SRC_CORRIDOR_CASING).apply {
                setProperties(
                    lineColor(casingColor),
                    lineWidth(9f),
                    lineCap(Property.LINE_CAP_ROUND),
                    lineJoin(Property.LINE_JOIN_ROUND)
                )
                lineOpacityTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_CORRIDOR_SEGMENTS) == null) {
        style.addLayer(
            LineLayer(LayerIds.LYR_CORRIDOR_SEGMENTS, LayerIds.SRC_CORRIDOR_SEGMENTS).apply {
                setProperties(
                    lineColor(Expression.get("color")),
                    lineWidth(5.5f),
                    lineCap(Property.LINE_CAP_BUTT)
                )
                lineOpacityTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_CORRIDOR_JUNCTIONS) == null) {
        style.addLayer(
            CircleLayer(LayerIds.LYR_CORRIDOR_JUNCTIONS, LayerIds.SRC_CORRIDOR_JUNCTIONS).apply {
                setProperties(
                    circleColor("#FFFFFF"),
                    circleRadius(5.5f),
                    circleStrokeColor("#0B111E"),
                    circleStrokeWidth(2.2f)
                )
                circleOpacityTransition = dataFade
                circleRadiusTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_CORRIDOR_BADGE_BG) == null) {
        style.addLayer(
            CircleLayer(LayerIds.LYR_CORRIDOR_BADGE_BG, LayerIds.SRC_CORRIDOR_BADGES).apply {
                setProperties(
                    circleColor("#0B111E"),
                    circleRadius(10f),
                    circleStrokeColor("#00E5FF"),
                    circleStrokeWidth(2f)
                )
                circleOpacityTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_REPAIR_SUSPECT) == null) {
        style.addLayer(
            CircleLayer(LayerIds.LYR_REPAIR_SUSPECT, LayerIds.SRC_REPAIR_POINTS)
                .withFilter(Expression.eq(Expression.get("isSuspect"), Expression.literal(true)))
                .withProperties(
                    circleColor("#FFB300"),
                    circleRadius(12f),
                    circleOpacity(0f)
                )
        )
    }

    // Crisp 20dp perpendicular cross-strip markers and replaced-span end-caps
    if (style.getLayer(LayerIds.LYR_REPAIR_POINTS) == null) {
        style.addLayer(
            SymbolLayer(LayerIds.LYR_REPAIR_POINTS, LayerIds.SRC_REPAIR_POINTS).apply {
                setProperties(
                    iconImage(Expression.get("iconId")),
                    iconSize(0.50f),
                    iconRotate(Expression.get("bearing")),
                    iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
                    iconAllowOverlap(true),
                    iconIgnorePlacement(true),
                    iconOpacity(Expression.get("opacity"))
                )
                iconOpacityTransition = dataFade
            }
        )
    }

    // Edit Mode Ghost Preview: dashed tether + ghost pin (alpha 0.35f) + ghost vertex dots (alpha 0.35f)
    if (style.getLayer(LayerIds.LYR_EDIT_GHOST_CONNECTORS) == null) {
        style.addLayer(
            LineLayer(LayerIds.LYR_EDIT_GHOST_CONNECTORS, LayerIds.SRC_EDIT_GHOST_CONNECTORS).apply {
                setProperties(
                    lineColor("#FFB300"),
                    lineWidth(2.2f),
                    lineOpacity(0.88f),
                    lineDasharray(arrayOf(2.4f, 1.8f)),
                    lineCap(Property.LINE_CAP_ROUND)
                )
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_EDIT_GHOST_DOTS) == null) {
        style.addLayer(
            CircleLayer(LayerIds.LYR_EDIT_GHOST_DOTS, LayerIds.SRC_EDIT_GHOST_DOTS).apply {
                setProperties(
                    circleColor("#94A3B8"),
                    circleRadius(8.0f),
                    circleOpacity(0.35f),
                    circleStrokeColor("#73FFFFFF"),
                    circleStrokeWidth(1.5f)
                )
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_EDIT_GHOST_PIN) == null) {
        style.addLayer(
            SymbolLayer(LayerIds.LYR_EDIT_GHOST_PIN, LayerIds.SRC_EDIT_GHOST_PIN).apply {
                setProperties(
                    iconImage(Expression.get("iconId")),
                    iconSize(0.54f),
                    iconAllowOverlap(true),
                    iconIgnorePlacement(true),
                    iconOpacity(0.35f)
                )
            }
        )
    }

    // Distinct shape symbols per AssetType (Square, Diamond, Triangle, Coil Ring, Hexagon, Star)
    if (style.getLayer(LayerIds.LYR_PIN_CIRCLES) == null) {
        style.addLayer(
            SymbolLayer(LayerIds.LYR_PIN_CIRCLES, LayerIds.SRC_PINS).apply {
                setProperties(
                    iconImage(Expression.get("iconId")),
                    iconSize(0.54f),
                    iconAllowOverlap(true),
                    iconIgnorePlacement(true),
                    iconOpacity(Expression.get("opacity"))
                )
                iconOpacityTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_DRAFT_LINE) == null) {
        style.addLayer(
            LineLayer(LayerIds.LYR_DRAFT_LINE, LayerIds.SRC_DRAFT_LINE).apply {
                setProperties(
                    lineColor(Expression.get("color")),
                    lineWidth(5f),
                    lineCap(Property.LINE_CAP_ROUND),
                    lineJoin(Property.LINE_JOIN_ROUND)
                )
                lineOpacityTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_DRAFT_MIDPOINTS) == null) {
        style.addLayer(
            CircleLayer(LayerIds.LYR_DRAFT_MIDPOINTS, LayerIds.SRC_DRAFT_MIDPOINTS).apply {
                setProperties(
                    circleColor(if (isNight) "#0B111E" else "#FFFFFF"),
                    circleRadius(9f),
                    circleOpacity(0.58f),
                    circleStrokeColor("#00E5FF"),
                    circleStrokeWidth(1.5f)
                )
                circleOpacityTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_TAIL_HALO) == null) {
        style.addLayer(
            CircleLayer(LayerIds.LYR_TAIL_HALO, LayerIds.SRC_TAIL_HALO).withProperties(
                circleColor("#00E5FF"),
                circleRadius(10f),
                circleOpacity(0f)
            )
        )
    }

    if (style.getLayer(LayerIds.LYR_DRAFT_SELECTION_RING) == null) {
        style.addLayer(
            CircleLayer(LayerIds.LYR_DRAFT_SELECTION_RING, LayerIds.SRC_DRAFT_SELECTION_RING).apply {
                setProperties(
                    circleColor("#FFB300"),
                    circleOpacity(0.24f),
                    circleRadius(16.5f),
                    circleStrokeColor("#FFB300"),
                    circleStrokeWidth(3.0f)
                )
                circleRadiusTransition = dataFade
                circleOpacityTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_DRAFT_DOTS) == null) {
        style.addLayer(
            CircleLayer(LayerIds.LYR_DRAFT_DOTS, LayerIds.SRC_DRAFT_DOTS).apply {
                setProperties(
                    circleColor(Expression.get("color")),
                    circleRadius(Expression.get("radius")),
                    circleStrokeColor("#FFFFFF"),
                    circleStrokeWidth(2.2f)
                )
                circleRadiusTransition = dataFade
                circleOpacityTransition = dataFade
                circleColorTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_SNAP_TETHER) == null) {
        style.addLayer(
            LineLayer(LayerIds.LYR_SNAP_TETHER, LayerIds.SRC_SNAP_TETHER).apply {
                setProperties(
                    lineColor("#00E5FF"),
                    lineWidth(3f),
                    lineDasharray(arrayOf(2.2f, 1.8f)),
                    lineCap(Property.LINE_CAP_ROUND)
                )
                lineOpacityTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_OTDR_HALO) == null) {
        style.addLayer(
            CircleLayer(LayerIds.LYR_OTDR_HALO, LayerIds.SRC_OTDR_FAULT).withProperties(
                circleColor("#FF3D57"),
                circleRadius(12f),
                circleOpacity(0f)
            )
        )
    }

    if (style.getLayer(LayerIds.LYR_OTDR_CORE) == null) {
        style.addLayer(
            CircleLayer(LayerIds.LYR_OTDR_CORE, LayerIds.SRC_OTDR_FAULT).apply {
                setProperties(
                    circleColor("#FF3D57"),
                    circleRadius(9f),
                    circleStrokeColor("#FFFFFF"),
                    circleStrokeWidth(2.5f)
                )
                circleOpacityTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_GPS_HALO) == null) {
        style.addLayer(
            CircleLayer(LayerIds.LYR_GPS_HALO, LayerIds.SRC_GPS_PUCK).apply {
                setProperties(
                    circleColor("#2979FF"),
                    circleRadius(16f),
                    circleOpacity(0.25f)
                )
                circleOpacityTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_GPS_DOT) == null) {
        style.addLayer(
            CircleLayer(LayerIds.LYR_GPS_DOT, LayerIds.SRC_GPS_PUCK).apply {
                setProperties(
                    circleColor("#2979FF"),
                    circleRadius(7f),
                    circleStrokeColor("#FFFFFF"),
                    circleStrokeWidth(2.5f)
                )
                circleOpacityTransition = dataFade
            }
        )
    }

    // All label layers are added strictly ABOVE dots/icons so text never hides behind markers
    if (style.getLayer(LayerIds.LYR_DRAFT_MIDPOINTS_PLUS) == null) {
        style.addLayer(
            SymbolLayer(LayerIds.LYR_DRAFT_MIDPOINTS_PLUS, LayerIds.SRC_DRAFT_MIDPOINTS).apply {
                setProperties(
                    textField("+"),
                    textFont(arrayOf("Noto Sans Regular")),
                    textSize(13f),
                    textColor(if (isNight) "#E2F8FF" else "#0F172A"),
                    textOpacity(0.85f),
                    textAllowOverlap(true),
                    textIgnorePlacement(true)
                )
                textOpacityTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_CORRIDOR_BADGE_TXT) == null) {
        style.addLayer(
            SymbolLayer(LayerIds.LYR_CORRIDOR_BADGE_TXT, LayerIds.SRC_CORRIDOR_BADGES).apply {
                setProperties(
                    textField(Expression.get("count")),
                    textFont(arrayOf("Noto Sans Regular")),
                    textSize(11f),
                    textColor("#FFFFFF"),
                    textAllowOverlap(true),
                    textIgnorePlacement(true)
                )
                textOpacityTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_SERVICE_AREA_LABEL) == null) {
        style.addLayer(
            SymbolLayer(LayerIds.LYR_SERVICE_AREA_LABEL, LayerIds.SRC_SERVICE_AREA_LINE).apply {
                setProperties(
                    textField(Expression.get("areaName")),
                    textFont(arrayOf("Noto Sans Regular")),
                    textSize(10.5f),
                    textColor(if (isNight) "#7DD3FC" else "#0369A1"),
                    textHaloColor(haloColor),
                    textHaloWidth(1.8f),
                    textOffset(arrayOf(0f, -1.0f)),
                    textAllowOverlap(false)
                )
                textOpacityTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_PIN_LABELS) == null) {
        style.addLayer(
            SymbolLayer(LayerIds.LYR_PIN_LABELS, LayerIds.SRC_PINS).apply {
                setProperties(
                    textField(Expression.get("label")),
                    textFont(arrayOf("Noto Sans Regular")),
                    textSize(11f),
                    textVariableAnchor(
                        arrayOf(
                            Property.TEXT_ANCHOR_TOP,
                            Property.TEXT_ANCHOR_BOTTOM,
                            Property.TEXT_ANCHOR_LEFT,
                            Property.TEXT_ANCHOR_RIGHT
                        )
                    ),
                    textRadialOffset(1.35f),
                    textColor(labelColor),
                    textHaloColor(haloColor),
                    textHaloWidth(2.0f),
                    textOpacity(Expression.get("opacity")),
                    textAllowOverlap(false)
                )
                textOpacityTransition = dataFade
            }
        )
    }

    if (style.getLayer(LayerIds.LYR_OTDR_LABEL) == null) {
        style.addLayer(
            SymbolLayer(LayerIds.LYR_OTDR_LABEL, LayerIds.SRC_OTDR_FAULT).apply {
                setProperties(
                    textField("OTDR FAULT"),
                    textFont(arrayOf("Noto Sans Regular")),
                    textSize(11f),
                    textOffset(arrayOf(0f, -1.8f)),
                    textColor("#FFFFFF"),
                    textHaloColor("#FF3D57"),
                    textHaloWidth(2.2f),
                    textAllowOverlap(true),
                    textIgnorePlacement(true)
                )
                textOpacityTransition = dataFade
            }
        )
    }
}

private object OverlayIconIds {
    const val PIN_OLT = "ft-pin-olt"
    const val PIN_OLT_DIM = "ft-pin-olt-dim"
    const val PIN_NAP = "ft-pin-nap"
    const val PIN_NAP_DIM = "ft-pin-nap-dim"
    const val PIN_SC = "ft-pin-sc"
    const val PIN_SC_DIM = "ft-pin-sc-dim"
    const val PIN_POLE = "ft-pin-pole"
    const val PIN_POLE_DIM = "ft-pin-pole-dim"
    const val PIN_LOOP = "ft-pin-loop"
    const val PIN_LOOP_DIM = "ft-pin-loop-dim"
    const val PIN_ROUTER = "ft-pin-router"
    const val PIN_ROUTER_DIM = "ft-pin-router-dim"

    const val REPAIR_RED = "ft-repair-red"
    const val REPAIR_AMBER = "ft-repair-amber"
    const val REPAIR_DIM = "ft-repair-dim"
    const val REPAIR_CAP_RED = "ft-repair-cap-red"
    const val REPAIR_CAP_AMBER = "ft-repair-cap-amber"
    const val REPAIR_CAP_DIM = "ft-repair-cap-dim"
}

private fun registerOverlaySymbolBitmaps(style: Style) {
    val muted = android.graphics.Color.parseColor("#9E9E9E")
    val entries = listOf(
        OverlayIconIds.PIN_OLT to createAssetShapeBitmap(AssetType.OLT, AssetPinVisuals.colorInt(AssetType.OLT)),
        OverlayIconIds.PIN_OLT_DIM to createAssetShapeBitmap(AssetType.OLT, muted),
        OverlayIconIds.PIN_NAP to createAssetShapeBitmap(AssetType.NAP, AssetPinVisuals.colorInt(AssetType.NAP)),
        OverlayIconIds.PIN_NAP_DIM to createAssetShapeBitmap(AssetType.NAP, muted),
        OverlayIconIds.PIN_SC to createAssetShapeBitmap(AssetType.SPLICE_CLOSURE, AssetPinVisuals.colorInt(AssetType.SPLICE_CLOSURE)),
        OverlayIconIds.PIN_SC_DIM to createAssetShapeBitmap(AssetType.SPLICE_CLOSURE, muted),
        OverlayIconIds.PIN_POLE to createAssetShapeBitmap(AssetType.POLE, AssetPinVisuals.colorInt(AssetType.POLE)),
        OverlayIconIds.PIN_POLE_DIM to createAssetShapeBitmap(AssetType.POLE, muted),
        OverlayIconIds.PIN_LOOP to createAssetShapeBitmap(AssetType.SLACK_COIL, AssetPinVisuals.colorInt(AssetType.SLACK_COIL)),
        OverlayIconIds.PIN_LOOP_DIM to createAssetShapeBitmap(AssetType.SLACK_COIL, muted),
        OverlayIconIds.PIN_ROUTER to createAssetShapeBitmap(AssetType.ROUTER, AssetPinVisuals.colorInt(AssetType.ROUTER)),
        OverlayIconIds.PIN_ROUTER_DIM to createAssetShapeBitmap(AssetType.ROUTER, muted),
        OverlayIconIds.REPAIR_RED to createRepairNecklaceBitmap(android.graphics.Color.parseColor("#FF3D57")),
        OverlayIconIds.REPAIR_AMBER to createRepairNecklaceBitmap(android.graphics.Color.parseColor("#FFB300")),
        OverlayIconIds.REPAIR_DIM to createRepairNecklaceBitmap(muted),
        OverlayIconIds.REPAIR_CAP_RED to createRepairEndCapBitmap(android.graphics.Color.parseColor("#FF3D57")),
        OverlayIconIds.REPAIR_CAP_AMBER to createRepairEndCapBitmap(android.graphics.Color.parseColor("#FFB300")),
        OverlayIconIds.REPAIR_CAP_DIM to createRepairEndCapBitmap(muted)
    )
    entries.forEach { (id, bmp) ->
        if (style.getImage(id) == null) {
            style.addImage(id, bmp)
        }
    }
}

private fun createAssetShapeBitmap(type: AssetType, fillColorInt: Int): Bitmap {
    val size = 64
    val cx = size / 2f
    val cy = size / 2f
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = fillColorInt
    }
    val whiteStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5.5f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        color = android.graphics.Color.WHITE
    }
    val outerHairline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7.5f
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        color = android.graphics.Color.argb(110, 11, 17, 30)
    }

    when (type) {
        AssetType.NAP -> {
            val rect = RectF(cx - 18f, cy - 18f, cx + 18f, cy + 18f)
            canvas.drawRoundRect(rect, 7f, 7f, outerHairline)
            canvas.drawRoundRect(rect, 7f, 7f, fillPaint)
            canvas.drawRoundRect(rect, 7f, 7f, whiteStroke)
        }
        AssetType.SPLICE_CLOSURE -> {
            val r = 21f
            val path = Path().apply {
                moveTo(cx, cy - r)
                lineTo(cx + r, cy)
                lineTo(cx, cy + r)
                lineTo(cx - r, cy)
                close()
            }
            canvas.drawPath(path, outerHairline)
            canvas.drawPath(path, fillPaint)
            canvas.drawPath(path, whiteStroke)
        }
        AssetType.POLE -> {
            val path = Path().apply {
                moveTo(cx, cy - 21f)
                lineTo(cx + 20f, cy + 17f)
                lineTo(cx - 20f, cy + 17f)
                close()
            }
            canvas.drawPath(path, outerHairline)
            canvas.drawPath(path, fillPaint)
            canvas.drawPath(path, whiteStroke)
        }
        AssetType.SLACK_COIL -> {
            val coilRadius = 17f
            val ringOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 11.5f
                color = android.graphics.Color.WHITE
            }
            val ringHair = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 13.5f
                color = android.graphics.Color.argb(110, 11, 17, 30)
            }
            val ringCore = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 7.5f
                color = fillColorInt
            }
            canvas.drawCircle(cx, cy, coilRadius, ringHair)
            canvas.drawCircle(cx, cy, coilRadius, ringOuter)
            canvas.drawCircle(cx, cy, coilRadius, ringCore)
        }
        AssetType.ROUTER -> {
            val r = 20.5f
            val path = Path()
            for (i in 0 until 6) {
                val angle = Math.toRadians((60 * i - 30).toDouble())
                val x = cx + (r * cos(angle)).toFloat()
                val y = cy + (r * sin(angle)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            canvas.drawPath(path, outerHairline)
            canvas.drawPath(path, fillPaint)
            canvas.drawPath(path, whiteStroke)
        }
        AssetType.OLT -> {
            val outerR = 23.5f
            val innerR = 10.5f
            val path = Path()
            for (i in 0 until 10) {
                val r = if (i % 2 == 0) outerR else innerR
                val angle = Math.toRadians((36.0 * i) - 90.0)
                val x = cx + (r * cos(angle)).toFloat()
                val y = cy + (r * sin(angle)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            val starStroke = Paint(whiteStroke).apply { strokeWidth = 4.5f }
            val starHair = Paint(outerHairline).apply { strokeWidth = 6.5f }
            canvas.drawPath(path, starHair)
            canvas.drawPath(path, fillPaint)
            canvas.drawPath(path, starStroke)
        }
    }
    return bitmap
}

/**
 * Generates a crisp, compact 20dp perpendicular cross-strip marker across the fiber line.
 * Drawn horizontal across the vertical cable axis (`halfLen = 20f` at `iconSize(0.50f)` -> 20dp)
 * with high-contrast dark border and bright amber/red core so the cable color remains distinct.
 */
private fun createRepairNecklaceBitmap(coreColorInt: Int): Bitmap {
    val size = 64
    val cx = size / 2f
    val cy = size / 2f
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val halfLen = 20f
    val darkBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 10.5f
        strokeCap = Paint.Cap.BUTT
        color = android.graphics.Color.argb(235, 11, 17, 30)
    }
    val innerBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7.5f
        strokeCap = Paint.Cap.BUTT
        color = android.graphics.Color.WHITE
    }
    val coreBar = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5.0f
        strokeCap = Paint.Cap.BUTT
        color = coreColorInt
    }
    canvas.drawLine(cx - halfLen, cy, cx + halfLen, cy, darkBorder)
    canvas.drawLine(cx - (halfLen - 1.5f), cy, cx + (halfLen - 1.5f), cy, innerBorder)
    canvas.drawLine(cx - (halfLen - 1.5f), cy, cx + (halfLen - 1.5f), cy, coreBar)
    return bitmap
}

/**
 * Generates a crisp perpendicular end-cap tick marker for replaced fiber span boundaries.
 */
private fun createRepairEndCapBitmap(coreColorInt: Int): Bitmap {
    val size = 64
    val cx = size / 2f
    val cy = size / 2f
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val halfLen = 17.5f
    val darkBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 8.5f
        strokeCap = Paint.Cap.SQUARE
        color = android.graphics.Color.argb(230, 11, 17, 30)
    }
    val coreBar = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4.5f
        strokeCap = Paint.Cap.BUTT
        color = coreColorInt
    }
    canvas.drawLine(cx - halfLen, cy, cx + halfLen, cy, darkBorder)
    canvas.drawLine(cx - halfLen, cy, cx + halfLen, cy, coreBar)
    return bitmap
}

private fun updatePulseLayers(
    style: Style,
    pulseProgress: Float,
    data: MapRenderData
) {
    val tailActive = (data.isDrawingMode || data.showExtendPulseHalo) && data.activeDraftVertices.isNotEmpty()
    val haloColorHex = if (data.extendFromStartOrigin) "#00E676" else "#00E5FF"
    style.getLayerAs<CircleLayer>(LayerIds.LYR_TAIL_HALO)?.setProperties(
        circleColor(haloColorHex),
        circleRadius(10f + 13f * pulseProgress),
        circleOpacity(if (tailActive) (1f - pulseProgress) * 0.78f else 0f)
    )

    val otdrActive = data.otdrFaultPoint != null
    style.getLayerAs<CircleLayer>(LayerIds.LYR_OTDR_HALO)?.setProperties(
        circleRadius(12f + 18f * pulseProgress),
        circleOpacity(if (otdrActive) (1f - pulseProgress) * 0.8f else 0f)
    )

    val suspectActive = data.otdrFaultPoint != null && data.otdrSuspectRepairUuids.isNotEmpty()
    style.getLayerAs<CircleLayer>(LayerIds.LYR_REPAIR_SUSPECT)?.setProperties(
        circleRadius(12f + 7f * pulseProgress),
        circleOpacity(if (suspectActive) (1f - pulseProgress) * 0.7f else 0f)
    )
}

private fun pushRenderDataToStyle(
    style: Style,
    data: MapRenderData
) {
    val selectedId = data.selectedRouteUuid
    val mutedGray = "#9E9E9E"

    // 1. Offline reference graticule when no PMTiles loaded
    val gridFeatures = if (data.showOfflineGrid) buildLocalGridFeatures(data) else emptyList()
    style.getSourceAs<GeoJsonSource>(LayerIds.SRC_GRID)
        ?.setGeoJson(FeatureCollection.fromFeatures(gridFeatures))

    // 1b. Dynamic Home Service Area boundary outline (hidden when inside/hovering, shown when zoomed out or panned away)
    val svcArea = data.serviceAreaConfig
    if (data.showServiceAreaOutline && svcArea != null && svcArea.isConfigured && svcArea.bounds.isValid) {
        val b = svcArea.bounds
        val ring = listOf(
            Point.fromLngLat(b.west, b.south),
            Point.fromLngLat(b.west, b.north),
            Point.fromLngLat(b.east, b.north),
            Point.fromLngLat(b.east, b.south),
            Point.fromLngLat(b.west, b.south)
        )
        val fillFeature = Feature.fromGeometry(Polygon.fromLngLats(listOf(ring)))
        val outlineFeature = Feature.fromGeometry(LineString.fromLngLats(ring))
        val labelFeature = Feature.fromGeometry(
            Point.fromLngLat(b.centerLng(), b.north)
        ).apply {
            addStringProperty("areaName", svcArea.areaName)
        }
        style.getSourceAs<GeoJsonSource>(LayerIds.SRC_SERVICE_AREA_FILL)
            ?.setGeoJson(FeatureCollection.fromFeatures(listOf(fillFeature)))
        style.getSourceAs<GeoJsonSource>(LayerIds.SRC_SERVICE_AREA_LINE)
            ?.setGeoJson(FeatureCollection.fromFeatures(listOf(outlineFeature, labelFeature)))
    } else {
        style.getSourceAs<GeoJsonSource>(LayerIds.SRC_SERVICE_AREA_FILL)
            ?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        style.getSourceAs<GeoJsonSource>(LayerIds.SRC_SERVICE_AREA_LINE)
            ?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
    }

    // 2. Solo fiber segments + highlight casing when selected
    val soloFeatures = mutableListOf<Feature>()
    val soloCasingFeatures = mutableListOf<Feature>()
    val visibleRouteMap = data.routes.filter { it.route.isVisible }.associateBy { it.route.uuid }

    // If a route is selected/isolated, render its full polyline prominently on top
    // (or as 0.35f Ghost original while editing its dots), and gray out all other lines.
    if (selectedId != null) {
        data.routes.filter { it.route.isVisible && it.vertices.size >= 2 }.forEach { details ->
            val pts = details.vertices.map { Point.fromLngLat(it.longitude, it.latitude) }
            val line = LineString.fromLngLats(pts)
            val isSelected = details.route.uuid == selectedId
            val isGhostOriginalSelected = isSelected && data.isEditRouteMode
            if (isSelected && !isGhostOriginalSelected) {
                soloCasingFeatures.add(
                    Feature.fromGeometry(line).apply {
                        addStringProperty("color", "#FFFFFF")
                        addNumberProperty("width", 10f)
                        addNumberProperty("opacity", 0.9f)
                    }
                )
            }
            soloFeatures.add(
                Feature.fromGeometry(line).apply {
                    addStringProperty("color", if (isSelected) details.route.colorHex else mutedGray)
                    addNumberProperty("width", if (isGhostOriginalSelected) 4.5f else if (isSelected) 6f else 3.2f)
                    addNumberProperty("opacity", if (isGhostOriginalSelected) 0.35f else if (isSelected) 1.0f else 0.5f)
                }
            )
        }
        // Hide multi-color corridor overlays during solo gray-out isolation
        style.getSourceAs<GeoJsonSource>(LayerIds.SRC_CORRIDOR_CASING)
            ?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        style.getSourceAs<GeoJsonSource>(LayerIds.SRC_CORRIDOR_SEGMENTS)
            ?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        style.getSourceAs<GeoJsonSource>(LayerIds.SRC_CORRIDOR_JUNCTIONS)
            ?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
        style.getSourceAs<GeoJsonSource>(LayerIds.SRC_CORRIDOR_BADGES)
            ?.setGeoJson(FeatureCollection.fromFeatures(emptyArray()))
    } else {
        // Normal mode: Solo segments solid, Shared corridors multi-color segmented
        data.corridorAnalysis.soloSegments.forEach { seg ->
            val pts = seg.points.map { Point.fromLngLat(it.longitude, it.latitude) }
            soloFeatures.add(
                Feature.fromGeometry(LineString.fromLngLats(pts)).apply {
                    addStringProperty("color", seg.route.colorHex)
                    addNumberProperty("width", 4.5f)
                    addNumberProperty("opacity", 1.0f)
                }
            )
        }

        val corridorCasings = mutableListOf<Feature>()
        val corridorSubDashes = mutableListOf<Feature>()
        val corridorBadges = mutableListOf<Feature>()

        data.corridorAnalysis.sharedCorridors.forEach { shared ->
            val line = LineString.fromLngLats(
                listOf(
                    Point.fromLngLat(shared.start.longitude, shared.start.latitude),
                    Point.fromLngLat(shared.end.longitude, shared.end.latitude)
                )
            )
            corridorCasings.add(Feature.fromGeometry(line))

            val segMeters = GeoMath.haversineMeters(shared.start, shared.end).coerceAtLeast(1.0)
            val routeCount = shared.routes.size.coerceAtLeast(2)
            val subCount = ((segMeters / 18.0).toInt()).coerceIn(routeCount * 2, 24)
            for (k in 0 until subCount) {
                val t0 = k.toDouble() / subCount.toDouble()
                val t1 = (k + 1).toDouble() / subCount.toDouble()
                val p0 = Point.fromLngLat(
                    shared.start.longitude + t0 * (shared.end.longitude - shared.start.longitude),
                    shared.start.latitude + t0 * (shared.end.latitude - shared.start.latitude)
                )
                val p1 = Point.fromLngLat(
                    shared.start.longitude + t1 * (shared.end.longitude - shared.start.longitude),
                    shared.start.latitude + t1 * (shared.end.latitude - shared.start.latitude)
                )
                val routeColor = shared.routes[k % routeCount].colorHex
                corridorSubDashes.add(
                    Feature.fromGeometry(LineString.fromLngLats(listOf(p0, p1))).apply {
                        addStringProperty("color", routeColor)
                    }
                )
            }

            corridorBadges.add(
                Feature.fromGeometry(Point.fromLngLat(shared.midpoint.longitude, shared.midpoint.latitude)).apply {
                    addStringProperty("count", shared.routes.size.toString())
                }
            )
        }

        val junctionDots = data.corridorAnalysis.junctionSplitDots.map { pt ->
            Feature.fromGeometry(Point.fromLngLat(pt.longitude, pt.latitude))
        }

        style.getSourceAs<GeoJsonSource>(LayerIds.SRC_CORRIDOR_CASING)
            ?.setGeoJson(FeatureCollection.fromFeatures(corridorCasings))
        style.getSourceAs<GeoJsonSource>(LayerIds.SRC_CORRIDOR_SEGMENTS)
            ?.setGeoJson(FeatureCollection.fromFeatures(corridorSubDashes))
        style.getSourceAs<GeoJsonSource>(LayerIds.SRC_CORRIDOR_JUNCTIONS)
            ?.setGeoJson(FeatureCollection.fromFeatures(junctionDots))
        style.getSourceAs<GeoJsonSource>(LayerIds.SRC_CORRIDOR_BADGES)
            ?.setGeoJson(FeatureCollection.fromFeatures(corridorBadges))
    }

    style.getSourceAs<GeoJsonSource>(LayerIds.SRC_SOLO_CASING)
        ?.setGeoJson(FeatureCollection.fromFeatures(soloCasingFeatures))
    style.getSourceAs<GeoJsonSource>(LayerIds.SRC_SOLO_LINES)
        ?.setGeoJson(FeatureCollection.fromFeatures(soloFeatures))

    // 3. Repair spans (strictly bounded [startChainageMeters..endChainageMeters] with perpendicular end-caps)
    //    & 20dp cross-strip point markers
    val spanFeatures = mutableListOf<Feature>()
    val pointRepairFeatures = mutableListOf<Feature>()
    data.repairs.filter { it.isVisible }.forEach { repair ->
        val routeDetails = visibleRouteMap[repair.routeUuid]
        val isDimmed = selectedId != null && repair.routeUuid != selectedId
        val isSuspect = data.otdrSuspectRepairUuids.contains(repair.uuid)
        val routePts = routeDetails?.vertices?.map { LatLngPoint(it.latitude, it.longitude) }.orEmpty()
        val boundedSpan = if (repair.repairType == RepairType.REPLACED_SPAN.name && repair.endChainageMeters != null && routeDetails != null) {
            GeoMath.computeBoundedRepairSpan(
                routePoints = routePts,
                startChainageMeters = repair.startChainageMeters,
                endChainageMeters = repair.endChainageMeters
            )
        } else null

        if (boundedSpan != null) {
            spanFeatures.add(
                Feature.fromGeometry(
                    LineString.fromLngLats(boundedSpan.polyline.map { Point.fromLngLat(it.longitude, it.latitude) })
                )
            )
            val capIconId = when {
                isDimmed -> OverlayIconIds.REPAIR_CAP_DIM
                isSuspect -> OverlayIconIds.REPAIR_CAP_AMBER
                else -> OverlayIconIds.REPAIR_CAP_RED
            }
            pointRepairFeatures.add(
                Feature.fromGeometry(Point.fromLngLat(boundedSpan.startCapPoint.longitude, boundedSpan.startCapPoint.latitude)).apply {
                    addStringProperty("iconId", capIconId)
                    addNumberProperty("bearing", boundedSpan.startCapBearingDeg.toFloat())
                    addNumberProperty("opacity", if (isDimmed) 0.45f else 1.0f)
                    addBooleanProperty("isSuspect", isSuspect)
                }
            )
            pointRepairFeatures.add(
                Feature.fromGeometry(Point.fromLngLat(boundedSpan.endCapPoint.longitude, boundedSpan.endCapPoint.latitude)).apply {
                    addStringProperty("iconId", capIconId)
                    addNumberProperty("bearing", boundedSpan.endCapBearingDeg.toFloat())
                    addNumberProperty("opacity", if (isDimmed) 0.45f else 1.0f)
                    addBooleanProperty("isSuspect", false)
                }
            )
        } else {
            val cableBearing = GeoMath.bearingAtDistanceDegrees(routePts, repair.startChainageMeters)
            val repairIconId = when {
                isDimmed -> OverlayIconIds.REPAIR_DIM
                isSuspect -> OverlayIconIds.REPAIR_AMBER
                else -> OverlayIconIds.REPAIR_RED
            }
            pointRepairFeatures.add(
                Feature.fromGeometry(Point.fromLngLat(repair.startLng, repair.startLat)).apply {
                    addStringProperty("iconId", repairIconId)
                    addNumberProperty("bearing", cableBearing.toFloat())
                    addNumberProperty("opacity", if (isDimmed) 0.45f else 1.0f)
                    addBooleanProperty("isSuspect", isSuspect)
                }
            )
        }
    }
    style.getSourceAs<GeoJsonSource>(LayerIds.SRC_REPAIR_SPANS)
        ?.setGeoJson(FeatureCollection.fromFeatures(spanFeatures))
    style.getSourceAs<GeoJsonSource>(LayerIds.SRC_REPAIR_POINTS)
        ?.setGeoJson(FeatureCollection.fromFeatures(pointRepairFeatures))

    // 4. Asset Pins (plus Edit Mode Ghost + Solid Pin Preview)
    fun resolvePinIconId(assetType: String, isDimmed: Boolean): String = when (assetType) {
        AssetType.OLT.name -> if (isDimmed) OverlayIconIds.PIN_OLT_DIM else OverlayIconIds.PIN_OLT
        AssetType.NAP.name -> if (isDimmed) OverlayIconIds.PIN_NAP_DIM else OverlayIconIds.PIN_NAP
        AssetType.SPLICE_CLOSURE.name -> if (isDimmed) OverlayIconIds.PIN_SC_DIM else OverlayIconIds.PIN_SC
        AssetType.SLACK_COIL.name -> if (isDimmed) OverlayIconIds.PIN_LOOP_DIM else OverlayIconIds.PIN_LOOP
        AssetType.ROUTER.name -> if (isDimmed) OverlayIconIds.PIN_ROUTER_DIM else OverlayIconIds.PIN_ROUTER
        else -> if (isDimmed) OverlayIconIds.PIN_POLE_DIM else OverlayIconIds.PIN_POLE
    }

    val editingCandidate = data.editingPinCandidate
    val editingOriginal = data.editingPinOriginal
    val effectivePins = if (editingCandidate != null) {
        data.pins.filter { it.isVisible && it.uuid != editingCandidate.uuid } + editingCandidate
    } else {
        data.pins.filter { it.isVisible }
    }

    val pinFeatures = effectivePins.map { pin ->
        val isDimmed = selectedId != null && pin.routeUuid != selectedId && pin.uuid != editingCandidate?.uuid
        val iconId = resolvePinIconId(pin.assetType, isDimmed)
        val displayLabel = if (pin.assetType == AssetType.SLACK_COIL.name && pin.loopMeters > 0.0) {
            "${pin.label} (+${GeoMath.formatCompactMeters(pin.loopMeters)})"
        } else {
            pin.label
        }
        Feature.fromGeometry(Point.fromLngLat(pin.longitude, pin.latitude)).apply {
            addStringProperty("iconId", iconId)
            addStringProperty("label", displayLabel)
            addNumberProperty("opacity", if (isDimmed) 0.45f else 1.0f)
        }
    }
    style.getSourceAs<GeoJsonSource>(LayerIds.SRC_PINS)
        ?.setGeoJson(FeatureCollection.fromFeatures(pinFeatures))

    // 4b. Ghost + Solid Preview overlays for moved pins and moved fiber vertex dots
    val ghostConnectorFeatures = mutableListOf<Feature>()
    val ghostDotFeatures = mutableListOf<Feature>()
    val ghostPinFeatures = mutableListOf<Feature>()

    if (editingOriginal != null && editingCandidate != null) {
        val movedMeters = GeoMath.haversineMeters(
            editingOriginal.latitude, editingOriginal.longitude,
            editingCandidate.latitude, editingCandidate.longitude
        )
        if (movedMeters > 0.05) {
            ghostPinFeatures.add(
                Feature.fromGeometry(Point.fromLngLat(editingOriginal.longitude, editingOriginal.latitude)).apply {
                    addStringProperty("iconId", resolvePinIconId(editingOriginal.assetType, isDimmed = false))
                }
            )
            ghostConnectorFeatures.add(
                Feature.fromGeometry(
                    LineString.fromLngLats(
                        listOf(
                            Point.fromLngLat(editingOriginal.longitude, editingOriginal.latitude),
                            Point.fromLngLat(editingCandidate.longitude, editingCandidate.latitude)
                        )
                    )
                )
            )
        }
    }

    data.draftGhostMoves.forEach { (origPt, candidatePt) ->
        if (GeoMath.haversineMeters(origPt, candidatePt) > 0.05) {
            ghostDotFeatures.add(
                Feature.fromGeometry(Point.fromLngLat(origPt.longitude, origPt.latitude))
            )
            ghostConnectorFeatures.add(
                Feature.fromGeometry(
                    LineString.fromLngLats(
                        listOf(
                            Point.fromLngLat(origPt.longitude, origPt.latitude),
                            Point.fromLngLat(candidatePt.longitude, candidatePt.latitude)
                        )
                    )
                )
            )
        }
    }

    style.getSourceAs<GeoJsonSource>(LayerIds.SRC_EDIT_GHOST_CONNECTORS)
        ?.setGeoJson(FeatureCollection.fromFeatures(ghostConnectorFeatures))
    style.getSourceAs<GeoJsonSource>(LayerIds.SRC_EDIT_GHOST_DOTS)
        ?.setGeoJson(FeatureCollection.fromFeatures(ghostDotFeatures))
    style.getSourceAs<GeoJsonSource>(LayerIds.SRC_EDIT_GHOST_PIN)
        ?.setGeoJson(FeatureCollection.fromFeatures(ghostPinFeatures))

    // 5. Active Drawing / Isolated Solid Edit Preview Overlay (alpha = 1.0f)
    val draftVerts = data.activeDraftVertices
    val draftLineFeatures = if (draftVerts.size >= 2) {
        listOf(
            Feature.fromGeometry(
                LineString.fromLngLats(draftVerts.map { Point.fromLngLat(it.longitude, it.latitude) })
            ).apply {
                addStringProperty("color", data.activeDraftColorHex ?: "#00E5FF")
            }
        )
    } else emptyList()

    val draftDotFeatures = draftVerts.mapIndexed { idx, pt ->
        val isTail = data.isDrawingMode && idx == draftVerts.lastIndex
        val isOriginDot = data.isEditRouteMode && idx == 0
        val isExtendAnchor = data.showExtendPulseHalo && (
            (data.extendFromStartOrigin && idx == 0) ||
                (!data.extendFromStartOrigin && idx == draftVerts.lastIndex)
            )
        val isEditSelected = data.isEditRouteMode && idx == data.editSelectedVertexIndex
        val color = when {
            isEditSelected -> "#FFB300"
            isExtendAnchor -> if (data.extendFromStartOrigin) "#00E676" else "#00E5FF"
            isOriginDot -> "#00E676"
            isTail -> "#00E676"
            else -> data.activeDraftColorHex ?: "#00E5FF"
        }
        val radius = when {
            isEditSelected -> 10.5f
            isExtendAnchor -> 9.0f
            isOriginDot -> 8.5f
            data.isEditRouteMode -> 7.5f
            isTail -> 8.5f
            else -> 6f
        }
        Feature.fromGeometry(Point.fromLngLat(pt.longitude, pt.latitude)).apply {
            addStringProperty("color", color)
            addNumberProperty("radius", radius)
        }
    }

    val selectionRingFeatures = if (data.isEditRouteMode &&
        data.editSelectedVertexIndex != null &&
        data.editSelectedVertexIndex in draftVerts.indices
    ) {
        val selPt = draftVerts[data.editSelectedVertexIndex]
        listOf(Feature.fromGeometry(Point.fromLngLat(selPt.longitude, selPt.latitude)))
    } else emptyList()

    val midpointFeatures = if (data.isEditRouteMode && data.showEditMidpoints && draftVerts.size >= 2) {
        val out = mutableListOf<Feature>()
        for (i in 0 until draftVerts.lastIndex) {
            val a = draftVerts[i]
            val b = draftVerts[i + 1]
            if (GeoMath.haversineMeters(a, b) >= 1.5) {
                val mid = GeoMath.midpointLatLng(a, b)
                out.add(Feature.fromGeometry(Point.fromLngLat(mid.longitude, mid.latitude)))
            }
        }
        out
    } else emptyList()

    val haloAnchor = when {
        data.isDrawingMode && draftVerts.isNotEmpty() -> draftVerts.last()
        data.showExtendPulseHalo && draftVerts.isNotEmpty() -> {
            if (data.extendFromStartOrigin) draftVerts.first() else draftVerts.last()
        }
        else -> null
    }
    val tailHaloFeatures = if (haloAnchor != null) {
        listOf(Feature.fromGeometry(Point.fromLngLat(haloAnchor.longitude, haloAnchor.latitude)))
    } else emptyList()

    style.getSourceAs<GeoJsonSource>(LayerIds.SRC_DRAFT_LINE)
        ?.setGeoJson(FeatureCollection.fromFeatures(draftLineFeatures))
    style.getSourceAs<GeoJsonSource>(LayerIds.SRC_DRAFT_SELECTION_RING)
        ?.setGeoJson(FeatureCollection.fromFeatures(selectionRingFeatures))
    style.getSourceAs<GeoJsonSource>(LayerIds.SRC_DRAFT_DOTS)
        ?.setGeoJson(FeatureCollection.fromFeatures(draftDotFeatures))
    style.getSourceAs<GeoJsonSource>(LayerIds.SRC_DRAFT_MIDPOINTS)
        ?.setGeoJson(FeatureCollection.fromFeatures(midpointFeatures))
    style.getSourceAs<GeoJsonSource>(LayerIds.SRC_TAIL_HALO)
        ?.setGeoJson(FeatureCollection.fromFeatures(tailHaloFeatures))

    // 6. Magnetic Snap Tether
    val tetherFeatures = if (data.snapTetherStart != null && data.snapTetherEnd != null) {
        listOf(
            Feature.fromGeometry(
                LineString.fromLngLats(
                    listOf(
                        Point.fromLngLat(data.snapTetherStart.longitude, data.snapTetherStart.latitude),
                        Point.fromLngLat(data.snapTetherEnd.longitude, data.snapTetherEnd.latitude)
                    )
                )
            )
        )
    } else emptyList()
    style.getSourceAs<GeoJsonSource>(LayerIds.SRC_SNAP_TETHER)
        ?.setGeoJson(FeatureCollection.fromFeatures(tetherFeatures))

    // 7. OTDR Fault Target Pulsing Ring
    val otdrFeatures = if (data.otdrFaultPoint != null) {
        listOf(
            Feature.fromGeometry(
                Point.fromLngLat(data.otdrFaultPoint.longitude, data.otdrFaultPoint.latitude)
            )
        )
    } else emptyList()
    style.getSourceAs<GeoJsonSource>(LayerIds.SRC_OTDR_FAULT)
        ?.setGeoJson(FeatureCollection.fromFeatures(otdrFeatures))

    // 8. Offline GPS Puck
    val gpsFeatures = if (data.gpsTelemetry.latitude != null && data.gpsTelemetry.longitude != null) {
        listOf(
            Feature.fromGeometry(
                Point.fromLngLat(data.gpsTelemetry.longitude, data.gpsTelemetry.latitude)
            )
        )
    } else emptyList()
    style.getSourceAs<GeoJsonSource>(LayerIds.SRC_GPS_PUCK)
        ?.setGeoJson(FeatureCollection.fromFeatures(gpsFeatures))
}

private fun buildLocalGridFeatures(data: MapRenderData): List<Feature> {
    val anchorLat = data.gpsTelemetry.latitude
        ?: data.routes.firstOrNull()?.vertices?.firstOrNull()?.latitude
        ?: 8.5200
    val anchorLng = data.gpsTelemetry.longitude
        ?: data.routes.firstOrNull()?.vertices?.firstOrNull()?.longitude
        ?: 125.9153

    val step = 0.005 // ~550m grid cells
    val baseLat = floor(anchorLat / step) * step
    val baseLng = floor(anchorLng / step) * step
    val features = mutableListOf<Feature>()
    val span = 14

    for (i in -span..span) {
        val lat = baseLat + i * step
        features.add(
            Feature.fromGeometry(
                LineString.fromLngLats(
                    listOf(
                        Point.fromLngLat(baseLng - span * step, lat),
                        Point.fromLngLat(baseLng + span * step, lat)
                    )
                )
            )
        )
        val lng = baseLng + i * step
        features.add(
            Feature.fromGeometry(
                LineString.fromLngLats(
                    listOf(
                        Point.fromLngLat(lng, baseLat - span * step),
                        Point.fromLngLat(lng, baseLat + span * step)
                    )
                )
            )
        )
    }
    return features
}
