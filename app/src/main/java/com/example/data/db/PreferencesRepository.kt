package com.example.data.db

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "fiber_trace_prefs")

const val PHILIPPINES_PMTILES_FILENAME = "philippines.pmtiles"

enum class MapStyleMode(val label: String) {
    DAY_GLARE("Day-Glare Sunlight"),
    NIGHT_OUTAGE("Night Outage Dark")
}

enum class LabelDensity(val label: String) {
    ALL("All Area Names"),
    MINIMAL("Minimal Labels")
}

enum class OfflineMapSourceType {
    ASSET,
    LOCAL_FILE,
    SAF_URI
}

@JsonClass(generateAdapter = true)
data class OfflineMapEntry(
    val id: String,
    val name: String,
    val sourceType: OfflineMapSourceType,
    val uriOrAssetPath: String,
    val fileSizeBytes: Long,
    val centerLat: Double,
    val centerLng: Double,
    val centerZoom: Int,
    val isBuiltIn: Boolean = false
)

@JsonClass(generateAdapter = true)
data class ServiceAreaBounds(
    val north: Double,
    val south: Double,
    val east: Double,
    val west: Double
) {
    val isValid: Boolean
        get() = north > south && east > west &&
            north in -85.0..85.0 && south in -85.0..85.0 &&
            east in -180.0..180.0 && west in -180.0..180.0

    fun centerLat(): Double = (north + south) / 2.0
    fun centerLng(): Double = (east + west) / 2.0
}

@JsonClass(generateAdapter = true)
data class ServiceAreaConfig(
    val isConfigured: Boolean = false,
    val areaName: String = "My Service Area",
    val centerLat: Double = 12.8797,
    val centerLng: Double = 121.7740,
    val zoomLevel: Double = 13.5,
    val bounds: ServiceAreaBounds = ServiceAreaBounds(
        north = 12.95,
        south = 12.80,
        east = 121.85,
        west = 121.70
    ),
    val showBoundaryOutline: Boolean = true,
    val promptDismissed: Boolean = false
)

val DefaultPhilippinesMap = OfflineMapEntry(
    id = "default_philippines",
    name = "Philippines (National)",
    sourceType = OfflineMapSourceType.ASSET,
    uriOrAssetPath = PHILIPPINES_PMTILES_FILENAME,
    fileSizeBytes = 0L,
    centerLat = 12.8797,
    centerLng = 121.7740,
    centerZoom = 6,
    isBuiltIn = true
)

val DefaultAgusanDelSurMap = OfflineMapEntry(
    id = "default_agusan_del_sur",
    name = "Agusan del Sur (Full Province)",
    sourceType = OfflineMapSourceType.ASSET,
    uriOrAssetPath = "agusan_del_sur_default.pmtiles",
    fileSizeBytes = 9_716_288L,
    centerLat = 8.5350,
    centerLng = 125.7550,
    centerZoom = 9,
    isBuiltIn = true
)

fun findLocalPhilippinesPmtilesFile(context: Context): File? {
    val candidates = buildList {
        add(File(File(context.filesDir, "offline_maps"), PHILIPPINES_PMTILES_FILENAME))
        add(File(context.filesDir, PHILIPPINES_PMTILES_FILENAME))
        context.getExternalFilesDir(null)?.let { ext ->
            add(File(File(ext, "offline_maps"), PHILIPPINES_PMTILES_FILENAME))
            add(File(ext, PHILIPPINES_PMTILES_FILENAME))
        }
    }
    return candidates.firstOrNull { it.exists() && it.isFile && it.length() > 127L }
}

fun hasBundledPhilippinesAsset(context: Context): Boolean {
    return runCatching {
        context.assets.list("")?.contains(PHILIPPINES_PMTILES_FILENAME) == true
    }.getOrDefault(false)
}

fun resolveAvailablePhilippinesMap(context: Context): OfflineMapEntry? {
    findLocalPhilippinesPmtilesFile(context)?.let { file ->
        return DefaultPhilippinesMap.copy(
            sourceType = OfflineMapSourceType.LOCAL_FILE,
            uriOrAssetPath = file.absolutePath,
            fileSizeBytes = file.length(),
            isBuiltIn = true
        )
    }
    if (hasBundledPhilippinesAsset(context)) {
        val assetLen = runCatching { context.assets.openFd(PHILIPPINES_PMTILES_FILENAME).length }
            .getOrDefault(0L)
            .coerceAtLeast(0L)
        return DefaultPhilippinesMap.copy(
            sourceType = OfflineMapSourceType.ASSET,
            uriOrAssetPath = PHILIPPINES_PMTILES_FILENAME,
            fileSizeBytes = assetLen,
            isBuiltIn = true
        )
    }
    return null
}

data class UserSettings(
    val offlineMaps: List<OfflineMapEntry> = listOf(DefaultAgusanDelSurMap),
    val activeMapId: String = DefaultAgusanDelSurMap.id,
    val mapStyleMode: MapStyleMode = MapStyleMode.NIGHT_OUTAGE,
    val labelDensity: LabelDensity = LabelDensity.ALL,
    val technicianName: String = "OSP-Tech-01",
    val lastCenterLat: Double = DefaultAgusanDelSurMap.centerLat,
    val lastCenterLng: Double = DefaultAgusanDelSurMap.centerLng,
    val lastZoom: Double = 9.5,
    val soundEffectsEnabled: Boolean = true,
    val serviceArea: ServiceAreaConfig = ServiceAreaConfig()
) {
    val activeMap: OfflineMapEntry
        get() = offlineMaps.find { it.id == activeMapId } ?: offlineMaps.firstOrNull() ?: DefaultAgusanDelSurMap

    val hasNationalPhilippinesMap: Boolean
        get() = offlineMaps.any { it.id == DefaultPhilippinesMap.id }
}

class PreferencesRepository(private val context: Context) {

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
    private val mapListType = Types.newParameterizedType(List::class.java, OfflineMapEntry::class.java)
    private val mapListAdapter = moshi.adapter<List<OfflineMapEntry>>(mapListType)
    private val serviceAreaAdapter = moshi.adapter(ServiceAreaConfig::class.java)

    private object Keys {
        val OFFLINE_MAPS_JSON = stringPreferencesKey("offline_maps_json")
        val ACTIVE_MAP_ID = stringPreferencesKey("active_map_id")
        val MAP_STYLE_MODE = stringPreferencesKey("map_style_mode")
        val LABEL_DENSITY = stringPreferencesKey("label_density")
        val TECHNICIAN_NAME = stringPreferencesKey("technician_name")
        val LAST_LAT = doublePreferencesKey("last_lat")
        val LAST_LNG = doublePreferencesKey("last_lng")
        val LAST_ZOOM = doublePreferencesKey("last_zoom")
        val SOUND_EFFECTS_ENABLED = booleanPreferencesKey("sound_effects_enabled")
        val SERVICE_AREA_JSON = stringPreferencesKey("service_area_json")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val detectedPhilippines = resolveAvailablePhilippinesMap(context)
        val defaultMaps = if (detectedPhilippines != null) {
            listOf(detectedPhilippines, DefaultAgusanDelSurMap)
        } else {
            listOf(DefaultAgusanDelSurMap)
        }

        val storedRawMaps = prefs[Keys.OFFLINE_MAPS_JSON]?.let { json ->
            runCatching { mapListAdapter.fromJson(json) }.getOrNull()
        }?.takeIf { it.isNotEmpty() }

        val rawMaps = if (storedRawMaps != null) {
            if (detectedPhilippines != null && storedRawMaps.none { it.id == DefaultPhilippinesMap.id }) {
                listOf(detectedPhilippines) + storedRawMaps
            } else {
                storedRawMaps
            }
        } else {
            defaultMaps
        }

        val parsedMaps = rawMaps.mapNotNull { entry ->
            when (entry.id) {
                DefaultAgusanDelSurMap.id -> DefaultAgusanDelSurMap
                DefaultPhilippinesMap.id -> when (entry.sourceType) {
                    OfflineMapSourceType.LOCAL_FILE -> {
                        val file = File(entry.uriOrAssetPath)
                        if (file.exists() && file.length() > 127L) {
                            entry.copy(fileSizeBytes = file.length(), isBuiltIn = true)
                        } else {
                            detectedPhilippines
                        }
                    }
                    OfflineMapSourceType.ASSET -> detectedPhilippines
                    OfflineMapSourceType.SAF_URI -> entry.copy(isBuiltIn = true)
                }
                else -> entry
            }
        }.ifEmpty { listOf(DefaultAgusanDelSurMap) }

        val storedActiveId = prefs[Keys.ACTIVE_MAP_ID]
        val validActiveId = if (parsedMaps.any { it.id == storedActiveId }) {
            storedActiveId!!
        } else {
            parsedMaps.first().id
        }
        val activeEntry = parsedMaps.firstOrNull { it.id == validActiveId } ?: parsedMaps.first()

        val parsedServiceArea = prefs[Keys.SERVICE_AREA_JSON]?.let { json ->
            runCatching { serviceAreaAdapter.fromJson(json) }.getOrNull()
        } ?: ServiceAreaConfig()

        UserSettings(
            offlineMaps = parsedMaps,
            activeMapId = validActiveId,
            mapStyleMode = prefs[Keys.MAP_STYLE_MODE]?.let {
                runCatching { MapStyleMode.valueOf(it) }.getOrNull()
            } ?: MapStyleMode.NIGHT_OUTAGE,
            labelDensity = prefs[Keys.LABEL_DENSITY]?.let {
                runCatching { LabelDensity.valueOf(it) }.getOrNull()
            } ?: LabelDensity.ALL,
            technicianName = prefs[Keys.TECHNICIAN_NAME] ?: "OSP-Tech-01",
            lastCenterLat = prefs[Keys.LAST_LAT] ?: activeEntry.centerLat,
            lastCenterLng = prefs[Keys.LAST_LNG] ?: activeEntry.centerLng,
            lastZoom = prefs[Keys.LAST_ZOOM] ?: activeEntry.centerZoom.toDouble(),
            soundEffectsEnabled = prefs[Keys.SOUND_EFFECTS_ENABLED] ?: true,
            serviceArea = parsedServiceArea
        )
    }

    suspend fun addAndActivateMap(entry: OfflineMapEntry) {
        context.dataStore.edit { prefs ->
            val current = readStoredOrDefaultMaps(prefs)
            val updated = (current.filterNot {
                it.id == entry.id || (it.uriOrAssetPath == entry.uriOrAssetPath && it.sourceType == entry.sourceType)
            } + entry)
            prefs[Keys.OFFLINE_MAPS_JSON] = mapListAdapter.toJson(updated)
            prefs[Keys.ACTIVE_MAP_ID] = entry.id
        }
    }

    suspend fun installOrActivatePhilippinesMap(entry: OfflineMapEntry) {
        val nationalEntry = entry.copy(
            id = DefaultPhilippinesMap.id,
            name = DefaultPhilippinesMap.name,
            isBuiltIn = true
        )
        context.dataStore.edit { prefs ->
            val current = readStoredOrDefaultMaps(prefs).filterNot { it.id == DefaultPhilippinesMap.id }
            val updated = listOf(nationalEntry) + current
            prefs[Keys.OFFLINE_MAPS_JSON] = mapListAdapter.toJson(updated)
            prefs[Keys.ACTIVE_MAP_ID] = nationalEntry.id
        }
    }

    suspend fun setActiveMap(mapId: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ACTIVE_MAP_ID] = mapId
        }
    }

    /**
     * Deletes a map only if more than 1 map exists; never deletes below 1 map.
     * Returns the new active map ID if deletion occurred, or null if blocked.
     */
    suspend fun deleteMapIfAllowed(mapId: String): OfflineMapEntry? {
        var nextActive: OfflineMapEntry? = null
        context.dataStore.edit { prefs ->
            val current = readStoredOrDefaultMaps(prefs)
            if (current.size <= 1) {
                nextActive = null
                return@edit
            }
            val remaining = current.filterNot { it.id == mapId }
            if (remaining.isEmpty()) {
                nextActive = null
                return@edit
            }
            prefs[Keys.OFFLINE_MAPS_JSON] = mapListAdapter.toJson(remaining)
            val currentActiveId = prefs[Keys.ACTIVE_MAP_ID]
            val resolvedActive = if (remaining.any { it.id == currentActiveId }) {
                remaining.first { it.id == currentActiveId }
            } else {
                remaining.first()
            }
            prefs[Keys.ACTIVE_MAP_ID] = resolvedActive.id
            nextActive = resolvedActive
        }
        return nextActive
    }

    suspend fun setMapStyleMode(mode: MapStyleMode) {
        context.dataStore.edit { it[Keys.MAP_STYLE_MODE] = mode.name }
    }

    suspend fun setLabelDensity(density: LabelDensity) {
        context.dataStore.edit { it[Keys.LABEL_DENSITY] = density.name }
    }

    suspend fun setTechnicianName(name: String) {
        val clean = name.trim().ifEmpty { "OSP-Tech-01" }
        context.dataStore.edit { it[Keys.TECHNICIAN_NAME] = clean }
    }

    suspend fun setLastCamera(lat: Double, lng: Double, zoom: Double) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_LAT] = lat
            prefs[Keys.LAST_LNG] = lng
            prefs[Keys.LAST_ZOOM] = zoom
        }
    }

    suspend fun setSoundEffectsEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SOUND_EFFECTS_ENABLED] = enabled
        }
    }

    suspend fun saveServiceArea(config: ServiceAreaConfig) {
        val normalized = config.copy(
            areaName = config.areaName.trim().ifEmpty { "My Service Area" },
            promptDismissed = true
        )
        context.dataStore.edit { prefs ->
            prefs[Keys.SERVICE_AREA_JSON] = serviceAreaAdapter.toJson(normalized)
        }
    }

    suspend fun setServiceAreaOutlineVisible(visible: Boolean) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.SERVICE_AREA_JSON]?.let { json ->
                runCatching { serviceAreaAdapter.fromJson(json) }.getOrNull()
            } ?: ServiceAreaConfig()
            prefs[Keys.SERVICE_AREA_JSON] = serviceAreaAdapter.toJson(
                current.copy(showBoundaryOutline = visible)
            )
        }
    }

    suspend fun setServiceAreaName(areaName: String) {
        val clean = areaName.trim().ifEmpty { "My Service Area" }
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.SERVICE_AREA_JSON]?.let { json ->
                runCatching { serviceAreaAdapter.fromJson(json) }.getOrNull()
            } ?: ServiceAreaConfig()
            prefs[Keys.SERVICE_AREA_JSON] = serviceAreaAdapter.toJson(
                current.copy(areaName = clean)
            )
        }
    }

    suspend fun dismissServiceAreaPrompt() {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.SERVICE_AREA_JSON]?.let { json ->
                runCatching { serviceAreaAdapter.fromJson(json) }.getOrNull()
            } ?: ServiceAreaConfig()
            prefs[Keys.SERVICE_AREA_JSON] = serviceAreaAdapter.toJson(
                current.copy(promptDismissed = true)
            )
        }
    }

    suspend fun clearServiceArea() {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.SERVICE_AREA_JSON]?.let { json ->
                runCatching { serviceAreaAdapter.fromJson(json) }.getOrNull()
            } ?: ServiceAreaConfig()
            prefs[Keys.SERVICE_AREA_JSON] = serviceAreaAdapter.toJson(
                ServiceAreaConfig(
                    showBoundaryOutline = current.showBoundaryOutline,
                    promptDismissed = true
                )
            )
        }
    }

    private fun readStoredOrDefaultMaps(prefs: Preferences): List<OfflineMapEntry> {
        return prefs[Keys.OFFLINE_MAPS_JSON]?.let { json ->
            runCatching { mapListAdapter.fromJson(json) }.getOrNull()
        }?.takeIf { it.isNotEmpty() } ?: buildList {
            resolveAvailablePhilippinesMap(context)?.let(::add)
            add(DefaultAgusanDelSurMap)
        }
    }
}
