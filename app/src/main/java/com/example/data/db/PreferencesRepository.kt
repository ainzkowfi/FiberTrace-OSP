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

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "fiber_trace_prefs")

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

data class UserSettings(
    val offlineMaps: List<OfflineMapEntry> = listOf(DefaultAgusanDelSurMap),
    val activeMapId: String = DefaultAgusanDelSurMap.id,
    val mapStyleMode: MapStyleMode = MapStyleMode.NIGHT_OUTAGE,
    val labelDensity: LabelDensity = LabelDensity.ALL,
    val technicianName: String = "OSP-Tech-01",
    val lastCenterLat: Double = DefaultAgusanDelSurMap.centerLat,
    val lastCenterLng: Double = DefaultAgusanDelSurMap.centerLng,
    val lastZoom: Double = 9.5,
    val soundEffectsEnabled: Boolean = true
) {
    val activeMap: OfflineMapEntry
        get() = offlineMaps.find { it.id == activeMapId } ?: offlineMaps.firstOrNull() ?: DefaultAgusanDelSurMap
}

class PreferencesRepository(private val context: Context) {

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
    private val mapListType = Types.newParameterizedType(List::class.java, OfflineMapEntry::class.java)
    private val mapListAdapter = moshi.adapter<List<OfflineMapEntry>>(mapListType)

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
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val rawMaps = prefs[Keys.OFFLINE_MAPS_JSON]?.let { json ->
            runCatching { mapListAdapter.fromJson(json) }.getOrNull()
        }?.takeIf { it.isNotEmpty() } ?: listOf(DefaultAgusanDelSurMap)

        val parsedMaps = rawMaps.map { entry ->
            if (entry.id == DefaultAgusanDelSurMap.id) DefaultAgusanDelSurMap else entry
        }

        val storedActiveId = prefs[Keys.ACTIVE_MAP_ID]
        val validActiveId = if (parsedMaps.any { it.id == storedActiveId }) {
            storedActiveId!!
        } else {
            parsedMaps.first().id
        }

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
            lastCenterLat = prefs[Keys.LAST_LAT] ?: DefaultAgusanDelSurMap.centerLat,
            lastCenterLng = prefs[Keys.LAST_LNG] ?: DefaultAgusanDelSurMap.centerLng,
            lastZoom = prefs[Keys.LAST_ZOOM] ?: 9.5,
            soundEffectsEnabled = prefs[Keys.SOUND_EFFECTS_ENABLED] ?: true
        )
    }

    suspend fun addAndActivateMap(entry: OfflineMapEntry) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.OFFLINE_MAPS_JSON]?.let { json ->
                runCatching { mapListAdapter.fromJson(json) }.getOrNull()
            }?.takeIf { it.isNotEmpty() } ?: listOf(DefaultAgusanDelSurMap)

            val updated = (current.filterNot { it.uriOrAssetPath == entry.uriOrAssetPath && it.sourceType == entry.sourceType } + entry)
            prefs[Keys.OFFLINE_MAPS_JSON] = mapListAdapter.toJson(updated)
            prefs[Keys.ACTIVE_MAP_ID] = entry.id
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
            val current = prefs[Keys.OFFLINE_MAPS_JSON]?.let { json ->
                runCatching { mapListAdapter.fromJson(json) }.getOrNull()
            }?.takeIf { it.isNotEmpty() } ?: listOf(DefaultAgusanDelSurMap)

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
}
