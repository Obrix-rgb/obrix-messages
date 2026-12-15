package dev.obrix.messages;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/* loaded from: /home/agora/work/apk/classes.dex */
public final class YerelSunucu {
    private volatile boolean calisiyor;
    private final Cekirdek cekirdek;
    private final Context ctx;
    private final String jeton = Kripto.hex(Kripto.rastgele(12));
    private int port;
    private ServerSocket ss;

    public YerelSunucu(Context context) {
        this.ctx = context.getApplicationContext();
        this.cekirdek = Cekirdek.al(context);
    }

    public void basla() throws IOException {
        ServerSocket serverSocket = new ServerSocket(0, 24, InetAddress.getByName("127.0.0.1"));
        this.ss = serverSocket;
        this.port = serverSocket.getLocalPort();
        this.calisiyor = true;
        Thread thread = new Thread(new Runnable() { // from class: dev.obrix.messages.YerelSunucu$$ExternalSyntheticLambda1
            @Override // java.lang.Runnable
            public final void run() {
                YerelSunucu.this.dongu();
            }
        }, "yerel-sunucu");
        thread.setDaemon(true);
        thread.start();
    }

    public String url() {
        return "http://127.0.0.1:" + this.port + "/" + this.jeton + "/";
    }

    public void dur() {
        this.calisiyor = false;
        try {
            ServerSocket serverSocket = this.ss;
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException unused) {
        }
    }

    private void dongu() {
        while (this.calisiyor) {
            try {
                final Socket accept = this.ss.accept();
                Thread thread = new Thread(new Runnable() {
                    @Override // java.lang.Runnable
                    public final void run() {
                        istek(accept);
                    }
                }, "yerel-istek");
                thread.setDaemon(true);
                thread.start();
            } catch (Exception unused) {
                if (!this.calisiyor) {
                    return;
                } else {
                    try {
                        Thread.sleep(200L);
                    } catch (InterruptedException unused2) {
                    }
                }
            }
        }
    }

    /**
     * Tek HTTP isteği: arayüz (assets/ui) ya da medya (Range destekli) sunar.
     * Yalnız 127.0.0.1'e bağlı ve her açılışta rastgele jetonlu yolu doğrular.
     */
    private void istek(Socket soket) {
        Socket s = soket;
        try {
            s.setSoTimeout(15000);
            InputStream in = s.getInputStream();
            OutputStream out = new java.io.BufferedOutputStream(s.getOutputStream(), 65536);
            StringBuilder bas = new StringBuilder();
            int c;
            while ((c = in.read()) > 0) {
                bas.append((char) c);
                if (bas.length() > 8192) break;
                if (bas.length() >= 4 && bas.substring(bas.length() - 4).equals("\r\n\r\n")) break;
            }
            String[] satirlar = bas.toString().split("\r\n");
            if (satirlar.length == 0) return;
            String[] ilk = satirlar[0].split(" ");
            if (ilk.length < 2) return;
            String yontem = ilk[0];
            String yol = ilk[1];
            long baslangic = -1;
            long bitis = -1;
            for (int i = 0; i < satirlar.length; i++) {
                String h = satirlar[i];
                if (h.toLowerCase().startsWith("range:")) {
                    String v = h.substring(6).trim();
                    int es = v.indexOf('=');
                    int tir = v.indexOf('-');
                    try {
                        if (es >= 0 && tir > es) {
                            String a = v.substring(es + 1, tir).trim();
                            String b = v.substring(tir + 1).trim();
                            baslangic = a.isEmpty() ? -1L : Long.parseLong(a);
                            bitis = b.isEmpty() ? -1L : Long.parseLong(b);
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
            int soru = yol.indexOf('?');
            if (soru >= 0) yol = yol.substring(0, soru);
            yol = java.net.URLDecoder.decode(yol, "UTF-8");
            String onek = "/" + this.jeton + "/";
            if (!yol.startsWith(onek)) {
                yaz(out, "403 Forbidden", "text/plain", "yetkisiz".getBytes(StandardCharsets.UTF_8));
                return;
            }
            String kalan = yol.substring(onek.length());
            if (kalan.isEmpty() || kalan.equals("index.html")) {
                arayuz(out, "ui/index.html", yontem);
            } else if (kalan.startsWith("ui/")) {
                arayuz(out, "ui/" + kalan.substring(3), yontem);
            } else if (kalan.startsWith("m/")) {
                medya(out, kalan.substring(2), yontem, baslangic, bitis);
            } else {
                yaz(out, "404 Not Found", "text/plain", "yok".getBytes(StandardCharsets.UTF_8));
            }
            out.flush();
        } catch (Exception ignored) {
        } finally {
            try {
                s.close();
            } catch (Exception ignored) {
            }
        }
    }

    private void arayuz(OutputStream outputStream, String str, String str2) throws IOException {
        if (str.contains("..")) {
            yaz(outputStream, "403 Forbidden", "text/plain", new byte[0]);
            return;
        }
        try {
            InputStream open = this.ctx.getAssets().open(str);
            try {
                byte[] oku = oku(open);
                if (open != null) {
                    open.close();
                }
                yaz(outputStream, "200 OK", tur(str), oku);
            } finally {
            }
        } catch (IOException unused) {
            yaz(outputStream, "404 Not Found", "text/plain", "yok".getBytes(StandardCharsets.UTF_8));
        }
    }

    private void medya(OutputStream outputStream, String str, String str2, long j, long j2) throws IOException {
        if (!str.matches("[A-Za-z0-9_.-]{1,80}")) {
            yaz(outputStream, "400 Bad Request", "text/plain", new byte[0]);
            return;
        }
        File medyaDosya = this.cekirdek.medyaDosya(str);
        if (!medyaDosya.exists() || !medyaDosya.isFile()) {
            yaz(outputStream, "404 Not Found", "text/plain", "yok".getBytes(StandardCharsets.UTF_8));
            return;
        }
        String dosyaMime = this.cekirdek.depo.dosyaMime(str);
        long length = medyaDosya.length();
        long min = j < 0 ? 0L : Math.min(j, length);
        long min2 = j2 < 0 ? length - 1 : Math.min(j2, length - 1);
        if (min > min2) {
            min = 0;
        }
        long j3 = (min2 - min) + 1;
        boolean z = j >= 0 || j2 >= 0;
        StringBuilder sb = new StringBuilder("HTTP/1.1 ");
        sb.append(z ? "206 Partial Content" : "200 OK");
        sb.append("\r\nContent-Type: ");
        sb.append(dosyaMime);
        sb.append("\r\nContent-Length: ");
        sb.append(j3);
        sb.append("\r\nAccept-Ranges: bytes\r\n");
        if (z) {
            sb.append("Content-Range: bytes ");
            sb.append(min);
            sb.append('-');
            sb.append(min2);
            sb.append('/');
            sb.append(length);
            sb.append("\r\n");
        }
        sb.append("Cache-Control: no-store\r\nConnection: close\r\n\r\n");
        outputStream.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        if ("HEAD".equals(str2)) {
            outputStream.flush();
            return;
        }
        RandomAccessFile randomAccessFile = new RandomAccessFile(medyaDosya, "r");
        try {
            randomAccessFile.seek(min);
            byte[] bArr = new byte[65536];
            while (j3 > 0) {
                int read = randomAccessFile.read(bArr, 0, (int) Math.min(65536, j3));
                if (read <= 0) {
                    break;
                }
                outputStream.write(bArr, 0, read);
                j3 -= read;
            }
            randomAccessFile.close();
        } finally {
        }
    }

    private static byte[] oku(InputStream inputStream) throws IOException {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        byte[] bArr = new byte[8192];
        while (true) {
            int read = inputStream.read(bArr);
            if (read <= 0) {
                return byteArrayOutputStream.toByteArray();
            }
            byteArrayOutputStream.write(bArr, 0, read);
        }
    }

    private void yaz(OutputStream outputStream, String str, String str2, byte[] bArr) throws IOException {
        outputStream.write(("HTTP/1.1 " + str + "\r\nContent-Type: " + str2 + "\r\nContent-Length: " + bArr.length + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        outputStream.write(bArr);
    }

    private static String tur(String str) {
        String lowerCase = str.toLowerCase();
        if (lowerCase.endsWith(".html")) {
            return "text/html; charset=utf-8";
        }
        if (lowerCase.endsWith(".css")) {
            return "text/css; charset=utf-8";
        }
        if (lowerCase.endsWith(".js")) {
            return "application/javascript; charset=utf-8";
        }
        if (lowerCase.endsWith(".json")) {
            return "application/json; charset=utf-8";
        }
        if (lowerCase.endsWith(".png")) {
            return "image/png";
        }
        if (lowerCase.endsWith(".svg")) {
            return "image/svg+xml";
        }
        if (lowerCase.endsWith(".woff2")) {
            return "font/woff2";
        }
        if (lowerCase.endsWith(".jpg") || lowerCase.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        return "application/octet-stream";
    }
}
