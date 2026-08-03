package mesh.tactical.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioModelsTest {
    private val alpha = MeshContact("a", "Альфа", "one", "11", true, 1)
    private val bravo = MeshContact("b", "Браво", "two", "22", true, 1)
    private val untrusted = MeshContact("c", "Чужий", "three", "33", false, 1)

    @Test fun globalChannelTargetsOnlyTrustedContacts() {
        assertEquals(
            listOf(alpha, bravo),
            resolveRadioRecipients(RadioChannel.GLOBAL, listOf(bravo, untrusted, alpha), privateContactId = null),
        )
    }

    @Test fun tacticalChannelsTargetOnlyContactsListeningOnThatChannel() {
        val drone = alpha.copy(radioChannel = RadioChannel.DRONE)
        val medic = bravo.copy(radioChannel = RadioChannel.MEDIC)

        assertEquals(
            listOf(drone),
            resolveRadioRecipients(RadioChannel.DRONE, listOf(medic, untrusted, drone), privateContactId = null),
        )
        assertEquals(
            listOf(medic),
            resolveRadioRecipients(RadioChannel.MEDIC, listOf(medic, drone), privateContactId = null),
        )
    }

    @Test fun privateChannelTargetsSelectedTrustedContactOnly() {
        assertEquals(
            listOf(bravo),
            resolveRadioRecipients(RadioChannel.PRIVATE, listOf(alpha, bravo, untrusted), privateContactId = "b"),
        )
        assertEquals(
            emptyList<MeshContact>(),
            resolveRadioRecipients(RadioChannel.PRIVATE, listOf(alpha, bravo, untrusted), privateContactId = "c"),
        )
    }

    @Test fun privateIsAddressingModeNotListeningChannel() {
        assertTrue(isListeningRadioChannel(RadioChannel.GLOBAL))
        assertTrue(isListeningRadioChannel(RadioChannel.TEAM))
        assertFalse(isListeningRadioChannel(RadioChannel.PRIVATE))
    }

    @Test fun commandVoiceHasHigherQueuePriorityThanRegularVoice() {
        assertEquals(MeshTrafficClass.COMMAND_VOICE, radioPriority(RadioChannel.COMMAND))
        assertEquals(MeshTrafficClass.VOICE, radioPriority(RadioChannel.GLOBAL))
        assertEquals(MeshTrafficClass.VOICE, radioPriority(RadioChannel.MEDIC))
    }

    @Test fun radioReceiptStatesPromoteMessageState() {
        val radio = RadioMessage(
            id = "r",
            channel = RadioChannel.TEAM,
            senderCallsign = "Командир",
            direction = MessageDirection.OUTGOING,
            state = DeliveryState.IN_TRANSIT,
            durationMs = 1200L,
            audioBase64 = "AA",
            createdAtEpochMs = 1L,
            recipients = listOf(
                RadioRecipientStatus("a", "Альфа", RadioReceiptState.PENDING),
                RadioRecipientStatus("b", "Браво", RadioReceiptState.PENDING),
            ),
        )

        assertEquals(
            DeliveryState.IN_TRANSIT,
            radio.withRadioRecipientState("a", RadioReceiptState.DELIVERED).state,
        )
        assertEquals(
            DeliveryState.DELIVERED,
            radio
                .withRadioRecipientState("a", RadioReceiptState.DELIVERED)
                .withRadioRecipientState("b", RadioReceiptState.DELIVERED)
                .state,
        )
        assertEquals(
            DeliveryState.FAILED,
            radio
                .withRadioRecipientState("a", RadioReceiptState.NOT_DELIVERED)
                .withRadioRecipientState("b", RadioReceiptState.NOT_DELIVERED)
                .state,
        )
    }

    @Test fun radioHistoryRemovesAudioButKeepsDeliveryMetadata() {
        val radio = RadioMessage(
            id = "r",
            channel = RadioChannel.COMMAND,
            senderCallsign = "Командир",
            direction = MessageDirection.OUTGOING,
            state = DeliveryState.IN_TRANSIT,
            durationMs = 900L,
            audioBase64 = "VOICE",
            createdAtEpochMs = 1L,
            recipients = listOf(RadioRecipientStatus("a", "Альфа", RadioReceiptState.PENDING)),
        )

        val delivered = radio
            .withRadioRecipientState("a", RadioReceiptState.DELIVERED)
            .withoutStoredAudio()

        assertEquals(DeliveryState.DELIVERED, delivered.state)
        assertEquals("", delivered.audioBase64)
        assertEquals(RADIO_AUDIO_NOT_STORED, delivered.reason)
        assertEquals(RadioReceiptState.DELIVERED, delivered.recipients.single().state)
    }

    @Test fun incomingDeliveredRadioAlsoDoesNotStayInHistory() {
        val radio = RadioMessage(
            id = "r",
            channel = RadioChannel.TEAM,
            senderCallsign = "Браво",
            direction = MessageDirection.INCOMING,
            state = DeliveryState.DELIVERED,
            durationMs = 900L,
            audioBase64 = "VOICE",
            createdAtEpochMs = 1L,
        )

        val stored = radio.withoutStoredAudio()
        assertEquals("", stored.audioBase64)
        assertEquals(RADIO_AUDIO_NOT_STORED, stored.reason)
    }
}
