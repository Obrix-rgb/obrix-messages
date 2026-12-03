package dev.obrix.messages;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.ViewGroup;

/** Arayüz teması: kod içinde gradyanlar ve yuvarlatılmış balonlar (XML kaynağı yok). */
public class Ui {
    public static final int BG_TOP = 0xFFF3F6FC;
    public static final int BG_BOT = 0xFFE6ECF9;
    public static final int INK = 0xFF12182A;
    public static final int MUTED = 0xFF6B7590;
    public static final int ACCENT = 0xFF3E6DF2;
    public static final int ACCENT2 = 0xFF7B5CFA;

    public static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable vertical(int top, int bottom) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bottom});
        return g;
    }

    public static GradientDrawable diagonal(int a, int b) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{a, b});
        return g;
    }

    public static GradientDrawable bubble(Context c, boolean out, boolean dark) {
        GradientDrawable g;
        if (out) {
            g = diagonal(0xFFCDEFE0, 0xFFB9E7D4);
        } else {
            g = new GradientDrawable();
            g.setColor(0xFFFFFFFF);
            g.setStroke(dp(c, 1), 0xFFDCE3F2);
        }
        g.setCornerRadii(new float[]{
                dp(c, 16), dp(c, 16), dp(c, 16), dp(c, 16),
                dp(c, out ? 16 : 4), dp(c, out ? 16 : 4),
                dp(c, out ? 4 : 16), dp(c, out ? 4 : 16)});
        return g;
    }

    public static GradientDrawable header(Context c) {
        GradientDrawable g = diagonal(0xFF10182B, 0xFF1B2A4A);
        float r = dp(c, 0);
        g.setCornerRadii(new float[]{r, r, r, r, dp(c, 18), dp(c, 18), dp(c, 18), dp(c, 18)});
        return g;
    }

    public static GradientDrawable chip(Context c, boolean active) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(c, 18));
        if (active) {
            g.setColors(new int[]{0xFF3E6DF2, 0xFF7B5CFA});
            g.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
        } else {
            g.setColor(0x22FFFFFF);
            g.setStroke(dp(c, 1), 0x55FFFFFF);
        }
        return g;
    }

    public static GradientDrawable card(Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFFFFFFFF);
        g.setCornerRadius(dp(c, 16));
        g.setStroke(dp(c, 1), 0xFFE3E9F6);
        return g;
    }

    public static void pad(Context c, ViewGroup v, float l, float t, float r, float b) {
        v.setPadding(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
    }

    public static int tickColor(int state) {
        if (state == 2) return 0xFF17A673;
        if (state == 1) return 0xFF5C6B8A;
        if (state == 3) return 0xFFD9534F;
        return 0xFF9AA3B8;
    }

    public static String tick(int state) {
        if (state == 0) return "⏳";
        if (state == 1) return "✓";
        if (state == 2) return "✓✓";
        return "⚠";
    }

    public static String human(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        return String.format("%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
