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

package proton.android.authenticator.business.applock.infrastructure

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

internal class CameraPermissionRequestStateImplTest {

    private val state = CameraPermissionRequestStateImpl()

    @Test
    fun `no request is in flight by default`() {
        assertFalse(state.isInFlight())
    }

    @Test
    fun `a request is in flight once it has been set`() {
        state.setInFlight(inFlight = true)

        assertTrue(state.isInFlight())
    }

    @Test
    fun `no request is in flight once it has been cleared`() {
        state.setInFlight(inFlight = true)
        state.setInFlight(inFlight = false)

        assertFalse(state.isInFlight())
    }

}
