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

package proton.android.authenticator.business.entries.infrastructure.network

import org.junit.Assert.assertEquals
import org.junit.Test

internal class SortEntriesRequestsTest {

    @Test
    fun `a list of exactly the batch size produces a single request with the same payload`() {
        val ids = (1..MAX_SORT_ENTRIES_BATCH_SIZE).map { "id-$it" }

        val requests = createSortEntriesRequests(startingPosition = 0, entryIds = ids)

        assertEquals(1, requests.size)
        assertEquals(0, requests.single().startingPosition)
        assertEquals(ids, requests.single().entryIds)
    }

    @Test
    fun `a list one over the batch size is split into two consecutive batches`() {
        val ids = (1..501).map { "id-$it" }

        val requests = createSortEntriesRequests(startingPosition = 0, entryIds = ids)

        assertEquals(listOf(0, 500), requests.map { it.startingPosition })
        assertEquals(listOf(500, 1), requests.map { it.entryIds.size })
        assertEquals(ids, requests.flatMap { it.entryIds })
    }

    @Test
    fun `batches keep cumulative starting positions from an offset`() {
        val ids = (1..1200).map { "id-$it" }

        val requests = createSortEntriesRequests(startingPosition = 3, entryIds = ids)

        assertEquals(listOf(3, 503, 1003), requests.map { it.startingPosition })
        assertEquals(listOf(500, 500, 200), requests.map { it.entryIds.size })
        assertEquals(ids, requests.flatMap { it.entryIds })
    }

    @Test
    fun `an empty list produces a single empty request`() {
        val requests = createSortEntriesRequests(startingPosition = 7, entryIds = emptyList())

        assertEquals(1, requests.size)
        assertEquals(7, requests.single().startingPosition)
        assertEquals(emptyList<String>(), requests.single().entryIds)
    }
}
