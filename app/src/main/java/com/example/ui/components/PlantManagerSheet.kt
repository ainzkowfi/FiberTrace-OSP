package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.db.AssetPinEntity
import com.example.data.db.FiberRouteEntity
import com.example.data.db.FiberRouteWithDetails
import com.example.data.db.RepairLogEntity
import com.example.data.db.RepairType
import com.example.geo.GeoMath
import com.example.ui.theme.SignalAmber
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
    onDeletePin: (AssetPinEntity) -> Unit,
    onToggleRepairVisibility: (RepairLogEntity) -> Unit,
    onDeleteRepair: (RepairLogEntity) -> Unit,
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
        modifier = Modifier.testTag("plant_manager_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Plant Manager", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${routes.size} routes • ${pins.size} pins • ${repairs.size} repairs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = { onSetAllVisibility(!anyVisible) },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("master_visibility_toggle")
                ) {
                    Icon(
                        imageVector = if (anyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (anyVisible) "Hide All" else "Show All")
                }
            }

            Spacer(Modifier.height(12.dp))
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Routes (${routes.size})") },
                    modifier = Modifier.testTag("tab_routes")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Pins (${pins.size})") },
                    modifier = Modifier.testTag("tab_pins")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Repairs (${repairs.size})") },
                    modifier = Modifier.testTag("tab_repairs")
                )
            }

            Spacer(Modifier.height(10.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp, max = 420.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        if (routes.isEmpty()) {
                            item {
                                EmptyPlantHint("No fiber routes mapped yet. Tap + to start drawing.")
                            }
                        } else {
                            items(routes, key = { it.route.uuid }) { details ->
                                val r = details.route
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onFocusRoute(details) }
                                        .testTag("manager_route_${r.uuid}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ColorSwatchDot(r.colorHex, size = 18.dp)
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(r.name, style = MaterialTheme.typography.titleMedium)
                                            val loopSuffix = if (details.totalLoopMeters > 0.0) {
                                                " + ${GeoMath.formatCompactMeters(details.totalLoopMeters)} loops"
                                            } else ""
                                            Text(
                                                "${r.coreCount} • ${GeoMath.formatCompactMeters(r.totalPhysicalMeters)} (+${r.slackPercent}%)$loopSuffix",
                                                style = TabularMonoSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (details.repairCount > 0) {
                                                Spacer(Modifier.height(4.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = SignalAmber.copy(alpha = 0.2f),
                                                    modifier = Modifier.clickable { onOpenRepairHistory(r.uuid) }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            Icons.Default.History,
                                                            contentDescription = null,
                                                            tint = SignalAmber,
                                                            modifier = Modifier.height(14.dp)
                                                        )
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(
                                                            "${details.repairCount} Repairs",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = SignalAmber
                                                        )
                                                    }
                                                }
                                            }
                                        }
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
                    1 -> {
                        if (pins.isEmpty()) {
                            item { EmptyPlantHint("No asset pins placed yet (OLT, NAP, Splice Closures).") }
                        } else {
                            items(pins, key = { it.uuid }) { pin ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val assetEnum = com.example.data.db.AssetType.entries.find { it.name == pin.assetType }
                                        Badge(containerColor = MaterialTheme.colorScheme.primary) {
                                            Text(assetEnum?.shortCode ?: pin.assetType.take(4))
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(pin.label, style = MaterialTheme.typography.titleMedium)
                                            val coilText = if (pin.loopMeters > 0.0) {
                                                "+${GeoMath.formatCompactMeters(pin.loopMeters)} loop • "
                                            } else ""
                                            Text(
                                                "$coilText@ ${GeoMath.formatCompactMeters(pin.chainageMeters)} • ${pin.notes.ifBlank { "No notes" }}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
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
                    else -> {
                        if (repairs.isEmpty()) {
                            item { EmptyPlantHint("No repairs logged yet.") }
                        } else {
                            items(repairs, key = { it.uuid }) { repair ->
                                val routeName = routes.find { it.route.uuid == repair.routeUuid }?.route?.name ?: "Unknown Route"
                                val spanText = if (repair.repairType == RepairType.REPLACED_SPAN.name && repair.endChainageMeters != null) {
                                    "${GeoMath.formatCompactMeters(repair.startChainageMeters)} -> ${GeoMath.formatCompactMeters(repair.endChainageMeters)}"
                                } else {
                                    "@ ${GeoMath.formatCompactMeters(repair.startChainageMeters)}"
                                }
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.Build,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("$routeName $spanText", style = MaterialTheme.typography.titleSmall)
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

@Composable
private fun EmptyPlantHint(message: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp)
        )
    }
}

@Composable
fun RepairHistoryModal(
    routeName: String,
    repairs: List<RepairLogEntity>,
    onDismiss: () -> Unit,
    onShareRepairQr: (RepairLogEntity) -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("repair_history_modal")
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Span Health: $routeName", style = MaterialTheme.typography.titleLarge)
                Text(
                    "${repairs.size} chronological repair(s) logged on this fiber.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider()
                LazyColumn(
                    modifier = Modifier.heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (repairs.isEmpty()) {
                        item { EmptyPlantHint("Clean span — zero historical cuts or splices.") }
                    } else {
                        items(repairs.sortedByDescending { it.repairedAt }, key = { it.uuid }) { r ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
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
                                    IconButton(onClick = { onShareRepairQr(r) }) {
                                        Icon(Icons.Default.QrCode2, contentDescription = "Share repair QR")
                                    }
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("close_repair_history_button")
                ) {
                    Text("Close")
                }
            }
        }
    }
}
