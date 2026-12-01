package com.example.sync

import com.example.data.db.AssetPinEntity
import com.example.data.db.FiberPlantRepository
import com.example.data.db.FiberRouteEntity
import com.example.data.db.FiberVertexEntity
import com.example.data.db.RepairLogEntity
import com.example.geo.GeoMath
import java.util.UUID

object ConflictDetector {

    suspend fun analyzeIncomingBundle(
        bundle: SyncBundle,
        repository: FiberPlantRepository
    ): ImportPreview {
        val localRoutes = repository.getAllRoutesIncludingDeleted().associateBy { it.uuid }
        val localVertices = repository.getAllVerticesOnce().groupBy { it.routeUuid }
        val localPins = repository.getAllPinsIncludingDeleted().associateBy { it.uuid }
        val localRepairs = repository.getAllRepairsIncludingDeleted().associateBy { it.uuid }

        val incomingVerticesByRoute = bundle.vertices.groupBy { it.routeUuid }

        var newRoutes = 0
        var updatedRoutes = 0
        var newPins = 0
        var updatedPins = 0
        var newRepairs = 0
        var updatedRepairs = 0
        var deletedItems = 0

        val conflicts = mutableListOf<ConflictItem>()
        val autoRoutes = mutableListOf<Pair<FiberRouteEntity, List<FiberVertexEntity>>>()
        val autoPins = mutableListOf<AssetPinEntity>()
        val autoRepairs = mutableListOf<RepairLogEntity>()

        for (inRoute in bundle.routes) {
            val inVerts = incomingVerticesByRoute[inRoute.uuid].orEmpty().sortedBy { it.orderIndex }
            val existing = localRoutes[inRoute.uuid]
            if (existing == null) {
                if (inRoute.isDeleted) {
                    deletedItems++
                } else {
                    newRoutes++
                    autoRoutes.add(inRoute to inVerts)
                }
            } else {
                val existingVerts = localVertices[inRoute.uuid].orEmpty().sortedBy { it.orderIndex }
                val sameContent = existing.name == inRoute.name &&
                    existing.coreCount == inRoute.coreCount &&
                    existing.colorHex == inRoute.colorHex &&
                    existing.slackPercent == inRoute.slackPercent &&
                    existing.isDeleted == inRoute.isDeleted &&
                    existingVerts.size == inVerts.size &&
                    existingVerts.zip(inVerts).all { (a, b) ->
                        a.latitude == b.latitude && a.longitude == b.longitude
                    }
                if (!sameContent) {
                    if (existing.updatedAt != inRoute.updatedAt || existing.updatedBy != inRoute.updatedBy) {
                        conflicts.add(
                            ConflictItem(
                                id = inRoute.uuid,
                                entityType = ConflictEntityType.ROUTE,
                                title = inRoute.name,
                                localSummary = "${existing.coreCount} • ${GeoMath.formatCompactMeters(existing.totalPhysicalMeters)}" +
                                    if (existing.isDeleted) " (Deleted)" else "",
                                localUpdatedAt = existing.updatedAt,
                                localUpdatedBy = existing.updatedBy,
                                incomingSummary = "${inRoute.coreCount} • ${GeoMath.formatCompactMeters(inRoute.totalPhysicalMeters)}" +
                                    if (inRoute.isDeleted) " (Deleted)" else "",
                                incomingUpdatedAt = inRoute.updatedAt,
                                incomingUpdatedBy = inRoute.updatedBy,
                                incomingIsNewer = inRoute.updatedAt >= existing.updatedAt
                            )
                        )
                    } else {
                        if (inRoute.isDeleted) deletedItems++ else updatedRoutes++
                        autoRoutes.add(inRoute to inVerts)
                    }
                }
            }
        }

        for (inPin in bundle.pins) {
            val existing = localPins[inPin.uuid]
            if (existing == null) {
                if (inPin.isDeleted) {
                    deletedItems++
                } else {
                    newPins++
                    autoPins.add(inPin)
                }
            } else {
                val sameContent = existing.label == inPin.label &&
                    existing.assetType == inPin.assetType &&
                    existing.chainageMeters == inPin.chainageMeters &&
                    existing.notes == inPin.notes &&
                    existing.isDeleted == inPin.isDeleted &&
                    existing.latitude == inPin.latitude &&
                    existing.longitude == inPin.longitude
                if (!sameContent) {
                    if (existing.updatedAt != inPin.updatedAt || existing.updatedBy != inPin.updatedBy) {
                        conflicts.add(
                            ConflictItem(
                                id = inPin.uuid,
                                entityType = ConflictEntityType.ASSET_PIN,
                                title = "${inPin.assetType}: ${inPin.label}",
                                localSummary = "${GeoMath.formatCompactMeters(existing.chainageMeters)} • ${existing.notes.ifBlank { "No notes" }}" +
                                    if (existing.isDeleted) " (Deleted)" else "",
                                localUpdatedAt = existing.updatedAt,
                                localUpdatedBy = existing.updatedBy,
                                incomingSummary = "${GeoMath.formatCompactMeters(inPin.chainageMeters)} • ${inPin.notes.ifBlank { "No notes" }}" +
                                    if (inPin.isDeleted) " (Deleted)" else "",
                                incomingUpdatedAt = inPin.updatedAt,
                                incomingUpdatedBy = inPin.updatedBy,
                                incomingIsNewer = inPin.updatedAt >= existing.updatedAt
                            )
                        )
                    } else {
                        if (inPin.isDeleted) deletedItems++ else updatedPins++
                        autoPins.add(inPin)
                    }
                }
            }
        }

        for (inRepair in bundle.repairs) {
            val existing = localRepairs[inRepair.uuid]
            if (existing == null) {
                if (inRepair.isDeleted) {
                    deletedItems++
                } else {
                    newRepairs++
                    autoRepairs.add(inRepair)
                }
            } else {
                val sameContent = existing.repairType == inRepair.repairType &&
                    existing.startChainageMeters == inRepair.startChainageMeters &&
                    existing.endChainageMeters == inRepair.endChainageMeters &&
                    existing.cause == inRepair.cause &&
                    existing.hardwareUsed == inRepair.hardwareUsed &&
                    existing.otdrLossDb == inRepair.otdrLossDb &&
                    existing.notes == inRepair.notes &&
                    existing.isDeleted == inRepair.isDeleted
                if (!sameContent) {
                    if (existing.updatedAt != inRepair.updatedAt || existing.repairedBy != inRepair.repairedBy) {
                        conflicts.add(
                            ConflictItem(
                                id = inRepair.uuid,
                                entityType = ConflictEntityType.REPAIR_LOG,
                                title = "Repair @ ${GeoMath.formatCompactMeters(inRepair.startChainageMeters)}",
                                localSummary = "${existing.cause} • ${existing.hardwareUsed} (${existing.otdrLossDb} dB)" +
                                    if (existing.isDeleted) " (Deleted)" else "",
                                localUpdatedAt = existing.updatedAt,
                                localUpdatedBy = existing.repairedBy,
                                incomingSummary = "${inRepair.cause} • ${inRepair.hardwareUsed} (${inRepair.otdrLossDb} dB)" +
                                    if (inRepair.isDeleted) " (Deleted)" else "",
                                incomingUpdatedAt = inRepair.updatedAt,
                                incomingUpdatedBy = inRepair.repairedBy,
                                incomingIsNewer = inRepair.updatedAt >= existing.updatedAt
                            )
                        )
                    } else {
                        if (inRepair.isDeleted) deletedItems++ else updatedRepairs++
                        autoRepairs.add(inRepair)
                    }
                }
            }
        }

        return ImportPreview(
            bundle = bundle,
            newRoutesCount = newRoutes,
            updatedRoutesCount = updatedRoutes,
            newPinsCount = newPins,
            updatedPinsCount = updatedPins,
            newRepairsCount = newRepairs,
            updatedRepairsCount = updatedRepairs,
            deletedItemsCount = deletedItems,
            conflicts = conflicts,
            autoRoutesToSave = autoRoutes,
            autoPinsToSave = autoPins,
            autoRepairsToSave = autoRepairs
        )
    }

    fun resolveConflictsAndBuildMutations(
        preview: ImportPreview,
        technicianTag: String
    ): Triple<
        List<Pair<FiberRouteEntity, List<FiberVertexEntity>>>,
        List<AssetPinEntity>,
        List<RepairLogEntity>
    > {
        val routesOut = preview.autoRoutesToSave.toMutableList()
        val pinsOut = preview.autoPinsToSave.toMutableList()
        val repairsOut = preview.autoRepairsToSave.toMutableList()

        val bundleRoutes = preview.bundle.routes.associateBy { it.uuid }
        val bundleVertices = preview.bundle.vertices.groupBy { it.routeUuid }
        val bundlePins = preview.bundle.pins.associateBy { it.uuid }
        val bundleRepairs = preview.bundle.repairs.associateBy { it.uuid }

        for (conflict in preview.conflicts) {
            when (conflict.entityType) {
                ConflictEntityType.ROUTE -> {
                    val inRoute = bundleRoutes[conflict.id] ?: continue
                    val inVerts = bundleVertices[conflict.id].orEmpty().sortedBy { it.orderIndex }
                    when (conflict.choice) {
                        ConflictResolutionChoice.KEEP_SCANNED -> routesOut.add(inRoute to inVerts)
                        ConflictResolutionChoice.KEEP_MINE -> Unit
                        ConflictResolutionChoice.KEEP_BOTH -> {
                            val newUuid = UUID.randomUUID().toString()
                            val copiedRoute = inRoute.copy(
                                uuid = newUuid,
                                name = "${inRoute.name} (Copy)",
                                updatedAt = System.currentTimeMillis(),
                                updatedBy = technicianTag,
                                isDeleted = false
                            )
                            val copiedVerts = inVerts.map { v ->
                                v.copy(uuid = UUID.randomUUID().toString(), routeUuid = newUuid)
                            }
                            routesOut.add(copiedRoute to copiedVerts)
                        }
                    }
                }
                ConflictEntityType.ASSET_PIN -> {
                    val inPin = bundlePins[conflict.id] ?: continue
                    when (conflict.choice) {
                        ConflictResolutionChoice.KEEP_SCANNED -> pinsOut.add(inPin)
                        ConflictResolutionChoice.KEEP_MINE -> Unit
                        ConflictResolutionChoice.KEEP_BOTH -> {
                            pinsOut.add(
                                inPin.copy(
                                    uuid = UUID.randomUUID().toString(),
                                    label = "${inPin.label} (Copy)",
                                    updatedAt = System.currentTimeMillis(),
                                    updatedBy = technicianTag,
                                    isDeleted = false
                                )
                            )
                        }
                    }
                }
                ConflictEntityType.REPAIR_LOG -> {
                    val inRepair = bundleRepairs[conflict.id] ?: continue
                    when (conflict.choice) {
                        ConflictResolutionChoice.KEEP_SCANNED -> repairsOut.add(inRepair)
                        ConflictResolutionChoice.KEEP_MINE -> Unit
                        ConflictResolutionChoice.KEEP_BOTH -> {
                            repairsOut.add(
                                inRepair.copy(
                                    uuid = UUID.randomUUID().toString(),
                                    notes = "${inRepair.notes} [Synced Copy]".trim(),
                                    updatedAt = System.currentTimeMillis(),
                                    isDeleted = false
                                )
                            )
                        }
                    }
                }
            }
        }
        return Triple(routesOut, pinsOut, repairsOut)
    }
}
