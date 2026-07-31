package mesh.tactical.core;

/** Mutable per-hop information kept outside the signed origin envelope (ADR-0004/0005). */
public record HopFrame(Envelope envelope, int remainingHops) {
    public HopFrame {
        if (envelope == null || remainingHops < 0 || remainingHops > envelope.initialHopLimit())
            throw new IllegalArgumentException("invalid remaining hop count");
    }

    public HopFrame forwarded() {
        if (remainingHops == 0) throw new IllegalStateException("hop limit exhausted");
        return new HopFrame(envelope, remainingHops - 1);
    }
}
