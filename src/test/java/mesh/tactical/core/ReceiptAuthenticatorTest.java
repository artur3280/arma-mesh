package mesh.tactical.core;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

class ReceiptAuthenticatorTest {
    @Test void authenticReceiptPassesAndBoundFieldMutationFails() throws Exception {
        var recipientKeys = CoreFixtures.keys();
        ReceiptAuthenticator authenticator = new ReceiptAuthenticator();
        DeliveryReceipt unsigned = new DeliveryReceipt(Envelope.VERSION, CoreFixtures.ID, CoreFixtures.A,
                CoreFixtures.B, CoreFixtures.token(), Instant.parse("2026-07-31T00:00:00Z"), new byte[0]);
        DeliveryReceipt signed = authenticator.sign(unsigned, recipientKeys.getPrivate());
        assertTrue(authenticator.verify(signed, recipientKeys.getPublic()));
        DeliveryReceipt mutated = new DeliveryReceipt(signed.protocolVersion(), signed.messageId(), CoreFixtures.B,
                signed.recipient(), signed.deliveryToken(), signed.receivedAt(), signed.signature());
        assertFalse(authenticator.verify(mutated, recipientKeys.getPublic()));
        assertFalse(authenticator.verify(signed, CoreFixtures.keys().getPublic()));
    }
}
