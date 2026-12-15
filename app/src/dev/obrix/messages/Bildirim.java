package dev.obrix.messages;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

/* loaded from: /home/agora/work/apk/classes.dex */
public final class Bildirim {
    public static final int ID_ARAMA = 2;
    public static final int ID_MESAJ = 1;
    public static final int ID_SERVIS = 3;
    public static final String K_ARAMA = "aramalar";
    public static final String K_MESAJ = "mesajlar";

    private Bildirim() {
    }

    public static void kanallar(Context context) {
        NotificationManager notificationManager = (NotificationManager) context.getSystemService("notification");
        if (notificationManager == null) {
            return;
        }
        NotificationChannel notificationChannel = new NotificationChannel(K_MESAJ, "Mesajlar", 3);
        notificationChannel.setDescription("Gelen mesajlar");
        notificationManager.createNotificationChannel(notificationChannel);
        NotificationChannel notificationChannel2 = new NotificationChannel(K_ARAMA, "Aramalar", 4);
        notificationChannel2.setDescription("Gelen sesli aramalar");
        notificationManager.createNotificationChannel(notificationChannel2);
    }

    private static boolean izinli(Context context) {
        NotificationManager notificationManager = (NotificationManager) context.getSystemService("notification");
        return notificationManager != null && notificationManager.areNotificationsEnabled();
    }

    public static void goster(Context context, String str, String str2) {
        NotificationManager notificationManager;
        if (izinli(context) && (notificationManager = (NotificationManager) context.getSystemService("notification")) != null) {
            Intent intent = new Intent(context, (Class<?>) MainActivity.class);
            intent.setFlags(335544320);
            try {
                notificationManager.notify((int) (System.currentTimeMillis() & 65535), new Notification.Builder(context, K_MESAJ).setContentTitle(str).setContentText(str2).setSmallIcon(R.drawable.ikon_kucuk).setAutoCancel(true).setContentIntent(PendingIntent.getActivity(context, 0, intent, 201326592)).build());
            } catch (Exception unused) {
            }
        }
    }

    public static void arama(Context context, String str, String str2) {
        NotificationManager notificationManager;
        if (izinli(context) && (notificationManager = (NotificationManager) context.getSystemService("notification")) != null) {
            Intent intent = new Intent(context, (Class<?>) MainActivity.class);
            intent.setFlags(335544320);
            intent.putExtra("arama", str2);
            try {
                notificationManager.notify(2, new Notification.Builder(context, K_ARAMA).setContentTitle("Gelen arama").setContentText(str + " seni arıyor").setSmallIcon(R.drawable.ikon_kucuk).setOngoing(true).setContentIntent(PendingIntent.getActivity(context, 1, intent, 201326592)).build());
            } catch (Exception unused) {
            }
        }
    }

    public static void aramaIptal(Context context) {
        NotificationManager notificationManager = (NotificationManager) context.getSystemService("notification");
        if (notificationManager != null) {
            notificationManager.cancel(2);
        }
    }

    public static Notification servisBildirimi(Context context) {
        return new Notification.Builder(context, K_MESAJ).setContentTitle("Obrix Messages").setContentText("Tor üzerinden dinleniyor — veriler yalnız bu cihazda").setSmallIcon(R.drawable.ikon_kucuk).setOngoing(true).setContentIntent(PendingIntent.getActivity(context, 2, new Intent(context, (Class<?>) MainActivity.class), 201326592)).build();
    }

    public static final int ID_GUNCELLEME = 4;

    /** Yeni sürüm yayında: kalıcı bildirim (dokununca Ayarlar → Güncelleme açılır). */
    public static void guncelleme(Context context, String surum) {
        NotificationManager nm = (NotificationManager) context.getSystemService("notification");
        if (nm == null || !izinli(context)) return;
        Intent intent = new Intent(context, (Class<?>) MainActivity.class);
        intent.setFlags(335544320);
        intent.putExtra("guncelleme", 1);
        try {
            nm.notify(ID_GUNCELLEME, new Notification.Builder(context, K_MESAJ)
                    .setContentTitle("Güncelleme hazır: " + surum)
                    .setContentText("Obrix Messages " + surum + " yüklensin mi? Güncellenmeden kullanılamaz.")
                    .setSmallIcon(R.drawable.ikon_kucuk)
                    .setOngoing(true)
                    .setAutoCancel(true)
                    .setContentIntent(PendingIntent.getActivity(context, 4, intent, 201326592))
                    .build());
        } catch (Exception ignored) {
        }
    }

    public static void guncellemeIptal(Context context) {
        NotificationManager nm = (NotificationManager) context.getSystemService("notification");
        if (nm != null) nm.cancel(ID_GUNCELLEME);
    }
}
