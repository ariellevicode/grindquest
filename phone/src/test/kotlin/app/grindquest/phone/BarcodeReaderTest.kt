package app.grindquest.phone

import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class BarcodeReaderTest {
    private val stride = 1344
    private val width = 1280
    private val height = 720

    /** What a phone's camera gives: a grey, soft and noisy picture with a barcode in the middle, turned by [quarters]. */
    private fun picture(code: String, format: BarcodeFormat = BarcodeFormat.EAN_13, dot: Int = 4, quarters: Int = 0, soft: Int = 1): ByteArray {
        val bars = MultiFormatWriter().encode(code, format, 1, 1)
        val across = bars.width * dot
        val tall = 200
        fun at(x: Int, y: Int): Int {
            val (cx, cy) = x - width / 2 to y - height / 2
            val (u, v) = when (quarters) { 0 -> cx to cy; 1 -> cy to -cx; 2 -> -cx to -cy; else -> -cy to cx }
            val (bx, by) = u + across / 2 to v + tall / 2
            return if (bx in 0 until across && by in 0 until tall && bars[bx / dot, 0]) 60 else 190
        }
        val random = Random(7)
        val bytes = ByteArray(stride * height) { 99 }
        for (y in 0 until height) for (x in 0 until width) {
            var sum = 0
            for (d in -soft..soft) sum += at(x + d, y) + at(x, y + d)
            bytes[y * stride + x] = (sum / (4 * soft + 2) + random.nextGaussian() * 6).toInt().coerceIn(0, 255).toByte()
        }
        return bytes
    }

    private fun read(picture: ByteArray) = BarcodeReader().read(picture, stride, width, height)

    @Test fun `it reads whichever way up the pack is`() {
        for (quarters in 0..3) assertEquals("7290000000008", read(picture("7290000000008", quarters = quarters)))
    }

    @Test fun `it reads from further away and a little out of focus`() {
        assertEquals("7290000000008", read(picture("7290000000008", dot = 2, quarters = 1, soft = 1)))
        assertEquals("7290000000008", read(picture("7290000000008", dot = 5, quarters = 1, soft = 3)))
    }

    @Test fun `it reads the short ones and the American ones`() {
        assertEquals("96385074", read(picture("96385074", BarcodeFormat.EAN_8)))
        assertEquals("0036000291452", read(picture("036000291452", BarcodeFormat.UPC_A)))
        assertEquals("0012345000065", read(picture("01234565", BarcodeFormat.UPC_E)))
    }

    @Test fun `it waits for a second reading that agrees`() {
        val reader = BarcodeReader()
        val one = picture("7290000000008")
        val other = picture("5901234123457")
        assertNull(reader.see(one, stride, width, height))
        assertNull(reader.see(other, stride, width, height))
        assertEquals("5901234123457", reader.see(other, stride, width, height))
    }

    @Test fun `nothing is read where there is nothing, and quickly`() {
        val random = Random(1)
        val noise = ByteArray(stride * height).also(random::nextBytes)
        val reader = BarcodeReader()
        repeat(5) { assertNull(reader.read(noise, stride, width, height)) }
        val start = System.nanoTime()
        repeat(10) { assertNull(reader.read(noise, stride, width, height)) }
        val each = (System.nanoTime() - start) / 10_000_000
        println("A picture without a barcode takes $each ms here")
        assertTrue("$each ms", each < 150)
    }
}
