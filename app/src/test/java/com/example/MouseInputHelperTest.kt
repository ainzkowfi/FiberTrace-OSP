package com.example

import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import com.example.map.MouseInputHelper
import com.example.ui.components.CompactTopStatsPill
import com.example.ui.components.TopStatModalKind
import com.example.ui.screens.IdleBottomHud
import com.example.ui.theme.FiberTraceTheme
import com.example.viewmodel.MainUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MouseInputHelperTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `mouse wheel scroll detection recognizes mouse, touchpad, and pointer sources`() {
        assertTrue(
            MouseInputHelper.isMouseWheelScrollEvent(
                actionMasked = MotionEvent.ACTION_SCROLL,
                source = InputDevice.SOURCE_MOUSE,
                toolType = MotionEvent.TOOL_TYPE_MOUSE
            )
        )
        assertTrue(
            MouseInputHelper.isMouseWheelScrollEvent(
                actionMasked = MotionEvent.ACTION_SCROLL,
                source = InputDevice.SOURCE_TOUCHPAD,
                toolType = MotionEvent.TOOL_TYPE_FINGER
            )
        )
        assertFalse(
            MouseInputHelper.isMouseWheelScrollEvent(
                actionMasked = MotionEvent.ACTION_MOVE,
                source = InputDevice.SOURCE_MOUSE,
                toolType = MotionEvent.TOOL_TYPE_MOUSE
            )
        )
    }

    @Test
    fun `non primary mouse button detection isolates right and middle clicks`() {
        assertTrue(
            MouseInputHelper.isNonPrimaryMouseButtonPressed(
                toolType = MotionEvent.TOOL_TYPE_MOUSE,
                buttonState = MotionEvent.BUTTON_SECONDARY
            )
        )
        assertTrue(
            MouseInputHelper.isNonPrimaryMouseButtonPressed(
                toolType = MotionEvent.TOOL_TYPE_MOUSE,
                buttonState = MotionEvent.BUTTON_TERTIARY
            )
        )
        assertFalse(
            MouseInputHelper.isNonPrimaryMouseButtonPressed(
                toolType = MotionEvent.TOOL_TYPE_MOUSE,
                buttonState = MotionEvent.BUTTON_PRIMARY
            )
        )
    }

    @Test
    fun `wheel zoom step zooms in, zooms out, and respects min max bounds`() {
        // Scroll up (+1.0f) -> zoom in by 0.75
        val zoomIn = MouseInputHelper.resolveWheelZoomStep(
            vScroll = 1.0f,
            scrollFallback = 0f,
            currentZoom = 12.0,
            minZoom = 5.0,
            maxZoom = 18.0
        )
        assertNotNull(zoomIn)
        assertEquals(0.75, zoomIn!!, 1e-4)

        // Scroll down (-1.0f) -> zoom out by -0.75
        val zoomOut = MouseInputHelper.resolveWheelZoomStep(
            vScroll = -1.0f,
            scrollFallback = 0f,
            currentZoom = 12.0,
            minZoom = 5.0,
            maxZoom = 18.0
        )
        assertNotNull(zoomOut)
        assertEquals(-0.75, zoomOut!!, 1e-4)

        // Fallback axis when vScroll == 0f
        val fallbackZoom = MouseInputHelper.resolveWheelZoomStep(
            vScroll = 0f,
            scrollFallback = 2.0f,
            currentZoom = 10.0,
            minZoom = 5.0,
            maxZoom = 18.0
        )
        assertEquals(1.5, fallbackZoom!!, 1e-4)

        // Already at maxZoom -> returns null instead of zero-delta moveCamera
        assertNull(
            MouseInputHelper.resolveWheelZoomStep(
                vScroll = 1.0f,
                scrollFallback = 0f,
                currentZoom = 18.0,
                minZoom = 5.0,
                maxZoom = 18.0
            )
        )

        // Already at minZoom -> returns null
        assertNull(
            MouseInputHelper.resolveWheelZoomStep(
                vScroll = -1.0f,
                scrollFallback = 0f,
                currentZoom = 5.0,
                minZoom = 5.0,
                maxZoom = 18.0
            )
        )
    }

    @Test
    fun `right click drag calculates bounded camera tilt`() {
        val tiltedUp = MouseInputHelper.calculateNextTiltDegrees(deltaY = -100f, currentTilt = 10.0)
        assertEquals(32.0, tiltedUp, 1e-4)

        val clampedMax = MouseInputHelper.calculateNextTiltDegrees(deltaY = -500f, currentTilt = 40.0)
        assertEquals(60.0, clampedMax, 1e-4)

        val clampedMin = MouseInputHelper.calculateNextTiltDegrees(deltaY = 200f, currentTilt = 10.0)
        assertEquals(0.0, clampedMin, 1e-4)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `mouse clicks work as touch alternative on bottom nav bar, FAB, and top stats`() {
        var clickedStat: TopStatModalKind? = null
        var homeClicked = false
        var fabClicked = false
        var settingsClicked = false

        composeRule.setContent {
            FiberTraceTheme(darkTheme = true) {
                androidx.compose.foundation.layout.Column {
                    CompactTopStatsPill(
                        state = MainUiState(),
                        onStatClick = { clickedStat = it }
                    )
                    IdleBottomHud(
                        state = MainUiState(),
                        fabExpanded = false,
                        onToggleFab = { fabClicked = true },
                        onSetFabExpanded = {},
                        onCenterGps = {},
                        onSnapToHomeServiceArea = { homeClicked = true },
                        onOpenManager = {},
                        onOpenSettings = { settingsClicked = true }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("stat_pins").performMouseInput {
            moveTo(center)
            click()
        }
        composeRule.onNodeWithTag("home_service_area_button").performMouseInput {
            moveTo(center)
            click()
        }
        composeRule.onNodeWithTag("primary_add_fab").performMouseInput {
            moveTo(center)
            click()
        }
        composeRule.onNodeWithTag("open_settings_button").performMouseInput {
            moveTo(center)
            click()
        }
        composeRule.waitForIdle()

        assertEquals(TopStatModalKind.PINS, clickedStat)
        assertTrue(homeClicked)
        assertTrue(fabClicked)
        assertTrue(settingsClicked)
    }
}
