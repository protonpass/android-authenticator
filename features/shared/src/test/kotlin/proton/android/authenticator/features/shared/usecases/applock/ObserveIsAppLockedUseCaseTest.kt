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

import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import proton.android.authenticator.business.applock.domain.AppLockState
import proton.android.authenticator.business.settings.domain.Settings
import proton.android.authenticator.business.settings.domain.SettingsAppLockType
import proton.android.authenticator.features.shared.usecases.settings.ObserveSettingsUseCase

internal class ObserveIsAppLockedUseCaseTest {

    @Test
    fun `is locked when the lock is biometric and authentication is required`() = runTest {
        val isLocked = useCase(SettingsAppLockType.Biometric, AppLockState.AuthRequired)

        assertTrue(isLocked)
    }

    @Test
    fun `is not locked when the lock is biometric and authentication is not required`() = runTest {
        val isLocked = useCase(SettingsAppLockType.Biometric, AppLockState.AuthNotRequired)

        assertFalse(isLocked)
    }

    @Test
    fun `is not locked when the lock is off even if authentication is required`() = runTest {
        val isLocked = useCase(SettingsAppLockType.None, AppLockState.AuthRequired)

        assertFalse(isLocked)
    }

    private suspend fun useCase(appLockType: SettingsAppLockType, appLockState: AppLockState): Boolean {
        val observeSettingsUseCase = mockk<ObserveSettingsUseCase> {
            every { this@mockk.invoke() } returns flowOf(
                mockk<Settings> { every { this@mockk.appLockType } returns appLockType }
            )
        }
        val observeAppLockStateUseCase = mockk<ObserveAppLockStateUseCase> {
            every { this@mockk.invoke() } returns MutableStateFlow(appLockState)
        }

        return ObserveIsAppLockedUseCase(
            observeSettingsUseCase = observeSettingsUseCase,
            observeAppLockStateUseCase = observeAppLockStateUseCase
        )().first()
    }

}
