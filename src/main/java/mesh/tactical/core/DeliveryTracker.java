package mesh.tactical.core;

import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/** Sender state cannot become DELIVERED without a matching verified endpoint receipt (FR-ACK-01). */
public final class DeliveryTracker {
    public enum Status { QUEUED, IN_TRANSIT, DELIVERED, EXPIRED }
    private record Pending(DeviceId source, DeviceId recipient, byte[] token, Instant expiry, Status status) {}
    private final Map<MessageId, Pending> messages = new HashMap<>();
    private final Clock clock;
    public DeliveryTracker(Clock clock) { this.clock = clock; }
    public synchronized void track(Envelope envelope) {
        messages.putIfAbsent(envelope.messageId(), new Pending(envelope.source(), envelope.recipient(),
                envelope.deliveryToken(), envelope.expiresAt(), Status.QUEUED));
    }
    public synchronized void markInTransit(MessageId id) {
        Pending p = require(id); if (p.status != Status.DELIVERED)
            messages.put(id, new Pending(p.source, p.recipient, p.token, p.expiry, Status.IN_TRANSIT));
    }
    public synchronized boolean acceptVerifiedReceipt(DeliveryReceipt receipt, boolean signatureVerified) {
        Pending p = messages.get(receipt.messageId());
        if (p == null || !signatureVerified || !p.expiry.isAfter(clock.instant())
                || !p.source.equals(receipt.originalSource()) || !p.recipient.equals(receipt.recipient())
                || receipt.receivedAt().isAfter(clock.instant().plusSeconds(300))
                || !MessageDigest.isEqual(p.token, receipt.deliveryToken())) return false;
        messages.put(receipt.messageId(), new Pending(p.source, p.recipient, p.token, p.expiry, Status.DELIVERED)); return true;
    }
    public synchronized Status status(MessageId id) {
        Pending p = require(id);
        return p.status != Status.DELIVERED && !p.expiry.isAfter(clock.instant()) ? Status.EXPIRED : p.status;
    }
    private Pending require(MessageId id) { Pending p = messages.get(id); if (p == null) throw new IllegalArgumentException("unknown message"); return p; }
}
