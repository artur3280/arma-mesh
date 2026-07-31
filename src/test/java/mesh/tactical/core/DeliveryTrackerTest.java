package mesh.tactical.core;

import org.junit.jupiter.api.Test;
import java.time.*;
import static org.junit.jupiter.api.Assertions.*;

class DeliveryTrackerTest {
    @Test void deliveredRequiresVerifiedMatchingReceipt() {
        DeliveryTracker tracker = new DeliveryTracker(Clock.fixed(CoreFixtures.NOW, ZoneOffset.UTC));
        Envelope envelope = CoreFixtures.unsigned(); tracker.track(envelope);
        tracker.markInTransit(CoreFixtures.ID);
        DeliveryReceipt wrongToken = receipt(new byte[32], CoreFixtures.A, CoreFixtures.B, CoreFixtures.NOW);
        DeliveryReceipt valid = receipt(CoreFixtures.token(), CoreFixtures.A, CoreFixtures.B, CoreFixtures.NOW);
        assertFalse(tracker.acceptVerifiedReceipt(wrongToken, true));
        assertFalse(tracker.acceptVerifiedReceipt(valid, false));
        assertEquals(DeliveryTracker.Status.IN_TRANSIT, tracker.status(CoreFixtures.ID));
        assertTrue(tracker.acceptVerifiedReceipt(valid, true));
        assertEquals(DeliveryTracker.Status.DELIVERED, tracker.status(CoreFixtures.ID));
    }

    @Test void lateReceiptCannotDeliver() {
        DeliveryTracker tracker = new DeliveryTracker(Clock.fixed(CoreFixtures.NOW, ZoneOffset.UTC));
        Envelope e = CoreFixtures.unsigned();
        Envelope expired = new Envelope(e.protocolVersion(), e.messageId(), e.source(), e.recipient(), e.createdAt().minusSeconds(4000),
                CoreFixtures.NOW.minusSeconds(1), e.initialHopLimit(), e.payloadKind(), e.deliveryToken(), e.ciphertext(), e.signature());
        tracker.track(expired);
        assertFalse(tracker.acceptVerifiedReceipt(receipt(CoreFixtures.token(), CoreFixtures.A, CoreFixtures.B, CoreFixtures.NOW), true));
        assertEquals(DeliveryTracker.Status.EXPIRED, tracker.status(CoreFixtures.ID));
    }

    @Test void receiptIsBoundToBothEndpointsAndReasonableTimestamp() {
        DeliveryTracker tracker = new DeliveryTracker(Clock.fixed(CoreFixtures.NOW, ZoneOffset.UTC)); tracker.track(CoreFixtures.unsigned());
        assertFalse(tracker.acceptVerifiedReceipt(receipt(CoreFixtures.token(), CoreFixtures.B, CoreFixtures.B, CoreFixtures.NOW), true));
        assertFalse(tracker.acceptVerifiedReceipt(receipt(CoreFixtures.token(), CoreFixtures.A, CoreFixtures.A, CoreFixtures.NOW), true));
        assertFalse(tracker.acceptVerifiedReceipt(receipt(CoreFixtures.token(), CoreFixtures.A, CoreFixtures.B, CoreFixtures.NOW.plusSeconds(301)), true));
    }

    private static DeliveryReceipt receipt(byte[] token, DeviceId source, DeviceId recipient, Instant time) {
        return new DeliveryReceipt(Envelope.VERSION, CoreFixtures.ID, source, recipient, token, time, new byte[]{1});
    }
}
