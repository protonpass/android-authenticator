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

    // Truncated auth tokens in request logs (e.g., "(auth rnpuu...)")
    private val authFragmentRegex = Regex("""\(auth\s+[A-Za-z0-9_-]+\.\.\.""", RegexOption.IGNORE_CASE)

    // URL query strings (e.g., "?SomeParam=value&Other=1"); queries already carrying a
    // precise redaction marker keep their finer-grained form.
    private val queryStringRegex = Regex("""\?[^\s]+""")

    // A value that is exactly one marker, e.g. "[REDACTED]" or "[EMAIL_REDACTED]".
    private val redactionMarkerRegex = Regex("""\[[A-Z_]*REDACTED]""")

    private const val TRAILING_SEPARATORS = ";,)'"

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
        .replace(authFragmentRegex, "(auth $REDACTED")
        .replace(queryStringRegex) { match ->
            val redacted = match.value.drop(1).split('&').joinToString("&") { param ->
                val key = param.substringBefore('=')
                val value = param.substringAfter('=', "")
                if (value.isEmpty() || redactionMarkerRegex.matches(value)) {
                    param
                } else {
                    val suffix = value.takeLastWhile { it in TRAILING_SEPARATORS }
                    if (value.length == suffix.length) param else "$key=$REDACTED$suffix"
                }
            }
            "?$redacted"
        }

}
