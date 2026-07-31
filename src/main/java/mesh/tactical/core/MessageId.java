package mesh.tactical.core;

import java.security.SecureRandom;
import java.util.Arrays;

public record MessageId(byte[] bytes) {
    public static final int SIZE = 16;
    public MessageId {
        if (bytes == null || bytes.length != SIZE) throw new IllegalArgumentException("MessageId must be 16 bytes");
        bytes = bytes.clone();
    }
    public static MessageId random(SecureRandom random) {
        byte[] value = new byte[SIZE]; random.nextBytes(value); return new MessageId(value);
    }
    @Override public byte[] bytes() { return bytes.clone(); }
    @Override public boolean equals(Object other) { return other instanceof MessageId id && Arrays.equals(bytes, id.bytes); }
    @Override public int hashCode() { return Arrays.hashCode(bytes); }
    @Override public String toString() { return "MessageId[redacted]"; }
}
