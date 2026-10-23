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

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import javax.inject.Inject
import kotlin.math.max
import zxingcpp.BarcodeReader

/**
 * Decodes QR codes with zxing-cpp, which reads photos of screens, close-ups and perspective
 * shots that the Rust decoder misses.
 *
 * Large photos are subsampled while decoding so a 50 MP image doesn't need a full-size
 * bitmap; zxing-cpp downscales internally anyway.
 */
internal class ZxingCppQrDecoder @Inject constructor() {

    private val barcodeReader = BarcodeReader(
        BarcodeReader.Options(
            formats = setOf(BarcodeReader.Format.QR_CODE),
            tryHarder = true,
            tryRotate = true,
            tryInvert = true,
            tryDownscale = true,
            textMode = BarcodeReader.TextMode.PLAIN
        )
    )

    fun decode(bytes: ByteArray): String? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateSampleSize(max(bounds.outWidth, bounds.outHeight))
            // zxing-cpp reads 8-bit bitmaps, while 16-bit PNGs would otherwise decode to RGBA_F16.
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            ?.let { bitmap ->
                try {
                    barcodeReader.read(bitmap).firstNotNullOfOrNull { result -> result.text }
                } finally {
                    bitmap.recycle()
                }
            }
    }

    internal companion object {

        internal const val MAX_DECODED_LONG_SIDE = 4096

        // Smallest power of two that brings the decoded long side down to MAX_DECODED_LONG_SIDE,
        // so 12 MP photos are decoded at full resolution and 50 MP ones at half.
        internal fun calculateSampleSize(sourceLongSide: Int): Int {
            var sampleSize = 1

            while (sourceLongSide / sampleSize > MAX_DECODED_LONG_SIDE) {
                sampleSize *= 2
            }

            return sampleSize
        }

    }

}
