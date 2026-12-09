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

package proton.android.authenticator.app

import proton.android.authenticator.business.applock.domain.AppLockState
import proton.android.authenticator.business.applock.domain.AuthOverrideState
import proton.android.authenticator.features.shared.usecases.applock.UpdateAppLockStateUseCase
import javax.inject.Inject
import javax.inject.Singleton

// Arms the app lock from signals that fire even when a lock/unlock cycle is shorter than the
// ~700 ms ProcessLifecycleOwner stop delay.
@Singleton
internal class AppLockArmer @Inject constructor(
    private val updateAppLockStateUseCase: UpdateAppLockStateUseCase,
    private val authOverrideState: AuthOverrideState
) {

    @Volatile
    private var isArmedByScreenOff = false

    suspend fun onScreenOff() {
        isArmedByScreenOff = true
        updateAppLockStateUseCase(state = AppLockState.AuthRequired)
    }

    // Pickers and permission dialogs also pause the activity while the screen stays on; arming then
    // would ask for unlock on return, since the process never stops to clear it.
    suspend fun onActivityInactive(isScreenInteractive: Boolean) {
        if (!isScreenInteractive) {
            onScreenOff()
        }
    }

    suspend fun onProcessStarted() {
        if (!authOverrideState.consumeOverride()) {
            updateAppLockStateUseCase(state = AppLockState.AuthRequired)
        }
    }

    // Screen off already armed the lock: clearing it here would drop the overlay from composition
    // and expose the OTP until the async process start re-arms it.
    suspend fun onProcessStopped() {
        if (isArmedByScreenOff) {
            isArmedByScreenOff = false
            return
        }

        updateAppLockStateUseCase(state = AppLockState.AuthNotRequired)
    }

}
