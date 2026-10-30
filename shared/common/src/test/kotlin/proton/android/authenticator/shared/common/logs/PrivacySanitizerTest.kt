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

internal class PrivacySanitizerTest {

    @Test
    fun `text without sensitive values is unchanged`() {
        assertEquals("Imported 3 entries", PrivacySanitizer.sanitize("Imported 3 entries"))
    }

    @Test
    fun `otpauth uri is fully redacted`() {
        val message = "Failed to parse otpauth://totp/Acme:jane?secret=ABCDEF&issuer=Acme at line 2"

        assertEquals("Failed to parse [OTP_URI_REDACTED] at line 2", PrivacySanitizer.sanitize(message))
    }

    @Test
    fun `otpauth migration uri is redacted regardless of case`() {
        val message = "bad OTPAUTH-MIGRATION://offline?data=abc"

        assertEquals("bad [OTP_URI_REDACTED]", PrivacySanitizer.sanitize(message))
    }

    @Test
    fun `query parameters with spaces are redacted whole`() {
        val message = "params secret=ABCDEF&issuer=Proton AG&account=Jane Doe"

        assertEquals(
            "params secret=[REDACTED]&issuer=[REDACTED]&account=[REDACTED]",
            PrivacySanitizer.sanitize(message)
        )
    }

    @Test
    fun `data class dump is redacted whole`() {
        val message = "Entry(id=42, name=Jane Doe, issuer=Proton AG, note=my backup, secret=ABCDEF, period=30)"

        assertEquals(
            "Entry(id=42, name=[REDACTED], issuer=[REDACTED], note=[REDACTED], secret=[REDACTED], period=30)",
            PrivacySanitizer.sanitize(message)
        )
    }

    @Test
    fun `json fields are redacted`() {
        val message = """entry {"issuer": "Acme Corp", "secret":"ABCDEF", "period":30}"""

        assertEquals(
            """entry {"issuer": [REDACTED], "secret":[REDACTED], "period":30}""",
            PrivacySanitizer.sanitize(message)
        )
    }

    @Test
    fun `debug formatted fields are redacted`() {
        val message = """InvalidEntry { secret: "ABCDEF", issuer: "Acme Corp", digits: 6 }"""

        assertEquals(
            """InvalidEntry { secret: [REDACTED], issuer: [REDACTED], digits: 6 }""",
            PrivacySanitizer.sanitize(message)
        )
    }

    @Test
    fun `keys inside longer words are not redacted`() {
        assertEquals("username=jane filename=a.txt", PrivacySanitizer.sanitize("username=jane filename=a.txt"))
    }

    @Test
    fun `truncated auth token fragments are redacted`() {
        val message = "GET https://account-api.proton.me/core/v4/pushes/active (auth rnpuu...)"

        assertEquals(
            "GET https://account-api.proton.me/core/v4/pushes/active (auth [REDACTED])",
            PrivacySanitizer.sanitize(message)
        )
    }

    @Test
    fun `url query strings are redacted whole`() {
        val message = "GET https://account-api.proton.me/core/v4/images/logo?Domain=www.amazon.ca&Size=64"

        assertEquals(
            "GET https://account-api.proton.me/core/v4/images/logo?Domain=[REDACTED]&Size=[REDACTED]",
            PrivacySanitizer.sanitize(message)
        )
    }

    @Test
    fun `precisely redacted query values are preserved`() {
        val message = "url https://example.com/api?issuer=[REDACTED]&Size=64"

        assertEquals(
            "url https://example.com/api?issuer=[REDACTED]&Size=[REDACTED]",
            PrivacySanitizer.sanitize(message)
        )
    }

    @Test
    fun `a sensitive key in the query does not vouch for the other parameters`() {
        assertEquals(
            "logo?Domain=[REDACTED]&name=[REDACTED]",
            PrivacySanitizer.sanitize("logo?Domain=www.example.com&name=x")
        )
    }

    @Test
    fun `a value only partly redacted is redacted whole`() {
        assertEquals(
            "api?q=[REDACTED]",
            PrivacySanitizer.sanitize("api?q=www.example.com,a@b.com")
        )
    }

    @Test
    fun `sanitizing twice gives the same result`() {
        val inputs = listOf(
            "issuer=Acme, jane@example.com otpauth://totp/x?secret=A",
            """{"issuer": "Acme", "secret":"A"}""",
            """Invalid { secret: "A", issuer: "Acme" }"""
        )

        inputs.forEach { input ->
            val once = PrivacySanitizer.sanitize(input)

            assertEquals(once, PrivacySanitizer.sanitize(once))
        }
    }

    @Test
    fun `plain and encoded emails are redacted`() {
        assertEquals(
            "user [EMAIL_REDACTED] and [EMAIL_REDACTED]",
            PrivacySanitizer.sanitize("user jane.doe@example.com and jane%40example.org")
        )
    }

}
