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

package proton.android.authenticator.business.backups.application.generate

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import proton.android.authenticator.business.backups.domain.Backup
import proton.android.authenticator.business.backups.domain.BackupEntry
import proton.android.authenticator.business.backups.domain.BackupFileCreationError
import proton.android.authenticator.business.backups.domain.BackupMissingFileNameError
import proton.android.authenticator.business.backups.domain.BackupNoEntriesError
import proton.android.authenticator.business.backups.domain.BackupNotEnabledError
import proton.android.authenticator.business.backups.domain.BackupRepository
import proton.android.authenticator.business.shared.domain.infrastructure.directories.DirectoryReader
import proton.android.authenticator.business.shared.domain.infrastructure.files.FileDeleter
import proton.android.authenticator.business.shared.domain.infrastructure.files.FileWriter
import proton.android.authenticator.AuthenticatorEntryModel
import proton.android.authenticator.AuthenticatorEntryType
import proton.android.authenticator.commonrust.AuthenticatorMobileClientInterface
import proton.android.authenticator.shared.common.domain.dispatchers.AppDispatchers
import proton.android.authenticator.shared.common.domain.models.MimeType
import proton.android.authenticator.shared.common.domain.providers.TimeProvider
import proton.android.authenticator.shared.common.logs.AuthenticatorLogger
import proton.android.authenticator.shared.crypto.domain.contexts.EncryptionContextProvider
import java.io.IOException
import javax.inject.Inject

internal class BackupGenerator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appDispatchers: AppDispatchers,
    private val authenticatorClient: AuthenticatorMobileClientInterface,
    private val encryptionContextProvider: EncryptionContextProvider,
    private val directoryReader: DirectoryReader,
    private val fileDeleter: FileDeleter,
    private val fileWriter: FileWriter,
    private val repository: BackupRepository,
    private val timeProvider: TimeProvider
) {

    internal suspend fun generate(backupEntries: List<BackupEntry>) {
        if (backupEntries.isEmpty()) {
            throw BackupNoEntriesError()
        }

        val currentBackup = repository.find()
            .first()
            .also(::ensureBackupIsEnabled)

        val newBackup = updateBackup(currentBackup)

        generateBackup(newBackup, backupEntries)
        repository.save(newBackup)

        // Cleanup runs only after the new file is written, so a failed or retried run never deletes old backups.
        cleanOldestBackupIfLimitReached(currentBackup)
    }

    private fun ensureBackupIsEnabled(backup: Backup) {
        if (backup.isEnabled) return

        throw BackupNotEnabledError()
    }

    private suspend fun cleanOldestBackupIfLimitReached(backup: Backup) {
        if (!backup.isBackupLimitReached) return

        try {
            directoryReader.read(backup.directoryUri)
                .filter { file ->
                    Backup.BACKUP_FILE_REGEX.matches(file.name.orEmpty())
                }
                .minByOrNull { file -> file.lastModified() }
                ?.also { file ->
                    fileDeleter.delete(uri = file.uri)
                }
        } catch (e: IOException) {
            AuthenticatorLogger.w(TAG, "Could not delete oldest backup: ${e.javaClass.simpleName}")
        } catch (e: SecurityException) {
            AuthenticatorLogger.w(TAG, "Could not delete oldest backup: ${e.javaClass.simpleName}")
        }
    }

    private suspend fun generateBackup(backup: Backup, backupEntries: List<BackupEntry>) {
        val fileName = backup.fileName ?: throw BackupMissingFileNameError()

        // Export first so a failing export never leaves an empty file in the user's folder.
        val backupContent = backupEntries.map(BackupEntry::toModel)
            .let { entryModels ->
                withContext(appDispatchers.default) {
                    backup.encryptedPassword
                        ?.let { backupEncryptedPassword ->
                            encryptionContextProvider.withEncryptionContext {
                                decrypt(backupEncryptedPassword)
                            }
                        }
                        ?.let { backupDecryptedPassword ->
                            authenticatorClient.exportEntriesWithPassword(entryModels, backupDecryptedPassword)
                        }
                        ?: authenticatorClient.exportEntries(entryModels)
                }
            }

        val backupFile = DocumentFile.fromTreeUri(context, backup.directoryUri)
            ?.createFile(MimeType.Json.value, fileName)
            ?: throw BackupFileCreationError()

        try {
            fileWriter.write(
                uri = backupFile.uri,
                content = backupContent
            )
        } catch (e: IOException) {
            deleteIncompleteBackup(backupFile.uri)
            throw e
        }
    }

    private suspend fun deleteIncompleteBackup(uri: Uri) {
        try {
            fileDeleter.delete(uri = uri)
        } catch (e: IOException) {
            AuthenticatorLogger.w(TAG, "Could not delete incomplete backup: ${e.javaClass.simpleName}")
        } catch (e: SecurityException) {
            AuthenticatorLogger.w(TAG, "Could not delete incomplete backup: ${e.javaClass.simpleName}")
        }
    }

    private fun updateBackup(backup: Backup) = backup.copy(
        count = backup.count.plus(1),
        lastBackupMillis = timeProvider.currentMillis()
    )

    private companion object {

        private const val TAG = "BackupGenerator"

    }

}

private fun BackupEntry.toModel() = AuthenticatorEntryModel(
    id = id,
    name = name,
    issuer = issuer,
    secret = secret,
    uri = uri,
    period = period,
    note = note,
    entryType = enumValues<AuthenticatorEntryType>()[entryTypeOrdinal]
)
