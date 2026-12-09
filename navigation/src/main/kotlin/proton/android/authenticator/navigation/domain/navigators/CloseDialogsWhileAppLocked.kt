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

package proton.android.authenticator.navigation.domain.navigators

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.navigation.NavController
import androidx.navigation.compose.DialogNavigator
import androidx.navigation.compose.currentBackStackEntryAsState
import proton.android.authenticator.shared.ui.domain.screens.LocalIsAppLocked

// Each dialog destination is hosted in its own window above the activity, so the lock overlay
// cannot cover it and it would swallow the first tap or back press meant for the unlock.
@Composable
fun CloseDialogsWhileAppLocked(navController: NavController) {
    val backStackEntry by navController.currentBackStackEntryAsState()

    if (LocalIsAppLocked.current && backStackEntry?.destination is DialogNavigator.Destination) {
        LaunchedEffect(key1 = backStackEntry) {
            navController.popBackStack()
        }
    }
}
