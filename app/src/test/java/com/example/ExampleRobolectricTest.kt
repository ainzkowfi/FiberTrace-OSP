package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.DefaultAgusanDelSurMap
import com.example.data.db.OfflineMapEntry
import com.example.data.db.OfflineMapSourceType
import com.example.data.db.PreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches FiberTrace`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("FiberTrace", appName)
    }

    @Test
    fun `bundled agusan del sur default pmtiles asset is valid v3 archive`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.assets.open(DefaultAgusanDelSurMap.uriOrAssetPath).use { stream ->
            val header = ByteArray(8)
            val read = stream.read(header)
            assertEquals(8, read)
            assertEquals("PMTiles", String(header, 0, 7, Charsets.US_ASCII))
            assertEquals(3, header[7].toInt() and 0xFF)
        }
    }

    @Test
    fun `offline map store keeps default Agusan del Sur and blocks deleting below one map`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = PreferencesRepository(context)

        val initial = repo.settingsFlow.first()
        assertEquals(1, initial.offlineMaps.size)
        assertEquals(DefaultAgusanDelSurMap.id, initial.activeMap.id)

        // Attempt to delete when only 1 map exists -> blocked
        val blockedResult = repo.deleteMapIfAllowed(DefaultAgusanDelSurMap.id)
        assertNull(blockedResult)
        assertEquals(1, repo.settingsFlow.first().offlineMaps.size)

        // Import a second map -> count becomes 2 and newly added becomes active
        val secondMap = OfflineMapEntry(
            id = "custom_butuan",
            name = "Butuan City Extract",
            sourceType = OfflineMapSourceType.SAF_URI,
            uriOrAssetPath = "content://maps/butuan.pmtiles",
            fileSizeBytes = 250_000L,
            centerLat = 8.9475,
            centerLng = 125.5406,
            centerZoom = 11,
            isBuiltIn = false
        )
        repo.addAndActivateMap(secondMap)
        val afterAdd = repo.settingsFlow.first()
        assertEquals(2, afterAdd.offlineMaps.size)
        assertEquals(secondMap.id, afterAdd.activeMap.id)

        // Deleting the active second map succeeds and falls back to the remaining map
        val nextActive = repo.deleteMapIfAllowed(secondMap.id)
        assertNotNull(nextActive)
        assertEquals(DefaultAgusanDelSurMap.id, nextActive!!.id)

        val afterDelete = repo.settingsFlow.first()
        assertEquals(1, afterDelete.offlineMaps.size)
        assertTrue(afterDelete.offlineMaps.any { it.id == DefaultAgusanDelSurMap.id })

        // Deleting the last remaining map is blocked again
        val blockedAgain = repo.deleteMapIfAllowed(DefaultAgusanDelSurMap.id)
        assertNull(blockedAgain)
        assertEquals(1, repo.settingsFlow.first().offlineMaps.size)
    }
}
