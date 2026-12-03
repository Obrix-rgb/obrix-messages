package dev.obrix.messages;

import android.content.Context;
import android.content.SharedPreferences;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;

/** Cihaz kimliği: cihazda üretilen EC (P-256) anahtar çifti. Sunucu yok, hesap yok. */
public class Id {
    public static PrivateKey priv;
    public static PublicKey pub;
    public static String fp; // parmak izi = SHA-256(pub) ilk 16 hex
    private static SharedPreferences p;

    public static void init(Context c) {
        if (priv != null) return;
        p = c.getSharedPreferences("id", Context.MODE_PRIVATE);
        try {
            KeyFactory kf = KeyFactory.getInstance("EC");
            String k = p.getString("priv", null);
            String u = p.getString("pub", null);
            if (k == null || u == null) {
                KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
                g.initialize(new ECGenParameterSpec("secp256r1"));
                KeyPair kp = g.generateKeyPair();
                priv = kp.getPrivate();
                pub = kp.getPublic();
                p.edit().putString("priv", U.b64(priv.getEncoded()))
                        .putString("pub", U.b64(pub.getEncoded())).apply();
            } else {
                priv = kf.generatePrivate(new PKCS8EncodedKeySpec(U.unb64(k)));
                pub = kf.generatePublic(new X509EncodedKeySpec(U.unb64(u)));
            }
            fp = U.hex(U.sha(pub.getEncoded())).substring(0, 16);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static String nick() {
        if (p == null) return "";
        return p.getString("nick", android.os.Build.MODEL);
    }

    public static void nick(String n) { if (p != null) p.edit().putString("nick", n).apply(); }
}
