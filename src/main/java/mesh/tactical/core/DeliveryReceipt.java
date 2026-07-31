package mesh.tactical.core;

import java.time.Instant;

/** End-to-end receipt signed by the intended recipient (FR-ACK-01). */
public record DeliveryReceipt(
        int protocolVersion,
        MessageId messageId,
        DeviceId originalSource,
        DeviceId recipient,
        byte[] deliveryToken,
        Instant receivedAt,
        byte[] signature
) {
    public DeliveryReceipt {
        if (messageId == null || originalSource == null || recipient == null || receivedAt == null)
            throw new IllegalArgumentException("required receipt field missing");
        if (deliveryToken == null || deliveryToken.length != Envelope.TOKEN_SIZE)
            throw new IllegalArgumentException("invalid delivery token");
        if (signature == null || signature.length > Envelope.MAX_SIGNATURE_BYTES)
            throw new IllegalArgumentException("invalid signature");
        deliveryToken = deliveryToken.clone();
        signature = signature.clone();
    }
    @Override public byte[] deliveryToken() { return deliveryToken.clone(); }
    @Override public byte[] signature() { return signature.clone(); }
    @Override public String toString() { return "DeliveryReceipt[metadata redacted]"; }
}
