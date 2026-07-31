package mesh.tactical.core;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;

/** Canonically signs and verifies delivery receipts with JCA Ed25519. */
public final class ReceiptAuthenticator {
    public DeliveryReceipt sign(DeliveryReceipt unsigned, PrivateKey key) throws GeneralSecurityException {
        if (unsigned.signature().length != 0) throw new IllegalArgumentException("receipt is already signed");
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(key); signer.update(signingBytes(unsigned));
        return copyWithSignature(unsigned, signer.sign());
    }

    public boolean verify(DeliveryReceipt receipt, PublicKey key) {
        if (receipt.protocolVersion() != Envelope.VERSION || receipt.signature().length == 0) return false;
        try {
            Signature verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(key); verifier.update(signingBytes(receipt));
            return verifier.verify(receipt.signature());
        } catch (GeneralSecurityException e) { return false; }
    }

    private byte[] signingBytes(DeliveryReceipt receipt) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(0x544D5243); // TMRC
            out.writeByte(receipt.protocolVersion()); out.write(receipt.messageId().bytes());
            out.write(receipt.originalSource().bytes()); out.write(receipt.recipient().bytes());
            out.write(receipt.deliveryToken()); out.writeLong(receipt.receivedAt().toEpochMilli());
            return bytes.toByteArray();
        } catch (IOException impossible) { throw new AssertionError(impossible); }
    }

    private static DeliveryReceipt copyWithSignature(DeliveryReceipt receipt, byte[] signature) {
        return new DeliveryReceipt(receipt.protocolVersion(), receipt.messageId(), receipt.originalSource(),
                receipt.recipient(), receipt.deliveryToken(), receipt.receivedAt(), signature);
    }
}
