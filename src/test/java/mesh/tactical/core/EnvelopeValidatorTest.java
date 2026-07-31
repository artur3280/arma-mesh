package mesh.tactical.core;

import org.junit.jupiter.api.Test;
import java.security.KeyPair;
import java.time.*;
import static org.junit.jupiter.api.Assertions.*;

class EnvelopeValidatorTest {
    private final EnvelopeCodec codec = new EnvelopeCodec();
    private final EnvelopeValidator validator = new EnvelopeValidator(Clock.fixed(CoreFixtures.NOW, ZoneOffset.UTC), codec, Duration.ofDays(7));

    @Test void acceptsAuthenticEnvelopeAndRejectsMutation() throws Exception {
        KeyPair pair = CoreFixtures.keys(); Envelope signed = CoreFixtures.signed(pair, codec);
        assertTrue(validator.validate(signed, pair.getPublic()).accepted());
        Envelope mutated = new Envelope(signed.protocolVersion(), signed.messageId(), signed.source(), signed.recipient(), signed.createdAt(),
                signed.expiresAt(), 7, signed.payloadKind(), signed.deliveryToken(), signed.ciphertext(), signed.signature());
        assertEquals(EnvelopeValidator.Rejection.BAD_SIGNATURE, validator.validate(mutated, pair.getPublic()).rejection());
    }

    @Test void rejectsUnknownVersionAndExpiredEnvelope() {
        Envelope e = CoreFixtures.unsigned();
        Envelope wrongVersion = new Envelope(2, e.messageId(), e.source(), e.recipient(), e.createdAt(), e.expiresAt(), 8, e.payloadKind(), e.deliveryToken(), e.ciphertext(), e.signature());
        assertEquals(EnvelopeValidator.Rejection.VERSION, validator.validate(wrongVersion, null).rejection());
        Envelope expired = new Envelope(1, e.messageId(), e.source(), e.recipient(), CoreFixtures.NOW.minusSeconds(20), CoreFixtures.NOW.minusSeconds(1), 8, e.payloadKind(), e.deliveryToken(), e.ciphertext(), e.signature());
        assertEquals(EnvelopeValidator.Rejection.TIME_WINDOW, validator.validate(expired, null).rejection());
    }
}
