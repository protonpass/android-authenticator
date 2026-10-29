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

package proton.android.authenticator.shared.common.logs

private const val HEX_RADIX = 16

private const val HEX_WIDTH = 4

private const val CONTINUATION_LINE_PREFIX = "\n\t"

// Line breaks are kept but indented, so multi-line messages and stack traces stay
// readable while no continuation line can pass for a new timestamped entry.
internal fun String.escapeControlCharacters(): String {
    if (none(Char::isISOControl)) return this

    return buildString(length) {
        for (char in this@escapeControlCharacters) {
            when {
                char == '\n' -> append(CONTINUATION_LINE_PREFIX)
                char == '\r' -> append("\\r")
                char == '\t' -> append(char)
                char.isISOControl() -> {
                    append("\\u")
                    append(char.code.toString(HEX_RADIX).padStart(HEX_WIDTH, '0'))
                }
                else -> append(char)
            }
        }
    }
}
