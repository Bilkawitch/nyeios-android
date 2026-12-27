package ru.nya.nyeios

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nya.nyeios.data.share.QrCodec

/**
 * Генерация QR через ZXing и декодирование luminance-плоскости (включая rowStride и поворот).
 */
class QrCodecTest {

    private val uri = "nyeios://share/AAAAAAAAAAAAAAAAAAAAAA#${"B".repeat(43)}"

    @Test
    fun encodeAndDecodeRoundTrip() {
        val matrix = QrCodec.encodeToBitMatrix(uri, 512)
        val light = luminanceFromMatrix(matrix)
        assertEquals(uri, QrCodec.decodeLuminance(light, matrix.width, matrix.height))
    }

    @Test
    fun quietZoneIsLight() {
        val matrix = QrCodec.encodeToBitMatrix(uri, 300)
        assertTrue(!matrix[0, 0])
        assertTrue(!matrix[matrix.width - 1, matrix.height - 1])
    }

    @Test
    fun decodeHandlesPaddedRowStrideAndRotations() {
        val matrix = QrCodec.encodeToBitMatrix(uri, 384)
        val size = matrix.width
        val upright = luminanceFromMatrix(matrix)

        val padded = padRows(upright, size, size + 32)
        assertEquals(uri, QrCodec.decodeYPlane(padded, size, size, size + 32, 0))

        for (rotation in listOf(90, 180, 270)) {
            val raw = rotateCounterClockwise(upright, size, rotation)
            assertEquals(
                "rotation=$rotation",
                uri,
                QrCodec.decodeYPlane(raw, size, size, size, rotation)
            )
        }
    }

    @Test
    fun decodeReturnsNullForBlankImage() {
        assertNull(QrCodec.decodeLuminance(ByteArray(100 * 100) { 255.toByte() }, 100, 100))
        assertNull(QrCodec.decodeYPlane(ByteArray(100 * 100), 100, 100, 100, 0))
    }

    private fun luminanceFromMatrix(matrix: com.google.zxing.common.BitMatrix): ByteArray {
        val w = matrix.width
        val h = matrix.height
        return ByteArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if (matrix[x, y]) 0 else 255.toByte()
        }
    }

    private fun padRows(src: ByteArray, width: Int, rowStride: Int): ByteArray {
        val height = src.size / width
        val out = ByteArray(rowStride * height) { 255.toByte() }
        for (y in 0 until height) {
            System.arraycopy(src, y * width, out, y * rowStride, width)
        }
        return out
    }

    private fun rotateCounterClockwise(src: ByteArray, size: Int, degrees: Int): ByteArray {
        if (degrees == 0) return src
        val out = ByteArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val srcX: Int
                val srcY: Int
                when (degrees) {
                    90 -> { srcX = size - 1 - y; srcY = x }
                    180 -> { srcX = size - 1 - x; srcY = size - 1 - y }
                    else -> { srcX = y; srcY = size - 1 - x }
                }
                out[y * size + x] = src[srcY * size + srcX]
            }
        }
        return out
    }
}
