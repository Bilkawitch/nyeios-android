package ru.nya.nyeios.data.share

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * Чистый ZXing (без Google Play Services): генерация BitMatrix и декодирование
 * Y-плоскости кадра (с учётом rowStride и поворота сенсора).
 *
 * QR рисуется всегда тёмными модулями по светлому полю; quiet zone — 4 модуля.
 */
object QrCodec {

    private const val QUIET_ZONE_MODULES = 4
    private const val MAX_ROTATION = 360

    fun encodeToBitMatrix(text: String, sizePx: Int): BitMatrix {
        val size = sizePx.coerceAtLeast(64)
        val hints = mapOf(
            EncodeHintType.MARGIN to QUIET_ZONE_MODULES,
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        return QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
    }

    fun decodeLuminance(luminance: ByteArray, width: Int, height: Int): String? {
        if (width <= 0 || height <= 0 || luminance.size < width * height) return null
        return try {
            val source = PlanarYUVLuminanceSource(
                luminance, width, height, 0, 0, width, height, false
            )
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            val hints = mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                DecodeHintType.TRY_HARDER to true,
                DecodeHintType.CHARACTER_SET to "UTF-8"
            )
            MultiFormatReader().decode(bitmap, hints).text
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Декодирует Y-плоскость камеры.
     * @param rowStride шаг строки в буфере (может быть больше width)
     * @param rotationDegrees на сколько градусов по часовой стрелке нужно повернуть кадр
     */
    fun decodeYPlane(
        yPlane: ByteArray,
        width: Int,
        height: Int,
        rowStride: Int,
        rotationDegrees: Int
    ): String? {
        if (width <= 0 || height <= 0 || rowStride < width) return null
        if (yPlane.size < rowStride * height) return null

        val packed = ByteArray(width * height)
        if (rowStride == width) {
            System.arraycopy(yPlane, 0, packed, 0, packed.size)
        } else {
            for (y in 0 until height) {
                System.arraycopy(yPlane, y * rowStride, packed, y * width, width)
            }
        }

        val rotation = ((rotationDegrees % MAX_ROTATION) + MAX_ROTATION) % MAX_ROTATION
        val (rotated, outW, outH) = rotateClockwise(packed, width, height, rotation)
        return decodeLuminance(rotated, outW, outH)
    }

    private fun rotateClockwise(
        src: ByteArray,
        width: Int,
        height: Int,
        rotation: Int
    ): Triple<ByteArray, Int, Int> {
        if (rotation == 0) return Triple(src, width, height)
        val outW = if (rotation == 180) width else height
        val outH = if (rotation == 180) height else width
        val out = ByteArray(outW * outH)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val v = src[y * width + x]
                val nx: Int
                val ny: Int
                when (rotation) {
                    90 -> {
                        nx = height - 1 - y
                        ny = x
                    }
                    180 -> {
                        nx = width - 1 - x
                        ny = height - 1 - y
                    }
                    else -> { // 270
                        nx = y
                        ny = width - 1 - x
                    }
                }
                out[ny * outW + nx] = v
            }
        }
        return Triple(out, outW, outH)
    }
}
