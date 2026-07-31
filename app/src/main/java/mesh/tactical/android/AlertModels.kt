package mesh.tactical.android

enum class AlertIconType { MISSILE, DRONE, AIR_RAID }

enum class AlertSoundType { ALARM, NOTIFICATION, RINGTONE, SILENT }

enum class AlertReceiptState { PENDING, ACCEPTED, NOT_ACCEPTED }

data class AlertPreset(
    val id: String,
    val name: String,
    val message: String,
    val icon: AlertIconType,
    val sound: AlertSoundType,
    val sendToAll: Boolean,
    val recipientIds: Set<String>,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
)

data class AlertRecipientStatus(
    val contactId: String,
    val callsign: String,
    val state: AlertReceiptState,
)

data class SentAlert(
    val id: String,
    val presetId: String,
    val title: String,
    val createdAtEpochMs: Long,
    val recipients: List<AlertRecipientStatus>,
)

data class IncomingAlert(
    val alertId: String,
    val sentAlertId: String,
    val fromContactId: String,
    val senderCallsign: String,
    val title: String,
    val message: String,
    val icon: AlertIconType,
    val sound: AlertSoundType,
    val receivedAtEpochMs: Long = System.currentTimeMillis(),
)

internal fun resolveAlertRecipients(preset: AlertPreset, contacts: Collection<MeshContact>): List<MeshContact> =
    contacts.filter { it.trusted && (preset.sendToAll || it.id in preset.recipientIds) }.sortedBy { it.callsign }

internal fun SentAlert.withRecipientState(contactId: String, state: AlertReceiptState): SentAlert = copy(
    recipients = recipients.map { if (it.contactId == contactId) it.copy(state = state) else it },
)
