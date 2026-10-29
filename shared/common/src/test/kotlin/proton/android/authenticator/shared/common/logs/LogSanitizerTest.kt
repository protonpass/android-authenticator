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

import org.junit.Assert.assertEquals
import org.junit.Test

internal class LogSanitizerTest {

    @Test
    fun `plain text is unchanged`() {
        assertEquals("hello world", "hello world".escapeControlCharacters())
    }

    @Test
    fun `line breaks are indented so no continuation line looks like a new entry`() {
        val result = "first\n2026-01-01 I: forged - entry\r\nsecond".escapeControlCharacters()

        assertEquals("first\n\t2026-01-01 I: forged - entry\\r\n\tsecond", result)
    }

    @Test
    fun `other control characters are escaped`() {
        assertEquals("a\\u0000b\\u001bcd", "a\u0000b\u001bcd".escapeControlCharacters())
    }

    @Test
    fun `tabs are kept so stack trace frames stay readable`() {
        assertEquals("error\n\t\tat com.example.Foo.bar", "error\n\tat com.example.Foo.bar".escapeControlCharacters())
    }

}
