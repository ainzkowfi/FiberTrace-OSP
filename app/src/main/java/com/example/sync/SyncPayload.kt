package com.example.sync

import com.ainzkowfi.fibertrace.BuildConfig
import com.example.data.db.AssetPinEntity
import com.example.data.db.FiberRouteEntity
import com.example.data.db.FiberVertexEntity
import com.example.data.db.RepairLogEntity
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class SyncBundle(
    val schemaVersion: Int = QrSyncEngine.SUPPORTED_SCHEMA_VERSION,
    val appVersionCode: Int = BuildConfig.VERSION_CODE,
    val exportedAt: Long,
    val exportedBy: String,
    val scopeLabel: String,
    val routes: List<FiberRouteEntity>,
    val vertices: List<FiberVertexEntity>,
    val pins: List<AssetPinEntity>,
    val repairs: List<RepairLogEntity>
)

enum class ConflictResolutionChoice(val label: String) {
    KEEP_SCANNED("Keep Scanned"),
    KEEP_MINE("Keep Mine"),
    KEEP_BOTH("Keep Both (Copy)")
}

enum class ConflictEntityType(val label: String) {
    ROUTE("Fiber Route"),
    ASSET_PIN("Asset Pin"),
    REPAIR_LOG("Repair Log")
}

data class ConflictItem(
    val id: String,
    val entityType: ConflictEntityType,
    val title: String,
    val localSummary: String,
    val localUpdatedAt: Long,
    val localUpdatedBy: String,
    val incomingSummary: String,
    val incomingUpdatedAt: Long,
    val incomingUpdatedBy: String,
    val incomingIsNewer: Boolean,
    val choice: ConflictResolutionChoice = if (incomingIsNewer) {
        ConflictResolutionChoice.KEEP_SCANNED
    } else {
        ConflictResolutionChoice.KEEP_MINE
    }
)

data class ImportPreview(
    val bundle: SyncBundle,
    val newRoutesCount: Int,
    val updatedRoutesCount: Int,
    val newPinsCount: Int,
    val updatedPinsCount: Int,
    val newRepairsCount: Int,
    val updatedRepairsCount: Int,
    val deletedItemsCount: Int,
    val conflicts: List<ConflictItem>,
    val autoRoutesToSave: List<Pair<FiberRouteEntity, List<FiberVertexEntity>>>,
    val autoPinsToSave: List<AssetPinEntity>,
    val autoRepairsToSave: List<RepairLogEntity>
)
