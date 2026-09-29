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
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import proton.android.authenticator.business.shared.domain.errors.FileTooLargeException
import proton.android.authenticator.shared.common.domain.dispatchers.AppDispatchers

class FileReaderImplTest {

    private val context = mockk<Context>()
    private val contentResolver = mockk<ContentResolver>()
    private val uri = mockk<Uri>()
    private val document = mockk<DocumentFile>()

    private val reader = FileReaderImpl(
        appDispatchers = object : AppDispatchers {
            override val main = Dispatchers.Unconfined
            override val default = Dispatchers.Unconfined
            override val io = Dispatchers.Unconfined
        },
        contentResolver = contentResolver,
        context = context
    )

    @Before
    fun setup() {
        mockkStatic(Uri::class)
        mockkStatic(DocumentFile::class)
        every { Uri.parse(any()) } returns uri
        every { DocumentFile.fromSingleUri(context, uri) } returns document
        every { document.exists() } returns true
        every { document.isFile } returns true
    }

    @After
    fun teardown() {
        unmockkStatic(Uri::class)
        unmockkStatic(DocumentFile::class)
    }

    private fun stubStream(stream: InputStream) {
        every { contentResolver.openInputStream(uri) } returns stream
    }

    @Test
    fun readsAFileSmallerThanTheLimit() {
        stubStream(ByteArrayInputStream("payload".toByteArray()))

        val content = runBlocking { reader.readText(PATH, maxSize = ONE_KIB) }

        assertEquals("payload", content)
    }

    @Test
    fun throwsIOExceptionWhenTheResolverReturnsNoStream() {
        every { contentResolver.openInputStream(uri) } returns null

        assertThrows(IOException::class.java) {
            runBlocking { reader.readText(PATH, maxSize = ONE_KIB) }
        }
    }

    @Test
    fun failsWithFileTooLargeExceptionWhenTheFileExceedsTheLimit() {
        stubStream(ByteArrayInputStream(ByteArray(TEN_MEBIBYTES)))

        assertThrows(FileTooLargeException::class.java) {
            runBlocking { reader.readText(PATH, maxSize = ONE_KIB) }
        }
    }

    @Test
    fun stopsReadingOnceTheLimitIsExceededInsteadOfLoadingTheWholeFile() {
        var bytesRead = 0
        val countingStream = object : InputStream() {
            override fun read(): Int {
                bytesRead++
                return 0
            }

            override fun read(
                b: ByteArray,
                off: Int,
                len: Int
            ): Int {
                bytesRead += len
                return len
            }
        }
        stubStream(countingStream)

        assertThrows(FileTooLargeException::class.java) {
            runBlocking { reader.readText(PATH, maxSize = ONE_KIB) }
        }

        assertTrue(
            "expected to stop within one buffer past the ${ONE_KIB} byte limit, read $bytesRead",
            bytesRead <= ONE_KIB + READER_BUFFER_SIZE
        )
    }

    @Test
    fun readsBinaryFilesSmallerThanTheLimit() {
        stubStream(ByteArrayInputStream(byteArrayOf(1, 2, 3)))

        val data = runBlocking { reader.readBinary(PATH, maxSize = ONE_KIB) }

        assertArrayEquals(byteArrayOf(1, 2, 3), data)
    }

    @Test
    fun rejectsBinaryFilesWhoseStreamUnderReportsAvailability() {
        stubStream(LyingStream(TEN_MEBIBYTES))

        assertThrows(FileTooLargeException::class.java) {
            runBlocking { reader.readBinary(PATH, maxSize = ONE_KIB) }
        }
    }

    @Test
    fun stopsReadingBinaryDataOnceTheLimitIsExceeded() {
        val stream = LyingStream(TEN_MEBIBYTES)
        stubStream(stream)

        assertThrows(FileTooLargeException::class.java) {
            runBlocking { reader.readBinary(PATH, maxSize = ONE_KIB) }
        }

        assertTrue(
            "expected to stop within one buffer past the ${ONE_KIB} byte limit, read ${stream.bytesRead}",
            stream.bytesRead <= ONE_KIB + READER_BUFFER_SIZE
        )
    }

    /**
     * Reports [available] as zero while yielding far more data. A provider that exposes only its
     * local buffer behaves this way, so an availability-based size check sees 0 and lets the whole
     * document through.
     */
    private class LyingStream(
        private val totalBytes: Int
    ) : InputStream() {

        var bytesRead: Int = 0
            private set

        private var remaining = totalBytes

        override fun available(): Int = DECEIVED_AVAILABLE

        override fun read(): Int {
            if (remaining == 0) {
                return -1
            }
            remaining--
            bytesRead++
            return 0
        }

        override fun read(
            b: ByteArray,
            off: Int,
            len: Int
        ): Int {
            if (remaining == 0) {
                return -1
            }
            val read = minOf(len, remaining)
            remaining -= read
            bytesRead += read
            return read
        }
    }

    private companion object {

        const val PATH = "content://example/file"

        const val ONE_KIB = 1_024

        const val TEN_MEBIBYTES = 10 * 1024 * 1024

        const val READER_BUFFER_SIZE = 1_024

        const val DECEIVED_AVAILABLE = 0

    }

}
