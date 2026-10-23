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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import proton.android.authenticator.commonrust.QrCodeScanner
import proton.android.authenticator.shared.common.dispatchers.AppDispatchersImpl
import proton.android.authenticator.shared.common.domain.scanners.QrScanResult

/**
 * Runs QR images through several decoders and prints per-file and per-group comparison tables
 * to logcat (tag [TAG]) and per-file TSV reports to the test app's external files dir:
 * - `rxing`: the Rust decoder alone, on the original image.
 * - `gallery`: the production gallery path, [RustQrScanner.scan] with a file [Uri]: zxing-cpp,
 *   then `rxing`, then `rxing` on padded and rescaled copies of the image.
 * - `zxing-cpp`: [ZxingCppQrDecoder] alone.
 * - `cpp>rxing`: zxing-cpp, falling back to `rxing` when it finds nothing. Derived from the two
 *   columns above, its time is the sum of both attempts when zxing-cpp fails.
 * - `java`: ZXing Java with the camera analyzer's hints and binarizer order, on the full image.
 * - `java-640`: the same on the image scaled to the camera's analysis resolution. The camera
 *   also crops to its scan window, which gallery images can't reproduce.
 *
 * Only the `gallery` column can fail a test, the others are report-only.
 *
 * [scansTheBundledQrCorpus] generates its own images: a QR code with a fake `example.com`
 * payload, degraded with perspective warp, blur and washed-out contrast using a fixed seed.
 * No file the Rust decoder reads may stop decoding, and no decoder may return a wrong payload.
 * Real photos are only covered by the external corpus below.
 *
 * [scansTheExternalQrCorpus] is report-only and uses public datasets that are not committed,
 * pushed to the device with one subdirectory per group:
 * `adb push <corpus> /data/local/tmp/qr-corpus-external`. A `<image>.expected` file next to an
 * image holds its expected payload. The location can be changed with the `qrCorpusExternalDir`
 * instrumentation argument, and the test is skipped when the directory is missing.
 */
@RunWith(AndroidJUnit4::class)
class RustQrScannerCorpusTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private val context: Context = instrumentation.context

    private val rustDecoder = QrCodeScanner()

    private val zxingCppDecoder = ZxingCppQrDecoder()

    private val scanner = RustQrScanner(
        appDispatchers = AppDispatchersImpl(),
        contentResolver = context.contentResolver,
        zxingCppQrDecoder = zxingCppDecoder,
        qrCodeScanner = rustDecoder,
        qrScanRetryImages = QrScanRetryImages()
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
    fun scansTheBundledQrCorpus() {
        val results = generateSyntheticCorpus().map { (name, bytes) ->
            scanFile(group = SYNTHETIC_GROUP, path = "$SYNTHETIC_GROUP/$name.png", bytes = bytes, expected = SYNTHETIC_PAYLOAD)
                .let { result -> result.copy(isExpected = result.isSyntheticResultExpected()) }
        }

        report(name = "bundled", results = results, logEveryFile = true)

        val unexpected = results.filterNot(ScanResult::isExpected)
        assertTrue(
            "Unexpected results: ${unexpected.joinToString { result -> result.path }}",
            unexpected.isEmpty()
        )
    }

    @Test
    fun scansTheExternalQrCorpus() {
        val rootDir = InstrumentationRegistry.getArguments()
            .getString(EXTERNAL_DIR_ARGUMENT, DEFAULT_EXTERNAL_DIR)
        val groups = listShellDir(rootDir)
        assumeTrue("No external QR corpus at $rootDir", groups.isNotEmpty())

        val results = groups.flatMap { group ->
            val fileNames = listShellDir("$rootDir/$group")

            fileNames
                .filterNot { fileName -> fileName.endsWith(EXPECTED_SUFFIX) }
                .map { fileName ->
                    val expected = "$fileName$EXPECTED_SUFFIX"
                        .takeIf { expectedName -> expectedName in fileNames }
                        ?.let { expectedName -> readShellFile("$rootDir/$group/$expectedName").decodeToString() }

                    scanFile(
                        group = group,
                        path = "$group/$fileName",
                        bytes = readShellFile("$rootDir/$group/$fileName"),
                        expected = expected
                    )
                }
        }

        report(name = "external", results = results, logEveryFile = true)
    }

    private fun scanFile(group: String, path: String, bytes: ByteArray, expected: String?): ScanResult {
        val file = File(context.cacheDir, "$CORPUS_DIR/$path").apply {
            parentFile?.mkdirs()
            writeBytes(bytes)
        }

        return ScanResult(
            group = group,
            path = path,
            expected = expected,
            rxing = measure { rustDecoder.scanQrCode(image = bytes) },
            gallery = measure { runBlocking { (scanner.scan(Uri.fromFile(file)) as? QrScanResult.Decoded)?.value } },
            zxingCpp = measure { zxingCppDecoder.decode(bytes) },
            zxingJava = measure { scanWithZxingJava(bytes, maxLongSide = null) },
            zxingJavaCamera = measure { scanWithZxingJava(bytes, maxLongSide = CAMERA_ANALYSIS_LONG_SIDE) }
        ).also { file.delete() }
    }

    private fun scanWithZxingJava(bytes: ByteArray, maxLongSide: Int?): String? {
        val source = decodeBitmap(bytes)?.let { bitmap ->
            maxLongSide?.let { longSide -> bitmap.scaledDownTo(longSide) } ?: bitmap
        } ?: return null
        val pixels = IntArray(source.width * source.height)
            .also { pixels -> source.getPixels(pixels, 0, source.width, 0, 0, source.width, source.height) }

        return RGBLuminanceSource(source.width, source.height, pixels)
            .also { source.recycle() }
            .let(::decodeLikeQrCodeAnalyzer)
    }

    // Same passes as QrCodeAnalyzer.tryDecode.
    private fun decodeLikeQrCodeAnalyzer(source: LuminanceSource): String? {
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

    private fun decodeBitmap(bytes: ByteArray): Bitmap? = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)

    private fun Bitmap.scaledDownTo(longSide: Int): Bitmap {
        val scale = longSide.toFloat() / max(width, height)
        if (scale >= 1f) return this

        return Bitmap.createScaledBitmap(
            this,
            (width * scale).roundToInt().coerceAtLeast(1),
            (height * scale).roundToInt().coerceAtLeast(1),
            true
        ).also { recycle() }
    }

    // Decoder crashes are reported as ERR instead of aborting the whole run.
    private fun measure(block: () -> String?): Decode {
        val startedAt = System.nanoTime()
        val (payload, error) = try {
            block() to null
        } catch (exception: RuntimeException) {
            Log.w(TAG, "Decoder crashed", exception)
            null to exception
        }

        return Decode(
            payload = payload,
            millis = (System.nanoTime() - startedAt) / NANOS_PER_MILLI,
            hasCrashed = error != null
        )
    }

    private fun listShellDir(path: String): List<String> = runShellCommand("ls $path")
        .decodeToString()
        .lines()
        .map(String::trim)
        .filter { line -> line.isNotEmpty() && !line.startsWith("ls:") }
        .sorted()

    private fun readShellFile(path: String): ByteArray = runShellCommand("cat $path")

    // The instrumentation shell can read /data/local/tmp, which the test app itself cannot.
    private fun runShellCommand(command: String): ByteArray = instrumentation.uiAutomation
        .executeShellCommand(command)
        .let(ParcelFileDescriptor::AutoCloseInputStream)
        .use { input -> input.readBytes() }

    private fun report(name: String, results: List<ScanResult>, logEveryFile: Boolean) {
        val fileRows = results.map { result ->
            listOf(
                result.path,
                result.outcome(result.rxing),
                "${result.rxing.millis}ms",
                result.outcome(result.gallery),
                "${result.gallery.millis}ms",
                result.outcome(result.zxingCpp),
                "${result.zxingCpp.millis}ms",
                result.outcome(result.cppThenRxing),
                result.outcome(result.zxingJava),
                "${result.zxingJava.millis}ms",
                result.outcome(result.zxingJavaCamera),
                result.change(),
                listOfNotNull(result.gallery.payload, result.zxingCpp.payload, result.zxingJava.payload)
                    .distinct()
                    .joinToString(separator = " | ") { payload ->
                        payload.replace(Regex("\\s+"), " ").take(PAYLOAD_PREVIEW_LENGTH)
                    }
            )
        }
        val groupRows = results.groupBy(ScanResult::group).map { (group, groupResults) ->
            summaryRow(label = group, results = groupResults)
        }

        log(
            header = listOf(
                "file", "rxing", "time", "gallery", "time", "zxing-cpp", "time", "cpp>rxing",
                "java", "time", "java-640", "change", "payload"
            ),
            rows = if (logEveryFile) {
                fileRows
            } else {
                fileRows.filterIndexed { index, _ -> results[index].change().isNotEmpty() }
            }
        )
        log(
            header = listOf(
                "group", "files", "rxing", "gallery", "zxing-cpp", "cpp>rxing", "java", "java-640",
                "avg rxing/gallery/cpp/java/java-640", "wrong", "err"
            ),
            rows = groupRows + listOf(summaryRow(label = "TOTAL", results = results))
        )

        context.getExternalFilesDir(null)?.let { dir ->
            File(dir, "qr-corpus-$name-report.tsv").writeText(
                fileRows.joinToString(separator = "\n", postfix = "\n") { row -> row.joinToString("\t") }
            )
        }
    }

    private fun summaryRow(label: String, results: List<ScanResult>): List<String> {
        fun decoded(decode: (ScanResult) -> Decode) = results.count { result -> result.outcome(decode(result)) == OK }

        fun averageMillis(decode: (ScanResult) -> Decode) = results.sumOf { result -> decode(result).millis } / results.size

        return listOf(
            label,
            "${results.size}",
            "${decoded(ScanResult::rxing)}",
            "${decoded(ScanResult::gallery)}",
            "${decoded(ScanResult::zxingCpp)}",
            "${decoded(ScanResult::cppThenRxing)}",
            "${decoded(ScanResult::zxingJava)}",
            "${decoded(ScanResult::zxingJavaCamera)}",
            listOf(ScanResult::rxing, ScanResult::gallery, ScanResult::zxingCpp, ScanResult::zxingJava)
                .plus(ScanResult::zxingJavaCamera)
                .joinToString(separator = "/", postfix = "ms") { decode -> "${averageMillis(decode)}" },
            "${results.count(ScanResult::hasWrongPayload)}",
            "${results.count(ScanResult::hasCrashed)}"
        )
    }

    private fun log(header: List<String>, rows: List<List<String>>) {
        val table = listOf(header) + rows
        val widths = header.indices.map { column -> table.maxOf { row -> row[column].length } }

        table.forEach { row ->
            Log.i(TAG, row.mapIndexed { column, cell -> cell.padEnd(widths[column]) }.joinToString("  ").trimEnd())
        }
    }

    private fun ScanResult.isSyntheticResultExpected(): Boolean = when {
        hasWrongPayload() || hasCrashed() -> false
        gallery.payload == null -> rxing.payload == null
        else -> true
    }

    private fun generateSyntheticCorpus(): List<Pair<String, ByteArray>> {
        val random = Random(SYNTHETIC_SEED)
        val clean = renderQr()
        val corpus = mutableListOf("clean" to clean)

        corpus += "washed" to clean.washedOut(strength = 0.6f)
        corpus += "blurred" to clean.blurred(factor = 3)
        SYNTHETIC_BLUR_FACTORS.forEach { factor -> corpus += "blurred-$factor" to clean.blurred(factor = factor) }
        SYNTHETIC_TILT_DEGREES.forEach { degrees ->
            val tilted = clean.tilted(degrees = degrees)

            corpus += "tilt-$degrees" to tilted
            corpus += "tilt-$degrees-washed-blurred" to tilted.washedOut(strength = 0.6f).blurred(factor = 4)
        }

        SYNTHETIC_WARP_PERCENTS.forEach { percent ->
            val warped = clean.warped(percent = percent, random = random)

            corpus += "warp-$percent" to warped
            corpus += "warp-$percent-washed" to warped.washedOut(strength = 0.6f)
            corpus += "warp-$percent-washed-blurred" to warped.washedOut(strength = 0.6f).blurred(factor = 4)
        }

        return corpus.map { (name, bitmap) -> name to bitmap.toPng() }
    }

    private fun renderQr(): Bitmap {
        val matrix = QRCodeWriter().encode(
            SYNTHETIC_PAYLOAD,
            BarcodeFormat.QR_CODE,
            0,
            0,
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 4)
        )
        val module = SYNTHETIC_QR_SIDE / matrix.width
        val side = matrix.width * module
        val pixels = IntArray(side * side) { index ->
            if (matrix.get(index % side / module, index / side / module)) Color.BLACK else Color.WHITE
        }

        return Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888)
    }

    // Draws the code on a grey backdrop through a 4-point projective transform.
    private fun Bitmap.warped(percent: Float, random: Random): Bitmap {
        val canvasSide = (width * 1.4f).roundToInt()
        val offset = (canvasSide - width) / 2f
        val shift = width * percent / 100f * SYNTHETIC_WARP_GAIN
        val source = floatArrayOf(0f, 0f, width.toFloat(), 0f, width.toFloat(), height.toFloat(), 0f, height.toFloat())
        val target = FloatArray(source.size) { index ->
            source[index] + offset + random.nextFloat() * shift * (if (random.nextBoolean()) 1 else -1)
        }
        val output = Bitmap.createBitmap(canvasSide, canvasSide, Bitmap.Config.ARGB_8888)

        Canvas(output).apply {
            drawColor(Color.LTGRAY)
            drawBitmap(this@warped, Matrix().apply { setPolyToPoly(source, 0, target, 0, 4) }, Paint(Paint.FILTER_BITMAP_FLAG))
        }

        return output
    }

    // Rotates and shears the code on a grey backdrop, as when a phone is held at an angle.
    private fun Bitmap.tilted(degrees: Int): Bitmap {
        val canvasSide = (width * 1.6f).roundToInt()
        val matrix = Matrix().apply {
            postTranslate(-width / 2f, -height / 2f)
            postSkew(degrees / 100f, -degrees / 200f)
            postRotate(degrees.toFloat())
            postTranslate(canvasSide / 2f, canvasSide / 2f)
        }
        val output = Bitmap.createBitmap(canvasSide, canvasSide, Bitmap.Config.ARGB_8888)

        Canvas(output).apply {
            drawColor(Color.LTGRAY)
            drawBitmap(this@tilted, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        }

        return output
    }

    // Pulls black and white towards mid grey, as an overexposed or screen-washed photo does.
    private fun Bitmap.washedOut(strength: Float): Bitmap {
        val scale = 1f - strength
        val translate = 255f * strength * 0.6f
        val matrix = ColorMatrix(
            floatArrayOf(
                scale, 0f, 0f, 0f, translate,
                0f, scale, 0f, 0f, translate,
                0f, 0f, scale, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

        Canvas(output).drawBitmap(this, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) })

        return output
    }

    // Down and up scaling with bilinear filtering, a cheap stand-in for an out-of-focus shot.
    private fun Bitmap.blurred(factor: Int): Bitmap = Bitmap
        .createScaledBitmap(this, (width / factor).coerceAtLeast(1), (height / factor).coerceAtLeast(1), true)
        .let { small -> Bitmap.createScaledBitmap(small, width, height, true) }

    private fun Bitmap.toPng(): ByteArray = ByteArrayOutputStream()
        .also { output -> compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, output) }
        .toByteArray()

    private data class Decode(val payload: String?, val millis: Long, val hasCrashed: Boolean = false)

    private data class ScanResult(
        val group: String,
        val path: String,
        val expected: String?,
        val rxing: Decode,
        val gallery: Decode,
        val zxingCpp: Decode,
        val zxingJava: Decode,
        val zxingJavaCamera: Decode,
        val isExpected: Boolean = true
    ) {

        // A wrong zxing-cpp payload doesn't fall through, production couldn't tell it was wrong.
        val cppThenRxing: Decode = zxingCpp.payload
            ?.let { zxingCpp }
            ?: Decode(payload = rxing.payload, millis = zxingCpp.millis + rxing.millis)

        private val decodes = listOf(rxing, gallery, zxingCpp, zxingJava, zxingJavaCamera)

        fun outcome(decode: Decode): String = when {
            decode.hasCrashed -> ERR
            decode.payload == null -> FAIL
            expected != null && !decode.payload.matches(expected) -> WRONG
            else -> OK
        }

        fun hasWrongPayload(): Boolean = decodes.any { decode -> outcome(decode) == WRONG }

        fun hasCrashed(): Boolean = decodes.any(Decode::hasCrashed)

        fun change(): String {
            val galleryDecoded = outcome(gallery) == OK
            val zxingCppDecoded = outcome(zxingCpp) == OK

            return when {
                !isExpected -> "UNEXPECTED"
                hasWrongPayload() -> "WRONG"
                gallery.payload != null && zxingCpp.payload != null && gallery.payload != zxingCpp.payload -> "MISMATCH"
                !galleryDecoded && zxingCppDecoded -> "CPP-ONLY"
                galleryDecoded && !zxingCppDecoded -> "FALLBACK"
                outcome(rxing) != OK && galleryDecoded -> "RESCUED"
                !galleryDecoded && outcome(cppThenRxing) != OK &&
                    (outcome(zxingJava) == OK || outcome(zxingJavaCamera) == OK) -> "JAVA-ONLY"
                else -> ""
            }
        }

        // Expected-payload files can differ from the decoded text in trailing whitespace only.
        private fun String.matches(expected: String): Boolean = this == expected || trimEnd() == expected.trimEnd()

    }

    private companion object {

        private const val TAG = "QrCorpus"
        private const val CORPUS_DIR = "qr-corpus"
        private const val SYNTHETIC_GROUP = "synthetic"
        private const val SYNTHETIC_PAYLOAD =
            "otpauth://totp/Example:test@example.com?secret=JBSWY3DPEHPK3PXP&issuer=Example"
        private const val SYNTHETIC_SEED = 20261023
        private const val SYNTHETIC_QR_SIDE = 600
        private const val SYNTHETIC_WARP_GAIN = 4f
        private val SYNTHETIC_WARP_PERCENTS = listOf(0.5f, 2f, 4f, 6f, 8f, 10f, 12f, 15f)
        private val SYNTHETIC_BLUR_FACTORS = listOf(3, 6, 9, 12)
        private val SYNTHETIC_TILT_DEGREES = listOf(15, 30, 45, 60)
        private const val PNG_QUALITY = 100
        private const val EXTERNAL_DIR_ARGUMENT = "qrCorpusExternalDir"
        private const val DEFAULT_EXTERNAL_DIR = "/data/local/tmp/qr-corpus-external"
        private const val EXPECTED_SUFFIX = ".expected"
        private const val PAYLOAD_PREVIEW_LENGTH = 48
        private const val CAMERA_ANALYSIS_LONG_SIDE = 640
        private const val NANOS_PER_MILLI = 1_000_000L
        private const val OK = "OK"
        private const val FAIL = "FAIL"
        private const val WRONG = "WRONG"
        private const val ERR = "ERR"

    }

}
