package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
                .testTag("corridor_repair_pick_dialog")
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Select Cable", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "Multiple lines share this corridor",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_corridor_pick_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close cable picker")
                    }
                }
                candidates.forEach { cand ->
                    val r = cand.routeWithDetails.route
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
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
                    shape = CircleShape,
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
    onUseGps: () -> Unit = {},
    onSave: (cause: String, hardware: String, otdrLossDb: Double, notes: String, photoPaths: List<String>) -> Unit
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
    var photoIds by remember { mutableStateOf<List<String>>(emptyList()) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val pA = session.pointA ?: return
    val pB = session.pointB

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        contentWindowInsets = { WindowInsets(0) },
        modifier = Modifier
            .statusBarsPadding()
            .displayCutoutPadding()
            .testTag("repair_log_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.navigationBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                )
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Log Fiber Repair",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("close_repair_log_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close repair form")
                }
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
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
                        Text(
                            text = chainText,
                            style = TabularMonoMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("repair_snapped_chainage_text")
                        )
                        Text(
                            text = String.format(
                                java.util.Locale.US,
                                "%.5f, %.5f • Tech: %s",
                                pA.snappedPoint.latitude,
                                pA.snappedPoint.longitude,
                                technicianName
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = onUseGps,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("repair_form_use_gps_button")
                    ) {
                        Icon(Icons.Default.GpsFixed, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Use My GPS", fontSize = 12.sp, maxLines = 1)
                    }
                }
            }

            Text("Failure Cause", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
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

            Text("Hardware Used", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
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
                label = { Text("Splice Loss (dB)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(16.dp),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("repair_loss_input")
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes") },
                shape = RoundedCornerShape(16.dp),
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("repair_notes_input")
            )

            FieldPhotoPickerSection(
                photoIds = photoIds,
                onPhotoIdsChanged = { photoIds = it }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("cancel_repair_form_button")
                ) { Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Button(
                    onClick = {
                        onSave(
                            selectedCause,
                            selectedHardware,
                            lossText.toDoubleOrNull() ?: 0.0,
                            notes,
                            photoIds
                        )
                    },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .testTag("save_repair_button")
                ) { Text("Save Repair", maxLines = 1, overflow = TextOverflow.Ellipsis) }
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
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        contentWindowInsets = { WindowInsets(0) },
        modifier = Modifier
            .statusBarsPadding()
            .displayCutoutPadding()
            .testTag("otdr_setup_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.navigationBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                )
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "OTDR Locate",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("close_otdr_setup_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close OTDR setup")
                }
            }
            if (visibleRoutes.isEmpty()) {
                Text(
                    "Create a route first to locate an OTDR fault.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onDismiss,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Close")
                }
            } else {
                Text("Fiber Line", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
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

                Text("Test Origin", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val compactOrigin = maxWidth < 380.dp
                    val origins = OtdrOriginMode.entries
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        origins.forEachIndexed { idx, mode ->
                            val shortLabel = when (mode) {
                                OtdrOriginMode.START_TO_END -> if (compactOrigin) "0m->End" else "Start->End"
                                OtdrOriginMode.END_TO_START -> if (compactOrigin) "End->0m" else "End->Start"
                                OtdrOriginMode.FROM_PIN -> if (compactOrigin) "From Pin" else "From Pin"
                            }
                            SegmentedButton(
                                selected = originMode == mode,
                                onClick = { originMode = mode },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = origins.size),
                                icon = {},
                                modifier = Modifier.testTag("otdr_origin_${mode.name}")
                            ) {
                                Text(
                                    text = shortLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = if (compactOrigin) 11.sp else 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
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
                Text("Distance & Slack", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                if (routeLoops.isNotEmpty()) {
                    val sumLoops = routeLoops.sumOf { it.loopMeters }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Includes ${routeLoops.size} loop(s) (+${GeoMath.formatCompactMeters(sumLoops)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = distanceInput,
                        onValueChange = { distanceInput = it },
                        label = { Text("Fault Reading") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("otdr_distance_input")
                    )
                    SingleChoiceSegmentedButtonRow {
                        SegmentedButton(
                            selected = !unitIsKm,
                            onClick = { unitIsKm = false },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                        ) {
                            Text("m")
                        }
                        SegmentedButton(
                            selected = unitIsKm,
                            onClick = { unitIsKm = true },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                        ) {
                            Text("km")
                        }
                    }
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
                        shape = RoundedCornerShape(16.dp),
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
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("otdr_launch_input")
                    )
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) { Text("Cancel", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    Button(
                        onClick = {
                            val route = selectedRoute ?: return@Button
                            val rawVal = distanceInput.toDoubleOrNull() ?: 0.0
                            val distMeters = if (unitIsKm) rawVal * 1000.0 else rawVal
                            val slack = slackInput.toDoubleOrNull() ?: route.route.slackPercent
                            val launch = launchCableInput.toDoubleOrNull() ?: 0.0
                            onLaunchOtdr(route, originMode, selectedPin, distMeters, slack, launch)
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1.4f)
                            .height(48.dp)
                            .testTag("launch_otdr_button")
                    ) { Text("Pinpoint Fault", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
    }
}
