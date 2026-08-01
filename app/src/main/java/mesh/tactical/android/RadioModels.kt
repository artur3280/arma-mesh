package mesh.tactical.android

enum class RadioChannel {
    GLOBAL,
    TEAM,
    DRONE,
    MEDIC,
    COMMAND,
    PRIVATE,
}

internal fun isListeningRadioChannel(channel: RadioChannel): Boolean = channel != RadioChannel.PRIVATE

enum class RadioReceiptState {
    PENDING,
    DELIVERED,
    NOT_DELIVERED,
}

data class RadioRecipientStatus(
    val contactId: String,
    val callsign: String,
    val state: RadioReceiptState,
)

data class RadioMessage(
    val id: String,
    val channel: RadioChannel,
    val senderCallsign: String,
    val direction: MessageDirection,
    val state: DeliveryState,
    val durationMs: Long,
    val audioBase64: String,
    val createdAtEpochMs: Long,
    val recipients: List<RadioRecipientStatus> = emptyList(),
    val reason: String? = null,
)

internal const val RADIO_AUDIO_PURGED_AFTER_DELIVERY = "audio-purged-after-delivery"

internal fun radioPriority(channel: RadioChannel): MeshTrafficClass =
    if (channel == RadioChannel.COMMAND) MeshTrafficClass.COMMAND_VOICE else MeshTrafficClass.VOICE

internal fun resolveRadioRecipients(
    channel: RadioChannel,
    contacts: Collection<MeshContact>,
    privateContactId: String?,
): List<MeshContact> {
    val trusted = contacts.filter { it.trusted }
    return when (channel) {
        RadioChannel.PRIVATE -> trusted.filter { it.id == privateContactId }
        RadioChannel.GLOBAL, RadioChannel.COMMAND -> trusted
        else -> trusted.filter { it.radioChannel == channel }
    }.sortedBy { it.callsign }
}

internal fun RadioMessage.withRadioRecipientState(contactId: String, state: RadioReceiptState): RadioMessage {
    val updated = recipients.map { if (it.contactId == contactId) it.copy(state = state) else it }
    val messageState = when {
        updated.isEmpty() -> this.state
        updated.all { it.state == RadioReceiptState.DELIVERED } -> DeliveryState.DELIVERED
        updated.any { it.state == RadioReceiptState.PENDING } -> DeliveryState.IN_TRANSIT
        else -> DeliveryState.FAILED
    }
    return copy(recipients = updated, state = messageState)
}

internal fun RadioMessage.withPurgedOutgoingAudioAfterDelivery(): RadioMessage =
    if (direction == MessageDirection.OUTGOING && state == DeliveryState.DELIVERED && audioBase64.isNotBlank()) {
        copy(audioBase64 = "", reason = RADIO_AUDIO_PURGED_AFTER_DELIVERY)
    } else {
        this
    }
