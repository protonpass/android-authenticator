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
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.compose.rememberNavController
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import proton.android.authenticator.navigation.domain.navigators.CloseDialogsWhileAppLocked
import proton.android.authenticator.shared.ui.domain.screens.LocalIsAppLocked

// NavHost hosts every dialog destination in its own window, so hiding the inner dialog is not enough.
internal class LockedDialogDestinationsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var isLocked by mutableStateOf(false)

    private lateinit var navController: NavHostController

    @Test
    fun dialogDestinationIsPoppedWhenTheLockIsArmed() {
        setNavHost()
        composeRule.runOnUiThread { navController.navigate(DIALOG_ROUTE) }
        composeRule.onNodeWithText(DIALOG_TEXT).assertExists()

        isLocked = true
        composeRule.waitForIdle()

        composeRule.onNodeWithText(DIALOG_TEXT).assertDoesNotExist()
        composeRule.runOnUiThread {
            assertEquals(HOME_ROUTE, navController.currentDestination?.route)
        }
    }

    @Test
    fun dialogDestinationIsPoppedWhenOpenedWhileLocked() {
        isLocked = true
        setNavHost()

        composeRule.runOnUiThread { navController.navigate(DIALOG_ROUTE) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(DIALOG_TEXT).assertDoesNotExist()
        composeRule.runOnUiThread {
            assertEquals(HOME_ROUTE, navController.currentDestination?.route)
        }
    }

    @Test
    fun dialogDestinationStaysWhenTheAppIsNotLocked() {
        setNavHost()

        composeRule.runOnUiThread { navController.navigate(DIALOG_ROUTE) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(DIALOG_TEXT).assertExists()
    }

    private fun setNavHost() {
        composeRule.setContent {
            CompositionLocalProvider(LocalIsAppLocked provides isLocked) {
                navController = rememberNavController()

                CloseDialogsWhileAppLocked(navController = navController)

                NavHost(navController = navController, startDestination = HOME_ROUTE) {
                    composable(HOME_ROUTE) { Text("home") }
                    dialog(DIALOG_ROUTE) { Text(DIALOG_TEXT) }
                }
            }
        }
    }

    private companion object {

        private const val HOME_ROUTE = "home"
        private const val DIALOG_ROUTE = "dialog"
        private const val DIALOG_TEXT = "dialog destination"

    }

}
