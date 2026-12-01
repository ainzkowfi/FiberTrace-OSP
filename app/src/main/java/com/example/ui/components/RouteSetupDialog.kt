package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.db.AssetPinEntity
import com.example.data.db.AssetType
import com.example.geo.GeoMath
import com.example.ui.theme.FiberPaletteColors
import com.example.viewmodel.DeleteConfirmTarget
import com.example.viewmodel.DrawingInputMode
import com.example.viewmodel.PendingPinPlacement

@Composable
fun RouteSetupDialog(
    onDismiss: () -> Unit,
    onStartDrawing: (
        name: String,
        coreCount: String,
        colorHex: String,
        slackPercent: Double,
        inputMode: DrawingInputMode
    ) -> Unit
) {
    val presetCores = listOf("6C", "12C", "24C", "48C", "96C", "Custom")
    var routeName by remember { mutableStateOf("") }
    var selectedCorePreset by remember { mutableStateOf("24C") }
    var customCoreText by remember { mutableStateOf("144C") }
    var selectedColorHex by remember { mutableStateOf(FiberPaletteColors.first().second) }
    var slackText by remember { mutableStateOf("3.0") }
    var inputMode by remember { mutableStateOf(DrawingInputMode.MANUAL) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("route_setup_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "New Fiber Route",
                    style = MaterialTheme.typography.headlineSmall
                )

                OutlinedTextField(
                    value = routeName,
                    onValueChange = { routeName = it },
                    label = { Text("Route / Trunk Name") },
                    placeholder = { Text("e.g., Brgy San Isidro Trunk A") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("route_name_input")
                )

                Text(
                    text = "Fiber Core Count",
                    style = MaterialTheme.typography.titleSmall
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    presetCores.forEach { preset ->
                        FilterChip(
                            selected = selectedCorePreset == preset,
                            onClick = { selectedCorePreset = preset },
                            label = { Text(preset) },
                            modifier = Modifier.testTag("core_chip_$preset")
                        )
                    }
                }
                if (selectedCorePreset == "Custom") {
                    OutlinedTextField(
                        value = customCoreText,
                        onValueChange = { customCoreText = it },
                        label = { Text("Custom Core Count") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_core_input")
                    )
                }

                Text(
                    text = "High-Contrast Cable Color",
                    style = MaterialTheme.typography.titleSmall
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FiberPaletteColors.forEach { (label, hex) ->
                        val selected = selectedColorHex == hex
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(parseColorHex(hex))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .clickable { selectedColorHex = hex }
                                .testTag("color_swatch_$label"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected $label",
                                    tint = Color.Black
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = slackText,
                    onValueChange = { slackText = it },
                    label = { Text("Slack / Sag Factor (%)") },
                    supportingText = { Text("Default 3% for pole sag & service loops") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("slack_percent_input")
                )

                Text(
                    text = "Starting Drawing Mode",
                    style = MaterialTheme.typography.titleSmall
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilterChip(
                        selected = inputMode == DrawingInputMode.MANUAL,
                        onClick = { inputMode = DrawingInputMode.MANUAL },
                        leadingIcon = {
                            Icon(Icons.Default.TouchApp, contentDescription = null)
                        },
                        label = { Text("Manual Dots") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_manual_chip")
                    )
                    FilterChip(
                        selected = inputMode == DrawingInputMode.GPS_DRIVE,
                        onClick = { inputMode = DrawingInputMode.GPS_DRIVE },
                        leadingIcon = {
                            Icon(Icons.Default.DirectionsCar, contentDescription = null)
                        },
                        label = { Text("GPS Drive") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_gps_drive_chip")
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
                            .testTag("cancel_route_setup_button")
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val core = if (selectedCorePreset == "Custom") {
                                customCoreText.trim().ifEmpty { "Custom" }
                            } else selectedCorePreset
                            val slack = slackText.toDoubleOrNull() ?: 3.0
                            onStartDrawing(routeName, core, selectedColorHex, slack, inputMode)
                        },
                        modifier = Modifier
                            .weight(1.3f)
                            .height(56.dp)
                            .testTag("start_drawing_button")
                    ) {
                        Text("Start Mapping")
                    }
                }
            }
        }
    }
}

@Composable
fun AssetPinDialog(
    pending: PendingPinPlacement,
    onDismiss: () -> Unit,
    onSave: (AssetType, String, String) -> Unit
) {
    var selectedType by remember { mutableStateOf(AssetType.NAP) }
    var label by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("asset_pin_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Drop Plant Asset Pin", style = MaterialTheme.typography.headlineSmall)
                if (pending.snappedRouteName != null) {
                    Text(
                        text = "Snapped to ${pending.snappedRouteName} @ ${GeoMath.formatCompactMeters(pending.chainageMeters)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(
                        text = "Standalone pin (not within 50m of a fiber line)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssetType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.shortCode) },
                            modifier = Modifier.testTag("asset_type_${type.name}")
                        )
                    }
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Asset Label / ID") },
                    placeholder = { Text("e.g., ${selectedType.shortCode}-04") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pin_label_input")
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Field Notes (Ports, Splitter, Pole #)") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pin_notes_input")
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
                            .testTag("cancel_pin_button")
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = { onSave(selectedType, label, notes) },
                        modifier = Modifier
                            .weight(1.2f)
                            .height(56.dp)
                            .testTag("save_pin_button")
                    ) {
                        Text("Save Pin")
                    }
                }
            }
        }
    }
}

@Composable
fun DeleteConfirmDialog(
    target: DeleteConfirmTarget,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val (category, label) = when (target) {
        is DeleteConfirmTarget.Route -> "Fiber Route" to target.label
        is DeleteConfirmTarget.Pin -> "Asset Pin" to target.label
        is DeleteConfirmTarget.Repair -> "Repair Log" to target.label
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.DeleteForever,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        },
        title = { Text("Delete $category?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
                Text(
                    text = "This removes it from the map and marks a deletion tombstone for future peer QR syncs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onConfirm()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("confirm_delete_button")
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("cancel_delete_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun EditPinMetadataDialog(
    pin: AssetPinEntity,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var label by remember(pin.uuid) { mutableStateOf(pin.label) }
    var notes by remember(pin.uuid) { mutableStateOf(pin.notes) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("edit_pin_dialog")
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Edit Pin Details", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) { Text("Back") }
                    Button(
                        onClick = { onSave(label, notes) },
                        modifier = Modifier
                            .weight(1.2f)
                            .height(52.dp)
                            .testTag("save_pin_edits_button")
                    ) { Text("Save Pin") }
                }
            }
        }
    }
}
