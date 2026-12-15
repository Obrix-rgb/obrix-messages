package dev.obrix.messages;

import android.content.Context;
import android.graphics.ImageFormat;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.graphics.YuvImage;
import android.hardware.Camera;

import java.io.ByteArrayOutputStream;

/** Kamera yakalama (Camera1 API). NV21 kareleri JPEG'e çevirir (~6 fps). */
public final class Kamera {
    public interface KareDinleyici {
        void kare(byte[] jpeg);
    }

    private static Camera kamera;
    private static SurfaceTexture yuzey;
    private static long sonGonderim;
    private static int aralik = 150;
    private static int genislik = 640;
    private static int yukseklik = 480;

    private Kamera() {
    }

    public static synchronized boolean acik() {
        return kamera != null;
    }

    public static synchronized void basla(Context ctx, final KareDinleyici dinleyici) {
        if (kamera != null) return;
        try {
            kamera = Camera.open(arkaKamera());
        } catch (Exception e) {
            kamera = null;
            return;
        }
        try {
            Camera.Parameters p = kamera.getParameters();
            Camera.Size secili = enYakin(p.getSupportedPreviewSizes(), genislik, yukseklik);
            if (secili != null) {
                genislik = secili.width;
                yukseklik = secili.height;
                p.setPreviewSize(genislik, yukseklik);
            }
            p.setPreviewFormat(ImageFormat.NV21);
            try {
                p.setPreviewFpsRange(10000, 15000);
            } catch (Exception ignored) {
            }
            kamera.setParameters(p);
            yuzey = new SurfaceTexture(0);
            kamera.setPreviewTexture(yuzey);
            final int g = genislik;
            final int y = yukseklik;
            kamera.setPreviewCallback(new Camera.PreviewCallback() {
                @Override
                public void onPreviewFrame(byte[] veri, Camera kam) {
                    long simdi = System.currentTimeMillis();
                    if (simdi - sonGonderim < aralik) return;
                    sonGonderim = simdi;
                    try {
                        YuvImage yuv = new YuvImage(veri, ImageFormat.NV21, g, y, null);
                        ByteArrayOutputStream bo = new ByteArrayOutputStream();
                        yuv.compressToJpeg(new Rect(0, 0, g, y), 45, bo);
                        dinleyici.kare(bo.toByteArray());
                    } catch (Exception ignored) {
                    }
                }
            });
            kamera.startPreview();
        } catch (Exception e) {
            durdur();
        }
    }

    public static synchronized void durdur() {
        if (kamera == null) return;
        try {
            kamera.setPreviewCallback(null);
            kamera.stopPreview();
        } catch (Exception ignored) {
        }
        try {
            kamera.release();
        } catch (Exception ignored) {
        }
        kamera = null;
        if (yuzey != null) {
            try {
                yuzey.release();
            } catch (Exception ignored) {
            }
            yuzey = null;
        }
    }

    private static int arkaKamera() {
        try {
            Camera.CameraInfo bilgi = new Camera.CameraInfo();
            int sayi = Camera.getNumberOfCameras();
            for (int i = 0; i < sayi; i++) {
                Camera.getCameraInfo(i, bilgi);
                if (bilgi.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) return i;
            }
        } catch (Exception ignored) {
        }
        return 0;
    }

    private static Camera.Size enYakin(java.util.List<Camera.Size> boyutlar, int g, int y) {
        if (boyutlar == null || boyutlar.isEmpty()) return null;
        Camera.Size en = null;
        long hedef = (long) g * y;
        long fark = Long.MAX_VALUE;
        for (Camera.Size s : boyutlar) {
            if (s.width > 1280) continue;
            long d = Math.abs((long) s.width * s.height - hedef);
            if (d < fark) {
                fark = d;
                en = s;
            }
        }
        return en == null ? boyutlar.get(0) : en;
    }
}
