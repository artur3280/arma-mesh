package mesh.tactical.core;

import java.time.Clock;
import java.time.Instant;
import java.util.*;

/** Bounded persist-before-forward abstraction (FR-RELAY-02, NFR-REL-01). */
public final class RelayQueue {
    public enum OfferResult { STORED, DUPLICATE, EXPIRED, HOPS_EXHAUSTED, CAPACITY_REJECTED }
    private record Entry(HopFrame frame, Instant storedAt) {}
    private final int capacity;
    private final Clock clock;
    private final LinkedHashMap<MessageId, Entry> queued = new LinkedHashMap<>();
    private final Map<MessageId, Instant> tombstones = new HashMap<>();

    public RelayQueue(int capacity, Clock clock) {
        if (capacity < 1) throw new IllegalArgumentException("capacity");
        this.capacity = capacity; this.clock = clock;
    }
    public synchronized OfferResult offer(HopFrame frame) {
        cleanup();
        MessageId id = frame.envelope().messageId();
        if (queued.containsKey(id) || tombstones.containsKey(id)) return OfferResult.DUPLICATE;
        if (!frame.envelope().expiresAt().isAfter(clock.instant())) return OfferResult.EXPIRED;
        if (frame.remainingHops() == 0) return OfferResult.HOPS_EXHAUSTED;
        if (queued.size() >= capacity) return OfferResult.CAPACITY_REJECTED;
        queued.put(id, new Entry(frame, clock.instant()));
        return OfferResult.STORED;
    }
    public synchronized List<HopFrame> readyToForward() {
        cleanup();
        return queued.values().stream().map(e -> e.frame.forwarded()).toList();
    }
    public synchronized boolean acknowledge(MessageId id) {
        Entry removed = queued.remove(id);
        if (removed == null) return false;
        tombstones.put(id, removed.frame.envelope().expiresAt()); return true;
    }
    public synchronized int size() { cleanup(); return queued.size(); }
    private void cleanup() {
        Instant now = clock.instant();
        queued.entrySet().removeIf(e -> !e.getValue().frame.envelope().expiresAt().isAfter(now));
        tombstones.entrySet().removeIf(e -> !e.getValue().isAfter(now));
    }
}
