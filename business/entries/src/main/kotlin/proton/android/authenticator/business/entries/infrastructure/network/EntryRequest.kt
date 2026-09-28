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

package proton.android.authenticator.business.entries.infrastructure.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class CreateEntriesRequestDto(
    @SerialName("Entries")
    internal val entries: List<CreateEntryRequestDto>
)

@Serializable
internal data class CreateEntryRequestDto(
    @SerialName("AuthenticatorKeyID")
    internal val authenticatorKeyID: String,
    @SerialName("Content")
    internal val content: String,
    @SerialName("ContentFormatVersion")
    internal val contentFormatVersion: Int
)

@Serializable
internal data class DeleteEntriesRequestDto(
    @SerialName("EntryIDs")
    internal val entryIds: List<String>
)

@Serializable
internal data class UpdateEntriesRequestDto(
    @SerialName("Entries")
    internal val entries: List<UpdateEntryRequestDto>
)

@Serializable
internal data class SortEntriesRequestDto(
    @SerialName("StartingPosition")
    internal val startingPosition: Int,
    @SerialName("Entries")
    internal val entryIds: List<String>
)

// The API rejects collections with more than 500 elements with a 400 validation error.
internal const val MAX_SORT_ENTRIES_BATCH_SIZE = 500

// Splits the order into consecutive batches, each one starting where the previous one ended.
// An empty list still produces a single (empty) request to preserve the unbatched behaviour.
internal fun createSortEntriesRequests(
    startingPosition: Int,
    entryIds: List<String>,
    batchSize: Int = MAX_SORT_ENTRIES_BATCH_SIZE
): List<SortEntriesRequestDto> = entryIds
    .chunked(size = batchSize)
    .ifEmpty { listOf(emptyList()) }
    .mapIndexed { index, batchEntryIds ->
        SortEntriesRequestDto(
            startingPosition = startingPosition + index * batchSize,
            entryIds = batchEntryIds
        )
    }

@Serializable
internal data class UpdateEntryRequestDto(
    @SerialName("AuthenticatorKeyID")
    internal val authenticatorKeyID: String,
    @SerialName("EntryID")
    internal val entryId: String,
    @SerialName("Content")
    internal val content: String,
    @SerialName("ContentFormatVersion")
    internal val contentFormatVersion: Int,
    @SerialName("LastRevision")
    internal val lastRevision: Int
)
