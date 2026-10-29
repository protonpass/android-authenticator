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

// Redacts values that identify an account or can generate codes, so free-form text
// can be logged or reported without dropping the whole message.
object PrivacySanitizer {

    private const val OTP_URI_REDACTED = "[OTP_URI_REDACTED]"

    private const val EMAIL_REDACTED = "[EMAIL_REDACTED]"

    private const val REDACTED = "[REDACTED]"

    private const val SENSITIVE_KEYS = "secret|issuer|account|label|password|name|note|uri"

    private val otpUriRegex = Regex("""otpauth(?:-migration)?://\S+""", RegexOption.IGNORE_CASE)

    private val emailRegex = Regex("""[A-Za-z0-9._%+-]+(?:@|%40)[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")

    // Covers `key=value` (query strings, toString dumps), `"key":"value"` (JSON) and
    // `key: "value"` (Debug output). Unquoted values end at a structural delimiter, not at
    // whitespace, so names such as "Proton AG" are redacted whole; trailing free text after
    // an unterminated value may be redacted too, which is the safe direction.
    private val sensitiveFieldRegex = Regex(
        """(["']?\b(?:$SENSITIVE_KEYS)\b["']?\s*[:=]\s*)(?!\s*\[REDACTED\])("[^"]*"|'[^']*'|[^&,;)\]}\n"']+)""",
        RegexOption.IGNORE_CASE
    )

    fun sanitize(message: String): String = message
        .replace(otpUriRegex, OTP_URI_REDACTED)
        .replace(sensitiveFieldRegex) { match -> "${match.groupValues[1]}$REDACTED" }
        .replace(emailRegex, EMAIL_REDACTED)

}
