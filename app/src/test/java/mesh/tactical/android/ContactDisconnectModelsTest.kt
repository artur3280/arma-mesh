package mesh.tactical.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactDisconnectModelsTest {
    @Test fun disconnectPayloadIsRecognized() {
        val payload = contactDisconnectPayload(1_800_000_000_000L)

        assertTrue(isContactDisconnectPayload(payload))
        assertFalse(isContactDisconnectAckPayload(payload))
    }

    @Test fun disconnectAckPayloadIsRecognized() {
        val payload = contactDisconnectAckPayload(1_800_000_000_000L)

        assertTrue(isContactDisconnectAckPayload(payload))
        assertFalse(isContactDisconnectPayload(payload))
    }

    @Test fun malformedPayloadsAreRejected() {
        assertFalse(isContactDisconnectPayload("not-json"))
        assertFalse(isContactDisconnectAckPayload("{}"))
    }
}
