package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.db.MapStyleMode
import com.example.ui.screens.MainMapScreen
import com.example.ui.theme.FiberTraceTheme
import com.example.viewmodel.FiberPlantViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val lightScrim = Color.argb(0xCC, 0xF3, 0xF6, 0xFA)
        val darkScrim = Color.argb(0xCC, 0x0B, 0x11, 0x1E)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(darkScrim),
            navigationBarStyle = SystemBarStyle.dark(darkScrim)
        )
        setContent {
            val viewModel: FiberPlantViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val isDark = state.settings.mapStyleMode == MapStyleMode.NIGHT_OUTAGE
            var lastAppliedDark by remember { mutableStateOf(true) }

            LaunchedEffect(isDark) {
                if (isDark != lastAppliedDark) {
                    lastAppliedDark = isDark
                    enableEdgeToEdge(
                        statusBarStyle = if (isDark) {
                            SystemBarStyle.dark(darkScrim)
                        } else {
                            SystemBarStyle.light(lightScrim, darkScrim)
                        },
                        navigationBarStyle = if (isDark) {
                            SystemBarStyle.dark(darkScrim)
                        } else {
                            SystemBarStyle.light(lightScrim, darkScrim)
                        }
                    )
                }
            }

            val locationPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { grants ->
                val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                    grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                if (granted) {
                    viewModel.onLocationPermissionGranted()
                }
            }

            LaunchedEffect(Unit) {
                val hasFine = ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                if (hasFine) {
                    viewModel.onLocationPermissionGranted()
                } else {
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            }

            FiberTraceTheme(darkTheme = isDark) {
                MainMapScreen(
                    state = state,
                    toastEvents = viewModel.toastEvents,
                    onImportPmtilesUri = viewModel::importPmtilesMap,
                    onInstallPhilippinesPmtilesUri = viewModel::installPhilippinesMapFromUri,
                    onSelectOfflineMap = viewModel::selectOfflineMap,
                    onDeleteOfflineMap = viewModel::deleteOfflineMap,
                    onSetStyleMode = viewModel::setMapStyleMode,
                    onSetLabelDensity = viewModel::setLabelDensity,
                    onSetSoundEffectsEnabled = viewModel::setSoundEffectsEnabled,
                    onSetTechName = viewModel::setTechnicianName,
                    onCameraCenterChanged = viewModel::onCameraCenterChanged,
                    onCameraMoving = viewModel::onCameraMoving,
                    onCameraBoundsChanged = viewModel::onCameraBoundsChanged,
                    onUserCameraGestureStarted = viewModel::onUserCameraGestureStarted,
                    onZoomIn = { viewModel.zoomBy(1.0) },
                    onZoomOut = { viewModel.zoomBy(-1.0) },
                    onSnapToHomeServiceArea = viewModel::snapToHomeServiceArea,
                    onUseCurrentViewServiceArea = viewModel::saveServiceAreaFromCurrentView,
                    onAutoFitRoutesServiceArea = viewModel::saveServiceAreaAutoFitRoutes,
                    onUseGpsServiceArea = viewModel::saveServiceAreaFromGps,
                    onSaveServiceAreaName = viewModel::setServiceAreaName,
                    onToggleServiceAreaOutline = viewModel::setServiceAreaBoundaryVisible,
                    onDismissServiceAreaPrompt = viewModel::dismissServiceAreaPrompt,
                    onClearServiceArea = viewModel::clearServiceArea,
                    onMapTap = viewModel::onMapTap,
                    onCenterGps = viewModel::centerOnGps,
                    onOpenRouteSetup = viewModel::openRouteSetupDialog,
                    onOpenEditRouteDetails = viewModel::openEditRouteDetailsDialog,
                    onDismissRouteSetup = viewModel::dismissRouteSetupDialog,
                    onStartDrawingRoute = viewModel::startDrawingRoute,
                    onSaveEditedRouteDetails = viewModel::saveEditedRouteDetails,
                    onSaveDetailsAndEditRouteDots = viewModel::saveDetailsAndEditRouteDots,
                    onSwitchDrawingMode = viewModel::switchDrawingInputMode,
                    onToggleGpsPause = viewModel::toggleGpsDrivePause,
                    onDropDotCrosshair = viewModel::dropDotAtCrosshair,
                    onDropDotGps = viewModel::dropDotAtGps,
                    onUndoDot = viewModel::undoDrawingDot,
                    onRedoDot = viewModel::redoDrawingDot,
                    onSaveDrawing = viewModel::saveDrawingRoute,
                    onCancelDrawing = viewModel::cancelDrawingRoute,
                    onStartRoadMeasure = viewModel::startRoadMeasureMode,
                    onDropRoadMeasureCrosshair = viewModel::dropRoadMeasurePinAtCrosshair,
                    onConvertMeasuredToRoute = viewModel::convertMeasuredRoadToNewRoute,
                    onCycleMeasureSlack = viewModel::cycleRoadMeasureSlack,
                    onCycleMeasureLoopReserve = viewModel::cycleRoadMeasureLoopReserve,
                    onUndoRoadMeasure = viewModel::undoRoadMeasurePin,
                    onRedoRoadMeasure = viewModel::redoRoadMeasurePin,
                    onClearRoadMeasure = viewModel::clearRoadMeasurePins,
                    onExitRoadMeasure = viewModel::exitRoadMeasureMode,
                    onSelectRouteFromBubble = viewModel::selectRouteFromCorridorBubble,
                    onDismissSelection = viewModel::dismissSelection,
                    onSetShowPlantManager = viewModel::setShowPlantManager,
                    onSetShowMapSettings = viewModel::setShowMapSettings,
                    onSetShowOtdrSetup = viewModel::setShowOtdrSetup,
                    onSetAllVisibility = viewModel::setAllVisibility,
                    onToggleRouteVisibility = viewModel::toggleRouteVisibility,
                    onTogglePinVisibility = viewModel::togglePinVisibility,
                    onToggleRepairVisibility = viewModel::toggleRepairVisibility,
                    onStartEditRoute = viewModel::startEditRoute,
                    onSwitchEditRouteToolTab = viewModel::switchEditRouteToolTab,
                    onSetEditExtendDirection = viewModel::setEditExtendDirection,
                    onSwitchEditRouteMode = viewModel::switchEditRouteInputMode,
                    onToggleEditGpsPause = viewModel::toggleEditGpsDrivePause,
                    onDropEditDotCrosshair = viewModel::dropEditDotAtCrosshair,
                    onDropEditDotGps = viewModel::dropEditDotAtGps,
                    onUndoEditDot = viewModel::undoEditDot,
                    onRedoEditDot = viewModel::redoEditDot,
                    onSelectEditVertexAt = viewModel::selectEditVertexAt,
                    onInsertEditMidpoint = viewModel::insertEditMidpoint,
                    onStartDraggingEditVertex = viewModel::startDraggingEditVertex,
                    onPreviewDragEditVertex = viewModel::previewDragEditVertex,
                    onFinishDragEditVertex = viewModel::finishDragEditVertex,
                    onSelectPrevEditVertex = viewModel::selectPreviousEditVertex,
                    onSelectNextEditVertex = viewModel::selectNextEditVertex,
                    onMoveEditVertexToCrosshair = viewModel::moveSelectedEditVertexToCrosshair,
                    onMoveEditVertexToGps = viewModel::moveSelectedEditVertexToGps,
                    onDeleteEditVertex = viewModel::deleteSelectedEditVertex,
                    onFlipEditOrigin = viewModel::flipEditRouteOrigin,
                    onSaveEditRoute = viewModel::saveEditRoute,
                    onCancelEditRoute = viewModel::cancelEditRoute,
                    onStartAddPin = viewModel::startAddAssetPinAtCrosshair,
                    onUseGpsForPendingPin = viewModel::movePendingPinToGps,
                    onDismissPendingPin = viewModel::dismissPendingPinPlacement,
                    onSaveNewPin = viewModel::saveNewAssetPin,
                    onStartEditPin = viewModel::startEditPin,
                    onMoveEditPinToCrosshair = viewModel::moveEditingPinToCrosshair,
                    onMoveEditPinToGps = viewModel::moveEditingPinToGps,
                    onUpdateEditingPinMetadata = viewModel::updateEditingPinDetails,
                    onSaveEditPinChanges = viewModel::commitEditPin,
                    onSaveEditPin = viewModel::saveEditPin,
                    onUpdatePinPhotos = viewModel::updatePinPhotos,
                    onCancelEditPin = viewModel::cancelEditPin,
                    onRequestDeleteRoute = viewModel::requestDeleteRoute,
                    onRequestDeletePin = viewModel::requestDeletePin,
                    onRequestDeleteRepair = viewModel::requestDeleteRepair,
                    onDismissDelete = viewModel::dismissDeleteConfirmation,
                    onConfirmDelete = viewModel::confirmDelete,
                    onFocusRoute = viewModel::focusOnRoute,
                    onFocusPin = viewModel::focusOnPin,
                    onFocusRepair = viewModel::focusOnRepair,
                    onOpenRepairHistory = viewModel::openRepairHistory,
                    onStartRepairPick = viewModel::startRepairPickMode,
                    onSetRepairPickType = viewModel::setRepairPickType,
                    onSnapRepairCrosshair = viewModel::snapRepairAtCrosshair,
                    onSnapRepairGps = viewModel::snapRepairAtGps,
                    onUseGpsForRepairForm = viewModel::reprojectRepairPickToGps,
                    onSelectCorridorCableForRepair = viewModel::selectCorridorCableForRepair,
                    onSaveRepairLog = viewModel::saveRepairLog,
                    onUpdateRepairPhotos = viewModel::updateRepairPhotos,
                    onCancelRepairPick = viewModel::cancelRepairPick,
                    onLaunchOtdr = viewModel::launchOtdrLocate,
                    onLogRepairAtOtdrFault = viewModel::logRepairAtOtdrFault,
                    onExitOtdr = viewModel::exitOtdrLocate,
                    onExportFullPlantQr = viewModel::exportFullPlantQr,
                    onExportFullPlantFile = viewModel::exportFullPlantFileToUri,
                    onExportRouteQr = viewModel::exportSingleRouteQr,
                    onExportRepairQr = viewModel::exportSingleRepairQr,
                    onDismissQrExport = viewModel::dismissQrExport,
                    onWriteExportFile = viewModel::writeExportBundleToUri,
                    onOpenQrScanner = viewModel::openQrScanner,
                    onCloseQrScanner = viewModel::closeQrScanner,
                    onQrDetected = viewModel::onQrCodeDetected,
                    onImportSyncFile = viewModel::importSyncFileFromUri,
                    onUpdateConflictChoice = viewModel::updateConflictChoice,
                    onCancelImportPreview = viewModel::cancelImportPreview,
                    onConfirmImport = viewModel::confirmAndApplyImport,
                    onDismissUnsupportedSchema = viewModel::dismissUnsupportedSchemaDialog,
                    onCheckForUpdates = viewModel::checkForUpdatesNow,
                    onDismissBanner = viewModel::dismissBanner
                )
            }
        }
    }
}
