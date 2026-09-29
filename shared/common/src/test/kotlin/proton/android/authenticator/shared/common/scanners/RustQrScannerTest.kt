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
import java.io.ByteArrayInputStream
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import proton.android.authenticator.commonrust.QrCodeScannerInterface
import proton.android.authenticator.shared.common.domain.dispatchers.AppDispatchers

class RustQrScannerTest {

    private val contentResolver = mockk<ContentResolver>()
    private val uri = mockk<Uri>()
    private val qrCodeScanner = mockk<QrCodeScannerInterface>()

    private val scanner = RustQrScanner(
        appDispatchers = object : AppDispatchers {
            override val main = Dispatchers.Unconfined
            override val default = Dispatchers.Unconfined
            override val io = Dispatchers.Unconfined
        },
        contentResolver = contentResolver,
        qrCodeScanner = qrCodeScanner
    )

    @Test
    fun decodesTheQrCodeOfAReadableImage() {
        every { contentResolver.openInputStream(uri) } returns ByteArrayInputStream(PNG_BYTES)
        every { qrCodeScanner.scanQrCode(any()) } returns DECODED_URI

        val result = runBlocking { scanner.scan(uri) }

        assertEquals(DECODED_URI, result)
    }

    @Test
    fun returnsNullWhenAccessToTheImageWasLost() {
        every { contentResolver.openInputStream(uri) } throws
            SecurityException("com.android.providers.media has no access to the content uri")

        val result = runBlocking { scanner.scan(uri) }

        assertNull(result)
    }

    @Test
    fun returnsNullWhenTheImageCannotBeRead() {
        every { contentResolver.openInputStream(uri) } throws IOException("read failed")

        val result = runBlocking { scanner.scan(uri) }

        assertNull(result)
    }

    @Test
    fun returnsNullWhenTheImageIsMissing() {
        every { contentResolver.openInputStream(uri) } throws FileNotFoundException("gone")

        val result = runBlocking { scanner.scan(uri) }

        assertNull(result)
    }

    @Test
    fun returnsNullWhenTheResolverOpensNothing() {
        every { contentResolver.openInputStream(uri) } returns null

        val result = runBlocking { scanner.scan(uri) }

        assertNull(result)
    }

    private companion object {

        val PNG_BYTES: ByteArray = byteArrayOf(1, 2, 3, 4)

        const val DECODED_URI = "otpauth://totp/Proton:alice?secret=JBSWY3DP"

    }

}
