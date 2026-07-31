package mesh.tactical.core;

import java.time.Instant;
import java.util.Arrays;

/** Immutable, endpoint-encrypted origin envelope (FR-MSG-01, FR-RELAY-01). */
public record Envelope(
        int protocolVersion,
        MessageId messageId,
        DeviceId source,
        DeviceId recipient,
        Instant createdAt,
        Instant expiresAt,
        int initialHopLimit,
        byte payloadKind,
        byte[] deliveryToken,
        byte[] ciphertext,
        byte[] signature
) {
    public static final int VERSION = 1;
    public static final int TOKEN_SIZE = 32;
    public static final int MAX_CIPHERTEXT_BYTES = 64 * 1024;
    public static final int MAX_SIGNATURE_BYTES = 128;

    public Envelope {
        if (messageId == null || source == null || recipient == null || createdAt == null || expiresAt == null)
            throw new IllegalArgumentException("required envelope field missing");
        deliveryToken = copyBounded(deliveryToken, TOKEN_SIZE, TOKEN_SIZE, "delivery token");
        ciphertext = copyBounded(ciphertext, 1, MAX_CIPHERTEXT_BYTES, "ciphertext");
        signature = copyBounded(signature, 0, MAX_SIGNATURE_BYTES, "signature");
    }

    private static byte[] copyBounded(byte[] value, int min, int max, String name) {
        if (value == null || value.length < min || value.length > max) throw new IllegalArgumentException("invalid " + name);
        return value.clone();
    }
    @Override public byte[] deliveryToken() { return deliveryToken.clone(); }
    @Override public byte[] ciphertext() { return ciphertext.clone(); }
    @Override public byte[] signature() { return signature.clone(); }
    @Override public boolean equals(Object o) {
        if (!(o instanceof Envelope e)) return false;
        return protocolVersion == e.protocolVersion && initialHopLimit == e.initialHopLimit && payloadKind == e.payloadKind
                && messageId.equals(e.messageId) && source.equals(e.source) && recipient.equals(e.recipient)
                && createdAt.equals(e.createdAt) && expiresAt.equals(e.expiresAt)
                && Arrays.equals(deliveryToken, e.deliveryToken) && Arrays.equals(ciphertext, e.ciphertext)
                && Arrays.equals(signature, e.signature);
    }
    @Override public int hashCode() { return messageId.hashCode(); }
    @Override public String toString() { return "Envelope[metadata redacted]"; }
}
