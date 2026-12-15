package dev.obrix.messages;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** STUN çözümleme + Medya (UDP deliklama) birim testleri — JVM üzerinde çalışır. */
public final class TestMedya {
    static int ok = 0, hata = 0;

    static void kontrol(boolean k, String ad) {
        if (k) {
            ok++;
            System.out.println("  ✓ " + ad);
        } else {
            hata++;
            System.out.println("  ✗ " + ad);
        }
    }

    public static void main(String[] a) throws Exception {
        stunTest();
        medyaTest();
        System.out.println();
        System.out.println("Sonuç: " + ok + " başarılı, " + hata + " başarısız");
        System.exit(hata > 0 ? 1 : 0);
    }

    /** Sahte STUN sunucusu: Binding isteğine XOR-MAPPED-ADDRESS yanıtı verir. */
    static final class SahteStun implements Runnable {
        final DatagramSocket ss;
        final String ip;
        final int port;

        SahteStun(String ip, int port) throws Exception {
            this.ss = new DatagramSocket(0, InetAddress.getByName("127.0.0.1"));
            this.ip = ip;
            this.port = port;
            Thread t = new Thread(this);
            t.setDaemon(true);
            t.start();
        }

        int portu() {
            return ss.getLocalPort();
        }

        public void run() {
            try {
                byte[] b = new byte[512];
                DatagramPacket p = new DatagramPacket(b, b.length);
                ss.receive(p);
                byte[] tid = Arrays.copyOfRange(b, 8, 20);
                byte[] yanit = new byte[20 + 12];
                yanit[0] = 0x01;
                yanit[1] = 0x01;
                yanit[2] = 0x00;
                yanit[3] = 0x0C;
                yanit[4] = 0x21;
                yanit[5] = 0x12;
                yanit[6] = (byte) 0xA4;
                yanit[7] = 0x42;
                System.arraycopy(tid, 0, yanit, 8, 12);
                // attr: XOR-MAPPED-ADDRESS (0x0020), len 8
                yanit[20] = 0x00;
                yanit[21] = 0x20;
                yanit[22] = 0x00;
                yanit[23] = 0x08;
                yanit[24] = 0x00;
                yanit[25] = 0x01; // aile IPv4
                int xport = port ^ 0x2112;
                yanit[26] = (byte) (xport >> 8);
                yanit[27] = (byte) xport;
                String[] par = ip.split("\\.");
                int[] say = new int[4];
                for (int i = 0; i < 4; i++) say[i] = Integer.parseInt(par[i]);
                yanit[28] = (byte) (say[0] ^ 0x21);
                yanit[29] = (byte) (say[1] ^ 0x12);
                yanit[30] = (byte) (say[2] ^ 0xA4);
                yanit[31] = (byte) (say[3] ^ 0x42);
                ss.send(new DatagramPacket(yanit, yanit.length, p.getAddress(), p.getPort()));
            } catch (Exception ignored) {
            }
        }
    }

    static void stunTest() throws Exception {
        System.out.println("== STUN ==");
        SahteStun s = new SahteStun("203.0.113.5", 54321);
        try (DatagramSocket istemci = new DatagramSocket(0, InetAddress.getByName("127.0.0.1"))) {
            InetSocketAddress r = Stun.kesfet(istemci, new String[]{"127.0.0.1:" + s.portu()}, 2000);
            kontrol(r != null, "STUN yanıtı alındı");
            kontrol(r != null && "203.0.113.5".equals(r.getAddress().getHostAddress()) && r.getPort() == 54321,
                    "XOR-MAPPED-ADDRESS doğru çözüldü: " + (r == null ? "null" : r));
        }
        // Bozuk/tanınmayan yanıt → null
        kontrol(Stun.ayristir(new byte[30], 30, new byte[12]) == null, "geçersiz paket null döner");
        // Aday metni biçimleri
        kontrol("1.2.3.4:99".equals(Stun.adayMetni(new InetSocketAddress("1.2.3.4", 99))),
                "IPv4 aday biçimi");
    }

    static class Gozlemci implements Medya.Dinleyici {
        final AtomicReference<String> adres = new AtomicReference<>("");
        final CountDownLatch baglandi = new CountDownLatch(1);
        final AtomicInteger sesSayisi = new AtomicInteger();
        byte[] sonSes;

        @Override
        public void baglandi(String uzakAdres) {
            adres.set(uzakAdres);
            baglandi.countDown();
        }

        @Override
        public void ses(byte[] pcm16) {
            sonSes = pcm16;
            sesSayisi.incrementAndGet();
        }

        @Override
        public void kare(byte[] jpeg) {
        }

        @Override
        public void kapandi() {
        }
    }

    static void medyaTest() throws Exception {
        System.out.println("== Medya (UDP deliklama) ==");
        byte[] anahtar = Kripto.rastgele(32);
        Gozlemci g1 = new Gozlemci();
        Gozlemci g2 = new Gozlemci();
        Medya m1 = new Medya(anahtar, g1);
        Medya m2 = new Medya(anahtar, g2);
        // Aynı makinede: karşılıklı olarak 127.0.0.1 adayı ver
        m1.uzakAdaylar(List.of("127.0.0.1:" + m2.port()));
        m2.uzakAdaylar(List.of("127.0.0.1:" + m1.port()));
        m1.basla();
        m2.basla();
        kontrol(g1.baglandi.await(5, TimeUnit.SECONDS) && g2.baglandi.await(5, TimeUnit.SECONDS),
                "iki taraf UDP deliğinden birbirini buldu");
        kontrol(m1.bagli() && m2.bagli(), "her iki taraf da 'bağlı'");
        kontrol(g1.adres.get().startsWith("127.0.0.1:"), "uzak adres doğru: " + g1.adres.get());

        // Ses paketi: 16 kHz 20 ms = 320 örnek = 640 bayt
        byte[] pcm = Kripto.rastgele(640);
        m1.gonderSes(pcm);
        long bitis = System.currentTimeMillis() + 3000;
        while (g2.sesSayisi.get() == 0 && System.currentTimeMillis() < bitis) Thread.sleep(20);
        kontrol(g2.sesSayisi.get() == 1 && Arrays.equals(pcm, g2.sonSes), "ses paketi birebir ulaştı");

        // Yanlış anahtarlı üçüncü cihaz: paketleri çözemez ve bağlantı kurulamaz
        Gozlemci g3 = new Gozlemci();
        Medya m3 = new Medya(Kripto.rastgele(32), g3);
        m3.uzakAdaylar(List.of("127.0.0.1:" + m1.port()));
        m3.basla();
        Thread.sleep(1500);
        kontrol(!m3.bagli(), "yanlış anahtarla bağlantı kurulamaz (şifreli yoklama)");
        m3.durdur();

        // Görüntü: 1200 B'lik parçalara bölünen 5 KB kare birleştirilip ulaşmalı
        final AtomicReference<byte[]> kare = new AtomicReference<>(null);
        Gozlemci g5 = new Gozlemci() {
            @Override
            public void kare(byte[] jpeg) {
                kare.set(jpeg);
            }
        };
        // m2'nin dinleyicisi g2; kareyi almak için ikinci bir çift kur
        byte[] a2 = Kripto.rastgele(32);
        Medya x = new Medya(a2, g2);
        Medya y = new Medya(a2, g5);
        x.uzakAdaylar(List.of("127.0.0.1:" + y.port()));
        y.uzakAdaylar(List.of("127.0.0.1:" + x.port()));
        x.basla();
        y.basla();
        Thread.sleep(1200);
        byte[] jpeg = Kripto.rastgele(5000);
        x.gonderKare(jpeg);
        bitis = System.currentTimeMillis() + 3000;
        while (kare.get() == null && System.currentTimeMillis() < bitis) Thread.sleep(20);
        kontrol(kare.get() != null && Arrays.equals(jpeg, kare.get()), "5 KB kare parçalanıp birebir birleşti");

        m1.durdur();
        m2.durdur();
        x.durdur();
        y.durdur();
    }
}
