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

package proton.android.authenticator.shared.common.scanners

import android.content.ContentResolver
import android.net.Uri
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.ByteArrayInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import proton.android.authenticator.commonrust.QrCodeScannerInterface
import proton.android.authenticator.shared.common.domain.dispatchers.AppDispatchers
import proton.android.authenticator.shared.common.domain.scanners.QrScanResult

class RustQrScannerTest {

    private val contentResolver = mockk<ContentResolver>()
    private val uri = mockk<Uri>()
    private val zxingCppQrDecoder = mockk<ZxingCppQrDecoder> {
        every { decode(any()) } returns null
    }
    private val qrCodeScanner = mockk<QrCodeScannerInterface>()
    private val qrScanRetryImages = mockk<QrScanRetryImages>()

    private val scanner = RustQrScanner(
        appDispatchers = object : AppDispatchers {
            override val main = Dispatchers.Unconfined
            override val default = Dispatchers.Unconfined
            override val io = Dispatchers.Unconfined
        },
        contentResolver = contentResolver,
        zxingCppQrDecoder = zxingCppQrDecoder,
        qrCodeScanner = qrCodeScanner,
        qrScanRetryImages = qrScanRetryImages
    )

    @Test
    fun decodesTheQrCodeOfAReadableImage() {
        every { contentResolver.openInputStream(uri) } returns ByteArrayInputStream(PNG_BYTES)
        every { qrCodeScanner.scanQrCode(any()) } returns DECODED_URI

        val result = runBlocking { scanner.scan(uri) }

        assertEquals(QrScanResult.Decoded(DECODED_URI), result)
    }

    @Test
    fun reportsReadErrorAndStopsReadingWhenTheImageExceedsTheSizeCap() {
        val endlessStream = object : InputStream() {
            var bytesServed = 0L

            override fun read(): Int = 0.also { bytesServed++ }

            override fun read(
                b: ByteArray,
                off: Int,
                len: Int
            ): Int = len.also { bytesServed += it }
        }
        every { contentResolver.openInputStream(uri) } returns endlessStream

        val result = runBlocking { scanner.scan(uri) }

        assertEquals(QrScanResult.ReadError("ImageTooLarge"), result)
        assertTrue(endlessStream.bytesServed <= 21L * 1024 * 1024)
        verify(exactly = 0) { qrCodeScanner.scanQrCode(any()) }
    }

    @Test
    fun reportsNotFoundWhenTheImageContainsNoQrCode() {
        every { contentResolver.openInputStream(uri) } returns ByteArrayInputStream(PNG_BYTES)
        every { qrCodeScanner.scanQrCode(any()) } returns null
        every { qrScanRetryImages.from(any()) } returns emptySequence()

        val result = runBlocking { scanner.scan(uri) }

        assertEquals(QrScanResult.NotFound, result)
    }

    @Test
    fun prefersZxingCppOverTheRustDecoder() {
        every { zxingCppQrDecoder.decode(PNG_BYTES) } returns DECODED_URI

        val result = runBlocking { scanner.scan(PNG_BYTES) }

        assertEquals(QrScanResult.Decoded(DECODED_URI), result)
        verify(exactly = 0) { qrCodeScanner.scanQrCode(any()) }
        verify(exactly = 0) { qrScanRetryImages.from(any()) }
    }

    @Test
    fun fallsBackToTheRustDecoderWhenZxingCppFindsNothing() {
        every { qrCodeScanner.scanQrCode(PNG_BYTES) } returns DECODED_URI

        val result = runBlocking { scanner.scan(PNG_BYTES) }

        assertEquals(QrScanResult.Decoded(DECODED_URI), result)
        verify(exactly = 1) { zxingCppQrDecoder.decode(PNG_BYTES) }
    }

    @Test
    fun fallsBackToTheRustDecoderWhenZxingCppThrows() {
        every { zxingCppQrDecoder.decode(PNG_BYTES) } throws IllegalArgumentException("unsupported bitmap")
        every { qrCodeScanner.scanQrCode(PNG_BYTES) } returns DECODED_URI

        val result = runBlocking { scanner.scan(PNG_BYTES) }

        assertEquals(QrScanResult.Decoded(DECODED_URI), result)
    }

    @Test
    fun doesNotBuildRetryImagesWhenTheOriginalImageDecodes() {
        every { qrCodeScanner.scanQrCode(PNG_BYTES) } returns DECODED_URI

        val result = runBlocking { scanner.scan(PNG_BYTES) }

        assertEquals(QrScanResult.Decoded(DECODED_URI), result)
        verify(exactly = 0) { qrScanRetryImages.from(any()) }
    }

    @Test
    fun decodesTheFirstRetryImageThatContainsAQrCode() {
        every { qrCodeScanner.scanQrCode(PNG_BYTES) } returns null
        every { qrCodeScanner.scanQrCode(RETRY_BYTES_1) } returns null
        every { qrCodeScanner.scanQrCode(RETRY_BYTES_2) } returns DECODED_URI
        every { qrScanRetryImages.from(PNG_BYTES) } returns sequenceOf(RETRY_BYTES_1, RETRY_BYTES_2, RETRY_BYTES_3)

        val result = runBlocking { scanner.scan(PNG_BYTES) }

        assertEquals(QrScanResult.Decoded(DECODED_URI), result)
        verify(exactly = 0) { qrCodeScanner.scanQrCode(RETRY_BYTES_3) }
    }

    @Test
    fun reportsNotFoundWhenNoRetryImageContainsAQrCode() {
        every { qrCodeScanner.scanQrCode(any()) } returns null
        every { qrScanRetryImages.from(PNG_BYTES) } returns sequenceOf(RETRY_BYTES_1, RETRY_BYTES_2)

        val result = runBlocking { scanner.scan(PNG_BYTES) }

        assertEquals(QrScanResult.NotFound, result)
    }

    @Test
    fun reportsNotFoundWhenTheImageCannotBeDecodedForRetries() {
        every { qrCodeScanner.scanQrCode(PNG_BYTES) } returns null
        every { qrScanRetryImages.from(PNG_BYTES) } returns emptySequence()

        val result = runBlocking { scanner.scan(PNG_BYTES) }

        assertEquals(QrScanResult.NotFound, result)
    }

    @Test
    fun reportsReadErrorWhenAccessToTheImageWasLost() {
        every { contentResolver.openInputStream(uri) } throws
            SecurityException("com.android.providers.media has no access to the content uri")

        val result = runBlocking { scanner.scan(uri) }

        assertEquals(QrScanResult.ReadError(cause = "SecurityException"), result)
    }

    @Test
    fun reportsReadErrorWhenTheImageCannotBeRead() {
        every { contentResolver.openInputStream(uri) } throws IOException("read failed")

        val result = runBlocking { scanner.scan(uri) }

        assertEquals(QrScanResult.ReadError(cause = "IOException"), result)
    }

    @Test
    fun reportsReadErrorWhenTheImageIsMissing() {
        every { contentResolver.openInputStream(uri) } throws FileNotFoundException("gone")

        val result = runBlocking { scanner.scan(uri) }

        assertEquals(QrScanResult.ReadError(cause = "FileNotFoundException"), result)
    }

    @Test
    fun reportsReadErrorWhenTheResolverOpensNothing() {
        every { contentResolver.openInputStream(uri) } returns null

        val result = runBlocking { scanner.scan(uri) }

        assertEquals(QrScanResult.ReadError(cause = "MissingImageContent"), result)
    }

    @Test
    fun decodesProvidedBytes() {
        every { qrCodeScanner.scanQrCode(any()) } returns DECODED_URI

        val result = runBlocking { scanner.scan(bytes = PNG_BYTES) }

        assertEquals(QrScanResult.Decoded(DECODED_URI), result)
    }

    @Test
    fun reportsNotFoundForBytesWithoutQrCode() {
        every { qrCodeScanner.scanQrCode(any()) } returns null
        every { qrScanRetryImages.from(any()) } returns emptySequence()

        val result = runBlocking { scanner.scan(bytes = PNG_BYTES) }

        assertEquals(QrScanResult.NotFound, result)
    }

    private companion object {

        val PNG_BYTES: ByteArray = byteArrayOf(1, 2, 3, 4)

        val RETRY_BYTES_1: ByteArray = byteArrayOf(5)

        val RETRY_BYTES_2: ByteArray = byteArrayOf(6)

        val RETRY_BYTES_3: ByteArray = byteArrayOf(7)

        const val DECODED_URI = "otpauth://totp/Proton:alice?secret=JBSWY3DP"

    }

}
