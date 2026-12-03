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

package proton.android.authenticator.business.biometrics.application.authentication

import android.content.Context
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import proton.android.authenticator.business.biometrics.domain.Biometric
import proton.android.authenticator.business.biometrics.domain.BiometricRepository
import proton.android.authenticator.business.biometrics.domain.BiometricStatus
import proton.android.authenticator.shared.common.domain.answers.Answer

class BiometricAuthenticatorTest {

    private val repository = mockk<BiometricRepository>()

    private fun authenticator() = BiometricAuthenticator(repository)

    private fun assertFailureWith(
        answer: Answer<Unit, AuthenticateBiometricReason>,
        expected: AuthenticateBiometricReason
    ) {
        assertTrue("expected a Failure answer, got $answer", answer is Answer.Failure)
        assertEquals(expected, (answer as Answer.Failure).reason)
    }

    private fun lifecycleAt(state: Lifecycle.State) = mockk<Lifecycle>()
        .also { lifecycle -> every { lifecycle.currentState } returns state }

    private suspend fun availableRepository() {
        every { repository.find() } returns flowOf(
            Biometric(status = BiometricStatus.Available, allowedAuthenticators = BIOMETRIC_STRONG)
        )
    }

    @Test
    fun `returns WrongContext when context is not a FragmentActivity`() = runTest {
        availableRepository()
        val context = mockk<Context>()

        val answer = authenticator().authenticate(
            title = "title",
            subtitle = "subtitle",
            cancelButton = "cancel",
            context = context
        ).first()

        assertFailureWith(answer, AuthenticateBiometricReason.WrongContext)
    }

    @Test
    fun `returns WrongContext when host activity is finishing`() = runTest {
        availableRepository()
        val activity = mockk<FragmentActivity>()
        every { activity.isFinishing } returns true
        every { activity.isDestroyed } returns false

        val answer = authenticator().authenticate(
            title = "title",
            subtitle = "subtitle",
            cancelButton = "cancel",
            context = activity
        ).first()

        assertFailureWith(answer, AuthenticateBiometricReason.WrongContext)
    }

    @Test
    fun `returns WrongContext when host activity is destroyed`() = runTest {
        availableRepository()
        val activity = mockk<FragmentActivity>()
        every { activity.isFinishing } returns false
        every { activity.isDestroyed } returns true

        val answer = authenticator().authenticate(
            title = "title",
            subtitle = "subtitle",
            cancelButton = "cancel",
            context = activity
        ).first()

        assertFailureWith(answer, AuthenticateBiometricReason.WrongContext)
    }

    @Test
    fun `returns WrongContext when host activity is stopped`() = runTest {
        availableRepository()
        val activity = mockk<FragmentActivity>()
        every { activity.isFinishing } returns false
        every { activity.isDestroyed } returns false
        every { activity.lifecycle } returns lifecycleAt(Lifecycle.State.CREATED)

        val answer = authenticator().authenticate(
            title = "title",
            subtitle = "subtitle",
            cancelButton = "cancel",
            context = activity
        ).first()

        assertFailureWith(answer, AuthenticateBiometricReason.WrongContext)
    }

    @Test
    fun `returns WrongContext when the host dies during the status lookup`() = runTest {
        availableRepository()
        val activity = mockk<FragmentActivity>()
        // Alive for the early check, gone by the time the await resumes.
        every { activity.isFinishing } returnsMany listOf(false, true)
        every { activity.isDestroyed } returns false
        every { activity.lifecycle } returns lifecycleAt(Lifecycle.State.STARTED)

        val answer = authenticator().authenticate(
            title = "title",
            subtitle = "subtitle",
            cancelButton = "cancel",
            context = activity
        ).first()

        assertFailureWith(answer, AuthenticateBiometricReason.WrongContext)
    }

    @Test
    fun `does not query biometric status when the host is unusable`() = runTest {
        val activity = mockk<FragmentActivity>()
        every { activity.isFinishing } returns true
        every { activity.isDestroyed } returns true

        authenticator().authenticate(
            title = "title",
            subtitle = "subtitle",
            cancelButton = "cancel",
            context = activity
        ).first()

        verify(exactly = 0) { repository.find() }
    }

}
