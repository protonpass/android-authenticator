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

package proton.android.authenticator.business.applock.domain

// Lets a flow that is about to hand off to an external picker suppress the AuthRequired write
// that would otherwise fire when the activity restarts to deliver that picker's result. The
// suppression expires on its own after a short TTL from when it was armed, so a picker left
// open (device unattended, or handed off without an immediate cancel) still re-locks. It is also
// single-use: consumeOverride() clears the arming on read, so only the one foreground event that
// follows the picker hand-off is skipped, not every foreground within the TTL window. Can only
// skip a lock-required write, never grants AuthNotRequired itself.
interface AuthOverrideState {

    fun setOverride(enabled: Boolean)

    fun consumeOverride(): Boolean

}
