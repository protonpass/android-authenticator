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

import java.io.File

// An entry starts at a non-indented line, and the indented lines that follow belong to it
// (see escapeControlCharacters). Lines before the first non-indented line form their own group.
internal fun List<String>.groupLogEntries(): List<List<String>> = buildList {
    var current: MutableList<String>? = null

    for (line in this@groupLogEntries) {
        val isContinuation = line.firstOrNull()?.isWhitespace() == true

        if (isContinuation && current != null) {
            current.add(line)
        } else {
            current = mutableListOf(line)
            add(current)
        }
    }
}

/**
 * Returns the last [entriesCount] log entries, newest first, with each entry's own lines kept in
 * their original order so continuation lines stay attached to the entry they belong to.
 */
fun List<String>.tailLogEntriesNewestFirst(entriesCount: Int): List<String> = groupLogEntries()
    .takeLast(entriesCount)
    .asReversed()
    .flatten()

/**
 * Writes the last [maxLines] lines of this file to [target], reading this file completely before
 * [target] is opened so the two can't interfere with each other.
 */
internal fun File.copyNewestLinesTo(target: File, maxLines: Int) {
    val newestLines = ArrayDeque<String>(maxLines)

    bufferedReader().use { reader ->
        reader.forEachLine { line ->
            if (newestLines.size == maxLines) {
                newestLines.removeFirst()
            }
            newestLines.addLast(line)
        }
    }

    target.bufferedWriter().use { writer ->
        newestLines.forEach(writer::appendLine)
        writer.flush()
    }
}
