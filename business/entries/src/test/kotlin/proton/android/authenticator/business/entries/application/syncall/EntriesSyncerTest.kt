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

package proton.android.authenticator.business.entries.application.syncall

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import proton.android.authenticator.business.entries.domain.EntriesApi
import proton.android.authenticator.business.entries.domain.EntriesRepository
import proton.android.authenticator.business.entries.domain.Entry
import proton.android.authenticator.business.entries.domain.EntryRemote
import proton.android.authenticator.business.entries.domain.EntryType
import proton.android.authenticator.business.entries.domain.FetchEntriesResult
import me.proton.core.crypto.common.keystore.EncryptedByteArray
import proton.android.authenticator.commonrust.EntryOperation
import proton.android.authenticator.commonrust.OperationType
import proton.android.authenticator.commonrust.SyncOperationCheckerInterface
import proton.android.authenticator.shared.common.domain.dispatchers.AppDispatchers
import proton.android.authenticator.shared.crypto.domain.contexts.EncryptionContext
import proton.android.authenticator.shared.crypto.domain.contexts.EncryptionContextProvider
import proton.android.authenticator.shared.crypto.domain.keys.EncryptionKey

@OptIn(ExperimentalCoroutinesApi::class)
internal class EntriesSyncerTest {

    private val testDispatcher = StandardTestDispatcher()

    private val api: EntriesApi = mockk(relaxed = true)
    private val authenticatorClient: proton.android.authenticator.commonrust.AuthenticatorMobileClientInterface =
        mockk(relaxed = true)
    private val encryptionContextProvider: EncryptionContextProvider = mockk()
    private val repository: EntriesRepository = mockk(relaxed = true)
    private val syncOperationChecker: SyncOperationCheckerInterface = mockk()
    private val appDispatchers: AppDispatchers = mockk {
        every { default } returns testDispatcher
        every { io } returns testDispatcher
        every { main } returns testDispatcher
    }

    private val syncer = EntriesSyncer(
        api = api,
        appDispatchers = appDispatchers,
        authenticatorClient = authenticatorClient,
        encryptionContextProvider = encryptionContextProvider,
        repository = repository,
        syncOperationChecker = syncOperationChecker
    )

    // Real key material so decryptSyncKeys succeeds without needing a full crypto stack
    private val masterKey = EncryptionKey(ByteArray(32) { it.toByte() })
    private val encryptedSyncKey = EncryptionContext(masterKey).encrypt(ByteArray(32) { (it + 1).toByte() })
    private val fakeSyncKey = SyncKey(id = "key-id", encryptedKey = encryptedSyncKey)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        // Execute withEncryptionContext blocks using a real context backed by masterKey
        coEvery {
            encryptionContextProvider.withEncryptionContext<Any>(any(), any())
        } coAnswers {
            val block = secondArg<suspend EncryptionContext.() -> Any>()
            EncryptionContext(masterKey).block()
        }

        coEvery { repository.findAll() } returns flowOf(emptyList())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `sync completes when entry to delete does not exist locally`() = runTest {
        val foreignLocalId = "foreign-device-uuid"

        val remoteEntry = mockk<EntryRemote>(relaxed = true) {
            every { id } returns "server-entry-id"
            every { localId } returns foreignLocalId
        }
        coEvery { api.fetchAll(any(), any()) } returns FetchEntriesResult(listOf(remoteEntry))

        val deleteOperation = mockk<EntryOperation>(relaxed = true) {
            every { operation } returns OperationType.DELETE_LOCAL
            every { entry } returns mockk(relaxed = true) { every { id } returns foreignLocalId }
        }
        every { syncOperationChecker.calculateOperations(any(), any()) } returns listOf(deleteOperation)

        // Entry does not exist locally — Room throws IllegalStateException for non-null Flow<T>
        coEvery { repository.find(foreignLocalId) } returns flow {
            throw IllegalStateException(
                "The query result was empty," +
                    " but expected a single row to return a NON-NULL object"
            )
        }

        // Should complete without throwing
        syncer.sync(userId = "user-id", keys = listOf(fakeSyncKey), entries = emptyList())

        // Entry was not found locally so there is nothing to remove
        coVerify(exactly = 0) { repository.removeAll(any()) }
    }

    @Test
    fun `sync completes when entry to delete does not exist locally and Room throws NullPointerException`() = runTest {
        val foreignLocalId = "foreign-device-uuid"

        val remoteEntry = mockk<EntryRemote>(relaxed = true) {
            every { id } returns "server-entry-id"
            every { localId } returns foreignLocalId
        }
        coEvery { api.fetchAll(any(), any()) } returns
            FetchEntriesResult(listOf(remoteEntry))

        val deleteOperation = mockk<EntryOperation>(relaxed = true) {
            every { operation } returns OperationType.DELETE_LOCAL
            every { entry } returns mockk(relaxed = true) { every { id } returns foreignLocalId }
        }
        every { syncOperationChecker.calculateOperations(any(), any()) } returns
            listOf(deleteOperation)

        coEvery { repository.find(foreignLocalId) } returns flow {
            throw NullPointerException()
        }

        syncer.sync(userId = "user-id", keys = listOf(fakeSyncKey), entries = emptyList())

        coVerify(exactly = 0) { repository.removeAll(any()) }
    }

    @Test
    fun `local reorder wins over stale remote order when entry is not yet synced`() = runTest {
        // Remote still has the pre-reorder order: local1 at 0, local2 at 1.
        val remote1 = mockk<EntryRemote>(relaxed = true) {
            every { id } returns "server1"
            every { localId } returns "local1"
            every { position } returns 0
            every { modifiedAt } returns 100L
        }
        val remote2 = mockk<EntryRemote>(relaxed = true) {
            every { id } returns "server2"
            every { localId } returns "local2"
            every { position } returns 1
            every { modifiedAt } returns 100L
        }
        coEvery { api.fetchAll(any(), any()) } returns FetchEntriesResult(listOf(remote1, remote2))
        every { syncOperationChecker.calculateOperations(any(), any()) } returns emptyList()

        // User just dragged local2 above local1. modifyTime ties with remote (same-second / clock skew),
        // but the entries are not synced yet, so the local order must be authoritative.
        val localEntries = listOf(
            syncEntry(id = "local1", position = 1, modifyTime = 100L, isSynced = false),
            syncEntry(id = "local2", position = 0, modifyTime = 100L, isSynced = false)
        )

        syncer.sync(userId = "user-id", keys = listOf(fakeSyncKey), entries = localEntries)

        // local order [local2, local1] -> remote ids [server2, server1]
        coVerify {
            api.sortAll(
                userId = "user-id",
                startingPosition = 0,
                entryIds = listOf("server2", "server1")
            )
        }
    }

    @Test
    fun `remote sort is skipped when there are no entries to order`() = runTest {
        coEvery { api.fetchAll(any(), any()) } returns FetchEntriesResult(emptyList())
        every { syncOperationChecker.calculateOperations(any(), any()) } returns emptyList()

        syncer.sync(userId = "user-id", keys = listOf(fakeSyncKey), entries = emptyList())

        coVerify(exactly = 0) { api.sortAll(any(), any(), any()) }
    }

    @Test
    fun `remote sort is skipped when the server already holds the local order`() = runTest {
        val remoteEntries = listOf(
            remoteEntry(id = "server1", localId = "local1", position = 0),
            remoteEntry(id = "server2", localId = "local2", position = 1)
        )
        coEvery { api.fetchAll(any(), any()) } returns FetchEntriesResult(remoteEntries)
        every { syncOperationChecker.calculateOperations(any(), any()) } returns emptyList()

        val localEntries = listOf(
            syncEntry(id = "local1", position = 0, modifyTime = 100L, isSynced = true),
            syncEntry(id = "local2", position = 1, modifyTime = 100L, isSynced = true)
        )

        syncer.sync(userId = "user-id", keys = listOf(fakeSyncKey), entries = localEntries)

        coVerify(exactly = 0) { api.sortAll(any(), any(), any()) }
    }

    @Test
    fun `remote sort is skipped when the order matches ignoring remote entries outside the desired set`() = runTest {
        val remoteEntries = listOf(
            remoteEntry(id = "server1", localId = "local1", position = 0),
            remoteEntry(id = "server3", localId = "local3", position = 1),
            remoteEntry(id = "server2", localId = "local2", position = 2)
        )
        coEvery { api.fetchAll(any(), any()) } returns FetchEntriesResult(remoteEntries)
        every { syncOperationChecker.calculateOperations(any(), any()) } returns emptyList()

        val localEntries = listOf(
            syncEntry(id = "local1", position = 0, modifyTime = 100L, isSynced = true),
            syncEntry(id = "local2", position = 1, modifyTime = 100L, isSynced = true)
        )

        syncer.sync(userId = "user-id", keys = listOf(fakeSyncKey), entries = localEntries)

        coVerify(exactly = 0) { api.sortAll(any(), any(), any()) }
    }

    @Test
    fun `remote sort is sent when the server holds the same entries in a different order`() = runTest {
        val remoteEntries = listOf(
            remoteEntry(id = "server1", localId = "local1", position = 0),
            remoteEntry(id = "server2", localId = "local2", position = 1)
        )
        coEvery { api.fetchAll(any(), any()) } returns FetchEntriesResult(remoteEntries)
        every { syncOperationChecker.calculateOperations(any(), any()) } returns emptyList()

        val localEntries = listOf(
            syncEntry(id = "local1", position = 1, modifyTime = 200L, isSynced = true),
            syncEntry(id = "local2", position = 0, modifyTime = 200L, isSynced = true)
        )

        syncer.sync(userId = "user-id", keys = listOf(fakeSyncKey), entries = localEntries)

        coVerify(exactly = 1) {
            api.sortAll(
                userId = "user-id",
                startingPosition = 0,
                entryIds = listOf("server2", "server1")
            )
        }
    }

    @Test
    fun `skipped sort adopts remote modification times instead of local ones`() = runTest {
        val remoteEntries = listOf(
            remoteEntry(id = "server1", localId = "local1", position = 0, modifiedAt = 100L),
            remoteEntry(id = "server2", localId = "local2", position = 1, modifiedAt = 100L)
        )
        coEvery { api.fetchAll(any(), any()) } returns FetchEntriesResult(remoteEntries)
        every { syncOperationChecker.calculateOperations(any(), any()) } returns emptyList()

        // Same relative order as the server, but touched at a far-future local-clock time.
        val localEntries = listOf(
            syncEntry(id = "local1", position = 0, modifyTime = 999L, isSynced = true),
            syncEntry(id = "local2", position = 1, modifyTime = 999L, isSynced = true)
        )
        val localRoomEntries = listOf(
            roomEntry(id = "local1"),
            roomEntry(id = "local2")
        )
        coEvery { repository.findAll() } returns flowOf(localRoomEntries)
        val savedEntries = slot<List<Entry>>()
        coEvery { repository.saveAll(capture(savedEntries)) } returns Unit

        syncer.sync(userId = "user-id", keys = listOf(fakeSyncKey), entries = localEntries)

        coVerify(exactly = 0) { api.sortAll(any(), any(), any()) }
        assertEquals(listOf(100L, 100L), savedEntries.captured.map(Entry::modifiedAt))
    }

    private fun roomEntry(id: String) = Entry(
        id = id,
        content = EncryptedByteArray(ByteArray(0)),
        createdAt = 0L,
        modifiedAt = 999L,
        isDeleted = false,
        isSynced = true,
        position = 0
    )

    private fun remoteEntry(
        id: String,
        localId: String,
        position: Int,
        modifiedAt: Long = 100L
    ) = mockk<EntryRemote>(relaxed = true) {
        every { this@mockk.id } returns id
        every { this@mockk.localId } returns localId
        every { this@mockk.position } returns position
        every { this@mockk.modifiedAt } returns modifiedAt
    }

    private fun syncEntry(
        id: String,
        position: Int,
        modifyTime: Long,
        isSynced: Boolean
    ) = SyncEntry(
        id = id,
        position = position,
        modifyTime = modifyTime,
        name = "name-$id",
        issuer = "issuer-$id",
        note = null,
        period = 30,
        secret = "secret",
        type = EntryType.TOTP,
        uri = "uri",
        isDeleted = false,
        isSynced = isSynced
    )
}
