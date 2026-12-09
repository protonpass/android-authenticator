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

import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import proton.android.authenticator.business.applock.domain.AppLockState
import proton.android.authenticator.business.applock.domain.AuthOverrideState
import proton.android.authenticator.features.shared.usecases.applock.UpdateAppLockStateUseCase
import proton.android.authenticator.shared.common.domain.answers.Answer

internal class AppLockArmerTest {

    private var lockState = AppLockState.AuthNotRequired

    private val updateAppLockStateUseCase = mockk<UpdateAppLockStateUseCase> {
        coEvery { this@mockk.invoke(any()) } answers {
            lockState = firstArg()
            Answer.Success(Unit)
        }
    }

    private val authOverrideState = mockk<AuthOverrideState> {
        every { consumeOverride() } returns false
    }

    private val armer = AppLockArmer(updateAppLockStateUseCase, authOverrideState)

    // A lock/unlock cycle shorter than ProcessLifecycleOwner's ~700 ms stop delay emits no process
    // ON_STOP/ON_START, so only the screen-off signal can arm the lock before the user is back.
    @Test
    fun `screen off arms the lock without any process lifecycle event`() = runTest {
        armer.onScreenOff()

        assertEquals(AppLockState.AuthRequired, lockState)
    }

    // The process ON_STOP arrives ~700 ms after screen off. It must not clear the lock that screen
    // off armed, otherwise the overlay leaves composition and the OTP shows until the async
    // ON_START re-arms it.
    @Test
    fun `process stop does not clear the lock armed by screen off`() = runTest {
        armer.onScreenOff()
        armer.onProcessStopped()

        assertEquals(AppLockState.AuthRequired, lockState)
    }

    // Characterization of the behaviour moved out of App.kt, expected to pass already.
    @Test
    fun `process stop clears the lock when screen off did not arm it`() = runTest {
        armer.onProcessStarted()
        armer.onProcessStopped()

        assertEquals(AppLockState.AuthNotRequired, lockState)
    }

    @Test
    fun `process start arms the lock`() = runTest {
        armer.onProcessStarted()

        assertEquals(AppLockState.AuthRequired, lockState)
    }

    @Test
    fun `process start keeps the lock off when an override is armed`() = runTest {
        every { authOverrideState.consumeOverride() } returns true

        armer.onProcessStarted()

        assertEquals(AppLockState.AuthNotRequired, lockState)
    }

    @Test
    fun `activity inactive with the screen off arms the lock`() = runTest {
        armer.onActivityInactive(isScreenInteractive = false)

        assertEquals(AppLockState.AuthRequired, lockState)
    }

    @Test
    fun `activity inactive with the screen on leaves the lock untouched`() = runTest {
        armer.onActivityInactive(isScreenInteractive = true)

        assertEquals(AppLockState.AuthNotRequired, lockState)
    }

    @Test
    fun `process stop does not clear the lock armed by an inactive activity with the screen off`() = runTest {
        armer.onActivityInactive(isScreenInteractive = false)
        armer.onProcessStopped()

        assertEquals(AppLockState.AuthRequired, lockState)
    }

    @Test
    fun `activity inactive twice with the screen off keeps the lock armed through one process stop`() = runTest {
        armer.onActivityInactive(isScreenInteractive = false)
        armer.onActivityInactive(isScreenInteractive = false)
        armer.onProcessStopped()

        assertEquals(AppLockState.AuthRequired, lockState)
    }

}
