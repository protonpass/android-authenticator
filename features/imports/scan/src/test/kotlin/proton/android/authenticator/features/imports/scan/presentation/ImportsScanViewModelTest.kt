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

package proton.android.authenticator.features.imports.scan.presentation

import androidx.lifecycle.SavedStateHandle
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import proton.android.authenticator.business.applock.domain.CameraPermissionRequestState
import proton.android.authenticator.features.shared.usecases.applock.ObserveIsAppLockedUseCase

@OptIn(ExperimentalCoroutinesApi::class)
internal class ImportsScanViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val isAppLocked = MutableStateFlow(false)

    private val observeIsAppLockedUseCase = mockk<ObserveIsAppLockedUseCase> {
        every { this@mockk.invoke() } returns isAppLocked
    }

    private val cameraPermissionRequestState: CameraPermissionRequestState = mockk(relaxed = true)

    private lateinit var viewModel: ImportsScanViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `does not request the camera permission while the app lock is required`() = runTest(testDispatcher) {
        isAppLocked.value = true
        givenViewModel()

        val state = collectedState()

        assertFalse(state.shouldRequestCameraPermission)
    }

    @Test
    fun `does not request the camera permission before the app lock state is known`() = runTest(testDispatcher) {
        every { observeIsAppLockedUseCase.invoke() } returns MutableSharedFlow()
        givenViewModel()

        val state = collectedState()

        assertFalse(state.shouldRequestCameraPermission)
    }

    @Test
    fun `requests the camera permission once the app lock is released`() = runTest(testDispatcher) {
        isAppLocked.value = true
        givenViewModel()
        collectedState()

        isAppLocked.value = false
        val state = collectedState()

        assertTrue(state.shouldRequestCameraPermission)
    }

    @Test
    fun `stops requesting the camera permission once it has been answered`() = runTest(testDispatcher) {
        givenViewModel()
        collectedState()

        viewModel.onCameraPermissionRequested(isGranted = false)
        val state = collectedState()

        assertFalse(state.shouldRequestCameraPermission)
    }

    @Test
    fun `discards a camera permission result delivered while the app is locked`() = runTest(testDispatcher) {
        givenViewModel()
        collectedState()
        isAppLocked.value = true
        collectedState()

        viewModel.onCameraPermissionRequested(isGranted = false)
        isAppLocked.value = false
        val state = collectedState()

        assertNull(state.hasCameraPermission)
        assertTrue(state.shouldRequestCameraPermission)
    }

    @Test
    fun `marks the camera permission request as in flight when it is launched`() = runTest(testDispatcher) {
        givenViewModel()

        viewModel.onCameraPermissionRequesting()

        verify { cameraPermissionRequestState.setInFlight(inFlight = true) }
    }

    @Test
    fun `clears the in flight camera permission request when it is answered`() = runTest(testDispatcher) {
        givenViewModel()

        viewModel.onCameraPermissionRequested(isGranted = true)

        verify { cameraPermissionRequestState.setInFlight(inFlight = false) }
    }

    @Test
    fun `clears the in flight camera permission request even when the result is discarded`() = runTest(testDispatcher) {
        givenViewModel()
        collectedState()
        isAppLocked.value = true
        collectedState()

        viewModel.onCameraPermissionRequested(isGranted = false)

        verify { cameraPermissionRequestState.setInFlight(inFlight = false) }
    }

    private fun TestScope.collectedState(): ImportsScanState {
        val job = backgroundScope.launch { viewModel.stateFlow.collect { } }
        advanceUntilIdle()
        job.cancel()

        return viewModel.stateFlow.value
    }

    private fun givenViewModel() {
        viewModel = ImportsScanViewModel(
            savedStateHandle = SavedStateHandle(mapOf("importType" to 0)),
            importEntriesUseCase = mockk(relaxed = true),
            authOverrideState = mockk(relaxed = true),
            observeIsAppLockedUseCase = observeIsAppLockedUseCase,
            cameraPermissionRequestState = cameraPermissionRequestState
        )
    }

}
