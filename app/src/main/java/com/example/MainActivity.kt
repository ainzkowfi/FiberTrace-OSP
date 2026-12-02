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
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            val viewModel: FiberPlantViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val isDark = state.settings.mapStyleMode == MapStyleMode.NIGHT_OUTAGE

            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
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
                    onImportPmtilesUri = viewModel::importPmtilesMap,
                    onSelectOfflineMap = viewModel::selectOfflineMap,
                    onDeleteOfflineMap = viewModel::deleteOfflineMap,
                    onSetStyleMode = viewModel::setMapStyleMode,
                    onSetLabelDensity = viewModel::setLabelDensity,
                    onSetSoundEffectsEnabled = viewModel::setSoundEffectsEnabled,
                    onSetTechName = viewModel::setTechnicianName,
                    onCameraCenterChanged = viewModel::onCameraCenterChanged,
                    onCameraMoving = viewModel::onCameraMoving,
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
                    onMoveEditVertexToCrosshair = viewModel::moveSelectedEditVertexToCrosshair,
                    onDeleteEditVertex = viewModel::deleteSelectedEditVertex,
                    onFlipEditOrigin = viewModel::flipEditRouteOrigin,
                    onSaveEditRoute = viewModel::saveEditRoute,
                    onCancelEditRoute = viewModel::cancelEditRoute,
                    onStartAddPin = viewModel::startAddAssetPinAtCrosshair,
                    onDismissPendingPin = viewModel::dismissPendingPinPlacement,
                    onSaveNewPin = viewModel::saveNewAssetPin,
                    onStartEditPin = viewModel::startEditPin,
                    onMoveEditPinToCrosshair = viewModel::moveEditingPinToCrosshair,
                    onSaveEditPin = viewModel::saveEditPin,
                    onCancelEditPin = viewModel::cancelEditPin,
                    onRequestDeleteRoute = viewModel::requestDeleteRoute,
                    onRequestDeletePin = viewModel::requestDeletePin,
                    onRequestDeleteRepair = viewModel::requestDeleteRepair,
                    onDismissDelete = viewModel::dismissDeleteConfirmation,
                    onConfirmDelete = viewModel::confirmDelete,
                    onFocusRoute = viewModel::focusOnRoute,
                    onOpenRepairHistory = viewModel::openRepairHistory,
                    onStartRepairPick = viewModel::startRepairPickMode,
                    onSetRepairPickType = viewModel::setRepairPickType,
                    onSnapRepairCrosshair = viewModel::snapRepairAtCrosshair,
                    onSnapRepairGps = viewModel::snapRepairAtGps,
                    onSelectCorridorCableForRepair = viewModel::selectCorridorCableForRepair,
                    onSaveRepairLog = viewModel::saveRepairLog,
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
                    onDismissBanner = viewModel::dismissBanner
                )
            }
        }
    }
}
