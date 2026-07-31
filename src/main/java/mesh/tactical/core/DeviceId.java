package mesh.tactical.core;

import java.security.SecureRandom;
import java.util.Arrays;

/** Random network identity; a callsign is deliberately not part of this type (FR-ID-01/02). */
public record DeviceId(byte[] bytes) implements Comparable<DeviceId> {
    public static final int SIZE = 16;

    public DeviceId {
        if (bytes == null || bytes.length != SIZE) throw new IllegalArgumentException("DeviceId must be 16 bytes");
        bytes = bytes.clone();
    }

    public static DeviceId random(SecureRandom random) {
        byte[] value = new byte[SIZE];
        random.nextBytes(value);
        return new DeviceId(value);
    }

    @Override public byte[] bytes() { return bytes.clone(); }
    @Override public int compareTo(DeviceId other) { return Arrays.compareUnsigned(bytes, other.bytes); }
    @Override public boolean equals(Object other) { return other instanceof DeviceId id && Arrays.equals(bytes, id.bytes); }
    @Override public int hashCode() { return Arrays.hashCode(bytes); }
    @Override public String toString() { return "DeviceId[redacted]"; }
}
