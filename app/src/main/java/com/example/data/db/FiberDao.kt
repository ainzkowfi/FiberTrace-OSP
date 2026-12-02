package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface FiberDao {

    @Query("SELECT * FROM fiber_routes WHERE isDeleted = 0 ORDER BY updatedAt DESC")
    fun observeActiveRoutes(): Flow<List<FiberRouteEntity>>

    @Query("SELECT * FROM fiber_vertices ORDER BY routeUuid ASC, orderIndex ASC")
    fun observeAllVertices(): Flow<List<FiberVertexEntity>>

    @Query("SELECT * FROM asset_pins WHERE isDeleted = 0 ORDER BY updatedAt DESC")
    fun observeActivePins(): Flow<List<AssetPinEntity>>

    @Query("SELECT * FROM repair_logs WHERE isDeleted = 0 ORDER BY repairedAt DESC")
    fun observeActiveRepairs(): Flow<List<RepairLogEntity>>

    // Snapshot queries for QR sync & conflict checking (includes soft-delete tombstones)
    @Query("SELECT * FROM fiber_routes")
    suspend fun getAllRoutesIncludingDeleted(): List<FiberRouteEntity>

    @Query("SELECT * FROM fiber_vertices ORDER BY routeUuid ASC, orderIndex ASC")
    suspend fun getAllVerticesOnce(): List<FiberVertexEntity>

    @Query("SELECT * FROM fiber_vertices WHERE routeUuid = :routeUuid ORDER BY orderIndex ASC")
    suspend fun getVerticesForRoute(routeUuid: String): List<FiberVertexEntity>

    @Query("SELECT * FROM asset_pins")
    suspend fun getAllPinsIncludingDeleted(): List<AssetPinEntity>

    @Query("SELECT * FROM repair_logs")
    suspend fun getAllRepairsIncludingDeleted(): List<RepairLogEntity>

    @Query("SELECT * FROM fiber_routes WHERE uuid = :uuid LIMIT 1")
    suspend fun getRouteByUuid(uuid: String): FiberRouteEntity?

    @Query("SELECT * FROM asset_pins WHERE uuid = :uuid LIMIT 1")
    suspend fun getPinByUuid(uuid: String): AssetPinEntity?

    @Query("SELECT * FROM repair_logs WHERE uuid = :uuid LIMIT 1")
    suspend fun getRepairByUuid(uuid: String): RepairLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoute(route: FiberRouteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoutes(routes: List<FiberRouteEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVertices(vertices: List<FiberVertexEntity>)

    @Query("DELETE FROM fiber_vertices WHERE routeUuid = :routeUuid")
    suspend fun deleteVerticesForRoute(routeUuid: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPin(pin: AssetPinEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPins(pins: List<AssetPinEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRepair(repair: RepairLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRepairs(repairs: List<RepairLogEntity>)

    @Query("UPDATE fiber_routes SET isVisible = :visible WHERE uuid = :uuid")
    suspend fun setRouteVisibility(uuid: String, visible: Boolean)

    @Query("UPDATE fiber_routes SET isVisible = :visible WHERE isDeleted = 0")
    suspend fun setAllRoutesVisibility(visible: Boolean)

    @Query("UPDATE asset_pins SET isVisible = :visible WHERE uuid = :uuid")
    suspend fun setPinVisibility(uuid: String, visible: Boolean)

    @Query("UPDATE asset_pins SET isVisible = :visible WHERE isDeleted = 0")
    suspend fun setAllPinsVisibility(visible: Boolean)

    @Query("UPDATE repair_logs SET isVisible = :visible WHERE uuid = :uuid")
    suspend fun setRepairVisibility(uuid: String, visible: Boolean)

    @Query("UPDATE repair_logs SET isVisible = :visible WHERE isDeleted = 0")
    suspend fun setAllRepairsVisibility(visible: Boolean)

    @Query("UPDATE fiber_routes SET isDeleted = 1, updatedAt = :updatedAt, updatedBy = :updatedBy WHERE uuid = :uuid")
    suspend fun softDeleteRoute(uuid: String, updatedAt: Long, updatedBy: String)

    @Query("UPDATE asset_pins SET isDeleted = 1, updatedAt = :updatedAt, updatedBy = :updatedBy WHERE routeUuid = :routeUuid AND isDeleted = 0")
    suspend fun softDeletePinsForRoute(routeUuid: String, updatedAt: Long, updatedBy: String)

    @Query("UPDATE repair_logs SET isDeleted = 1, updatedAt = :updatedAt, repairedBy = :updatedBy WHERE routeUuid = :routeUuid AND isDeleted = 0")
    suspend fun softDeleteRepairsForRoute(routeUuid: String, updatedAt: Long, updatedBy: String)

    @Transaction
    suspend fun softDeleteRouteCascade(routeUuid: String, updatedAt: Long, updatedBy: String) {
        softDeleteRoute(routeUuid, updatedAt, updatedBy)
        softDeletePinsForRoute(routeUuid, updatedAt, updatedBy)
        softDeleteRepairsForRoute(routeUuid, updatedAt, updatedBy)
    }

    @Query("UPDATE asset_pins SET isDeleted = 1, updatedAt = :updatedAt, updatedBy = :updatedBy WHERE uuid = :uuid")
    suspend fun softDeletePin(uuid: String, updatedAt: Long, updatedBy: String)

    @Query("UPDATE repair_logs SET isDeleted = 1, updatedAt = :updatedAt, repairedBy = :updatedBy WHERE uuid = :uuid")
    suspend fun softDeleteRepair(uuid: String, updatedAt: Long, updatedBy: String)

    @Transaction
    suspend fun replaceRouteWithVertices(route: FiberRouteEntity, vertices: List<FiberVertexEntity>) {
        upsertRoute(route)
        deleteVerticesForRoute(route.uuid)
        if (vertices.isNotEmpty()) {
            upsertVertices(vertices)
        }
    }
}
