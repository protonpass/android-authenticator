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

package proton.android.authenticator.business.shared.infrastructure.files

import android.content.ContentResolver
import android.net.Uri
import io.mockk.every
import io.mockk.mockk
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import proton.android.authenticator.shared.common.domain.dispatchers.AppDispatchers

class FileWriterImplTest {

    private val contentResolver = mockk<ContentResolver>()
    private val uri = mockk<Uri>()

    private val writer = FileWriterImpl(
        appDispatchers = object : AppDispatchers {
            override val main = Dispatchers.Unconfined
            override val default = Dispatchers.Unconfined
            override val io = Dispatchers.Unconfined
        },
        contentResolver = contentResolver
    )

    @Test
    fun `writes content to the opened stream`() = runTest {
        val output = ByteArrayOutputStream()
        every { contentResolver.openOutputStream(uri) } returns output

        writer.write(uri, "payload")

        assertEquals("payload", output.toString(Charsets.UTF_8.name()))
    }

    @Test
    fun `throws IOException when the provider rejects writes`() = runTest {
        every { contentResolver.openOutputStream(uri) } throws
            UnsupportedOperationException("w is not supported, only 'r'")

        val error = assertThrows(IOException::class.java) {
            kotlinx.coroutines.runBlocking { writer.write(uri, "payload") }
        }

        assertTrue(error.cause is UnsupportedOperationException)
    }

    @Test
    fun `throws IOException when the resolver returns no stream`() = runTest {
        every { contentResolver.openOutputStream(uri) } returns null

        assertThrows(IOException::class.java) {
            kotlinx.coroutines.runBlocking { writer.write(uri, "payload") }
        }
    }

}
