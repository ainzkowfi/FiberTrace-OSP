package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.db.AssetPinEntity
import com.example.data.db.FiberRouteWithDetails
import com.example.data.db.RepairType
import com.example.geo.CorridorCandidate
import com.example.geo.GeoMath
import com.example.ui.theme.TabularMonoMedium
import com.example.ui.theme.TabularMonoSmall
import com.example.viewmodel.OtdrOriginMode
import com.example.viewmodel.RepairPickSession

@Composable
fun CorridorRepairPickDialog(
    candidates: List<CorridorCandidate>,
    onSelect: (CorridorCandidate) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("corridor_repair_pick_dialog")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Which Fiber Was Repaired?", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Multiple cables share this corridor. Pick the exact cable to snap onto:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                candidates.forEach { cand ->
                    val r = cand.routeWithDetails.route
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(cand) }
                            .testTag("repair_corridor_option_${r.uuid}")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ColorSwatchDot(r.colorHex, size = 18.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${r.name} (${r.coreCount})", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Snap @ ${GeoMath.formatCompactMeters(cand.snap.chainageMeters)}",
                                    style = TabularMonoSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) { Text("Cancel") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepairLogSheet(
    session: RepairPickSession,
    technicianName: String,
    onDismiss: () -> Unit,
    onSave: (cause: String, hardware: String, otdrLossDb: Double, notes: String) -> Unit
) {
    val causes = listOf("Truck/Vehicle Snag", "Tree/Branch", "Typhoon/Wind", "Rodent", "Road Work", "Other")
    val hardwares = listOf("Dome Closure", "Inline Closure", "Mechanical Splice", "New Span Pulled")

    var selectedCause by remember { mutableStateOf(causes.first()) }
    var selectedHardware by remember {
        mutableStateOf(
            if (session.repairType == RepairType.REPLACED_SPAN) "New Span Pulled" else hardwares.first()
        )
    }
    var lossText by remember { mutableStateOf("0.15") }
    var notes by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val pA = session.pointA ?: return
    val pB = session.pointB

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("repair_log_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Log Fiber Repair", style = MaterialTheme.typography.headlineSmall)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ColorSwatchDot(pA.routeWithDetails.route.colorHex, size = 14.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${pA.routeWithDetails.route.name} (${pA.routeWithDetails.route.coreCount})",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    val chainText = if (pB != null) {
                        "Replaced Span: ${GeoMath.formatCompactMeters(minOf(pA.chainageMeters, pB.chainageMeters))} -> ${GeoMath.formatCompactMeters(maxOf(pA.chainageMeters, pB.chainageMeters))}"
                    } else {
                        "Snapped Chainage: ${GeoMath.formatCompactMeters(pA.chainageMeters)}"
                    }
                    Text(chainText, style = TabularMonoMedium, color = MaterialTheme.colorScheme.primary)
                    Text("Tech: $technicianName", style = MaterialTheme.typography.labelSmall)
                }
            }

            Text("Failure Cause", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                causes.forEach { c ->
                    FilterChip(
                        selected = selectedCause == c,
                        onClick = { selectedCause = c },
                        label = { Text(c) },
                        modifier = Modifier.testTag("cause_chip_$c")
                    )
                }
            }

            Text("Hardware Used", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                hardwares.forEach { h ->
                    FilterChip(
                        selected = selectedHardware == h,
                        onClick = { selectedHardware = h },
                        label = { Text(h) },
                        modifier = Modifier.testTag("hardware_chip_$h")
                    )
                }
            }

            OutlinedTextField(
                value = lossText,
                onValueChange = { lossText = it },
                label = { Text("Measured OTDR Splice Loss (dB)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("repair_loss_input")
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Field Notes (Pole #, Loop Left, Core Colors)") },
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("repair_notes_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .testTag("cancel_repair_form_button")
                ) { Text("Cancel") }
                Button(
                    onClick = {
                        onSave(
                            selectedCause,
                            selectedHardware,
                            lossText.toDoubleOrNull() ?: 0.0,
                            notes
                        )
                    },
                    modifier = Modifier
                        .weight(1.3f)
                        .height(56.dp)
                        .testTag("save_repair_button")
                ) { Text("Save Repair") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OtdrSetupSheet(
    routes: List<FiberRouteWithDetails>,
    pins: List<AssetPinEntity>,
    initialSelectedRouteUuid: String?,
    onDismiss: () -> Unit,
    onLaunchOtdr: (
        route: FiberRouteWithDetails,
        originMode: OtdrOriginMode,
        originPin: AssetPinEntity?,
        distanceMeters: Double,
        slackPercent: Double,
        launchCableOffsetMeters: Double
    ) -> Unit
) {
    val visibleRoutes = routes.filter { it.vertices.size >= 2 }
    var selectedRoute by remember(visibleRoutes, initialSelectedRouteUuid) {
        mutableStateOf(
            visibleRoutes.find { it.route.uuid == initialSelectedRouteUuid }
                ?: visibleRoutes.firstOrNull()
        )
    }
    var originMode by remember { mutableStateOf(OtdrOriginMode.START_TO_END) }
    val routePins = remember(selectedRoute, pins) {
        pins.filter { it.routeUuid == selectedRoute?.route?.uuid }
    }
    var selectedPin by remember(routePins) { mutableStateOf(routePins.firstOrNull()) }
    var distanceInput by remember { mutableStateOf("1250") }
    var unitIsKm by remember { mutableStateOf(false) }
    var slackInput by remember(selectedRoute) {
        mutableStateOf((selectedRoute?.route?.slackPercent ?: 3.0).toString())
    }
    var launchCableInput by remember { mutableStateOf("0") }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("otdr_setup_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("OTDR Fault Locator", style = MaterialTheme.typography.headlineSmall)
            if (visibleRoutes.isEmpty()) {
                Text(
                    "Map at least one fiber route with 2+ points before locating an OTDR fault.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text("Close")
                }
            } else {
                Text("1. Target Fiber Line", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    visibleRoutes.forEach { r ->
                        FilterChip(
                            selected = selectedRoute?.route?.uuid == r.route.uuid,
                            onClick = { selectedRoute = r },
                            leadingIcon = { ColorSwatchDot(r.route.colorHex, size = 12.dp) },
                            label = { Text("${r.route.name} (${r.route.coreCount})") },
                            modifier = Modifier.testTag("otdr_route_${r.route.uuid}")
                        )
                    }
                }

                Text("2. OTDR Test Origin", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OtdrOriginMode.entries.forEach { mode ->
                        FilterChip(
                            selected = originMode == mode,
                            onClick = { originMode = mode },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("otdr_origin_${mode.name}")
                        )
                    }
                }

                if (originMode == OtdrOriginMode.FROM_PIN) {
                    if (routePins.isEmpty()) {
                        Text(
                            "No Asset Pins attached to this route. Using Start (0m).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            routePins.forEach { pin ->
                                FilterChip(
                                    selected = selectedPin?.uuid == pin.uuid,
                                    onClick = { selectedPin = pin },
                                    label = { Text("${pin.label} (${GeoMath.formatCompactMeters(pin.chainageMeters)})") }
                                )
                            }
                        }
                    }
                }

                val routeLoops = remember(selectedRoute, pins) {
                    pins.filter {
                        it.routeUuid == selectedRoute?.route?.uuid &&
                            it.assetType == com.example.data.db.AssetType.SLACK_COIL.name &&
                            it.loopMeters > 0.0
                    }
                }
                Text("3. OTDR Distance & Loop Calibration", style = MaterialTheme.typography.titleSmall)
                if (routeLoops.isNotEmpty()) {
                    val sumLoops = routeLoops.sumOf { it.loopMeters }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Compensating ${routeLoops.size} Loop pin(s) totaling +${GeoMath.formatCompactMeters(sumLoops)} along this line.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = distanceInput,
                        onValueChange = { distanceInput = it },
                        label = { Text("Fault Reading") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("otdr_distance_input")
                    )
                    FilterChip(
                        selected = !unitIsKm,
                        onClick = { unitIsKm = false },
                        label = { Text("Meters") }
                    )
                    FilterChip(
                        selected = unitIsKm,
                        onClick = { unitIsKm = true },
                        label = { Text("km") }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = slackInput,
                        onValueChange = { slackInput = it },
                        label = { Text("Loop / Sag (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("otdr_slack_input")
                    )
                    OutlinedTextField(
                        value = launchCableInput,
                        onValueChange = { launchCableInput = it },
                        label = { Text("Launch Box (m)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("otdr_launch_input")
                    )
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                    ) { Text("Cancel") }
                    Button(
                        onClick = {
                            val route = selectedRoute ?: return@Button
                            val rawVal = distanceInput.toDoubleOrNull() ?: 0.0
                            val distMeters = if (unitIsKm) rawVal * 1000.0 else rawVal
                            val slack = slackInput.toDoubleOrNull() ?: route.route.slackPercent
                            val launch = launchCableInput.toDoubleOrNull() ?: 0.0
                            onLaunchOtdr(route, originMode, selectedPin, distMeters, slack, launch)
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .height(56.dp)
                            .testTag("launch_otdr_button")
                    ) { Text("Pinpoint Fault") }
                }
            }
        }
    }
}
