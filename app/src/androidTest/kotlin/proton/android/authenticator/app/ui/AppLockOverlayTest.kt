/*
 * Copyright (c) 2025 Proton AG
 * This file is part of Proton AG and Proton Authenticator.
 *
 * Proton Authenticator is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Proton Authenticator is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Proton Authenticator.  If not, see <https://www.gnu.org/licenses/>.
 */

package proton.android.authenticator.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

internal class AppLockOverlayTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun overlayIsComposedWhenLocked() {
        composeRule.mainClock.autoAdvance = false

        composeRule.setContent {
            AppLockOverlay(isLocked = true) { Box(modifier = Modifier.testTag(OVERLAY_TAG)) }
        }

        composeRule.onNodeWithTag(OVERLAY_TAG).assertExists()
    }

    // The clock is frozen on the first frame after the lock is armed. Composed is not enough: an
    // enter fade would compose the overlay at ~0 alpha and the OTP below it would still show.
    @Test
    fun overlayIsOpaqueInTheFirstFrameAfterTheLockIsArmed() {
        var isLocked by mutableStateOf(false)
        composeRule.setContent {
            AppLockOverlay(isLocked = isLocked) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Red).testTag(OVERLAY_TAG))
            }
        }
        composeRule.onNodeWithTag(OVERLAY_TAG).assertDoesNotExist()
        composeRule.mainClock.autoAdvance = false

        isLocked = true
        composeRule.mainClock.advanceTimeByFrame()

        val pixelMap = composeRule.onNodeWithTag(OVERLAY_TAG).captureToImage().toPixelMap()
        assertEquals(Color.Red, pixelMap[pixelMap.width / 2, pixelMap.height / 2])
    }

    @Test
    fun overlayIsNotDisplayedWhenUnlocked() {
        composeRule.setContent {
            AppLockOverlay(isLocked = false) { Box(modifier = Modifier.testTag(OVERLAY_TAG)) }
        }

        composeRule.onNodeWithTag(OVERLAY_TAG).assertDoesNotExist()
    }

    private companion object {

        private const val OVERLAY_TAG = "overlay"

    }

}
