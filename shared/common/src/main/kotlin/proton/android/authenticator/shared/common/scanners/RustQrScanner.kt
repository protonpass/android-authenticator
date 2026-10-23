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
            contentResolver.openInputStream(uri)?.use(InputStream::readBytes)
        }.fold(
            onSuccess = { imageByteArray ->
                when (imageByteArray) {
                    null -> QrScanResult.ReadError(cause = MISSING_IMAGE_CONTENT)
                    else -> scan(bytes = imageByteArray)
                }
            },
            onFailure = { error ->
                AuthenticatorLogger.w(TAG, error, "There was an error while reading the QR code image")

                QrScanResult.ReadError(cause = error.javaClass.simpleName)
            }
        )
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

    }

}
