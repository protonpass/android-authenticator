/*
 * Copyright (c) 2026 Proton AG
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

import android.net.Uri
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import proton.android.authenticator.business.applock.domain.AuthOverrideState
import proton.android.authenticator.business.applock.domain.CameraPermissionRequestState
import proton.android.authenticator.features.home.scan.usecases.CreateEntryUseCase
import proton.android.authenticator.features.home.scan.usecases.ScanEntryQrUseCase
import proton.android.authenticator.features.shared.usecases.applock.ObserveIsAppLockedUseCase
import proton.android.authenticator.shared.common.domain.answers.Answer
import proton.android.authenticator.shared.common.domain.scanners.QrScanResult
import proton.android.authenticator.shared.common.logs.AuthenticatorLogger

@OptIn(ExperimentalCoroutinesApi::class)
internal class HomeScanViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val contentUri: Uri = mockk()
    private val createEntryUseCase: CreateEntryUseCase = mockk()
    private val scanEntryQrUseCase: ScanEntryQrUseCase = mockk()
    private val authOverrideState: AuthOverrideState = mockk(relaxed = true)
    private val observeIsAppLockedUseCase: ObserveIsAppLockedUseCase = mockk()
    private val cameraPermissionRequestState: CameraPermissionRequestState = mockk(relaxed = true)
    private val isAppLocked = MutableStateFlow(false)

    private lateinit var viewModel: HomeScanViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        mockkObject(AuthenticatorLogger)

        coEvery { createEntryUseCase.invoke(any()) } returns Answer.Success(Unit)
        every { observeIsAppLockedUseCase.invoke() } returns isAppLocked
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkObject(AuthenticatorLogger)
    }

    @Test
    fun `camera scan success logs decoded outcome`() = runTest(testDispatcher) {
        givenViewModel()

        viewModel.onCameraQrScanned(uri = DECODED_URI)
        advanceUntilIdle()

        verify {
            AuthenticatorLogger.i(LOG_TAG, "QR scan attempt: source=camera outcome=decoded cause=none")
        }
    }

    @Test
    fun `gallery scan decoded logs decoded outcome and creates entry`() = runTest(testDispatcher) {
        givenViewModel()
        givenScanResult(QrScanResult.Decoded(DECODED_URI))

        viewModel.onScanEntryQr(uri = contentUri)
        advanceUntilIdle()

        verify {
            AuthenticatorLogger.i(LOG_TAG, "QR scan attempt: source=gallery outcome=decoded cause=none")
        }
        verify(exactly = 0) {
            AuthenticatorLogger.i(LOG_TAG, "QR scan attempt: source=camera outcome=decoded cause=none")
        }
        coVerify { createEntryUseCase.invoke(DECODED_URI) }
    }

    @Test
    fun `gallery scan without code logs not found outcome`() = runTest(testDispatcher) {
        givenViewModel()
        givenScanResult(QrScanResult.NotFound)

        viewModel.onScanEntryQr(uri = contentUri)
        advanceUntilIdle()

        verify {
            AuthenticatorLogger.i(LOG_TAG, "QR scan attempt: source=gallery outcome=not_found cause=none")
        }
        val state = viewModel.stateFlow.first { it.event != HomeScanEvent.Idle }

        assertEquals(HomeScanEvent.OnEntryCreationFailed, state.event)
    }

    @Test
    fun `gallery scan read error logs read error outcome with cause`() = runTest(testDispatcher) {
        givenViewModel()
        givenScanResult(QrScanResult.ReadError(cause = "SecurityException"))

        viewModel.onScanEntryQr(uri = contentUri)
        advanceUntilIdle()

        verify {
            AuthenticatorLogger.i(LOG_TAG, "QR scan attempt: source=gallery outcome=read_error cause=SecurityException")
        }
    }

    @Test
    fun `cancelled gallery pick logs nothing`() = runTest(testDispatcher) {
        givenViewModel()

        viewModel.onScanEntryQr(uri = null)
        advanceUntilIdle()

        verify(exactly = 0) { AuthenticatorLogger.i(any(), any()) }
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

    private fun TestScope.collectedState(): HomeScanState {
        val job = backgroundScope.launch { viewModel.stateFlow.collect { } }
        advanceUntilIdle()
        job.cancel()

        return viewModel.stateFlow.value
    }

    private fun givenViewModel() {
        viewModel = HomeScanViewModel(
            createEntryUseCase = createEntryUseCase,
            scanEntryQrUseCase = scanEntryQrUseCase,
            authOverrideState = authOverrideState,
            observeIsAppLockedUseCase = observeIsAppLockedUseCase,
            cameraPermissionRequestState = cameraPermissionRequestState
        )
    }

    private fun givenScanResult(result: QrScanResult) {
        coEvery { scanEntryQrUseCase.invoke(any()) } returns result
    }

    private companion object {

        const val DECODED_URI = "otpauth://totp/Proton:alice?secret=JBSWY3DP"

        const val LOG_TAG = "HomeScanViewModel"

    }

}
