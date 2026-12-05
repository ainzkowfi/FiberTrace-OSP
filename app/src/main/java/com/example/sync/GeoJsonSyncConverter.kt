package com.example.sync

import com.ainzkowfi.fibertrace.BuildConfig
import com.example.data.db.AssetPinEntity
import com.example.data.db.AssetType
import com.example.data.db.FiberRouteEntity
import com.example.data.db.FiberVertexEntity
import com.example.data.db.RepairLogEntity
import com.example.data.db.RepairType
import com.example.geo.GeoMath
import com.example.geo.LatLngPoint
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.UUID

/**
 * Pure Kotlin / Moshi GeoJSON <-> SyncBundle converter so teams can export and import
 * standard RFC 7946 FeatureCollections alongside native .wisp sync bundles.
 */
object GeoJsonSyncConverter {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    ).indent("  ")

    fun exportToGeoJson(bundle: SyncBundle): String {
        val features = mutableListOf<Map<String, Any?>>()
        val verticesByRoute = bundle.vertices.groupBy { it.routeUuid }

        bundle.routes.filter { !it.isDeleted }.forEach { route ->
            val coords = verticesByRoute[route.uuid]
                .orEmpty()
                .sortedBy { it.orderIndex }
                .map { listOf(it.longitude, it.latitude) }
            if (coords.isNotEmpty()) {
                val geomType = if (coords.size >= 2) "LineString" else "Point"
                val geomCoords: Any = if (coords.size >= 2) coords else coords.first()
                features.add(
                    mapOf(
                        "type" to "Feature",
                        "geometry" to mapOf(
                            "type" to geomType,
                            "coordinates" to geomCoords
                        ),
                        "properties" to mapOf(
                            "fiberFeatureType" to "route",
                            "uuid" to route.uuid,
                            "name" to route.name,
                            "coreCount" to route.coreCount,
                            "colorHex" to route.colorHex,
                            "slackPercent" to route.slackPercent,
                            "totalPhysicalMeters" to route.totalPhysicalMeters,
                            "isVisible" to route.isVisible,
                            "updatedAt" to route.updatedAt,
                            "updatedBy" to route.updatedBy
                        )
                    )
                )
            }
        }

        bundle.pins.filter { !it.isDeleted }.forEach { pin ->
            features.add(
                mapOf(
                    "type" to "Feature",
                    "geometry" to mapOf(
                        "type" to "Point",
                        "coordinates" to listOf(pin.longitude, pin.latitude)
                    ),
                    "properties" to mapOf(
                        "fiberFeatureType" to "pin",
                        "uuid" to pin.uuid,
                        "routeUuid" to pin.routeUuid,
                        "assetType" to pin.assetType,
                        "label" to pin.label,
                        "chainageMeters" to pin.chainageMeters,
                        "notes" to pin.notes,
                        "loopMeters" to pin.loopMeters,
                        "photoPaths" to pin.photoPaths,
                        "isVisible" to pin.isVisible,
                        "updatedAt" to pin.updatedAt,
                        "updatedBy" to pin.updatedBy
                    )
                )
            )
        }

        bundle.repairs.filter { !it.isDeleted }.forEach { repair ->
            val geometry = if (repair.endLat != null && repair.endLng != null) {
                mapOf(
                    "type" to "LineString",
                    "coordinates" to listOf(
                        listOf(repair.startLng, repair.startLat),
                        listOf(repair.endLng, repair.endLat)
                    )
                )
            } else {
                mapOf(
                    "type" to "Point",
                    "coordinates" to listOf(repair.startLng, repair.startLat)
                )
            }
            features.add(
                mapOf(
                    "type" to "Feature",
                    "geometry" to geometry,
                    "properties" to mapOf(
                        "fiberFeatureType" to "repair",
                        "uuid" to repair.uuid,
                        "routeUuid" to repair.routeUuid,
                        "repairType" to repair.repairType,
                        "startChainageMeters" to repair.startChainageMeters,
                        "endChainageMeters" to repair.endChainageMeters,
                        "cause" to repair.cause,
                        "hardwareUsed" to repair.hardwareUsed,
                        "otdrLossDb" to repair.otdrLossDb,
                        "notes" to repair.notes,
                        "photoPaths" to repair.photoPaths,
                        "repairedAt" to repair.repairedAt,
                        "repairedBy" to repair.repairedBy,
                        "isVisible" to repair.isVisible,
                        "updatedAt" to repair.updatedAt
                    )
                )
            )
        }

        val root = mapOf(
            "type" to "FeatureCollection",
            "name" to "FiberTrace-OSP",
            "properties" to mapOf(
                "schemaVersion" to bundle.schemaVersion,
                "appVersionCode" to bundle.appVersionCode,
                "exportedAt" to bundle.exportedAt,
                "exportedBy" to bundle.exportedBy,
                "scopeLabel" to bundle.scopeLabel
            ),
            "features" to features
        )
        return mapAdapter.toJson(root)
    }

    /**
     * Parses either a standard RFC 7946 GeoJSON FeatureCollection or a native .wisp SyncBundle JSON.
     */
    fun decodeGeoJsonOrWisp(rawText: String, fallbackActor: String = "GIS Import"): SyncDecodeResult {
        val trimmed = rawText.trim()
        if (!trimmed.startsWith("{")) {
            return SyncDecodeResult.Invalid("Invalid .wisp / GeoJSON format")
        }
        val rootMap = runCatching { mapAdapter.fromJson(trimmed) }.getOrNull()
            ?: return SyncDecodeResult.Invalid("Unable to parse JSON content")

        val docType = rootMap["type"] as? String
        if (!docType.equals("FeatureCollection", ignoreCase = true)) {
            return QrSyncEngine.decodeJsonChecked(trimmed)
        }

        val docProps = (rootMap["properties"] as? Map<*, *>).orEmpty()
        val incomingSchema = (docProps["schemaVersion"] as? Number)?.toInt()
            ?: QrSyncEngine.SUPPORTED_SCHEMA_VERSION
        if (incomingSchema > QrSyncEngine.SUPPORTED_SCHEMA_VERSION) {
            return SyncDecodeResult.UnsupportedSchema(
                incomingSchemaVersion = incomingSchema,
                supportedSchemaVersion = QrSyncEngine.SUPPORTED_SCHEMA_VERSION
            )
        }

        val now = System.currentTimeMillis()
        val exportedAt = (docProps["exportedAt"] as? Number)?.toLong() ?: now
        val exportedBy = (docProps["exportedBy"] as? String)?.takeIf { it.isNotBlank() } ?: fallbackActor
        val scopeLabel = (docProps["scopeLabel"] as? String)?.takeIf { it.isNotBlank() } ?: "GeoJSON Import"

        val rawFeatures = rootMap["features"] as? List<*>
            ?: return SyncDecodeResult.Invalid("GeoJSON missing features array")

        val routes = mutableListOf<FiberRouteEntity>()
        val vertices = mutableListOf<FiberVertexEntity>()
        val pins = mutableListOf<AssetPinEntity>()
        val repairs = mutableListOf<RepairLogEntity>()

        rawFeatures.forEachIndexed { idx, item ->
            val feature = item as? Map<*, *> ?: return@forEachIndexed
            val geometry = feature["geometry"] as? Map<*, *> ?: return@forEachIndexed
            val props = (feature["properties"] as? Map<*, *>).orEmpty()
            val geomType = geometry["type"] as? String ?: return@forEachIndexed
            val featureKind = (props["fiberFeatureType"] as? String)?.lowercase()

            when {
                featureKind == "repair" -> {
                    val repairUuid = (props["uuid"] as? String)?.takeIf { it.isNotBlank() }
                        ?: UUID.randomUUID().toString()
                    val routeUuid = (props["routeUuid"] as? String).orEmpty()
                    val repairType = (props["repairType"] as? String)
                        ?: if (geomType.equals("LineString", ignoreCase = true)) {
                            RepairType.REPLACED_SPAN.name
                        } else {
                            RepairType.POINT_SPLICE.name
                        }
                    val points = extractCoordinates(geomType, geometry["coordinates"])
                    val startPt = points.firstOrNull() ?: return@forEachIndexed
                    val endPt = if (points.size >= 2) points.last() else null
                    repairs.add(
                        RepairLogEntity(
                            uuid = repairUuid,
                            routeUuid = routeUuid,
                            repairType = repairType,
                            startChainageMeters = (props["startChainageMeters"] as? Number)?.toDouble() ?: 0.0,
                            endChainageMeters = (props["endChainageMeters"] as? Number)?.toDouble(),
                            startLat = startPt.latitude,
                            startLng = startPt.longitude,
                            endLat = endPt?.latitude,
                            endLng = endPt?.longitude,
                            cause = (props["cause"] as? String) ?: "Other",
                            hardwareUsed = (props["hardwareUsed"] as? String) ?: "Dome Closure",
                            otdrLossDb = (props["otdrLossDb"] as? Number)?.toDouble() ?: 0.0,
                            notes = (props["notes"] as? String).orEmpty(),
                            repairedAt = (props["repairedAt"] as? Number)?.toLong() ?: exportedAt,
                            repairedBy = (props["repairedBy"] as? String) ?: exportedBy,
                            isVisible = (props["isVisible"] as? Boolean) ?: true,
                            updatedAt = (props["updatedAt"] as? Number)?.toLong() ?: exportedAt,
                            isDeleted = false,
                            photoPaths = (props["photoPaths"] as? String).orEmpty()
                        )
                    )
                }

                featureKind == "route" || geomType.equals("LineString", ignoreCase = true) -> {
                    val routeUuid = (props["uuid"] as? String)?.takeIf { it.isNotBlank() }
                        ?: UUID.randomUUID().toString()
                    val pts = extractCoordinates(geomType, geometry["coordinates"])
                    if (pts.size < 2) return@forEachIndexed
                    val computedLength = GeoMath.polylineLengthMeters(pts)
                    val routeName = (props["name"] as? String)?.takeIf { it.isNotBlank() }
                        ?: "Imported Route ${idx + 1}"
                    routes.add(
                        FiberRouteEntity(
                            uuid = routeUuid,
                            name = routeName,
                            coreCount = (props["coreCount"] as? String)?.takeIf { it.isNotBlank() } ?: "24C",
                            colorHex = (props["colorHex"] as? String)?.takeIf { it.isNotBlank() } ?: "#00E5FF",
                            slackPercent = (props["slackPercent"] as? Number)?.toDouble() ?: 3.0,
                            totalPhysicalMeters = (props["totalPhysicalMeters"] as? Number)?.toDouble() ?: computedLength,
                            isVisible = (props["isVisible"] as? Boolean) ?: true,
                            updatedAt = (props["updatedAt"] as? Number)?.toLong() ?: exportedAt,
                            updatedBy = (props["updatedBy"] as? String) ?: exportedBy,
                            isDeleted = false
                        )
                    )
                    pts.forEachIndexed { vIdx, pt ->
                        vertices.add(
                            FiberVertexEntity(
                                uuid = "${routeUuid}_v$vIdx",
                                routeUuid = routeUuid,
                                orderIndex = vIdx,
                                latitude = pt.latitude,
                                longitude = pt.longitude
                            )
                        )
                    }
                }

                featureKind == "pin" || geomType.equals("Point", ignoreCase = true) -> {
                    val pts = extractCoordinates(geomType, geometry["coordinates"])
                    val pt = pts.firstOrNull() ?: return@forEachIndexed
                    val pinUuid = (props["uuid"] as? String)?.takeIf { it.isNotBlank() }
                        ?: UUID.randomUUID().toString()
                    val rawType = (props["assetType"] as? String) ?: AssetType.NAP.name
                    val validType = AssetType.entries.find { it.name == rawType }?.name ?: AssetType.NAP.name
                    pins.add(
                        AssetPinEntity(
                            uuid = pinUuid,
                            routeUuid = props["routeUuid"] as? String,
                            assetType = validType,
                            label = (props["label"] as? String)
                                ?: (props["name"] as? String)
                                ?: "PIN-${idx + 1}",
                            chainageMeters = (props["chainageMeters"] as? Number)?.toDouble() ?: 0.0,
                            latitude = pt.latitude,
                            longitude = pt.longitude,
                            notes = (props["notes"] as? String).orEmpty(),
                            isVisible = (props["isVisible"] as? Boolean) ?: true,
                            updatedAt = (props["updatedAt"] as? Number)?.toLong() ?: exportedAt,
                            updatedBy = (props["updatedBy"] as? String) ?: exportedBy,
                            isDeleted = false,
                            loopMeters = (props["loopMeters"] as? Number)?.toDouble() ?: 0.0,
                            photoPaths = (props["photoPaths"] as? String).orEmpty()
                        )
                    )
                }
            }
        }

        if (routes.isEmpty() && pins.isEmpty() && repairs.isEmpty()) {
            return SyncDecodeResult.Invalid("No fiber routes, pins, or repairs found in GeoJSON")
        }

        return SyncDecodeResult.Success(
            SyncBundle(
                schemaVersion = incomingSchema,
                appVersionCode = (docProps["appVersionCode"] as? Number)?.toInt() ?: BuildConfig.VERSION_CODE,
                exportedAt = exportedAt,
                exportedBy = exportedBy,
                scopeLabel = scopeLabel,
                routes = routes,
                vertices = vertices,
                pins = pins,
                repairs = repairs
            )
        )
    }

    private fun extractCoordinates(geomType: String, rawCoords: Any?): List<LatLngPoint> {
        return when {
            geomType.equals("Point", ignoreCase = true) -> {
                val pair = rawCoords as? List<*> ?: return emptyList()
                val pt = toLatLng(pair) ?: return emptyList()
                listOf(pt)
            }
            geomType.equals("LineString", ignoreCase = true) -> {
                val list = rawCoords as? List<*> ?: return emptyList()
                list.mapNotNull { entry ->
                    (entry as? List<*>)?.let { toLatLng(it) }
                }
            }
            else -> emptyList()
        }
    }

    private fun toLatLng(coords: List<*>): LatLngPoint? {
        if (coords.size < 2) return null
        val lng = (coords[0] as? Number)?.toDouble() ?: return null
        val lat = (coords[1] as? Number)?.toDouble() ?: return null
        return LatLngPoint(latitude = lat, longitude = lng)
    }
}
