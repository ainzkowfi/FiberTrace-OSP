package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Badge
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.AssetPinEntity
import com.example.data.db.FiberRouteEntity
import com.example.data.db.FiberRouteWithDetails
import com.example.data.db.RepairLogEntity
import com.example.data.db.RepairType
import com.example.geo.GeoMath
import com.example.media.PhotoAttachmentCodec
import com.example.ui.theme.TabularMonoSmall

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlantManagerSheet(
    routes: List<FiberRouteWithDetails>,
    pins: List<AssetPinEntity>,
    repairs: List<RepairLogEntity>,
    onDismiss: () -> Unit,
    onSetAllVisibility: (Boolean) -> Unit,
    onToggleRouteVisibility: (FiberRouteEntity) -> Unit,
    onEditRoute: (FiberRouteWithDetails) -> Unit,
    onDeleteRoute: (FiberRouteEntity) -> Unit,
    onFocusRoute: (FiberRouteWithDetails) -> Unit,
    onShareRouteQr: (FiberRouteWithDetails) -> Unit,
    onOpenRepairHistory: (String) -> Unit,
    onTogglePinVisibility: (AssetPinEntity) -> Unit,
    onEditPin: (AssetPinEntity) -> Unit,
    onOpenPinPhotos: (AssetPinEntity) -> Unit = {},
    onDeletePin: (AssetPinEntity) -> Unit,
    onToggleRepairVisibility: (RepairLogEntity) -> Unit,
    onDeleteRepair: (RepairLogEntity) -> Unit,
    onOpenRepairPhotos: (RepairLogEntity) -> Unit = {},
    onShareRepairQr: (RepairLogEntity) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = LocalHapticFeedback.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val anyVisible = routes.any { it.route.isVisible } ||
        pins.any { it.isVisible } ||
        repairs.any { it.isVisible }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        contentWindowInsets = { WindowInsets(0) },
        modifier = Modifier
            .statusBarsPadding()
            .displayCutoutPadding()
            .testTag("plant_manager_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.navigationBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                )
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Plant Manager",
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = { onSetAllVisibility(!anyVisible) },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("master_visibility_toggle")
                ) {
                    Icon(
                        imageVector = if (anyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (anyVisible) "Hide All" else "Show All", maxLines = 1)
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("close_plant_manager_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close Plant Manager")
                }
            }

            Spacer(Modifier.height(12.dp))
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Routes (${routes.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("tab_routes")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Pins (${pins.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("tab_pins")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Repairs (${repairs.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("tab_repairs")
                )
            }

            Spacer(Modifier.height(12.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(min = 160.dp, max = 440.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        if (routes.isEmpty()) {
                            item {
                                EmptyPlantHint(
                                    icon = Icons.Default.Route,
                                    message = "No routes yet",
                                    tip = "Tap Add -> Draw Route to trace a fiber line."
                                )
                            }
                        } else {
                            items(routes, key = { it.route.uuid }) { details ->
                                val r = details.route
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable { onFocusRoute(details) }
                                        .testTag("manager_route_${r.uuid}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            ColorSwatchDot(r.colorHex, size = 18.dp)
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = r.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val loopSuffix = if (details.totalLoopMeters > 0.0) {
                                                    " + ${GeoMath.formatCompactMeters(details.totalLoopMeters)} loops"
                                                } else ""
                                                Text(
                                                    "${r.coreCount} • ${GeoMath.formatCompactMeters(r.totalPhysicalMeters)} (+${r.slackPercent}%)$loopSuffix",
                                                    style = TabularMonoSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            if (details.repairCount > 0) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .clickable { onOpenRepairHistory(r.uuid) }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            Icons.Default.History,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(
                                                            "${details.repairCount} Repairs",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                                        )
                                                    }
                                                }
                                            } else {
                                                Spacer(Modifier.width(1.dp))
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                IconButton(
                                                    onClick = { onShareRouteQr(details) },
                                                    modifier = Modifier.testTag("share_route_qr_${r.uuid}")
                                                ) {
                                                    Icon(Icons.Default.QrCode2, contentDescription = "Share QR")
                                                }
                                                IconButton(
                                                    onClick = { onToggleRouteVisibility(r) },
                                                    modifier = Modifier.testTag("eye_route_${r.uuid}")
                                                ) {
                                                    Icon(
                                                        if (r.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                                        contentDescription = "Toggle visibility"
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { onEditRoute(details) },
                                                    modifier = Modifier.testTag("edit_route_${r.uuid}")
                                                ) {
                                                    Icon(Icons.Default.Edit, contentDescription = "Edit route")
                                                }
                                                IconButton(
                                                    onClick = {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        onDeleteRoute(r)
                                                    },
                                                    modifier = Modifier.testTag("delete_route_${r.uuid}")
                                                ) {
                                                    Icon(
                                                        Icons.Default.Delete,
                                                        contentDescription = "Delete route",
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        if (pins.isEmpty()) {
                            item {
                                EmptyPlantHint(
                                    icon = Icons.Default.Place,
                                    message = "No pins yet",
                                    tip = "Tap Add -> Drop Pin to mark closures, NAPs, or coils."
                                )
                            }
                        } else {
                            items(pins, key = { it.uuid }) { pin ->
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val assetEnum = AssetPinVisuals.fromName(pin.assetType)
                                            AssetPinShapeIcon(type = assetEnum, size = 18.dp)
                                            Spacer(Modifier.width(6.dp))
                                            Badge(
                                                containerColor = AssetPinVisuals.composeColor(assetEnum).copy(alpha = 0.18f),
                                                contentColor = MaterialTheme.colorScheme.onSurface
                                            ) {
                                                Text(assetEnum.shortCode)
                                            }
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = pin.label,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val coilText = if (pin.loopMeters > 0.0) {
                                                    "+${GeoMath.formatCompactMeters(pin.loopMeters)} loop • "
                                                } else ""
                                                Text(
                                                    "$coilText@ ${GeoMath.formatCompactMeters(pin.chainageMeters)} • ${pin.notes.ifBlank { "No notes" }}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        val pinPhotoCount = remember(pin.photoPaths) { PhotoAttachmentCodec.decode(pin.photoPaths).size }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (pinPhotoCount > 0) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .clickable { onOpenPinPhotos(pin) }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            Icons.Default.PhotoLibrary,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(
                                                            "$pinPhotoCount Photos",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                                        )
                                                    }
                                                }
                                            } else {
                                                Spacer(Modifier.width(1.dp))
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                IconButton(
                                                    onClick = { onOpenPinPhotos(pin) },
                                                    modifier = Modifier.testTag("pin_photos_${pin.uuid}")
                                                ) {
                                                    Icon(Icons.Default.PhotoLibrary, contentDescription = "Pin photos")
                                                }
                                                IconButton(onClick = { onTogglePinVisibility(pin) }) {
                                                    Icon(
                                                        if (pin.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                                        contentDescription = "Toggle pin visibility"
                                                    )
                                                }
                                                IconButton(onClick = { onEditPin(pin) }) {
                                                    Icon(Icons.Default.Edit, contentDescription = "Edit pin")
                                                }
                                                IconButton(
                                                    onClick = {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        onDeletePin(pin)
                                                    }
                                                ) {
                                                    Icon(
                                                        Icons.Default.Delete,
                                                        contentDescription = "Delete pin",
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        if (repairs.isEmpty()) {
                            item {
                                EmptyPlantHint(
                                    icon = Icons.Default.Build,
                                    message = "No repairs yet",
                                    tip = "Tap Add -> Log Repair to snap splices onto a line."
                                )
                            }
                        } else {
                            items(repairs, key = { it.uuid }) { repair ->
                                val routeName = routes.find { it.route.uuid == repair.routeUuid }?.route?.name ?: "Unknown Route"
                                val spanText = if (repair.repairType == RepairType.REPLACED_SPAN.name && repair.endChainageMeters != null) {
                                    "${GeoMath.formatCompactMeters(repair.startChainageMeters)} -> ${GeoMath.formatCompactMeters(repair.endChainageMeters)}"
                                } else {
                                    "@ ${GeoMath.formatCompactMeters(repair.startChainageMeters)}"
                                }
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.errorContainer)
                                            ) {
                                                Icon(
                                                    Icons.Default.Build,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "$routeName $spanText",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    "${repair.cause} • ${repair.hardwareUsed} • ${repair.otdrLossDb} dB",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    "${formatTimestamp(repair.repairedAt)} by ${repair.repairedBy}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        val repairPhotoCount = remember(repair.photoPaths) { PhotoAttachmentCodec.decode(repair.photoPaths).size }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (repairPhotoCount > 0) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .clickable { onOpenRepairPhotos(repair) }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            Icons.Default.PhotoLibrary,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(
                                                            "$repairPhotoCount Photos",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                                        )
                                                    }
                                                }
                                            } else {
                                                Spacer(Modifier.width(1.dp))
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                IconButton(
                                                    onClick = { onOpenRepairPhotos(repair) },
                                                    modifier = Modifier.testTag("repair_photos_${repair.uuid}")
                                                ) {
                                                    Icon(Icons.Default.PhotoLibrary, contentDescription = "Repair photos")
                                                }
                                                IconButton(onClick = { onShareRepairQr(repair) }) {
                                                    Icon(Icons.Default.QrCode2, contentDescription = "Share repair QR")
                                                }
                                                IconButton(onClick = { onToggleRepairVisibility(repair) }) {
                                                    Icon(
                                                        if (repair.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                                        contentDescription = "Toggle repair visibility"
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        onDeleteRepair(repair)
                                                    }
                                                ) {
                                                    Icon(
                                                        Icons.Default.Delete,
                                                        contentDescription = "Delete repair",
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EmptyPlantHint(
    icon: ImageVector,
    message: String,
    tip: String = ""
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (tip.isNotBlank()) {
                    Text(
                        text = tip,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun RepairHistoryModal(
    routeName: String,
    repairs: List<RepairLogEntity>,
    onDismiss: () -> Unit,
    onShareRepairQr: (RepairLogEntity) -> Unit,
    onOpenRepairPhotos: (RepairLogEntity) -> Unit = {}
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .safeDrawingPadding()
                .padding(16.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .testTag("repair_history_modal")
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(routeName, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            "${repairs.size} repairs",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("top_close_repair_history_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close repair history")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                LazyColumn(
                    modifier = Modifier.heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (repairs.isEmpty()) {
                        item {
                            EmptyPlantHint(
                                icon = Icons.Default.Build,
                                message = "No repairs logged"
                            )
                        }
                    } else {
                        items(repairs.sortedByDescending { it.repairedAt }, key = { it.uuid }) { r ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        val mark = if (r.endChainageMeters != null) {
                                            "Span ${GeoMath.formatCompactMeters(r.startChainageMeters)} - ${GeoMath.formatCompactMeters(r.endChainageMeters)}"
                                        } else {
                                            "Point @ ${GeoMath.formatCompactMeters(r.startChainageMeters)}"
                                        }
                                        Text(mark, style = TabularMonoSmall, color = MaterialTheme.colorScheme.primary)
                                        Text("${r.cause} • ${r.hardwareUsed} (${r.otdrLossDb} dB)", style = MaterialTheme.typography.bodyMedium)
                                        if (r.notes.isNotBlank()) {
                                            Text(r.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text("${formatTimestamp(r.repairedAt)} • ${r.repairedBy}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        IconButton(onClick = { onOpenRepairPhotos(r) }) {
                                            Icon(Icons.Default.PhotoLibrary, contentDescription = "Repair photos")
                                        }
                                        IconButton(onClick = { onShareRepairQr(r) }) {
                                            Icon(Icons.Default.QrCode2, contentDescription = "Share repair QR")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = onDismiss,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("close_repair_history_button")
                ) {
                    Text("Close")
                }
            }
        }
    }
}
