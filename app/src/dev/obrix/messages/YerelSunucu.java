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

    /* JADX INFO: Access modifiers changed from: private */
    public void dongu() {
        while (this.calisiyor) {
            try {
                final Socket accept = this.ss.accept();
                Thread thread = new Thread(new Runnable() { // from class: dev.obrix.messages.YerelSunucu$$ExternalSyntheticLambda0
                    @Override // java.lang.Runnable
                    public final void run() {
                        YerelSunucu.this.lambda$dongu$0(accept);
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

    /* JADX INFO: Access modifiers changed from: private */
    /* JADX WARN: Removed duplicated region for block: B:79:0x0181 A[Catch: Exception -> 0x0193, TRY_ENTER, TRY_LEAVE, TryCatch #3 {Exception -> 0x0193, blocks: (B:18:0x005b, B:27:0x006e, B:66:0x0118, B:79:0x0181, B:103:0x0192, B:102:0x018f, B:4:0x000a, B:5:0x0021, B:7:0x0027, B:9:0x0034, B:12:0x003b, B:15:0x004c, B:23:0x0060, B:30:0x0072, B:32:0x007f, B:34:0x008d, B:39:0x00a8, B:42:0x00c8, B:47:0x00d1, B:50:0x00c3, B:58:0x00dd, B:60:0x00e3, B:61:0x00e7, B:64:0x0109, B:69:0x011c, B:71:0x012a, B:74:0x0133, B:76:0x0139, B:77:0x017c, B:82:0x0151, B:84:0x0159, B:85:0x0169, B:86:0x0177, B:97:0x0189), top: B:2:0x000a, inners: #0, #2 }] */
    /* JADX WARN: Removed duplicated region for block: B:81:0x0193 A[ORIG_RETURN, RETURN] */
    /* renamed from: istek, reason: merged with bridge method [inline-methods] */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    public void lambda$dongu$0(java.net.Socket r19) {
        /*
            Method dump skipped, instructions count: 404
            To view this dump add '--comments-level debug' option
        */
        throw new UnsupportedOperationException("Method not decompiled: dev.obrix.messages.YerelSunucu.lambda$dongu$0(java.net.Socket):void");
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
