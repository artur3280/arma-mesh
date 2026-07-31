package mesh.tactical.prototype;

import mesh.tactical.core.*;

import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.time.*;

/** Deterministic host-side functional scenario. It does not claim radio/device evidence. */
public final class FunctionalScenario {
    public record Result(int relaysTraversed, int remainingHops, DeliveryTracker.Status status) {}

    public Result run() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-07-31T00:00:00Z"), ZoneOffset.UTC);
        SecureRandom random = SecureRandom.getInstance("SHA1PRNG");
        random.setSeed(new byte[]{1, 9, 8, 4});
        DeviceId alpha = DeviceId.random(random), bravo = DeviceId.random(random);
        MessageId id = MessageId.random(random); byte[] token = new byte[Envelope.TOKEN_SIZE]; random.nextBytes(token);
        var alphaKeys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        var bravoKeys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        EnvelopeCodec codec = new EnvelopeCodec();
        byte[] opaqueCiphertextFixture = new byte[48]; random.nextBytes(opaqueCiphertextFixture);
        Envelope unsigned = new Envelope(Envelope.VERSION, id, alpha, bravo, clock.instant(),
                clock.instant().plus(Duration.ofHours(1)), 8, (byte) 1, token,
                opaqueCiphertextFixture, new byte[0]);
        Envelope envelope = new EnvelopeSigner(codec).sign(unsigned, alphaKeys.getPrivate());

        RelayQueue relay1 = new RelayQueue(16, clock), relay2 = new RelayQueue(16, clock);
        requireStored(relay1.offer(new HopFrame(envelope, envelope.initialHopLimit())));
        HopFrame afterRelay1 = relay1.readyToForward().getFirst();
        requireStored(relay2.offer(afterRelay1));

        // Bravo was absent until now: relay2 retained the opaque envelope before forwarding it.
        HopFrame atBravo = relay2.readyToForward().getFirst();
        EnvelopeValidator validator = new EnvelopeValidator(clock, codec, Duration.ofDays(7));
        if (!atBravo.envelope().recipient().equals(bravo)
                || !validator.validate(atBravo.envelope(), alphaKeys.getPublic()).accepted())
            throw new IllegalStateException("recipient rejected envelope");

        DeliveryReceipt receipt = new DeliveryReceipt(Envelope.VERSION, id, alpha, bravo, token, clock.instant(), new byte[0]);
        ReceiptAuthenticator receipts = new ReceiptAuthenticator();
        receipt = receipts.sign(receipt, bravoKeys.getPrivate());
        DeliveryTracker tracker = new DeliveryTracker(clock); tracker.track(envelope); tracker.markInTransit(id);
        boolean verified = receipts.verify(receipt, bravoKeys.getPublic());
        if (!tracker.acceptVerifiedReceipt(receipt, verified))
            throw new IllegalStateException("sender rejected receipt");
        relay1.acknowledge(id); relay2.acknowledge(id);
        return new Result(2, atBravo.remainingHops(), tracker.status(id));
    }

    private static void requireStored(RelayQueue.OfferResult result) {
        if (result != RelayQueue.OfferResult.STORED) throw new IllegalStateException("relay rejected envelope: " + result);
    }
}
