package dev.obrix.messages;

import java.security.PublicKey;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** ECDH (P-256) + SHA-256 -> AES-256-GCM. */
public class Crypto {
    private static final SecureRandom R = new SecureRandom();

    public static SecretKey sessionKey(PublicKey peer) throws Exception {
        KeyAgreement ka = KeyAgreement.getInstance("ECDH");
        ka.init(Id.priv);
        ka.doPhase(peer, true);
        byte[] secret = ka.generateSecret();
        byte[] k = U.sha(secret, "yanki-v1".getBytes("UTF-8"));
        return new SecretKeySpec(k, "AES");
    }

    public static byte[] encrypt(SecretKey key, byte[] plain) throws Exception {
        byte[] iv = new byte[12];
        R.nextBytes(iv);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
        byte[] ct = c.doFinal(plain);
        byte[] out = new byte[12 + ct.length];
        System.arraycopy(iv, 0, out, 0, 12);
        System.arraycopy(ct, 0, out, 12, ct.length);
        return out;
    }

    public static byte[] decrypt(SecretKey key, byte[] data) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, data, 0, 12));
        return c.doFinal(data, 12, data.length - 12);
    }
}
