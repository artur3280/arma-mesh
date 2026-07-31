package mesh.tactical.android

import org.junit.Assert.assertEquals
import org.junit.Test

class AlertModelsTest {
    private val alpha = MeshContact("a", "Альфа", "one", "11", true, 1)
    private val bravo = MeshContact("b", "Браво", "two", "22", true, 1)
    private val untrusted = MeshContact("c", "Чужий", "three", "33", false, 1)

    @Test fun allTargetsOnlyTrustedContacts() {
        val preset = AlertPreset("p", "Тривога", "Укриття", AlertIconType.AIR_RAID, AlertSoundType.ALARM, true, emptySet())
        assertEquals(listOf(alpha, bravo), resolveAlertRecipients(preset, listOf(bravo, untrusted, alpha)))
    }

    @Test fun selectedTargetsAreFilteredByTrust() {
        val preset = AlertPreset("p", "Дрон", "Увага", AlertIconType.DRONE, AlertSoundType.NOTIFICATION, false, setOf("b", "c"))
        assertEquals(listOf(bravo), resolveAlertRecipients(preset, listOf(alpha, bravo, untrusted)))
    }

    @Test fun explicitAcceptanceUpdatesOnlyMatchingRecipient() {
        val alert = SentAlert("s", "p", "Тривога", 1, listOf(
            AlertRecipientStatus("a", "Альфа", AlertReceiptState.NOT_ACCEPTED),
            AlertRecipientStatus("b", "Браво", AlertReceiptState.NOT_ACCEPTED),
        ))
        assertEquals(
            listOf(AlertReceiptState.NOT_ACCEPTED, AlertReceiptState.ACCEPTED),
            alert.withRecipientState("b", AlertReceiptState.ACCEPTED).recipients.map { it.state },
        )
    }
}
