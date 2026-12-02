package com.example.data.db

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class FiberPlantRepository(private val dao: FiberDao) {

    val activeRoutesWithDetails: Flow<List<FiberRouteWithDetails>> = combine(
        dao.observeActiveRoutes(),
        dao.observeAllVertices(),
        dao.observeActivePins(),
        dao.observeActiveRepairs()
    ) { routes, allVertices, pins, repairs ->
        val verticesByRoute = allVertices.groupBy { it.routeUuid }
        val pinsByRoute = pins.filter { !it.routeUuid.isNullOrBlank() }.groupBy { it.routeUuid!! }
        val repairsByRoute = repairs.groupingBy { it.routeUuid }.eachCount()
        routes.map { route ->
            val routePins = pinsByRoute[route.uuid].orEmpty()
            val loopSum = routePins
                .filter { it.assetType == AssetType.SLACK_COIL.name }
                .sumOf { it.loopMeters.coerceAtLeast(0.0) }
            FiberRouteWithDetails(
                route = route,
                vertices = (verticesByRoute[route.uuid] ?: emptyList()).sortedBy { it.orderIndex },
                repairCount = repairsByRoute[route.uuid] ?: 0,
                totalLoopMeters = loopSum,
                linkedPinCount = routePins.size
            )
        }
    }

    val activePins: Flow<List<AssetPinEntity>> = dao.observeActivePins()
    val activeRepairs: Flow<List<RepairLogEntity>> = dao.observeActiveRepairs()

    suspend fun saveRoute(route: FiberRouteEntity, vertices: List<FiberVertexEntity>) {
        val normalized = vertices.mapIndexed { idx, v ->
            v.copy(routeUuid = route.uuid, orderIndex = idx)
        }
        dao.replaceRouteWithVertices(route, normalized)
    }

    suspend fun flipRouteDirection(routeUuid: String, updatedBy: String) {
        val route = dao.getRouteByUuid(routeUuid) ?: return
        val vertices = dao.getVerticesForRoute(routeUuid)
        if (vertices.size < 2) return
        val flipped = vertices.reversed().mapIndexed { index, vertex ->
            vertex.copy(orderIndex = index)
        }
        dao.replaceRouteWithVertices(
            route.copy(updatedAt = System.currentTimeMillis(), updatedBy = updatedBy),
            flipped
        )
    }

    suspend fun upsertPin(pin: AssetPinEntity) {
        dao.upsertPin(pin)
    }

    suspend fun upsertRepair(repair: RepairLogEntity) {
        dao.upsertRepair(repair)
    }

    suspend fun setRouteVisibility(uuid: String, visible: Boolean) {
        dao.setRouteVisibility(uuid, visible)
    }

    suspend fun setPinVisibility(uuid: String, visible: Boolean) {
        dao.setPinVisibility(uuid, visible)
    }

    suspend fun setRepairVisibility(uuid: String, visible: Boolean) {
        dao.setRepairVisibility(uuid, visible)
    }

    suspend fun setAllVisibility(visible: Boolean) {
        dao.setAllRoutesVisibility(visible)
        dao.setAllPinsVisibility(visible)
        dao.setAllRepairsVisibility(visible)
    }

    suspend fun softDeleteRoute(uuid: String, updatedBy: String) {
        dao.softDeleteRouteCascade(uuid, System.currentTimeMillis(), updatedBy)
    }

    suspend fun softDeletePin(uuid: String, updatedBy: String) {
        dao.softDeletePin(uuid, System.currentTimeMillis(), updatedBy)
    }

    suspend fun softDeleteRepair(uuid: String, updatedBy: String) {
        dao.softDeleteRepair(uuid, System.currentTimeMillis(), updatedBy)
    }

    suspend fun getAllRoutesIncludingDeleted(): List<FiberRouteEntity> =
        dao.getAllRoutesIncludingDeleted()

    suspend fun getAllVerticesOnce(): List<FiberVertexEntity> =
        dao.getAllVerticesOnce()

    suspend fun getVerticesForRoute(routeUuid: String): List<FiberVertexEntity> =
        dao.getVerticesForRoute(routeUuid)

    suspend fun getAllPinsIncludingDeleted(): List<AssetPinEntity> =
        dao.getAllPinsIncludingDeleted()

    suspend fun getAllRepairsIncludingDeleted(): List<RepairLogEntity> =
        dao.getAllRepairsIncludingDeleted()

    suspend fun applySyncImport(
        routesToSave: List<Pair<FiberRouteEntity, List<FiberVertexEntity>>>,
        pinsToSave: List<AssetPinEntity>,
        repairsToSave: List<RepairLogEntity>
    ) {
        routesToSave.forEach { (route, vertices) ->
            dao.replaceRouteWithVertices(route, vertices.sortedBy { it.orderIndex })
        }
        if (pinsToSave.isNotEmpty()) {
            dao.upsertPins(pinsToSave)
        }
        if (repairsToSave.isNotEmpty()) {
            dao.upsertRepairs(repairsToSave)
        }
    }
}
