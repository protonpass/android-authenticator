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

package proton.android.authenticator.shared.ui.domain.components.texts

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class HighlightTextTest {

    private val style = SpanStyle(color = Color.Red)

    @Test
    fun highlightsCaseInsensitiveMatches() {
        val result = buildHighlightedText("Proton Pass", "pass", style)

        assertEquals("Proton Pass", result.text)
        assertEquals(1, result.spanStyles.size)
        assertEquals(7, result.spanStyles.single().start)
        assertEquals(11, result.spanStyles.single().end)
    }

    @Test
    fun doesNotThrowWhenTextContainsCharactersThatChangeLengthWhenLowercased() {
        // U+0130 lowercases to two UTF-16 units, which used to shift the offsets.
        val text = "İİİ abc"

        val result = buildHighlightedText(text, "abc", style)

        assertEquals(text, result.text)
        assertEquals(4, result.spanStyles.single().start)
        assertEquals(7, result.spanStyles.single().end)
    }

    @Test
    fun returnsPlainTextWhenThereIsNoMatch() {
        val result = buildHighlightedText("Proton", "xyz", style)

        assertEquals("Proton", result.text)
        assertEquals(0, result.spanStyles.size)
    }
}
