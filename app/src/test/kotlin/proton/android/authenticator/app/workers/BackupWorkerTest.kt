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

package proton.android.authenticator.app.workers

import android.content.Context
import android.content.UriPermission
import android.net.Uri
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Test
import proton.android.authenticator.business.backups.application.generate.GenerateBackupReason
import proton.android.authenticator.business.backups.domain.Backup
import proton.android.authenticator.features.shared.entries.usecases.ObserveEntryModelsUseCase
import proton.android.authenticator.features.shared.usecases.backups.GenerateBackupUseCase
import proton.android.authenticator.features.shared.usecases.backups.ObserveBackupUseCase
import proton.android.authenticator.features.shared.usecases.backups.UpdateBackupUseCase
import proton.android.authenticator.features.shared.usecases.notifications.DispatchNotificationUseCase
import proton.android.authenticator.shared.common.domain.answers.Answer

internal class BackupWorkerTest {

    private val dispatchNotificationUseCase = mockk<DispatchNotificationUseCase>(relaxed = true)
    private val observeEntryModelsUseCase = mockk<ObserveEntryModelsUseCase>()
    private val generateBackupUseCase = mockk<GenerateBackupUseCase>()
    private val observeBackupUseCase = mockk<ObserveBackupUseCase>()
    private val updateBackupUseCase = mockk<UpdateBackupUseCase>(relaxed = true)

    private val directoryUri = mockk<Uri>(relaxed = true)
    private val backup = mockk<Backup>(relaxed = true).also { backup ->
        every { backup.directoryUri } returns directoryUri
    }

    @Test
    fun `retries when file creation fails and attempts remain`() = runTest {
        assertEquals(Result.retry(), runWorker(GenerateBackupReason.FileCreationFailed, attempt = 0))
        assertEquals(
            Result.retry(),
            runWorker(GenerateBackupReason.FileCreationFailed, attempt = BackupWorker.MAX_RETRY_ATTEMPTS - 1)
        )
        assertConfigurationKept()
    }

    @Test
    fun `retries when backup cannot be generated and attempts remain`() = runTest {
        assertEquals(Result.retry(), runWorker(GenerateBackupReason.CannotGenerate, attempt = 1))
        assertConfigurationKept()
    }

    @Test
    fun `keeps configuration and fails once retries are exhausted`() = runTest {
        listOf(GenerateBackupReason.FileCreationFailed, GenerateBackupReason.CannotGenerate).forEach { reason ->
            assertEquals(Result.failure(), runWorker(reason, attempt = BackupWorker.MAX_RETRY_ATTEMPTS))
        }
        assertConfigurationKept()
    }

    @Test
    fun `disables backup on permanent error`() = runTest {
        every {
            backup.copy(
                isEnabled = any(),
                frequencyType = any(),
                count = any(),
                lastBackupMillis = any(),
                directoryUri = any(),
                encryptedPassword = any()
            )
        } returns backup

        assertEquals(Result.failure(), runWorker(GenerateBackupReason.MissingFileName, attempt = 0))

        coVerify(exactly = 1) { updateBackupUseCase(newBackup = backup) }
        verify(exactly = 1) { dispatchNotificationUseCase.invoke(any()) }
    }

    @Test
    fun `disables backup when write permission was revoked instead of retrying`() = runTest {
        every { backup.copy(any(), any(), any(), any(), any(), any()) } returns backup

        assertEquals(
            Result.failure(),
            runWorker(GenerateBackupReason.FileCreationFailed, attempt = 0, hasWritePermission = false)
        )

        coVerify(exactly = 1) { updateBackupUseCase(newBackup = backup) }
        verify(exactly = 1) { dispatchNotificationUseCase.invoke(any()) }
    }

    @Test
    fun `skips without retry when backup is not enabled`() = runTest {
        assertEquals(Result.success(), runWorker(GenerateBackupReason.NotEnabled, attempt = 0))
        assertConfigurationKept()
    }

    private suspend fun runWorker(
        reason: GenerateBackupReason,
        attempt: Int,
        hasWritePermission: Boolean = true
    ): Result {
        every { observeEntryModelsUseCase() } returns flowOf(emptyList())
        every { observeBackupUseCase() } returns flowOf(backup)
        coEvery { generateBackupUseCase(any()) } returns Answer.Failure(reason)

        val params = mockk<WorkerParameters>(relaxed = true) { every { runAttemptCount } returns attempt }
        val permission = mockk<UriPermission> {
            every { uri } returns directoryUri
            every { isWritePermission } returns hasWritePermission
        }
        val context = mockk<Context>(relaxed = true) {
            every { applicationContext } returns this
            every { contentResolver.persistedUriPermissions } returns listOf(permission)
        }

        return BackupWorker(
            context = context,
            workerParameters = params,
            dispatchNotificationUseCase = dispatchNotificationUseCase,
            observeEntryModelsUseCase = observeEntryModelsUseCase,
            generateBackupUseCase = generateBackupUseCase,
            observeBackupUseCase = observeBackupUseCase,
            updateBackupUseCase = updateBackupUseCase
        ).doWork()
    }

    private fun assertConfigurationKept() {
        coVerify(exactly = 0) { updateBackupUseCase(any()) }
        verify(exactly = 0) { dispatchNotificationUseCase.invoke(any()) }
    }

    companion object {

        // Uri.EMPTY is null in the mockable android.jar, which breaks Backup's static initializer.
        @JvmStatic
        @BeforeClass
        fun setUpUriEmpty() {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val unsafe = unsafeClass.getDeclaredField("theUnsafe")
                .apply { isAccessible = true }
                .get(null)
            val emptyField = Uri::class.java.getField("EMPTY")
            val base = unsafeClass.getMethod("staticFieldBase", java.lang.reflect.Field::class.java)
                .invoke(unsafe, emptyField)
            val offset = unsafeClass.getMethod("staticFieldOffset", java.lang.reflect.Field::class.java)
                .invoke(unsafe, emptyField) as Long
            unsafeClass.getMethod("putObject", Any::class.java, Long::class.javaPrimitiveType, Any::class.java)
                .invoke(unsafe, base, offset, mockk<Uri>(relaxed = true))
        }

    }

}
