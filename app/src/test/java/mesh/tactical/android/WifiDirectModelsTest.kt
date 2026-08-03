package mesh.tactical.android

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WifiDirectModelsTest {
    @Test
    fun serviceRecordContainsOnlyProtocolPortAndEphemeralToken() {
        val record = buildWifiDirectServiceRecord(43877, "ephemeral-session-token")

        assertEquals(WIFI_DIRECT_PROTOCOL_VERSION, record["proto"])
        assertEquals("43877", record["port"])
        assertEquals("ephemeral-session-token", record["token"])
        assertEquals(setOf("proto", "port", "token"), record.keys)
    }

    @Test
    fun servicePortParserRejectsInvalidValues() {
        assertEquals(49152, parseWifiDirectServicePort(mapOf("port" to "49152")))
        assertNull(parseWifiDirectServicePort(mapOf("port" to "0")))
        assertNull(parseWifiDirectServicePort(mapOf("port" to "70000")))
        assertNull(parseWifiDirectServicePort(mapOf("port" to "not-a-port")))
    }

    @Test
    fun frameCodecAddsBoundedLengthPrefix() {
        val payload = "direct-pilot".toByteArray()
        val encoded = encodeWifiDirectFrame(payload)

        assertArrayEquals(payload, decodeWifiDirectFrame(encoded))
        assertNull(decodeWifiDirectFrame(byteArrayOf(0x01, 0x02)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun frameCodecRejectsOversizedPayloads() {
        encodeWifiDirectFrame(ByteArray(WIFI_DIRECT_MAX_FRAME_BYTES + 1))
    }
}
