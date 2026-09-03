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

import proton.android.authenticator.business.applock.domain.AuthOverrideState
import proton.android.authenticator.business.applock.domain.ElapsedTimeProvider
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class AuthOverrideStateImpl @Inject constructor(
    private val elapsedTimeProvider: ElapsedTimeProvider
) : AuthOverrideState {

    @Volatile
    private var armedAtMillis: Long? = null

    @Synchronized
    override fun setOverride(enabled: Boolean) {
        armedAtMillis = if (enabled) elapsedTimeProvider.elapsedRealtimeMillis() else null
    }

    @Synchronized
    override fun consumeOverride(): Boolean {
        val armedAt = armedAtMillis ?: return false
        armedAtMillis = null

        return elapsedTimeProvider.elapsedRealtimeMillis() - armedAt <= OVERRIDE_TTL_MILLIS
    }

    private companion object {

        private const val OVERRIDE_TTL_MILLIS = 60_000L

    }

}
