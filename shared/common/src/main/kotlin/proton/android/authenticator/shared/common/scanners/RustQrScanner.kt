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

package proton.android.authenticator.shared.common.scanners

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.withContext
import proton.android.authenticator.commonrust.QrCodeScannerInterface
import proton.android.authenticator.shared.common.domain.dispatchers.AppDispatchers
import proton.android.authenticator.shared.common.domain.scanners.QrScanResult
import proton.android.authenticator.shared.common.domain.scanners.QrScanner
import proton.android.authenticator.shared.common.logs.AuthenticatorLogger
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject

internal class RustQrScanner @Inject constructor(
    private val appDispatchers: AppDispatchers,
    private val contentResolver: ContentResolver,
    private val zxingCppQrDecoder: ZxingCppQrDecoder,
    private val qrCodeScanner: QrCodeScannerInterface,
    private val qrScanRetryImages: QrScanRetryImages
) : QrScanner {

    override suspend fun scan(uri: Uri): QrScanResult = withContext(appDispatchers.io) {
        runCatching {
            contentResolver.openInputStream(uri)?.use(::readLimited)
        }.fold(
            onSuccess = { imageByteArray ->
                when (imageByteArray) {
                    null -> QrScanResult.ReadError(cause = MISSING_IMAGE_CONTENT)
                    else -> scan(bytes = imageByteArray)
                }
            },
            onFailure = { error ->
                AuthenticatorLogger.w(TAG, error, "There was an error while reading the QR code image")

                QrScanResult.ReadError(
                    cause = when (error) {
                        is ImageTooLargeException -> IMAGE_TOO_LARGE
                        else -> error.javaClass.simpleName
                    }
                )
            }
        )
    }

    private fun readLimited(inputStream: InputStream): ByteArray {
        val outputStream = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_SIZE)
        var total = 0
        while (true) {
            val bytesRead = inputStream.read(buffer)
            if (bytesRead == -1) {
                break
            }
            total += bytesRead
            if (total > MAX_IMAGE_SIZE_BYTES) {
                throw ImageTooLargeException()
            }
            outputStream.write(buffer, 0, bytesRead)
        }
        return outputStream.toByteArray()
    }

    override suspend fun scan(bytes: ByteArray): QrScanResult = withContext(appDispatchers.default) {
        (
            scanWithZxingCpp(bytes)
                ?: qrCodeScanner.scanQrCode(image = bytes)
                    ?.also { AuthenticatorLogger.i(TAG, "Decoded QR code with the Rust decoder fallback") }
                ?: scanRetryImages(bytes)
            )
            ?.let(QrScanResult::Decoded)
            ?: QrScanResult.NotFound
    }

    // A zxing-cpp failure must not skip the Rust decoder fallback.
    private fun scanWithZxingCpp(bytes: ByteArray): String? = try {
        zxingCppQrDecoder.decode(bytes)
    } catch (error: IllegalArgumentException) {
        logZxingCppFailure(error)
    } catch (error: IllegalStateException) {
        logZxingCppFailure(error)
    }

    private fun logZxingCppFailure(error: RuntimeException): String? {
        AuthenticatorLogger.w(TAG, "zxing-cpp failed to decode the QR code")
        AuthenticatorLogger.w(TAG, error)

        return null
    }

    private fun scanRetryImages(bytes: ByteArray): String? = qrScanRetryImages.from(bytes)
        .withIndex()
        .firstNotNullOfOrNull { (index, retryImage) ->
            qrCodeScanner.scanQrCode(image = retryImage)
                ?.also { AuthenticatorLogger.i(TAG, "Decoded QR code on retry image ${index + 1}") }
        }

    private companion object {

        private const val TAG = "RustQrScanner"

        private const val MISSING_IMAGE_CONTENT = "MissingImageContent"

        private const val IMAGE_TOO_LARGE = "ImageTooLarge"

        private const val BUFFER_SIZE = 8 * 1024

        private const val MAX_IMAGE_SIZE_BYTES = 20 * 1024 * 1024

    }

}

private class ImageTooLargeException : IOException("QR code image exceeds the maximum allowed size")
