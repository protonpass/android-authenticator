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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

internal class LogEntriesTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `entries are reversed while continuation lines stay below their own entry`() {
        val lines = listOf("1 first", "\tfirst detail", "2 second", "\tsecond detail", "\tsecond more", "3 third")

        val result = lines.tailLogEntriesNewestFirst(entriesCount = 10)

        assertEquals(
            listOf("3 third", "2 second", "\tsecond detail", "\tsecond more", "1 first", "\tfirst detail"),
            result
        )
    }

    @Test
    fun `only the requested number of newest entries is kept`() {
        val lines = listOf("1 first", "\tfirst detail", "2 second", "3 third", "\tthird detail")

        val result = lines.tailLogEntriesNewestFirst(entriesCount = 2)

        assertEquals(listOf("3 third", "\tthird detail", "2 second"), result)
    }

    @Test
    fun `leading continuation lines without an entry stay together`() {
        val lines = listOf("\torphan", "1 first")

        val result = lines.tailLogEntriesNewestFirst(entriesCount = 10)

        assertEquals(listOf("1 first", "\torphan"), result)
    }

    @Test
    fun `no lines gives no entries`() {
        assertEquals(emptyList<String>(), emptyList<String>().tailLogEntriesNewestFirst(entriesCount = 10))
    }

    @Test
    fun `copying newest lines keeps the last lines of a log larger than the limit`() {
        val source = temporaryFolder.newFile("source.log").apply { writeText((1..10).joinToString("\n")) }
        val target = temporaryFolder.newFile("target.log").apply { writeText("stale") }

        source.copyNewestLinesTo(target, maxLines = 3)

        assertEquals(listOf("8", "9", "10"), target.readLines())
    }

    @Test
    fun `copying newest lines keeps every line of a log smaller than the limit`() {
        val source = temporaryFolder.newFile("source.log").apply { writeText("1\n2") }
        val target = temporaryFolder.newFile("target.log")

        source.copyNewestLinesTo(target, maxLines = 3)

        assertEquals(listOf("1", "2"), target.readLines())
    }

}
