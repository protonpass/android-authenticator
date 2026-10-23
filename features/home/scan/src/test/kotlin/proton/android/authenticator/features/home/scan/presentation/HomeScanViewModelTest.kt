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
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import proton.android.authenticator.business.applock.domain.AuthOverrideState
import proton.android.authenticator.features.home.scan.usecases.CreateEntryUseCase
import proton.android.authenticator.features.home.scan.usecases.ScanEntryQrUseCase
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

    private lateinit var viewModel: HomeScanViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        mockkObject(AuthenticatorLogger)

        coEvery { createEntryUseCase.invoke(any()) } returns Answer.Success(Unit)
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

    private fun givenViewModel() {
        viewModel = HomeScanViewModel(
            createEntryUseCase = createEntryUseCase,
            scanEntryQrUseCase = scanEntryQrUseCase,
            authOverrideState = authOverrideState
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
