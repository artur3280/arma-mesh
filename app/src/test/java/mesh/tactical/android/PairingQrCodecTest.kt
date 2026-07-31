package mesh.tactical.android

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.EncodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingQrCodecTest {
    private val now = 1_800_000_000_000L
    private val valid = PairingQrData(
        deviceId = "device-id-1234567890",
        callsign = "Ретранслятор-1",
        discoveryToken = "discovery-token-123",
        pairKey = "pair-key-123456789012345678901234567890123456",
        expiresAtEpochMs = now + 120_000,
    )

    @Test fun roundTripPreservesAllFields() {
        val encoded = PairingQrCodec.encode(valid)
        assertTrue(encoded.length < 180)
        assertEquals(valid, PairingQrCodec.decode(encoded, now))
    }

    @Test fun expiredPayloadIsRejected() {
        assertNull(PairingQrCodec.decode(PairingQrCodec.encode(valid), valid.expiresAtEpochMs + 1))
    }

    @Test fun malformedOrMutatedPayloadIsRejected() {
        assertNull(PairingQrCodec.decode("not-a-tactical-qr", now))
        assertNull(PairingQrCodec.decode(PairingQrCodec.encode(valid).replace(valid.pairKey, "short"), now))
    }

    @Test fun renderedQrCanBeDecodedByZxing() {
        val payload = PairingQrCodec.encode(valid)
        val matrix = QRCodeWriter().encode(
            payload,
            BarcodeFormat.QR_CODE,
            640,
            640,
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 3),
        )
        val pixels = IntArray(matrix.width * matrix.height)
        for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
            pixels[y * matrix.width + x] = if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        val decoded = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(matrix.width, matrix.height, pixels))))
        assertEquals(payload, decoded.text)
        assertEquals(valid, PairingQrCodec.decode(decoded.text, now))
    }
}
