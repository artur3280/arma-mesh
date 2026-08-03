package mesh.tactical.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MeshQueueModelsTest {
    @Test
    fun priorityOrderKeepsControlAndAlertsAheadOfUserText() {
        val ordered = prioritizeMeshQueue(
            listOf(
                MeshQueueItem("text", MeshTrafficClass.TEXT, createdAtEpochMs = 1L, attemptCount = 1),
                MeshQueueItem("voice", MeshTrafficClass.VOICE, createdAtEpochMs = 1L, attemptCount = 1),
                MeshQueueItem("alert", MeshTrafficClass.ALERT, createdAtEpochMs = 1L, attemptCount = 1),
                MeshQueueItem("control", MeshTrafficClass.CONTROL, createdAtEpochMs = 1L, attemptCount = 1),
                MeshQueueItem("command", MeshTrafficClass.COMMAND_VOICE, createdAtEpochMs = 1L, attemptCount = 1),
            )
        )

        assertEquals(
            listOf("control", "alert", "command", "voice", "text"),
            ordered.map { it.id },
        )
    }

    @Test
    fun textKeepsOneSecondRetryCadenceForManualRetryWindow() {
        val policy = meshQueueRetryPolicy(MeshTrafficClass.TEXT)

        assertEquals(60_000L, policy.maxWindowMs)
        assertEquals(1_000L, nextMeshQueueRetryDelayMs(policy, attemptCount = 1))
        assertEquals(1_000L, nextMeshQueueRetryDelayMs(policy, attemptCount = 40))
    }

    @Test
    fun voiceQueueUsesShorterBoundedWindowThanText() {
        val voice = meshQueueRetryPolicy(MeshTrafficClass.VOICE)
        val text = meshQueueRetryPolicy(MeshTrafficClass.TEXT)

        assertTrue(voice.maxWindowMs < text.maxWindowMs)
        assertTrue(voice.maxAttempts < text.maxAttempts)
        assertEquals(2_000L, nextMeshQueueRetryDelayMs(voice, attemptCount = 4))
    }

    @Test
    fun queueSummaryIncludesLivePendingCounts() {
        val summary = meshQueueSummary(
            MeshQueueSnapshot(
                textPending = 2,
                alertPending = 1,
                voicePending = 3,
                controlPending = 1,
            )
        )

        assertTrue(summary.contains("pending 7"))
        assertTrue(summary.contains("control 1"))
        assertTrue(summary.contains("alert 1"))
        assertTrue(summary.contains("voice 3"))
        assertTrue(summary.contains("text 2"))
    }
}
