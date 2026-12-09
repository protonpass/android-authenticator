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

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import proton.android.authenticator.shared.ui.domain.models.UiText
import proton.android.authenticator.shared.ui.domain.screens.AlertDialogScreen
import proton.android.authenticator.shared.ui.domain.screens.BottomSheetScreen
import proton.android.authenticator.shared.ui.domain.screens.CustomDialogScreen
import proton.android.authenticator.shared.ui.domain.screens.LocalIsAppLocked

// Dialogs are separate windows above the activity, so only leaving composition hides them.
internal class LockedDialogsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var isLocked by mutableStateOf(true)

    @Test
    fun alertDialogIsNotComposedWhileLocked() {
        setAlertDialog()

        composeRule.onNodeWithText(ALERT_TITLE).assertDoesNotExist()
    }

    @Test
    fun customDialogIsNotComposedWhileLocked() {
        setCustomDialog()

        composeRule.onNodeWithText(CUSTOM_TITLE).assertDoesNotExist()
    }

    @Test
    fun alertDialogLeavesCompositionWhenTheLockIsArmed() {
        isLocked = false
        setAlertDialog()
        composeRule.onNodeWithText(ALERT_TITLE).assertExists()

        isLocked = true
        composeRule.waitForIdle()

        composeRule.onNodeWithText(ALERT_TITLE).assertDoesNotExist()
    }

    @Test
    fun customDialogLeavesCompositionWhenTheLockIsArmed() {
        isLocked = false
        setCustomDialog()
        composeRule.onNodeWithText(CUSTOM_TITLE).assertExists()

        isLocked = true
        composeRule.waitForIdle()

        composeRule.onNodeWithText(CUSTOM_TITLE).assertDoesNotExist()
    }

    @Test
    fun bottomSheetIsNotComposedWhileLocked() {
        composeRule.setContent {
            CompositionLocalProvider(LocalIsAppLocked provides isLocked) {
                BottomSheetScreen(onDismissed = {}) { Text(SHEET_TEXT) }
            }
        }

        composeRule.onNodeWithText(SHEET_TEXT).assertDoesNotExist()
    }

    @Test
    fun bottomSheetLeavesCompositionWhenTheLockIsArmed() {
        isLocked = false
        composeRule.setContent {
            CompositionLocalProvider(LocalIsAppLocked provides isLocked) {
                BottomSheetScreen(onDismissed = {}) { Text(SHEET_TEXT) }
            }
        }
        composeRule.onNodeWithText(SHEET_TEXT).assertExists()

        isLocked = true
        composeRule.waitForIdle()

        composeRule.onNodeWithText(SHEET_TEXT).assertDoesNotExist()
    }

    private fun setAlertDialog() {
        composeRule.setContent {
            CompositionLocalProvider(LocalIsAppLocked provides isLocked) {
                AlertDialogScreen(
                    title = UiText.Dynamic(ALERT_TITLE),
                    messages = listOf(UiText.Dynamic("message")),
                    confirmText = UiText.Dynamic("ok"),
                    onConfirmation = {}
                )
            }
        }
    }

    private fun setCustomDialog() {
        composeRule.setContent {
            CompositionLocalProvider(LocalIsAppLocked provides isLocked) {
                CustomDialogScreen(
                    title = UiText.Dynamic(CUSTOM_TITLE),
                    message = UiText.Dynamic("message"),
                    confirmText = UiText.Dynamic("ok"),
                    onConfirmClick = {},
                    onDismissed = {}
                ) {}
            }
        }
    }

    private companion object {

        private const val ALERT_TITLE = "alert title"
        private const val CUSTOM_TITLE = "custom title"
        private const val SHEET_TEXT = "sheet content"

    }

}
