package mesh.tactical.core;

import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.security.Signature;

/** Signs immutable origin fields with the platform Ed25519 implementation (ADR-0005). */
public final class EnvelopeSigner {
    private final EnvelopeCodec codec;

    public EnvelopeSigner(EnvelopeCodec codec) { this.codec = codec; }

    public Envelope sign(Envelope unsigned, PrivateKey key) throws GeneralSecurityException {
        if (unsigned.signature().length != 0) throw new IllegalArgumentException("envelope is already signed");
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(key);
        signer.update(codec.signingBytes(unsigned));
        return new Envelope(unsigned.protocolVersion(), unsigned.messageId(), unsigned.source(), unsigned.recipient(),
                unsigned.createdAt(), unsigned.expiresAt(), unsigned.initialHopLimit(), unsigned.payloadKind(),
                unsigned.deliveryToken(), unsigned.ciphertext(), signer.sign());
    }
}
