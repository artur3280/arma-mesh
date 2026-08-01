package mesh.tactical.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatModelsTest {
    @Test fun emptyConversationCannotBeDeleted() {
        assertFalse(canDeleteChat(emptyList()))
    }

    @Test fun nonEmptyConversationCanBeDeleted() {
        assertTrue(canDeleteChat(listOf(
            ChatMessage(
                id = "m1",
                contactId = "c1",
                body = "test",
                direction = MessageDirection.INCOMING,
                state = DeliveryState.DELIVERED,
            )
        )))
    }
}
