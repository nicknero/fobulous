package org.nicknero.fobulous

import com.google.zxing.LuminanceSource
import com.google.zxing.common.BitMatrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Draws every barcode type the way the app does, then reads it back. */
class BarcodeRoundTripTest {

    private val samples = mapOf(
        CodeType.CODE_128 to "0412778933",
        CodeType.QR_CODE to "MEMBER-88231-GOLD",
        CodeType.EAN_13 to "4006381333931",
        CodeType.UPC_A to "036000291452",
        CodeType.EAN_8 to "96385074",
        CodeType.UPC_E to "01234565",
        CodeType.CODE_39 to "GYM12345",
        CodeType.CODE_93 to "LIB-2290",
        CodeType.CODABAR to "A40156B",
        CodeType.ITF to "12345670",
        CodeType.PDF_417 to "PDF417 member 7781",
        CodeType.AZTEC to "AZTEC-5521",
        CodeType.DATA_MATRIX to "DM-90017",
    )

    /** Scales the matrix up like the screen does (1D codes stretched tall), as a grayscale image. */
    private fun image(m: BitMatrix, twoD: Boolean, scale: Int = 4): LuminanceSource {
        val rows = if (twoD) m.height else 1
        val w = m.width * scale
        val h = if (twoD) rows * scale else 120
        val px = ByteArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val my = if (twoD) y / scale else 0
            px[y * w + x] = if (m[x / scale, my]) 0 else 255.toByte()
        }
        return object : LuminanceSource(w, h) {
            override fun getRow(y: Int, row: ByteArray?): ByteArray {
                val r = if (row == null || row.size < w) ByteArray(w) else row
                System.arraycopy(px, y * w, r, 0, w); return r
            }
            override fun getMatrix(): ByteArray = px
        }
    }

    @Test
    fun everyTypeHasASample() {
        assertEquals(CodeType.entries.toSet(), samples.keys)
    }

    @Test
    fun everyTypeRoundTrips() {
        for ((type, text) in samples) {
            assertNull("$type should accept $text", BarcodeCore.problem(text, type))
            val m = BarcodeCore.encode(text, type)
            val r = BarcodeCore.decode(image(m, type.twoD))
            assertNotNull("$type didn't decode", r)
            assertEquals("$type format", type, CodeType.fromZx(r!!.barcodeFormat))
            val expected = if (type == CodeType.UPC_A) "0$text" else text // UPC-A reads back as EAN-13
            if (type == CodeType.UPC_A) {
                assert(r.text == text || r.text == expected) { "$type text was ${r.text}" }
            } else assertEquals("$type text", text, r.text)
        }
    }

    @Test
    fun badInputGetsAPlainReason() {
        assertNotNull(BarcodeCore.problem("12345", CodeType.EAN_13))
        assertNotNull(BarcodeCore.problem("123", CodeType.ITF))
        assertNotNull(BarcodeCore.problem("", CodeType.CODE_128))
    }

    @Test
    fun guessesGroceryCodes() {
        assertEquals(CodeType.EAN_13, BarcodeCore.guessType("4006381333931"))
        assertEquals(CodeType.UPC_A, BarcodeCore.guessType("036000291452"))
        assertEquals(CodeType.CODE_128, BarcodeCore.guessType("0412778933"))
    }

    @Test
    fun backupJsonReadsBack() {
        val lib = Library(cards = listOf(Card(name = "Maple Street Market", number = "0412778933")))
        val text = FobJson.encodeToString(Library.serializer(), lib)
        val back = FobJson.decodeFromString(Library.serializer(), text)
        assertEquals(lib.cards.first().copy(), back.cards.first())
    }
}
