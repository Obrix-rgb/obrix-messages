package dev.obrix.messages;

import android.util.Base64;
import java.security.MessageDigest;

public class U {
    public static String b64(byte[] b) { return b == null ? "" : Base64.encodeToString(b, Base64.NO_WRAP); }
    public static byte[] unb64(String s) { return Base64.decode(s, Base64.NO_WRAP); }

    public static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < b.length; i++) sb.append(String.format("%02x", b[i] & 0xff));
        return sb.toString();
    }

    public static byte[] sha(byte[]... parts) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (byte[] p : parts) md.update(p);
            return md.digest();
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    public static String niceFp(String fp) {
        // 16 hex -> "a1b2 c3d4 e5f6 7890"
        if (fp == null || fp.length() < 16) return fp == null ? "" : fp;
        return fp.substring(0, 4) + " " + fp.substring(4, 8) + " " + fp.substring(8, 12) + " " + fp.substring(12, 16);
    }

    public static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) {} }
}
