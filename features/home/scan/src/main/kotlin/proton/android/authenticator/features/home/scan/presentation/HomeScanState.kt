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

package proton.android.authenticator.features.home.scan.presentation

import androidx.compose.runtime.Stable

@Stable
internal data class HomeScanState(
    internal val hasCameraPermission: Boolean?,
    internal val event: HomeScanEvent,
    internal val isAppLocked: Boolean
) {

    internal val showBottomBar: Boolean = hasCameraPermission == true

    internal val shouldRequestCameraPermission: Boolean = !isAppLocked && hasCameraPermission == null

    internal companion object {

        internal val Initial: HomeScanState = HomeScanState(
            hasCameraPermission = null,
            event = HomeScanEvent.Idle,
            isAppLocked = true
        )

    }

}
