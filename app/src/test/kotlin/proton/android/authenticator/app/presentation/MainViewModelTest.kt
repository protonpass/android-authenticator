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

package proton.android.authenticator.app.presentation

import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import proton.android.authenticator.business.settings.domain.Settings
import proton.android.authenticator.business.settings.domain.SettingsAppLockType
import proton.android.authenticator.features.shared.usecases.applock.ObserveIsAppLockedUseCase
import proton.android.authenticator.features.shared.usecases.featureflag.ObserveFeatureFlagUseCase
import proton.android.authenticator.features.shared.usecases.settings.ObserveSettingsUseCase

@OptIn(ExperimentalCoroutinesApi::class)
internal class MainViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    private val lockState = MutableStateFlow(false)

    private val observeSettingsUseCase = mockk<ObserveSettingsUseCase> {
        every { this@mockk.invoke() } returns flowOf(
            mockk<Settings> { every { appLockType } returns SettingsAppLockType.Biometric }
        )
    }

    private val observeIsAppLockedUseCase = mockk<ObserveIsAppLockedUseCase> {
        every { this@mockk.invoke() } returns lockState
    }

    private val observeFeatureFlagUseCase = mockk<ObserveFeatureFlagUseCase>(relaxed = true) {
        every { this@mockk.invoke(any()) } returns flowOf(false)
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun keepsTheLockStateCurrentWhileNobodyCollects() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val collector: Job = launch { viewModel.settingsStateFlow.collect { } }
        runCurrent()
        collector.cancel()

        advanceTimeBy(delayTimeMillis = 10_000)
        lockState.value = true
        runCurrent()

        assertEquals(true, viewModel.settingsStateFlow.value?.isAppLocked)
    }

    // Until persisted settings load, the lock type is unknown: protected content must stay withheld.
    @Test
    fun settingsStateIsUnknownUntilPersistedSettingsLoad() = runTest(dispatcher) {
        val settingsFlow = MutableSharedFlow<Settings>(replay = 1)
        val viewModel = createViewModel(
            settingsUseCase = mockk { every { this@mockk.invoke() } returns settingsFlow }
        )
        val collector: Job = launch { viewModel.settingsStateFlow.collect { } }
        runCurrent()

        assertNull(viewModel.settingsStateFlow.value)

        settingsFlow.emit(mockk { every { appLockType } returns SettingsAppLockType.Biometric })
        runCurrent()
        collector.cancel()

        assertEquals(
            SettingsState(appLockType = SettingsAppLockType.Biometric, isAppLocked = false),
            viewModel.settingsStateFlow.value
        )
    }

    @Test
    fun settingsStateReportsLockedWhenTheLockStateIsRequired() = runTest(dispatcher) {
        lockState.value = true
        val viewModel = createViewModel()
        val collector: Job = launch { viewModel.settingsStateFlow.collect { } }
        runCurrent()
        collector.cancel()

        assertEquals(
            SettingsState(appLockType = SettingsAppLockType.Biometric, isAppLocked = true),
            viewModel.settingsStateFlow.value
        )
    }

    private fun createViewModel(settingsUseCase: ObserveSettingsUseCase = observeSettingsUseCase) = MainViewModel(
        observeEntryModelsUseCase = mockk(relaxed = true),
        getBuildFlavorUseCase = mockk(relaxed = true),
        observeSettingsUseCase = settingsUseCase,
        accountManager = mockk(relaxed = true),
        authOrchestrator = mockk(relaxed = true),
        timeProvider = mockk(relaxed = true),
        updateSettingsUseCase = mockk(relaxed = true),
        observeIsAppLockedUseCase = observeIsAppLockedUseCase,
        observeFeatureFlagUseCase = observeFeatureFlagUseCase,
        telemetryManager = mockk(relaxed = true)
    )

}
