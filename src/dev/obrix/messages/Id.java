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

/** Cihaz kimliği: cihazda üretilen EC (P-256) anahtar çifti. Sunucu yok, hesap sunucusu yok. */
public class Id {
    private static final String B32 = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    public static PrivateKey priv;
    public static PublicKey pub;
    public static String fp;      // parmak izi = SHA-256(pub) ilk 16 hex
    public static String pubId;   // kısa kimlik (paylaşılan): 10 karakter base32
    private static SharedPreferences p;

    /** 5+5 biçiminde kısa kimlik. */
    public static String shortId(byte[] pubEnc) {
        byte[] h = U.sha(pubEnc);
        StringBuilder sb = new StringBuilder();
        int bits = 0, acc = 0;
        for (int i = 0; sb.length() < 10; i++) {
            acc = (acc << 8) | (h[i] & 0xff);
            bits += 8;
            while (bits >= 5 && sb.length() < 10) {
                bits -= 5;
                sb.append(B32.charAt((acc >> bits) & 31));
            }
        }
        String s = sb.toString();
        return s.substring(0, 5) + "-" + s.substring(5);
    }

    /** Kısa kimliği ağ konusu için sadeleştir (küçük harf, tiresiz). */
    public static String topicId(String id) {
        return id.replace("-", "").replace(" ", "").toLowerCase();
    }

    public static void init(Context c) {
        if (priv != null && p != null) return;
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
            pubId = shortId(pub.getEncoded());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static String nick() { return p == null ? "" : p.getString("nick", android.os.Build.MODEL); }
    public static String handle() { return p == null ? "" : p.getString("handle", ""); }
    public static void setProfile(String nick, String handle) {
        if (p != null) p.edit().putString("nick", nick).putString("handle", handle).apply();
    }
    public static boolean hasAccount() { return p != null && p.getBoolean("account", false); }
    public static void setAccount(boolean v) { if (p != null) p.edit().putBoolean("account", v).apply(); }

    /** Yedek kodu: priv|pub (base64). Telefon değişince hesabı geri yüklemek için. */
    public static String exportCode() {
        return "OBX1." + U.b64(priv.getEncoded()) + "." + U.b64(pub.getEncoded());
    }

    public static boolean importCode(String code) {
        String[] t = code.trim().split("\\.");
        if (t.length != 3 || !"OBX1".equals(t[0])) return false;
        try {
            KeyFactory kf = KeyFactory.getInstance("EC");
            PrivateKey pr = kf.generatePrivate(new PKCS8EncodedKeySpec(U.unb64(t[1])));
            PublicKey pu = kf.generatePublic(new X509EncodedKeySpec(U.unb64(t[2])));
            p.edit().putString("priv", U.b64(pr.getEncoded()))
                    .putString("pub", U.b64(pu.getEncoded())).apply();
            priv = pr;
            pub = pu;
            fp = U.hex(U.sha(pub.getEncoded())).substring(0, 16);
            pubId = shortId(pub.getEncoded());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void reset() {
        if (p != null) p.edit().clear().apply();
        priv = null; pub = null; fp = null; pubId = null; p = null;
    }
}
