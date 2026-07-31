package mesh.tactical.core;

import java.security.*;
import java.time.Instant;
import java.util.Arrays;

final class CoreFixtures {
    static final Instant NOW = Instant.parse("2026-07-30T12:00:00Z");
    static final DeviceId A = new DeviceId(fill(1));
    static final DeviceId B = new DeviceId(fill(2));
    static final MessageId ID = new MessageId(fill(3));
    static byte[] fill(int value) { byte[] bytes = new byte[16]; Arrays.fill(bytes, (byte) value); return bytes; }
    static byte[] token() { byte[] bytes = new byte[32]; Arrays.fill(bytes, (byte) 4); return bytes; }
    static KeyPair keys() throws GeneralSecurityException { return KeyPairGenerator.getInstance("Ed25519").generateKeyPair(); }
    static Envelope unsigned() {
        return new Envelope(1, ID, A, B, NOW, NOW.plusSeconds(3600), 8, (byte) 1, token(), new byte[]{7, 8, 9}, new byte[0]);
    }
    static Envelope signed(KeyPair pair, EnvelopeCodec codec) throws GeneralSecurityException {
        Envelope unsigned = unsigned();
        Signature signer = Signature.getInstance("Ed25519"); signer.initSign(pair.getPrivate()); signer.update(codec.signingBytes(unsigned));
        return new Envelope(unsigned.protocolVersion(), unsigned.messageId(), unsigned.source(), unsigned.recipient(),
                unsigned.createdAt(), unsigned.expiresAt(), unsigned.initialHopLimit(), unsigned.payloadKind(),
                unsigned.deliveryToken(), unsigned.ciphertext(), signer.sign());
    }
    private CoreFixtures() {}
}
