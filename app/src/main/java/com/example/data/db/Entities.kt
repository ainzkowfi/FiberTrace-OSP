package com.example.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass

enum class AssetType(val label: String, val shortCode: String) {
    OLT("OLT Headend", "OLT"),
    NAP("NAP / Splitter", "NAP"),
    SPLICE_CLOSURE("Splice Closure", "SC"),
    POLE("Utility Pole", "POLE"),
    SLACK_COIL("Service Loop", "LOOP"),
    ROUTER("Router / Switch", "RTR")
}

enum class RepairType(val label: String) {
    POINT_SPLICE("Single-Point Splice / Closure"),
    REPLACED_SPAN("Replaced Cable Section (Span)")
}

@JsonClass(generateAdapter = true)
@Entity(tableName = "fiber_routes")
data class FiberRouteEntity(
    @PrimaryKey val uuid: String,
    val name: String,
    val coreCount: String,
    val colorHex: String,
    val slackPercent: Double,
    val totalPhysicalMeters: Double,
    val isVisible: Boolean = true,
    val updatedAt: Long,
    val updatedBy: String,
    val isDeleted: Boolean = false
)

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "fiber_vertices",
    foreignKeys = [
        ForeignKey(
            entity = FiberRouteEntity::class,
            parentColumns = ["uuid"],
            childColumns = ["routeUuid"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("routeUuid")]
)
data class FiberVertexEntity(
    @PrimaryKey val uuid: String,
    val routeUuid: String,
    val orderIndex: Int,
    val latitude: Double,
    val longitude: Double
)

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "asset_pins",
    foreignKeys = [
        ForeignKey(
            entity = FiberRouteEntity::class,
            parentColumns = ["uuid"],
            childColumns = ["routeUuid"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("routeUuid")]
)
data class AssetPinEntity(
    @PrimaryKey val uuid: String,
    val routeUuid: String?,
    val assetType: String,
    val label: String,
    val chainageMeters: Double,
    val latitude: Double,
    val longitude: Double,
    val notes: String,
    val isVisible: Boolean = true,
    val updatedAt: Long,
    val updatedBy: String,
    val isDeleted: Boolean = false,
    val loopMeters: Double = 0.0,
    val photoPaths: String = ""
)

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "repair_logs",
    foreignKeys = [
        ForeignKey(
            entity = FiberRouteEntity::class,
            parentColumns = ["uuid"],
            childColumns = ["routeUuid"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("routeUuid")]
)
data class RepairLogEntity(
    @PrimaryKey val uuid: String,
    val routeUuid: String,
    val repairType: String,
    val startChainageMeters: Double,
    val endChainageMeters: Double?,
    val startLat: Double,
    val startLng: Double,
    val endLat: Double?,
    val endLng: Double?,
    val cause: String,
    val hardwareUsed: String,
    val otdrLossDb: Double,
    val notes: String,
    val repairedAt: Long,
    val repairedBy: String,
    val isVisible: Boolean = true,
    val updatedAt: Long,
    val isDeleted: Boolean = false,
    val photoPaths: String = ""
)

data class FiberRouteWithDetails(
    val route: FiberRouteEntity,
    val vertices: List<FiberVertexEntity>,
    val repairCount: Int,
    val totalLoopMeters: Double = 0.0,
    val linkedPinCount: Int = 0
)
