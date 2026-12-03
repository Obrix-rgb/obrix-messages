package dev.obrix.messages;

import android.content.Context;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.crypto.SecretKey;

/**
 * Sunucusuz ağ katmanı.
 * - Aynı Wi-Fi / hotspot üzerindeki cihazları UDP broadcast ile bulur.
 * - Mesajlar TCP üzerinden, ECDH ile anlaşılan AES-256-GCM anahtarıyla şifreli gider.
 * - Hiçbir sunucuya bağlanılmaz, hiçbir veri cihaz dışına (hedef cihaz hariç) çıkmaz.
 */
public class Net {
    public static final int TCP_PORT = 47100;
    public static final int UDP_PORT = 47101;

    public static class Peer {
        public String fp = "";
        public String nick = "";
        public String ip = "";
        public int port = TCP_PORT;
        public long seen = 0;
        public volatile Socket sock;
        public volatile BufferedWriter out;
        public volatile SecretKey key;
    }

    private static final ConcurrentHashMap<String, Peer> peers = new ConcurrentHashMap<>();
    private static final AtomicBoolean running = new AtomicBoolean(false);
    private static volatile DatagramSocket udp;
    private static volatile String lastLog = "";
    private static Context appCtx;

    public static String logLine() { return lastLog; }

    public static Collection<Peer> peers() { return new ArrayList<>(peers.values()); }

    public static Peer peer(String fp) { return peers.get(fp); }

    static void log(String s) {
        lastLog = s;
        android.util.Log.i("YANKI", s);
    }

    public static void start(Context c) {
        if (!running.compareAndSet(false, true)) return;
        appCtx = c.getApplicationContext();
        new Thread(new Runnable() { public void run() { udpLoop(); } }, "yanki-udp").start();
        new Thread(new Runnable() { public void run() { announceLoop(); } }, "yanki-ann").start();
        new Thread(new Runnable() { public void run() { tcpLoop(); } }, "yanki-tcp").start();
    }

    // ---------- UDP: keşif ----------

    private static void udpLoop() {
        while (running.get()) {
            DatagramSocket d = null;
            try {
                d = new DatagramSocket(null);
                d.setReuseAddress(true);
                d.setBroadcast(true);
                d.bind(new InetSocketAddress(UDP_PORT));
                udp = d;
                log("Keşif dinleniyor :" + UDP_PORT);
                byte[] buf = new byte[1024];
                while (running.get()) {
                    DatagramPacket p = new DatagramPacket(buf, buf.length);
                    d.receive(p);
                    String m = new String(p.getData(), 0, p.getLength(), "UTF-8");
                    onAnnounce(m, p.getAddress());
                }
            } catch (Exception e) {
                log("UDP hata: " + e.getClass().getSimpleName() + " " + e.getMessage());
                U.sleep(1500);
            } finally {
                if (d != null) d.close();
                udp = null;
            }
        }
    }

    private static void onAnnounce(String m, InetAddress from) {
        try {
            String[] t = m.split(" ");
            if (t.length < 4 || !"YANKI1".equals(t[0])) return;
            String fp = t[1];
            if (fp.equals(Id.fp)) return;
            String nick = new String(U.unb64(t[2]), "UTF-8");
            int port = Integer.parseInt(t[3]);
            Peer pe = peers.get(fp);
            if (pe == null) {
                pe = new Peer();
                pe.fp = fp;
                Peer old = peers.putIfAbsent(fp, pe);
                if (old != null) pe = old;
                log("Yeni cihaz: " + nick + " (" + U.niceFp(fp) + ")");
            }
            pe.nick = nick;
            pe.ip = from.getHostAddress();
            pe.port = port;
            pe.seen = System.currentTimeMillis();
            Store.upsertPeer(fp, nick, pe.ip, pe.port);
            // karşı taraf bizi hemen görsün diye tek seferlik duyuru
            new Thread(new Runnable() { public void run() { U.sleep(120 + (long) (Math.random() * 250)); sendAnnounce(); } }).start();
        } catch (Exception e) {}
    }

    private static void announceLoop() {
        while (running.get()) {
            sendAnnounce();
            U.sleep(4000);
        }
    }

    private static void sendAnnounce() {
        DatagramSocket d = udp;
        if (d == null) return;
        try {
            String s = "YANKI1 " + Id.fp + " " + U.b64(Id.nick().getBytes("UTF-8")) + " " + TCP_PORT;
            byte[] b = s.getBytes("UTF-8");
            d.send(new DatagramPacket(b, b.length, InetAddress.getByName("255.255.255.255"), UDP_PORT));
            for (Peer pe : peers.values()) {
                if (pe.ip != null && pe.ip.length() > 0) {
                    try { d.send(new DatagramPacket(b, b.length, InetAddress.getByName(pe.ip), UDP_PORT)); } catch (Exception e) {}
                }
            }
        } catch (Exception e) {}
    }

    // ---------- TCP: mesajlar ----------

    private static void tcpLoop() {
        while (running.get()) {
            ServerSocket ss = null;
            try {
                ss = new ServerSocket();
                ss.setReuseAddress(true);
                ss.bind(new InetSocketAddress(TCP_PORT));
                log("Mesaj portu dinleniyor :" + TCP_PORT);
                while (running.get()) {
                    final Socket s = ss.accept();
                    new Thread(new Runnable() { public void run() { handle(s); } }, "yanki-conn").start();
                }
            } catch (Exception e) {
                log("TCP hata: " + e.getMessage());
                U.sleep(1500);
            } finally {
                if (ss != null) try { ss.close(); } catch (Exception e) {}
            }
        }
    }

    private static void handle(Socket s) {
        Peer pe = null;
        BufferedReader in = null;
        BufferedWriter out = null;
        try {
            s.setTcpNoDelay(true);
            s.setSoTimeout(20000);
            in = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
            out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), "UTF-8"));

            String hello = "HELLO " + Id.fp + " " + U.b64(Id.pub.getEncoded()) + " " + U.b64(Id.nick().getBytes("UTF-8"));
            out.write(hello + "\n");
            out.flush();

            String line = in.readLine();
            if (line == null) { s.close(); return; }
            String[] t = line.split(" ");
            if (t.length < 3 || !"HELLO".equals(t[0])) { s.close(); return; }
            String fp = t[1];
            if (fp.equals(Id.fp)) { s.close(); return; }
            PublicKey pk = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(U.unb64(t[2])));
            SecretKey key = Crypto.sessionKey(pk);
            String nick = t.length > 3 ? new String(U.unb64(t[3]), "UTF-8") : "?";

            pe = peers.get(fp);
            if (pe == null) {
                pe = new Peer();
                pe.fp = fp;
                Peer old = peers.putIfAbsent(fp, pe);
                if (old != null) pe = old;
            }
            pe.nick = nick;
            if (pe.ip == null || pe.ip.length() == 0) {
                String ipp = Store.peerIp(fp);
                if (ipp != null) {
                    int bar = ipp.indexOf('|');
                    pe.ip = ipp.substring(0, bar);
                    pe.port = Integer.parseInt(ipp.substring(bar + 1));
                }
            }
            synchronized (pe) {
                if (pe.sock != null && pe.sock != s) try { pe.sock.close(); } catch (Exception e) {}
                pe.sock = s;
                pe.out = out;
                pe.key = key;
            }
            Store.upsertPeer(fp, nick, pe.ip == null ? "" : pe.ip, pe.port);
            log("Bağlantı kuruldu: " + nick);
            s.setSoTimeout(0);

            while (true) {
                String l = in.readLine();
                if (l == null) break;
                if (l.startsWith("M ")) {
                    int sp = l.indexOf(' ', 2);
                    if (sp < 0) continue;
                    String id = l.substring(2, sp);
                    byte[] ct = U.unb64(l.substring(sp + 1));
                    String body;
                    try { body = new String(Crypto.decrypt(key, ct), "UTF-8"); }
                    catch (Exception e) { log("Çözülemedi: " + e.getMessage()); continue; }
                    Store.addMsg(id, fp, 0, body, 2);
                    try { out.write("A " + id + "\n"); out.flush(); } catch (Exception e) {}
                    log("Mesaj alındı: " + nick);
                } else if (l.startsWith("A ")) {
                    String mid = l.substring(2).trim();
                    Store.setState(mid, 2);
                } else if (l.startsWith("F ")) {
                    String[] p = l.split(" ", 4);
                    if (p.length < 4) continue;
                    String id = p[1];
                    String fname = new String(U.unb64(p[2]), "UTF-8");
                    byte[] data;
                    try { data = Crypto.decrypt(key, U.unb64(p[3])); }
                    catch (Exception e) { log("Dosya çözülemedi"); continue; }
                    String path = Relay.save(id, fname, data);
                    Store.addMsg(id, fp, 0, fname + " · " + Ui.human(data.length), 2, 1, path, fname);
                    try { out.write("A " + id + "\n"); out.flush(); } catch (Exception e) {}
                    log("Dosya alındı: " + fname);
                }
            }
        } catch (Exception e) {
            log("Bağlantı hatası: " + e.getClass().getSimpleName());
        } finally {
            if (pe != null) {
                synchronized (pe) {
                    if (pe.sock == s) { pe.sock = null; pe.out = null; pe.key = null; }
                }
            }
            try { if (in != null) in.close(); } catch (Exception e) {}
            try { if (out != null) out.close(); } catch (Exception e) {}
            try { s.close(); } catch (Exception e) {}
        }
    }

    /** Bağlantı yoksa kurmayı dener. true: artık gönderilebilir. */
    public static boolean link(Peer pe) {
        synchronized (pe) {
            if (pe.out != null && pe.sock != null && pe.sock.isConnected() && !pe.sock.isClosed()) return true;
        }
        if (pe.ip == null || pe.ip.length() == 0) {
            String ipp = Store.peerIp(pe.fp);
            if (ipp == null) return false;
            int bar = ipp.indexOf('|');
            pe.ip = ipp.substring(0, bar);
            pe.port = Integer.parseInt(ipp.substring(bar + 1));
        }
        try {
            final Socket s = new Socket();
            s.connect(new InetSocketAddress(pe.ip, pe.port), 4000);
            new Thread(new Runnable() { public void run() { handle(s); } }, "yanki-conn").start();
            for (int i = 0; i < 50; i++) {
                if (pe.out != null) return true;
                U.sleep(100);
            }
            try { s.close(); } catch (Exception e) {}
            return false;
        } catch (Exception e) {
            log("Bağlanamadı: " + pe.ip + " (" + e.getClass().getSimpleName() + ")");
            return false;
        }
    }

    /** Şifreli mesaj gönderir. */
    public static boolean send(String fp, String id, String body) {
        Peer pe = peers.get(fp);
        if (pe == null) return false;
        try {
            if (!link(pe)) return false;
            SecretKey key = pe.key;
            BufferedWriter out = pe.out;
            if (key == null || out == null) return false;
            byte[] enc = Crypto.encrypt(key, body.getBytes("UTF-8"));
            out.write("M " + id + " " + U.b64(enc) + "\n");
            out.flush();
            return true;
        } catch (Exception e) {
            log("Gönderilemedi: " + e.getMessage());
            synchronized (pe) { pe.out = null; pe.sock = null; pe.key = null; }
            return false;
        }
    }

    /** Yerel ağda dosya gönderir (base64 tek satır, ~1.9 MB sınır). */
    public static boolean sendFile(String fp, String id, String fname, byte[] data) {
        Peer pe = peers.get(fp);
        if (pe == null) return false;
        try {
            if (data.length > Relay.MAX_FILE) return false;
            if (!link(pe)) return false;
            BufferedWriter out = pe.out;
            SecretKey key = pe.key;
            if (out == null || key == null) return false;
            byte[] enc = Crypto.encrypt(key, data);
            String line = "F " + id + " " + U.b64(fname.getBytes("UTF-8")) + " " + U.b64(enc);
            out.write(line + "\n");
            out.flush();
            return true;
        } catch (Exception e) {
            log("Dosya gönderilemedi: " + e.getMessage());
            synchronized (pe) { pe.out = null; pe.sock = null; pe.key = null; }
            return false;
        }
    }

    public static boolean online(String fp) {
        Peer pe = peers.get(fp);
        return pe != null && pe.out != null;
    }

    public static List<Peer> snapshot() {
        List<Peer> l = new ArrayList<>(peers.values());
        return l;
    }
}
