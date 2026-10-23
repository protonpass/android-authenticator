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
import android.graphics.Canvas
import android.graphics.Color
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Builds alternative versions of an image for a second decoding attempt when the original
 * contains no QR code the decoder can locate.
 *
 * Every version gets a white border, because the decoder needs a quiet zone around the
 * code and tightly cropped photos or screenshots often lack one. Each version is also scaled
 * to a different long side, because large camera photos have more pixels than the
 * decoder handles well. Versions are built lazily, so a later one is only produced if the
 * previous one failed.
 */
internal class QrScanRetryImages @Inject constructor() {

    fun from(bytes: ByteArray): Sequence<ByteArray> {
        val source = decode(bytes) ?: return emptySequence()
        val sourceLongSide = max(source.width, source.height)

        return RETRY_LONG_SIDES
            .map { longSide -> minOf(longSide, sourceLongSide) }
            .distinct()
            .asSequence()
            .map { longSide -> source.scaledTo(longSide).withQuietZone().toPngBytes() }
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateSampleSize(max(bounds.outWidth, bounds.outHeight))
        }

        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun Bitmap.scaledTo(longSide: Int): Bitmap {
        val currentLongSide = max(width, height)
        if (longSide == currentLongSide) return this

        val scale = longSide.toFloat() / currentLongSide

        return Bitmap.createScaledBitmap(
            this,
            (width * scale).roundToInt().coerceAtLeast(1),
            (height * scale).roundToInt().coerceAtLeast(1),
            true
        )
    }

    private fun Bitmap.withQuietZone(): Bitmap {
        val border = (max(width, height) * QUIET_ZONE_RATIO).roundToInt()

        return Bitmap.createBitmap(width + border * 2, height + border * 2, Bitmap.Config.ARGB_8888)
            .also { padded ->
                Canvas(padded).apply {
                    drawColor(Color.WHITE)
                    drawBitmap(this@withQuietZone, border.toFloat(), border.toFloat(), null)
                }
            }
    }

    private fun Bitmap.toPngBytes(): ByteArray = ByteArrayOutputStream()
        .also { stream -> compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, stream) }
        .toByteArray()

    internal companion object {

        internal val RETRY_LONG_SIDES = listOf(1600, 800)

        internal const val QUIET_ZONE_RATIO = 0.15f

        private const val PNG_QUALITY = 100

        // Largest power of two that keeps the decoded long side at or above the biggest
        // retry size, so 12 MP photos are not decoded at full resolution.
        internal fun calculateSampleSize(sourceLongSide: Int): Int {
            val maxRetryLongSide = RETRY_LONG_SIDES.max()
            var sampleSize = 1

            while (sourceLongSide / (sampleSize * 2) >= maxRetryLongSide) {
                sampleSize *= 2
            }

            return sampleSize
        }

    }

}
