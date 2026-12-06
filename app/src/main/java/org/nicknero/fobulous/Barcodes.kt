package org.nicknero.fobulous

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.MultiFormatWriter
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.Result
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** Pure barcode logic (no Android classes), so it can be unit tested on the JVM. */
object BarcodeCore {

    /** The smallest matrix for this code, one cell per module, with a quiet zone. 1D codes are 1 row tall. */
    fun encode(text: String, type: CodeType): BitMatrix {
        val hints = mutableMapOf<EncodeHintType, Any>(
            // Total quiet zone, split across both sides. 1D scanners want about 10 modules each side.
            EncodeHintType.MARGIN to if (type.twoD) 2 else 20,
        )
        if (type == CodeType.QR_CODE) {
            hints[EncodeHintType.CHARACTER_SET] = "UTF-8"
            hints[EncodeHintType.ERROR_CORRECTION] = ErrorCorrectionLevel.M
        }
        val m = MultiFormatWriter().encode(text, type.zx, 0, 0, hints)
        // Data Matrix ignores MARGIN, so add its quiet zone here.
        return if (type == CodeType.DATA_MATRIX) pad(m, 2) else m
    }

    private fun pad(m: BitMatrix, by: Int): BitMatrix {
        val out = BitMatrix(m.width + by * 2, m.height + by * 2)
        for (y in 0 until m.height) for (x in 0 until m.width) if (m[x, y]) out.set(x + by, y + by)
        return out
    }

    /** Null if [text] can be drawn as [type]; otherwise a short reason to show the user. */
    fun problem(text: String, type: CodeType): String? {
        if (text.isBlank()) return "Enter the number under the barcode."
        return try {
            encode(text, type); null
        } catch (e: Exception) {
            when (type) {
                CodeType.EAN_13 -> "EAN-13 needs 12 or 13 digits."
                CodeType.UPC_A -> "UPC-A needs 11 or 12 digits."
                CodeType.EAN_8 -> "EAN-8 needs 7 or 8 digits."
                CodeType.UPC_E -> "UPC-E needs 7 or 8 digits, starting with 0 or 1."
                CodeType.ITF -> "ITF needs an even number of digits."
                CodeType.CODABAR -> "Codabar takes digits and - $ : / . +"
                CodeType.CODE_39, CodeType.CODE_93 -> "This code takes capital letters, digits and a few symbols."
                else -> "This number can't be drawn as ${type.label}. Try Code 128."
            } + (e.message?.let { if (it.contains("checksum", true)) " The check digit doesn't match." else "" } ?: "")
        }
    }

    /** Guess a barcode type for a typed number. Only a suggestion; the user can change it. */
    fun guessType(text: String): CodeType {
        val t = text.trim()
        if (t.all { it.isDigit() }) {
            if (t.length == 13 && problem(t, CodeType.EAN_13) == null) return CodeType.EAN_13
            if (t.length == 12 && problem(t, CodeType.UPC_A) == null) return CodeType.UPC_A
        }
        return CodeType.CODE_128
    }

    val decodeHints: Map<DecodeHintType, Any> = mapOf(
        DecodeHintType.TRY_HARDER to true,
        // Keep Codabar start/stop letters (A to D) so the card is redrawn exactly.
        DecodeHintType.RETURN_CODABAR_START_END to true,
        DecodeHintType.POSSIBLE_FORMATS to CodeType.entries.map { it.zx } + listOf(
            BarcodeFormat.RSS_14, BarcodeFormat.RSS_EXPANDED, BarcodeFormat.MAXICODE,
        ),
    )

    fun decode(source: LuminanceSource): Result? {
        val reader = MultiFormatReader().apply { setHints(decodeHints) }
        for (bin in listOf(HybridBinarizer(source), GlobalHistogramBinarizer(source))) {
            try {
                return reader.decodeWithState(BinaryBitmap(bin))
            } catch (_: Exception) {
            } finally {
                reader.reset()
            }
        }
        // White-on-dark codes (common in dark-mode apps).
        return try {
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source.invert())))
        } catch (_: Exception) {
            null
        }
    }
}

/** Android side: bitmaps for display, and reading codes out of pictures. */
object Barcodes {

    /** One pixel per module. Draw it scaled up with no filtering to keep bars sharp. */
    fun bitmap(text: String, type: CodeType): Bitmap? = try {
        val m = BarcodeCore.encode(text, type)
        val rows = if (type.twoD) m.height else 1
        val px = IntArray(m.width * rows)
        for (y in 0 until rows) for (x in 0 until m.width) {
            px[y * m.width + x] = if (m[x, y]) Color.BLACK else Color.WHITE
        }
        Bitmap.createBitmap(px, m.width, rows, Bitmap.Config.ARGB_8888)
    } catch (e: Exception) {
        null
    }

    data class Found(val text: String, val type: CodeType?, val rawFormat: String)

    /** Finds a barcode in a photo or screenshot. Runs off the main thread. */
    fun findIn(picture: Bitmap): Found? {
        val maxSide = 1600
        val scale = maxSide.toFloat() / maxOf(picture.width, picture.height)
        val bmp = if (scale < 1f) {
            Bitmap.createScaledBitmap(picture, (picture.width * scale).toInt(), (picture.height * scale).toInt(), true)
        } else picture
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val r = BarcodeCore.decode(RGBLuminanceSource(bmp.width, bmp.height, px)) ?: return null
        return Found(r.text, CodeType.fromZx(r.barcodeFormat), r.barcodeFormat.name)
    }
}
