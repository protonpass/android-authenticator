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
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.camera.core.ImageProxy
import androidx.test.platform.app.InstrumentationRegistry
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt
import org.junit.Assume.assumeTrue
import org.junit.Test
import zxingcpp.BarcodeReader

/**
 * Report-only: feeds the external corpus to the camera decoders as rotated 640 px luminance frames
 * (a fake [ImageProxy] with a direct Y plane, a sideways image and a centred crop in buffer
 * coordinates). The proxy reports rotation 0 like the analyzer's wrapper does: with rotation 90
 * (`qrFrameRotation=90`) zxing-cpp 3.1.1 hangs on boofcv-damaged/image035 (384x640), with or without
 * `tryDownscale`. Downscaling is off unless `qrFrameDownscale=true`.
 * Results are logged with the `QrCorpus` tag.
 */
class CameraFrameCorpusTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private val zxingCppReader = BarcodeReader(
        BarcodeReader.Options(
            formats = setOf(BarcodeReader.Format.QR_CODE),
            tryHarder = true,
            tryInvert = true,
            tryDownscale = InstrumentationRegistry.getArguments().getString("qrFrameDownscale") == "true",
            textMode = BarcodeReader.TextMode.PLAIN
        )
    )

    private val zxingJavaReader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to arrayListOf(BarcodeFormat.QR_CODE),
                DecodeHintType.TRY_HARDER to true,
                DecodeHintType.ALSO_INVERTED to true
            )
        )
    }

    @Test
    fun scansTheExternalCorpusAsCameraFrames() {
        val rootDir = InstrumentationRegistry.getArguments()
            .getString("qrCorpusExternalDir", "/data/local/tmp/qr-corpus-external")
        val onlyFile = InstrumentationRegistry.getArguments().getString("qrFrameOnly")
        val groups = listShellDir(rootDir)
        assumeTrue("No external QR corpus at $rootDir", groups.isNotEmpty())

        var errors = 0
        val perGroup = sortedMapOf<String, IntArray>()

        groups.forEach { group ->
            val row = perGroup.getOrPut(group) { IntArray(COLUMNS) }
            listShellDir("$rootDir/$group")
                .filterNot { fileName -> fileName.endsWith(".expected") }
                .filter { fileName -> onlyFile == null || "$group/$fileName" == onlyFile }
                .forEach { fileName ->
                    row[0]++
                    val startedAt = System.nanoTime()
                    val frame = runCatching { toFrame(readShellFile("$rootDir/$group/$fileName")) }
                        .getOrNull() ?: return@forEach
                    val framedAt = System.nanoTime()
                    Log.d(TAG, "frame-start $group/$fileName ${frame.width}x${frame.height} crop=${frame.crop}")
                    val cpp = try {
                        decodeWithZxingCpp(frame)
                    } catch (exception: RuntimeException) {
                        errors++
                        Log.w(TAG, "camera-frame zxing-cpp crashed on $group/$fileName", exception)
                        null
                    }
                    val cppAt = System.nanoTime()
                    Log.d(TAG, "frame-cpp-done $group/$fileName ${cpp != null}")
                    val java = decodeWithZxingJava(frame)
                    Log.d(
                        TAG,
                        "frame $group/$fileName ${frame.width}x${frame.height} load=${(framedAt - startedAt) / MILLI}ms " +
                            "cpp=${cpp != null}/${(cppAt - framedAt) / MILLI}ms java=${java != null}/${(System.nanoTime() - cppAt) / MILLI}ms"
                    )

                    if (cpp != null) row[1]++
                    if (java != null) row[2]++
                    if (cpp != null || java != null) row[3]++
                }
        }

        perGroup.forEach { (group, row) ->
            Log.i(TAG, "frames $group: files=${row[0]} cpp=${row[1]} java=${row[2]} cpp>java=${row[3]}")
        }
        val totals = (1 until COLUMNS).map { column -> perGroup.values.sumOf { row -> row[column] } }
        Log.i(TAG, "frames TOTAL: files=${perGroup.values.sumOf { row -> row[0] }} cpp=${totals[0]} java=${totals[1]} cpp>java=${totals[2]} err=$errors")
    }

    private class Frame(val luminance: ByteArray, val width: Int, val height: Int, val crop: Rect)

    // The image is rotated by -90, as in the buffer of a portrait phone.
    private fun toFrame(bytes: ByteArray): Frame? {
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val scale = CAMERA_ANALYSIS_LONG_SIDE.toFloat() / max(decoded.width, decoded.height)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).roundToInt().coerceAtLeast(1),
                (decoded.height * scale).roundToInt().coerceAtLeast(1),
                true
            ).also { decoded.recycle() }
        } else {
            decoded
        }
        val degrees = InstrumentationRegistry.getArguments().getString("qrFrameDegrees")?.toFloat() ?: -90f
        val rotated = Bitmap.createBitmap(
            scaled, 0, 0, scaled.width, scaled.height, Matrix().apply { postRotate(degrees) }, true
        )
        val pixels = IntArray(rotated.width * rotated.height)
            .also { rotated.getPixels(it, 0, rotated.width, 0, 0, rotated.width, rotated.height) }
        val luminance = ByteArray(pixels.size) { index ->
            val pixel = pixels[index]
            (((pixel shr 16 and 0xFF) * 299 + (pixel shr 8 and 0xFF) * 587 + (pixel and 0xFF) * 114) / 1000).toByte()
        }
        val marginX = rotated.width * CROP_MARGIN
        val marginY = rotated.height * CROP_MARGIN

        return Frame(
            luminance = luminance,
            width = rotated.width,
            height = rotated.height,
            crop = Rect(marginX.toInt(), marginY.toInt(), (rotated.width - marginX).toInt(), (rotated.height - marginY).toInt())
        ).also {
            scaled.recycle()
            rotated.recycle()
        }
    }

    private fun decodeWithZxingCpp(frame: Frame): String? {
        val buffer = ByteBuffer.allocateDirect(frame.luminance.size).put(frame.luminance).also { it.rewind() }
        val plane = Proxy.newProxyInstance(
            javaClass.classLoader, arrayOf(ImageProxy.PlaneProxy::class.java)
        ) { _, method, _ ->
            when (method.name) {
                "getBuffer" -> buffer
                "getRowStride" -> frame.width
                "getPixelStride" -> 1
                else -> error("Unexpected PlaneProxy.${method.name}")
            }
        } as ImageProxy.PlaneProxy
        val info = Proxy.newProxyInstance(
            javaClass.classLoader, arrayOf(androidx.camera.core.ImageInfo::class.java)
        ) { _, method, _ ->
            when (method.name) {
                "getRotationDegrees" -> InstrumentationRegistry.getArguments().getString("qrFrameRotation")?.toInt() ?: ROTATION_DEGREES
                else -> error("Unexpected ImageInfo.${method.name}")
            }
        } as androidx.camera.core.ImageInfo
        var cropRect = Rect(0, 0, frame.width, frame.height)
        val image = Proxy.newProxyInstance(
            javaClass.classLoader, arrayOf(ImageProxy::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getFormat" -> ImageFormat.YUV_420_888
                "getWidth" -> frame.width
                "getHeight" -> frame.height
                "getPlanes" -> arrayOf(plane)
                "getImageInfo" -> info
                "getCropRect" -> cropRect
                "setCropRect" -> { cropRect = args[0] as Rect; null }
                "close" -> null
                else -> error("Unexpected ImageProxy.${method.name}")
            }
        } as ImageProxy
        image.setCropRect(frame.crop)

        return zxingCppReader.read(image).firstNotNullOfOrNull { result -> result.text }
    }

    // Same passes as QrCodeAnalyzer.tryDecode, on the same crop.
    private fun decodeWithZxingJava(frame: Frame): String? {
        val source = PlanarYUVLuminanceSource(
            frame.luminance, frame.width, frame.height,
            frame.crop.left, frame.crop.top, frame.crop.width(), frame.crop.height(), false
        )
        try {
            try {
                return zxingJavaReader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
            } catch (_: ReaderException) {
            }
            return try {
                zxingJavaReader.decodeWithState(BinaryBitmap(GlobalHistogramBinarizer(source))).text
            } catch (_: ReaderException) {
                null
            }
        } finally {
            zxingJavaReader.reset()
        }
    }

    private fun listShellDir(path: String): List<String> = runShellCommand("ls $path")
        .decodeToString()
        .lines()
        .map(String::trim)
        .filter { line -> line.isNotEmpty() && !line.startsWith("ls:") }
        .sorted()

    private fun readShellFile(path: String): ByteArray = runShellCommand("cat $path")

    private fun runShellCommand(command: String): ByteArray = instrumentation.uiAutomation
        .executeShellCommand(command)
        .let(ParcelFileDescriptor::AutoCloseInputStream)
        .use { input -> input.readBytes() }

    private companion object {

        private const val TAG = "QrCorpus"
        private const val CAMERA_ANALYSIS_LONG_SIDE = 640
        private const val ROTATION_DEGREES = 0
        private const val CROP_MARGIN = 0.05f
        private const val COLUMNS = 4
        private const val MILLI = 1_000_000L

    }

}
