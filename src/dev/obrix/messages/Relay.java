package dev.obrix.messages;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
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
 * İnternet modu: kişisel sunucu yok, herkese açık bir ntfy aktarıcısı kullanılıyor.
 * Aktarıcı yalnızca ŞİFRELİ paketi taşır (ECDH + AES-256-GCM); metni göremez.
 * Kişi listesi, mesaj geçmişi, anahtarlar aktarıcıda tutulmaz — yalnız cihazda.
 *
 * Konular:  obxq-<kimlik> gelen kutusu · obxi-<kimlik> açık anahtar kartı
 * Dosyalar: aktarıcıya şifreli blob olarak yüklenir, adres mesajla gönderilir.
 */
public class Relay {
    public static final String DEFAULT_BASE = "https://ntfy.sh";
    public static final int MAX_FILE = 1900 * 1024;   // ntfy.sh: 2 MB/dosya, 20 MB/ziyaretçi

    private static final ConcurrentHashMap<String, SecretKey> keys = new ConcurrentHashMap<>();
    private static final AtomicBoolean running = new AtomicBoolean(false);
    private static volatile String lastLog = "internet kapalı";
    private static Context ctx;
    private static long since = 0;      // saniye
    private static long lastProfile = 0;

    public static String logLine() { return lastLog; }

    private static void log(String s) { lastLog = s; android.util.Log.i("OBRIX", "relay: " + s); }

    public static String base() {
        SharedPreferences p = ctx.getSharedPreferences("id", Context.MODE_PRIVATE);
        return p.getString("relay", DEFAULT_BASE);
    }

    public static void setBase(String u) {
        ctx.getSharedPreferences("id", Context.MODE_PRIVATE).edit().putString("relay", u).apply();
    }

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

    private static String postRaw(String topic, byte[] body, String contentType, String filename) {
        try {
            HttpURLConnection c = open("/" + topic, "PUT");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", contentType == null ? "text/plain; charset=utf-8" : contentType);
            if (filename != null) c.setRequestProperty("Filename", filename);
            c.setFixedLengthStreamingMode(body.length);
            OutputStream o = c.getOutputStream();
            o.write(body);
            o.flush();
            o.close();
            int code = c.getResponseCode();
            String txt = "";
            if (code >= 200 && code < 300) {
                try {
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    InputStream in = c.getInputStream();
                    byte[] b = new byte[4096];
                    int n;
                    while ((n = in.read(b)) > 0) bo.write(b, 0, n);
                    in.close();
                    txt = new String(bo.toByteArray(), "UTF-8");
                } catch (Exception e) {}
            }
            c.disconnect();
            return code >= 200 && code < 300 ? txt : null;
        } catch (Exception e) {
            log("gönderilemedi: " + e.getMessage());
            return null;
        }
    }

    private static boolean post(String topic, String body) {
        try {
            return postRaw(topic, body.getBytes("UTF-8"), "text/plain; charset=utf-8", null) != null;
        } catch (Exception e) {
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
            BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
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

    /** Dosyayı şifreleyip aktarıcıya yükler, adresi şifreli mesajla bildirir. */
    public static boolean sendFile(String peerId, String msgId, String fname, byte[] data) {
        try {
            if (data.length > MAX_FILE) { log("dosya çok büyük: " + Ui.human(data.length)); return false; }
            SecretKey s = session(peerId, null);
            if (s == null) { log("anahtar yok: " + peerId); return false; }
            byte[] enc = Crypto.encrypt(s, data);
            String topic = "obxf-" + Id.topicId(Id.pubId) + "-" + Id.topicId(peerId).substring(0, 5)
                    + "-" + msgId.substring(0, 8);
            String resp = postRaw(topic, enc, "application/octet-stream", "blob.enc");
            if (resp == null) return false;
            String url = null;
            try {
                JSONObject o = new JSONObject(resp);
                JSONObject a = o.optJSONObject("attachment");
                if (a != null) url = a.optString("url");
            } catch (Exception e) {}
            if (url == null) { log("dosya adresi alınamadı"); return false; }
            JSONObject j = new JSONObject();
            j.put("t", "f");
            j.put("f", Id.topicId(Id.pubId));
            j.put("k", U.b64(Id.pub.getEncoded()));
            j.put("n", Id.nick());
            j.put("i", msgId);
            j.put("u", url);
            j.put("fn", fname);
            j.put("s", data.length);
            boolean ok = post("obxq-" + Id.topicId(peerId), j.toString());
            log(ok ? "dosya gönderildi: " + fname : "dosya bildirimi gönderilemedi");
            return ok;
        } catch (Exception e) {
            log("dosya hatası: " + e.getMessage());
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
                handle(new JSONObject(msg));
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
            if (Store.exists(msgId)) { ack(from, msgId); return; }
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
            ack(from, msgId);                 // onay yalnız mesaj KAYDEDİLDİKTEN sonra
            log("mesaj alındı: " + (nick.length() > 0 ? nick : from));
        } else if ("f".equals(t)) {
            String msgId = m.optString("i");
            String url = m.optString("u");
            String fname = m.optString("fn", "dosya");
            long size = m.optLong("s", 0);
            if (Store.exists(msgId)) { ack(from, msgId); return; }
            SecretKey s = session(from, m.optString("k"));
            if (s == null) return;
            String label = fname + " · " + Ui.human(size);
            int saved = 0;
            String path = null;
            try {
                byte[] enc = download(url);
                byte[] plain = Crypto.decrypt(s, enc);
                path = save(msgId, fname, plain);
                saved = 1;
            } catch (Exception e) {
                log("dosya alınamadı: " + e.getMessage());
            }
            Store.addMsg(msgId, "net:" + from, 0, label, 2, 1, path, fname);
            if (saved == 1) ack(from, msgId);
            log(saved == 1 ? ("dosya alındı: " + fname) : "dosya kaydedilemedi");
        } else if ("a".equals(t)) {
            String mid = m.optString("a");
            String owner = Store.msgPeer(mid);
            if (owner != null && owner.equals("net:" + from)) {
                Store.setState(mid, 2);       // ✓✓ = karşı taraf çözdü, başka kimse veremez
            }
        }
    }

    private static byte[] download(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(60000);
        c.setRequestProperty("User-Agent", "ObrixMessages/" + U.VER);
        InputStream in = c.getInputStream();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        int n;
        int total = 0;
        while ((n = in.read(b)) > 0) {
            total += n;
            if (total > 4 * 1024 * 1024) break;
            bo.write(b, 0, n);
        }
        in.close();
        c.disconnect();
        return bo.toByteArray();
    }

    /** Dosyayı uygulama dizinine kaydeder; API 29+ ise İndirilenler'e de kopyalar. */
    public static String save(String msgId, String fname, byte[] data) {
        try {
            File dir = new File(ctx.getFilesDir(), "files");
            dir.mkdirs();
            String safe = fname.replaceAll("[^A-Za-z0-9._-]", "_");
            File f = new File(dir, msgId.substring(0, 8) + "_" + safe);
            FileOutputStream fo = new FileOutputStream(f);
            fo.write(data);
            fo.close();
            try {
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    android.content.ContentValues v = new android.content.ContentValues();
                    v.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME,
                            fname.replaceAll("[^A-Za-z0-9._-]", "_"));
                    v.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, guessMime(fname));
                    v.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                            android.os.Environment.DIRECTORY_DOWNLOADS + "/Obrix");
                    android.net.Uri uri = ctx.getContentResolver().insert(
                            android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                    if (uri != null) {
                        OutputStream o = ctx.getContentResolver().openOutputStream(uri);
                        o.write(data);
                        o.close();
                    }
                }
            } catch (Exception e) {}
            return f.getAbsolutePath();
        } catch (Exception e) {
            return null;
        }
    }

    public static String guessMime(String name) {
        String n = name == null ? "" : name.toLowerCase();
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".gif")) return "image/gif";
        if (n.endsWith(".webp")) return "image/webp";
        if (n.endsWith(".pdf")) return "application/pdf";
        if (n.endsWith(".mp4")) return "video/mp4";
        if (n.endsWith(".mp3")) return "audio/mpeg";
        if (n.endsWith(".txt")) return "text/plain";
        return "application/octet-stream";
    }
}
