package mesh.tactical.core;

import java.security.PublicKey;
import java.security.Signature;
import java.time.Clock;
import java.time.Duration;

/** Structural and origin-authenticity gate. Uses the JCA Ed25519 provider, never custom crypto (ADR-0005). */
public final class EnvelopeValidator {
    public enum Rejection { VERSION, TIME_WINDOW, HOP_LIMIT, SOURCE_EQUALS_RECIPIENT, BAD_SIGNATURE }
    public record Result(boolean accepted, Rejection rejection) {
        static Result ok() { return new Result(true, null); }
        static Result reject(Rejection reason) { return new Result(false, reason); }
    }
    private final Clock clock;
    private final EnvelopeCodec codec;
    private final Duration maximumLifetime;

    public EnvelopeValidator(Clock clock, EnvelopeCodec codec, Duration maximumLifetime) {
        this.clock = clock; this.codec = codec; this.maximumLifetime = maximumLifetime;
    }
    public Result validate(Envelope e, PublicKey trustedOriginKey) {
        if (e.protocolVersion() != Envelope.VERSION) return Result.reject(Rejection.VERSION);
        if (!e.createdAt().isBefore(e.expiresAt()) || e.expiresAt().isBefore(clock.instant())
                || Duration.between(e.createdAt(), e.expiresAt()).compareTo(maximumLifetime) > 0)
            return Result.reject(Rejection.TIME_WINDOW);
        if (e.initialHopLimit() < 1 || e.initialHopLimit() > 32) return Result.reject(Rejection.HOP_LIMIT);
        if (e.source().equals(e.recipient())) return Result.reject(Rejection.SOURCE_EQUALS_RECIPIENT);
        if (trustedOriginKey != null && !verify(e, trustedOriginKey)) return Result.reject(Rejection.BAD_SIGNATURE);
        return Result.ok();
    }
    private boolean verify(Envelope e, PublicKey key) {
        try {
            Signature verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(key); verifier.update(codec.signingBytes(e)); return verifier.verify(e.signature());
        } catch (Exception ignored) { return false; }
    }
}
