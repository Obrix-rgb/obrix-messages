package dev.obrix.messages;

import android.app.Application;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.text.DateFormat;
import java.util.Date;

public final class Uygulama extends Application {
    private static final String HATA_DOSYASI = "son-hata.txt";

    @Override
    public void onCreate() {
        super.onCreate();
        // Çökme günlüğü: bir sonraki açılışta "Ayarlar → Tanı" bölümünde görünür.
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                File f = new File(getFilesDir(), HATA_DOSYASI);
                PrintWriter pw = new PrintWriter(new FileWriter(f, false));
                pw.println("Zaman: " + DateFormat.getDateTimeInstance().format(new Date()));
                pw.println("Sürüm: " + surum());
                pw.println("İş parçacığı: " + t.getName());
                e.printStackTrace(pw);
                pw.close();
            } catch (Throwable ignored) {
            }
            try {
                android.os.Process.killProcess(android.os.Process.myPid());
            } catch (Throwable ignored) {
            }
            System.exit(10);
        });
        Bildirim.kanallar(this);
        Cekirdek.al(this);
    }

    private String surum() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }
}
