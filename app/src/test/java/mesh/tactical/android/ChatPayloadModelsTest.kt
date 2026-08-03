package mesh.tactical.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ChatPayloadModelsTest {
    @Test fun textPayloadRoundTripsBodyAndEmoji() {
        val parsed = parseChatPayload(chatTextPayload("Прийняв ✅"))

        assertEquals("Прийняв ✅", parsed.body)
        assertNull(parsed.attachment)
    }

    @Test fun imagePayloadCarriesCaptionAndAttachment() {
        val payload = chatImagePayload("Фото позиції", "image/jpeg", ByteArray(128) { it.toByte() })
        val parsed = parseChatPayload(requireNotNull(payload))

        assertEquals("Фото позиції", parsed.body)
        assertNotNull(parsed.attachment)
        assertEquals(ChatAttachmentType.IMAGE, parsed.attachment?.type)
        assertEquals("image/jpeg", parsed.attachment?.mimeType)
    }

    @Test fun oversizedImagePayloadIsRejectedBeforeEnvelope() {
        assertNull(chatImagePayload("Фото", "image/jpeg", ByteArray(MAX_CHAT_IMAGE_BYTES + 1)))
    }
}
