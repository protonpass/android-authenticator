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

import org.junit.Assert.assertEquals
import org.junit.Test

class ZxingCppQrDecoderTest {

    @Test
    fun decodesTypicalPhonePhotosAtFullResolution() {
        assertEquals(1, ZxingCppQrDecoder.calculateSampleSize(sourceLongSide = 166))
        assertEquals(1, ZxingCppQrDecoder.calculateSampleSize(sourceLongSide = 4032))
        assertEquals(1, ZxingCppQrDecoder.calculateSampleSize(sourceLongSide = 4096))
    }

    @Test
    fun subsamplesLargerPhotosUntilTheyFitTheMaximumLongSide() {
        assertEquals(2, ZxingCppQrDecoder.calculateSampleSize(sourceLongSide = 4097))
        assertEquals(2, ZxingCppQrDecoder.calculateSampleSize(sourceLongSide = 8160))
        assertEquals(4, ZxingCppQrDecoder.calculateSampleSize(sourceLongSide = 12_000))
    }

}
