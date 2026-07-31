package mesh.tactical.core;

import org.junit.jupiter.api.Test;
import java.time.*;
import static org.junit.jupiter.api.Assertions.*;

class RelayQueueTest {
    @Test void storesBeforeForwardingDecrementsAndDeduplicates() {
        RelayQueue queue = new RelayQueue(4, Clock.fixed(CoreFixtures.NOW, ZoneOffset.UTC));
        HopFrame frame = new HopFrame(CoreFixtures.unsigned(), 8);
        assertEquals(RelayQueue.OfferResult.STORED, queue.offer(frame));
        assertEquals(RelayQueue.OfferResult.DUPLICATE, queue.offer(frame));
        assertEquals(7, queue.readyToForward().getFirst().remainingHops());
        assertEquals(8, frame.remainingHops());
        assertTrue(queue.acknowledge(frame.envelope().messageId()));
        assertEquals(RelayQueue.OfferResult.DUPLICATE, queue.offer(frame));
    }

    @Test void neverUnderflowsAndEnforcesCapacity() {
        RelayQueue queue = new RelayQueue(1, Clock.fixed(CoreFixtures.NOW, ZoneOffset.UTC));
        assertEquals(RelayQueue.OfferResult.HOPS_EXHAUSTED, queue.offer(new HopFrame(CoreFixtures.unsigned(), 0)));
        assertThrows(IllegalStateException.class, () -> new HopFrame(CoreFixtures.unsigned(), 0).forwarded());
        assertEquals(RelayQueue.OfferResult.STORED, queue.offer(new HopFrame(CoreFixtures.unsigned(), 1)));
        Envelope second = new Envelope(1, new MessageId(CoreFixtures.fill(9)), CoreFixtures.A, CoreFixtures.B,
                CoreFixtures.NOW, CoreFixtures.NOW.plusSeconds(10), 8, (byte) 1, CoreFixtures.token(), new byte[]{1}, new byte[0]);
        assertEquals(RelayQueue.OfferResult.CAPACITY_REJECTED, queue.offer(new HopFrame(second, 8)));
    }
}
