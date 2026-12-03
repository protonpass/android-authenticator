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

package proton.android.authenticator.features.unlock.master.presentation

import android.content.Context
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import proton.android.authenticator.business.applock.domain.AppLockState
import proton.android.authenticator.business.biometrics.application.authentication.AuthenticateBiometricReason
import proton.android.authenticator.features.shared.usecases.applock.UpdateAppLockStateUseCase
import proton.android.authenticator.features.shared.usecases.biometrics.AuthenticateBiometricUseCase
import proton.android.authenticator.shared.common.domain.answers.Answer
import kotlin.coroutines.cancellation.CancellationException

@OptIn(ExperimentalCoroutinesApi::class)
internal class UnlockMasterViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val authenticateBiometricUseCase: AuthenticateBiometricUseCase = mockk()
    private val updateAppLockStateUseCase: UpdateAppLockStateUseCase = mockk()
    private val context: Context = mockk { every { getString(any()) } returns "text" }

    // One entry per authentication started, in order. Tests complete them by hand.
    private val pendingAuthentications = mutableListOf<CompletableDeferred<AuthAnswer>>()
    private var cancelledAuthentications = 0

    private lateinit var viewModel: UnlockMasterViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        coEvery { authenticateBiometricUseCase(any(), any(), any(), any()) } coAnswers {
            val pending = CompletableDeferred<AuthAnswer>()
            pendingAuthentications += pending
            try {
                pending.await()
            } catch (error: CancellationException) {
                cancelledAuthentications++
                throw error
            }
        }
        coEvery { updateAppLockStateUseCase(any()) } returns Answer.Success(Unit)

        viewModel = UnlockMasterViewModel(
            authenticateBiometricUseCase = authenticateBiometricUseCase,
            updateAppLockStateUseCase = updateAppLockStateUseCase
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `successful authentication unlocks the app`() = runTest(testDispatcher) {
        viewModel.onRequestBiometricAuthentication(context)
        runCurrent()

        pendingAuthentications.single().complete(Answer.Success(Unit))
        runCurrent()

        coVerify(exactly = 1) { updateAppLockStateUseCase(AppLockState.AuthNotRequired) }
    }

    @Test
    fun `failed authentication does not unlock the app`() = runTest(testDispatcher) {
        viewModel.onRequestBiometricAuthentication(context)
        runCurrent()

        pendingAuthentications.single().complete(Answer.Failure(AuthenticateBiometricReason.UserCanceled))
        runCurrent()

        coVerify(exactly = 0) { updateAppLockStateUseCase(any()) }
        assertEquals(0, cancelledAuthentications)
    }

    @Test
    fun `cancelling stops the in-flight authentication`() = runTest(testDispatcher) {
        viewModel.onRequestBiometricAuthentication(context)
        runCurrent()

        viewModel.onCancelBiometricAuthentication()
        runCurrent()

        assertEquals(1, cancelledAuthentications)
    }

    @Test
    fun `a result arriving after cancelling does not unlock the app`() = runTest(testDispatcher) {
        viewModel.onRequestBiometricAuthentication(context)
        runCurrent()

        viewModel.onCancelBiometricAuthentication()
        pendingAuthentications.single().complete(Answer.Success(Unit))
        runCurrent()

        coVerify(exactly = 0) { updateAppLockStateUseCase(any()) }
    }

    @Test
    fun `cancelling without an authentication in flight does nothing`() = runTest(testDispatcher) {
        viewModel.onCancelBiometricAuthentication()
        viewModel.onCancelBiometricAuthentication()
        runCurrent()

        assertTrue(pendingAuthentications.isEmpty())
        assertEquals(0, cancelledAuthentications)
    }

    @Test
    fun `cancelling after a finished authentication does nothing`() = runTest(testDispatcher) {
        viewModel.onRequestBiometricAuthentication(context)
        runCurrent()
        pendingAuthentications.single().complete(Answer.Failure(AuthenticateBiometricReason.Canceled))
        runCurrent()

        viewModel.onCancelBiometricAuthentication()
        runCurrent()

        assertEquals(0, cancelledAuthentications)
    }

    @Test
    fun `requesting again cancels the previous authentication`() = runTest(testDispatcher) {
        viewModel.onRequestBiometricAuthentication(context)
        runCurrent()

        viewModel.onRequestBiometricAuthentication(context)
        runCurrent()

        assertEquals(2, pendingAuthentications.size)
        assertEquals(1, cancelledAuthentications)
        assertFalse(pendingAuthentications.last().isCompleted)
    }

    @Test
    fun `only the latest request unlocks the app`() = runTest(testDispatcher) {
        viewModel.onRequestBiometricAuthentication(context)
        runCurrent()
        viewModel.onRequestBiometricAuthentication(context)
        runCurrent()

        pendingAuthentications.first().complete(Answer.Success(Unit))
        runCurrent()
        coVerify(exactly = 0) { updateAppLockStateUseCase(any()) }

        pendingAuthentications.last().complete(Answer.Success(Unit))
        runCurrent()
        coVerify(exactly = 1) { updateAppLockStateUseCase(AppLockState.AuthNotRequired) }
    }

    @Test
    fun `can request again after cancelling`() = runTest(testDispatcher) {
        viewModel.onRequestBiometricAuthentication(context)
        runCurrent()
        viewModel.onCancelBiometricAuthentication()
        runCurrent()

        viewModel.onRequestBiometricAuthentication(context)
        runCurrent()
        pendingAuthentications.last().complete(Answer.Success(Unit))
        runCurrent()

        assertEquals(2, pendingAuthentications.size)
        assertEquals(1, cancelledAuthentications)
        coVerify(exactly = 1) { updateAppLockStateUseCase(AppLockState.AuthNotRequired) }
    }

}

private typealias AuthAnswer = Answer<Unit, AuthenticateBiometricReason>
