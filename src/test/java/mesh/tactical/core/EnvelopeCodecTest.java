package mesh.tactical.core;

import org.junit.jupiter.api.Test;
import java.security.SecureRandom;
import static org.junit.jupiter.api.Assertions.*;

class EnvelopeCodecTest {
    private final EnvelopeCodec codec = new EnvelopeCodec();

    @Test void deterministicRoundTrip() throws Exception {
        Envelope envelope = CoreFixtures.unsigned();
        assertArrayEquals(codec.encode(envelope), codec.encode(envelope));
        assertEquals(envelope, codec.decode(codec.encode(envelope)));
    }

    @Test void arbitraryInputIsRejectedWithoutRuntimeFailure() {
        SecureRandom random = new SecureRandom(new byte[]{1, 2, 3});
        for (int i = 0; i < 5_000; i++) {
            byte[] input = new byte[random.nextInt(2048)]; random.nextBytes(input);
            try { codec.decode(input); } catch (EnvelopeCodec.ProtocolException expected) { /* typed rejection */ }
        }
    }

    @Test void rejectsTrailingAndOversizedFrames() {
        byte[] valid = codec.encode(CoreFixtures.unsigned());
        byte[] trailing = java.util.Arrays.copyOf(valid, valid.length + 1);
        assertThrows(EnvelopeCodec.ProtocolException.class, () -> codec.decode(trailing));
        assertThrows(EnvelopeCodec.ProtocolException.class, () -> codec.decode(new byte[71 * 1024]));
    }
}
