package mesh.tactical.core;

import java.io.*;
import java.time.Instant;

/** Deterministic, length-bounded binary codec. This is prototype evidence toward OD-03, not its closure. */
public final class EnvelopeCodec {
    private static final int MAGIC = 0x544D5348; // TMSH
    private static final int MAX_FRAME = 70 * 1024;

    public byte[] encode(Envelope envelope) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(MAGIC); out.writeByte(envelope.protocolVersion());
            out.write(envelope.messageId().bytes()); out.write(envelope.source().bytes()); out.write(envelope.recipient().bytes());
            out.writeLong(envelope.createdAt().toEpochMilli()); out.writeLong(envelope.expiresAt().toEpochMilli());
            out.writeByte(envelope.initialHopLimit()); out.writeByte(envelope.payloadKind());
            writeBytes(out, envelope.deliveryToken()); writeBytes(out, envelope.ciphertext()); writeBytes(out, envelope.signature());
            return bytes.toByteArray();
        } catch (IOException impossible) { throw new AssertionError(impossible); }
    }

    public Envelope decode(byte[] frame) throws ProtocolException {
        if (frame == null || frame.length > MAX_FRAME) throw new ProtocolException("frame size rejected");
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(frame));
            if (in.readInt() != MAGIC) throw new ProtocolException("bad magic");
            int version = in.readUnsignedByte();
            byte[] message = in.readNBytes(MessageId.SIZE), source = in.readNBytes(DeviceId.SIZE), recipient = in.readNBytes(DeviceId.SIZE);
            requireLength(message, MessageId.SIZE); requireLength(source, DeviceId.SIZE); requireLength(recipient, DeviceId.SIZE);
            Instant created = Instant.ofEpochMilli(in.readLong()), expires = Instant.ofEpochMilli(in.readLong());
            int hops = in.readUnsignedByte(); byte kind = in.readByte();
            byte[] token = readBytes(in, Envelope.TOKEN_SIZE), ciphertext = readBytes(in, Envelope.MAX_CIPHERTEXT_BYTES);
            byte[] signature = readBytes(in, Envelope.MAX_SIGNATURE_BYTES);
            if (in.available() != 0) throw new ProtocolException("trailing data");
            return new Envelope(version, new MessageId(message), new DeviceId(source), new DeviceId(recipient), created,
                    expires, hops, kind, token, ciphertext, signature);
        } catch (EOFException | IllegalArgumentException e) {
            throw new ProtocolException("malformed frame", e);
        } catch (IOException e) { throw new ProtocolException("frame read failed", e); }
    }

    public byte[] signingBytes(Envelope e) {
        return encode(new Envelope(e.protocolVersion(), e.messageId(), e.source(), e.recipient(), e.createdAt(),
                e.expiresAt(), e.initialHopLimit(), e.payloadKind(), e.deliveryToken(), e.ciphertext(), new byte[0]));
    }
    private static void writeBytes(DataOutputStream out, byte[] value) throws IOException { out.writeInt(value.length); out.write(value); }
    private static byte[] readBytes(DataInputStream in, int max) throws IOException, ProtocolException {
        int size = in.readInt();
        if (size < 0 || size > max) throw new ProtocolException("field size rejected");
        byte[] value = in.readNBytes(size); requireLength(value, size); return value;
    }
    private static void requireLength(byte[] value, int expected) throws ProtocolException {
        if (value.length != expected) throw new ProtocolException("truncated frame");
    }
    public static final class ProtocolException extends Exception {
        public ProtocolException(String message) { super(message); }
        public ProtocolException(String message, Throwable cause) { super(message, cause); }
    }
}
