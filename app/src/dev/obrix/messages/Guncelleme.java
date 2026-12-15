package dev.obrix.messages;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.provider.Settings;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Güncelleme denetimi: GitHub Releases (Obrix-rgb/obrix-messages).
 * Yeni sürüm varsa uygulama kilitlenir; "İndir ve kur" ile yeni APK kurulur.
 * Sunucu olarak yalnız GitHub kullanılır (kendi sunucumuz yok).
 */
public final class Guncelleme {
    public static final String DEPO = "Obrix-rgb/obrix-messages";
    public static final String API = "https://api.github.com/repos/" + DEPO + "/releases/latest";
    public static final String SURUM_SAYFASI = "https://github.com/" + DEPO + "/releases/latest";

    private Guncelleme() {
    }

    public static int kodCoz(String surum) {
        try {
            String s = surum.trim();
            if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
            int tire = s.indexOf('-');
            if (tire > 0) s = s.substring(0, tire);
            String[] p = s.split("\\.");
            int a = Integer.parseInt(p[0]);
            int b = p.length > 1 ? Integer.parseInt(p[1]) : 0;
            int d = p.length > 2 ? Integer.parseInt(p[2]) : 0;
            return a * 10000 + b * 100 + d;
        } catch (Exception e) {
            return 0;
        }
    }

    private static int mevcutKod(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    private static String mevcutAd(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    public static Map<String, Object> kontrol(Context c) {
        Map<String, Object> sonuc = new LinkedHashMap<>();
        sonuc.put("ok", false);
        sonuc.put("guncel", true);
        sonuc.put("mevcut", mevcutAd(c));
        sonuc.put("mevcutKod", mevcutKod(c));
        try {
            HttpURLConnection h = (HttpURLConnection) new URL(API).openConnection();
            h.setRequestMethod("GET");
            h.setConnectTimeout(10000);
            h.setReadTimeout(15000);
            h.setRequestProperty("Accept", "application/vnd.github+json");
            h.setRequestProperty("User-Agent", "ObrixMessages-" + mevcutAd(c));
            int kod = h.getResponseCode();
            if (kod != 200) {
                sonuc.put("hata", "GitHub yanıtı: " + kod);
                return sonuc;
            }
            InputStream in = h.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int r;
            while ((r = in.read(b)) > 0) bo.write(b, 0, r);
            in.close();
            Map<String, Object> j = Json.nesneOku(new String(bo.toByteArray(), StandardCharsets.UTF_8));
            String etiket = Json.al(j, "tag_name", "");
            String surum = etiket.startsWith("v") || etiket.startsWith("V") ? etiket.substring(1) : etiket;
            int yeniKod = kodCoz(etiket);
            String url = "";
            long boyut = 0;
            for (Object o : Json.alDizi(j, "assets")) {
                if (!(o instanceof Map)) continue;
                @SuppressWarnings("unchecked")
                Map<String, Object> a = (Map<String, Object>) o;
                String ad = Json.al(a, "name", "");
                if (ad.toLowerCase().endsWith(".apk")) {
                    url = Json.al(a, "browser_download_url", "");
                    boyut = Json.alSayi(a, "size", 0);
                    break;
                }
            }
            sonuc.put("ok", true);
            sonuc.put("surum", surum);
            sonuc.put("kod", yeniKod);
            sonuc.put("notlar", Json.al(j, "body", ""));
            sonuc.put("url", url);
            sonuc.put("boyut", boyut);
            sonuc.put("guncel", !(yeniKod > mevcutKod(c) && !url.isEmpty()));
            if (yeniKod > mevcutKod(c) && url.isEmpty()) sonuc.put("hata", "Yeni sürümde APK eki yok");
            return sonuc;
        } catch (Exception e) {
            sonuc.put("hata", e.getClass().getSimpleName() + ": " + e.getMessage());
            return sonuc;
        }
    }

    /**
     * Güncellemeyi tarayıcıda açar (GitHub Releases sayfası).
     * APK'yı uygulama kendisi indirip kurmaz: "bilinmeyen uygulama yükleme" izni
     * istenmez, Play Protect'ın "zararlı uygulama engellendi" uyarısına yol açmaz.
     */
    public static Map<String, Object> ac(Context c, String url) {
        try {
            String hedef = (url == null || url.isEmpty()) ? SURUM_SAYFASI : url;
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(hedef));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            Map<String, Object> m = Cekirdek.basarili("İndirme sayfası açıldı. APK'yı indirip kur.");
            m.put("url", hedef);
            return m;
        } catch (Exception e) {
            return Cekirdek.hata("Tarayıcı açılamadı: " + e.getMessage());
        }
    }
}
