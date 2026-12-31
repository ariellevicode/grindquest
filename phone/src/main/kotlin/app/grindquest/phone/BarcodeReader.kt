package app.grindquest.phone

import app.grindquest.core.Barcode
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.oned.MultiFormatUPCEANReader
import com.google.zxing.oned.UPCEReader

/** Finds the barcode of a food in what the camera sees, whichever way up it is held. */
class BarcodeReader {
    private val reader = MultiFormatUPCEANReader(
        mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E),
        ),
    )
    private var last: String? = null
    private var turned = ByteArray(0)

    /** One picture's brightness, a byte a dot. Answers only once two readings agree, because a blurred one can come out as another number. */
    fun see(bytes: ByteArray, stride: Int, width: Int, height: Int): String? {
        val code = read(bytes, stride, width, height) ?: return null
        val sure = code == last
        last = code
        return code.takeIf { sure }
    }

    /** Lines are read from left to right, so a barcode that stands on its side needs the picture turned. */
    internal fun read(bytes: ByteArray, stride: Int, width: Int, height: Int): String? {
        find(PlanarYUVLuminanceSource(bytes, stride, height, 0, 0, width, height, false))?.let { return it }
        if (turned.size < width * height) turned = ByteArray(width * height)
        for (y in 0 until height) {
            var from = y * stride
            var to = height - 1 - y
            repeat(width) { turned[to] = bytes[from++]; to += height }
        }
        return find(PlanarYUVLuminanceSource(turned, height, width, 0, 0, height, width, false))
    }

    private fun find(picture: LuminanceSource): String? = try {
        val found = reader.decode(BinaryBitmap(HybridBinarizer(picture)))
        Barcode.clean(if (found.barcodeFormat == BarcodeFormat.UPC_E) UPCEReader.convertUPCEtoUPCA(found.text) else found.text)
    } catch (_: ReaderException) {
        null
    } finally {
        reader.reset()
    }
}
