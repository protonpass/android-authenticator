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

package proton.android.authenticator.features.shared.usecases.applock

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import proton.android.authenticator.business.applock.domain.AppLockState
import proton.android.authenticator.business.settings.domain.SettingsAppLockType
import proton.android.authenticator.features.shared.usecases.settings.ObserveSettingsUseCase
import javax.inject.Inject

class ObserveIsAppLockedUseCase @Inject constructor(
    private val observeSettingsUseCase: ObserveSettingsUseCase,
    private val observeAppLockStateUseCase: ObserveAppLockStateUseCase
) {

    operator fun invoke(): Flow<Boolean> = combine(
        observeSettingsUseCase().map { settings -> settings.appLockType },
        observeAppLockStateUseCase()
    ) { appLockType, appLockState ->
        appLockType == SettingsAppLockType.Biometric && appLockState == AppLockState.AuthRequired
    }

}
