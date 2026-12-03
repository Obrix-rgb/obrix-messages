package dev.obrix.messages;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.crypto.SecretKey;

/**
 * İnternet modu: kendi sunucumuz yok. Herkese açık bir ntfy aktarıcısı (relay) kullanılıyor.
 * Aktarıcı yalnızca şifreli paketi taşır; içerik uçtan uca şifreli (ECDH + AES-256-GCM).
 * Konular:  obxq-<kimlik>  gelen kutusu   ·   obxi-<kimlik>  açık anahtar kartı
 */
public class Relay {
    public static final String DEFAULT_BASE = "https://ntfy.sh";
    private static final ConcurrentHashMap<String, SecretKey> keys = new ConcurrentHashMap<>();
    private static final AtomicBoolean running = new AtomicBoolean(false);
    private static volatile String lastLog = "internet kapalı";
    private static Context ctx;
    private static long since = 0;      // saniye
    private static long lastProfile = 0;

    public static String logLine() { return lastLog; }

    public static String base() {
        SharedPreferences p = ctx.getSharedPreferences("id", Context.MODE_PRIVATE);
        return p.getString("relay", DEFAULT_BASE);
    }

    public static void setBase(String u) {
        ctx.getSharedPreferences("id", Context.MODE_PRIVATE).edit().putString("relay", u).apply();
    }

    private static void log(String s) { lastLog = s; android.util.Log.i("OBRIX", "relay: " + s); }

    public static void start(Context c) {
        ctx = c.getApplicationContext();
        if (!running.compareAndSet(false, true)) return;
        new Thread(new Runnable() { public void run() { loop(); } }, "obx-relay").start();
    }

    public static void stop() { running.set(false); }

    private static void loop() {
        while (running.get()) {
            try {
                if (System.currentTimeMillis() - lastProfile > 6L * 3600 * 1000) {
                    publishProfile();
                    lastProfile = System.currentTimeMillis();
                }
                stream();
            } catch (Exception e) {
                log("bağlantı hatası: " + e.getClass().getSimpleName() + " — yeniden deniyor");
                U.sleep(5000);
            }
        }
    }

    // ---------- HTTP yardımcıları ----------

    private static HttpURLConnection open(String path, String method) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(base() + path).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(15000);
        c.setReadTimeout(120000);
        c.setRequestProperty("User-Agent", "ObrixMessages/" + U.VER);
        return c;
    }

    private static boolean post(String topic, String body) {
        try {
            HttpURLConnection c = open("/" + topic, "POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
            byte[] b = body.getBytes("UTF-8");
            c.setFixedLengthStreamingMode(b.length);
            OutputStream o = c.getOutputStream();
            o.write(b);
            o.flush();
            o.close();
            int code = c.getResponseCode();
            c.disconnect();
            return code >= 200 && code < 300;
        } catch (Exception e) {
            log("gönderilemedi: " + e.getMessage());
            return false;
        }
    }

    // ---------- profil (açık anahtar kartı) ----------

    public static void publishProfile() {
        try {
            JSONObject j = new JSONObject();
            j.put("t", "p");
            j.put("f", Id.topicId(Id.pubId));
            j.put("n", Id.nick());
            j.put("k", U.b64(Id.pub.getEncoded()));
            boolean ok = post("obxi-" + Id.topicId(Id.pubId), j.toString());
            log(ok ? "anahtar kartı yayınlandı (" + Id.pubId + ")" : "anahtar kartı yayınlanamadı");
        } catch (Exception e) {}
    }

    /** Kişinin açık anahtarını aktarıcıdan alır (varsa önbellekten). */
    public static String fetchKey(String peerId) {
        String cached = Store.contactKey(peerId);
        if (cached != null && cached.length() > 0) return cached;
        try {
            HttpURLConnection c = open("/obxi-" + Id.topicId(peerId) + "/json?poll=1&since=all", "GET");
            InputStream in = c.getInputStream();
            BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            String line, key = null, nick = null;
            while ((line = r.readLine()) != null) {
                try {
                    JSONObject o = new JSONObject(line);
                    if (!"message".equals(o.optString("event"))) continue;
                    JSONObject m = new JSONObject(o.optString("message", "{}"));
                    if (!"p".equals(m.optString("t"))) continue;
                    key = m.optString("k");
                    nick = m.optString("n");
                } catch (Exception e) {}
            }
            r.close();
            c.disconnect();
            if (key != null && key.length() > 0) {
                Store.upsertContact(peerId, nick, key);
                log("anahtar alındı: " + (nick == null ? peerId : nick));
                return key;
            }
        } catch (Exception e) {
            log("anahtar alınamadı: " + e.getMessage());
        }
        return null;
    }

    // ---------- oturum anahtarı ----------

    private static SecretKey session(String peerId, String pubB64) throws Exception {
        String k = Id.topicId(peerId);
        SecretKey s = keys.get(k);
        if (s != null) return s;
        String pub = pubB64 != null && pubB64.length() > 0 ? pubB64 : fetchKey(peerId);
        if (pub == null) return null;
        PublicKey pk = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(U.unb64(pub)));
        s = Crypto.sessionKey(pk);
        keys.put(k, s);
        Store.upsertContact(k, Store.contactNick(k), pub);
        return s;
    }

    // ---------- gönderme ----------

    public static boolean send(String peerId, String msgId, String body) {
        try {
            SecretKey s = session(peerId, null);
            if (s == null) { log("anahtar yok: " + peerId); return false; }
            byte[] enc = Crypto.encrypt(s, body.getBytes("UTF-8"));
            JSONObject j = new JSONObject();
            j.put("t", "d");
            j.put("f", Id.topicId(Id.pubId));
            j.put("k", U.b64(Id.pub.getEncoded()));
            j.put("n", Id.nick());
            j.put("i", msgId);
            j.put("d", U.b64(enc));
            boolean ok = post("obxq-" + Id.topicId(peerId), j.toString());
            if (ok) log("gönderildi: " + peerId);
            return ok;
        } catch (Exception e) {
            log("hata: " + e.getMessage());
            return false;
        }
    }

    private static void ack(String peerId, String msgId) {
        try {
            JSONObject j = new JSONObject();
            j.put("t", "a");
            j.put("f", Id.topicId(Id.pubId));
            j.put("a", msgId);
            post("obxq-" + Id.topicId(peerId), j.toString());
        } catch (Exception e) {}
    }

    // ---------- dinleme ----------

    private static void stream() throws Exception {
        String path = "/obxq-" + Id.topicId(Id.pubId) + "/json?since=" + (since > 2 ? since - 2 : 0);
        HttpURLConnection c = open(path, "GET");
        log("dinleniyor: " + Id.pubId);
        BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
        String line;
        while (running.get() && (line = r.readLine()) != null) {
            try {
                JSONObject o = new JSONObject(line);
                String ev = o.optString("event");
                if ("open".equals(ev)) { log("bağlı — " + Id.pubId); continue; }
                if (!"message".equals(ev)) continue;
                long t = o.optLong("time", 0);
                if (t > since) since = t;
                String msg = o.optString("message", "");
                if (msg.length() == 0) continue;
                JSONObject m = new JSONObject(msg);
                handle(m);
            } catch (Exception e) {}
        }
        r.close();
        c.disconnect();
    }

    private static void handle(JSONObject m) throws Exception {
        String t = m.optString("t");
        String from = Id.topicId(m.optString("f"));
        if (from.length() == 0 || from.equals(Id.topicId(Id.pubId))) return;
        String nick = m.optString("n");
        Store.upsertContact(from, nick, m.optString("k"));
        if ("d".equals(t)) {
            String msgId = m.optString("i");
            SecretKey s = session(from, m.optString("k"));
            if (s == null) return;
            String body;
            try {
                body = new String(Crypto.decrypt(s, U.unb64(m.optString("d"))), "UTF-8");
            } catch (Exception e) {
                log("çözülemedi (" + from + ")");
                return;
            }
            Store.addMsg(msgId, "net:" + from, 0, body, 2);
            ack(from, msgId);
            log("mesaj alındı: " + (nick.length() > 0 ? nick : from));
        } else if ("a".equals(t)) {
            Store.setState(m.optString("a"), 2);
        }
    }
}
