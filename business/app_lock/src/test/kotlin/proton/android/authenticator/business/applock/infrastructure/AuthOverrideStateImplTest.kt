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

package proton.android.authenticator.business.applock.infrastructure

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import proton.android.authenticator.business.applock.domain.ElapsedTimeProvider

private class FakeElapsedTimeProvider(var currentMillis: Long = 0L) : ElapsedTimeProvider {
    override fun elapsedRealtimeMillis(): Long = currentMillis
}

internal class AuthOverrideStateImplTest {

    private val elapsedTimeProvider = FakeElapsedTimeProvider()
    private val authOverrideState = AuthOverrideStateImpl(elapsedTimeProvider)

    @Test
    fun `override is inactive by default`() {
        assertFalse(authOverrideState.consumeOverride())
    }

    @Test
    fun `override is active immediately after being armed`() {
        authOverrideState.setOverride(enabled = true)

        assertTrue(authOverrideState.consumeOverride())
    }

    @Test
    fun `override stays active before the TTL elapses`() {
        authOverrideState.setOverride(enabled = true)

        elapsedTimeProvider.currentMillis += 59_000L

        assertTrue(authOverrideState.consumeOverride())
    }

    @Test
    fun `override expires once the TTL elapses even though it was never explicitly cleared`() {
        authOverrideState.setOverride(enabled = true)

        elapsedTimeProvider.currentMillis += 60_001L

        assertFalse(authOverrideState.consumeOverride())
    }

    @Test
    fun `override becomes inactive once explicitly disabled`() {
        authOverrideState.setOverride(enabled = true)
        authOverrideState.setOverride(enabled = false)

        assertFalse(authOverrideState.consumeOverride())
    }

    @Test
    fun `override is single-use, a second consume within the TTL returns false`() {
        authOverrideState.setOverride(enabled = true)

        assertTrue(authOverrideState.consumeOverride())
        assertFalse(authOverrideState.consumeOverride())
    }

}
