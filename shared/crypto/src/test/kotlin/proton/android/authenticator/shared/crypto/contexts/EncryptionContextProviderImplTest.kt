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

package proton.android.authenticator.shared.crypto.contexts

import android.content.Context
import io.mockk.every
import io.mockk.mockk
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import me.proton.core.crypto.common.keystore.EncryptedByteArray
import me.proton.core.crypto.common.keystore.KeyStoreCrypto
import me.proton.core.crypto.common.keystore.PlainByteArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import proton.android.authenticator.shared.common.domain.dispatchers.AppDispatchers
import proton.android.authenticator.shared.crypto.domain.errors.LocalKeyUnavailableError
import proton.android.authenticator.shared.crypto.domain.keys.EncryptionKey

class EncryptionContextProviderImplTest {

    private lateinit var tempDir: File
    private lateinit var keyFile: File

    private val appDispatchers = object : AppDispatchers {
        override val main = Dispatchers.Unconfined
        override val default = Dispatchers.Unconfined
        override val io = Dispatchers.Unconfined
    }

    @Before
    fun setup() {
        tempDir = createTempDirectory("encryption-context-provider").toFile()
        keyFile = File(tempDir, KEY_FILE_NAME)
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `generates a key, persists it encrypted, and reads it back on next launch`() = runTest {
        val encrypted = createProvider(keystoreAvailable = true)
            .withEncryptionContext { encrypt("secret content") }

        assertTrue(keyFile.exists())
        assertEquals(STORED_KEY_SIZE.toLong(), keyFile.length())
        assertEquals(
            "secret content",
            createProvider(keystoreAvailable = true).withEncryptionContext { decrypt(encrypted) }
        )
    }

    @Test
    fun `reuses the cached key within the same provider`() = runTest {
        val provider = createProvider(keystoreAvailable = true)

        val encrypted = provider.withEncryptionContext { encrypt("payload") }

        assertEquals("payload", provider.withEncryptionContext { decrypt(encrypted) })
    }

    @Test
    fun `fails with LocalKeyUnavailableError when keystore returns the key unchanged`() = runTest {
        keyFile.writeBytes(ByteArray(STORED_KEY_SIZE))
        val provider = createProvider(keystoreAvailable = false)

        val error = assertThrows(LocalKeyUnavailableError::class.java) {
            runBlockingCall(provider)
        }

        assertTrue(error.message!!.contains("usingKeyStore=false"))
    }

    @Test
    fun `leaves the stored key untouched when it is rejected`() = runTest {
        val original = ByteArray(STORED_KEY_SIZE)
        keyFile.writeBytes(original)
        val provider = createProvider(keystoreAvailable = false)

        assertThrows(LocalKeyUnavailableError::class.java) { runBlockingCall(provider) }

        assertEquals(original.toList(), keyFile.readBytes().toList())
    }

    @Test
    fun `keeps failing on every attempt instead of caching a rejected key`() = runTest {
        keyFile.writeBytes(ByteArray(STORED_KEY_SIZE))
        val provider = createProvider(keystoreAvailable = false)

        repeat(2) {
            assertThrows(LocalKeyUnavailableError::class.java) { runBlockingCall(provider) }
        }
    }

    private fun runBlockingCall(provider: EncryptionContextProviderImpl) {
        kotlinx.coroutines.runBlocking {
            provider.withEncryptionContext { encrypt("anything") }
        }
    }

    private fun createProvider(keystoreAvailable: Boolean): EncryptionContextProviderImpl {
        val context = mockk<Context>(relaxed = true)
        every { context.dataDir } returns tempDir

        val keyStoreCrypto = mockk<KeyStoreCrypto>()
        every { keyStoreCrypto.isUsingKeyStore() } returns keystoreAvailable
        every { keyStoreCrypto.encrypt(any<PlainByteArray>()) } answers {
            EncryptedByteArray(ByteArray(IV_SIZE) + firstArg<PlainByteArray>().array + ByteArray(TAG_SIZE))
        }
        // Reproduces core behaviour when the keystore is unusable: content comes back unchanged.
        every { keyStoreCrypto.decrypt(any<EncryptedByteArray>()) } answers {
            val input = firstArg<EncryptedByteArray>().array
            if (keystoreAvailable) {
                PlainByteArray(input.copyOfRange(IV_SIZE, input.size - TAG_SIZE))
            } else {
                PlainByteArray(input.copyOf())
            }
        }

        return EncryptionContextProviderImpl(context, keyStoreCrypto, appDispatchers)
    }

    private companion object {
        const val KEY_FILE_NAME = "authenticator.key"
        const val IV_SIZE = 12
        const val TAG_SIZE = 16
        const val STORED_KEY_SIZE = IV_SIZE + EncryptionKey.KEY_SIZE + TAG_SIZE
    }

}
