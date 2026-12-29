package com.sam.discordwatch;

import android.content.Context;
import android.content.SharedPreferences;

public final class Prefs {
    private static final String FILE = "discord_watch_prefs";
    private static final String KEY_ENABLED = "auto_dpi_enabled";
    private static final String KEY_DISCORD_DPI = "discord_dpi";
    private static final String KEY_NATIVE_DPI = "native_dpi";
    private static final String KEY_ZOOM_SCALE = "corner_zoom_scale";
    private static final String KEY_OVERLAY_ENABLED = "corner_overlay_enabled";
    private static final String KEY_UNIVERSAL_MODE = "universal_all_apps_mode";
    private static final String KEY_PILL_EDGE = "pill_edge"; // 0=top, 1=right, 2=bottom, 3=left

    public static final int DEFAULT_DISCORD_DPI = 135;
    public static final int DEFAULT_NATIVE_DPI = 340;
    public static final float DEFAULT_ZOOM_SCALE = 3.5f;

    private Prefs() {}

    private static SharedPreferences sp(Context ctx) {
        return ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static boolean isAutoDpiEnabled(Context ctx) {
        return sp(ctx).getBoolean(KEY_ENABLED, true);
    }

    public static void setAutoDpiEnabled(Context ctx, boolean enabled) {
        sp(ctx).edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    public static int getDiscordDpi(Context ctx) {
        return sp(ctx).getInt(KEY_DISCORD_DPI, DEFAULT_DISCORD_DPI);
    }

    public static void setDiscordDpi(Context ctx, int dpi) {
        int clamped = Math.max(90, Math.min(300, dpi));
        sp(ctx).edit().putInt(KEY_DISCORD_DPI, clamped).apply();
    }

    public static int getNativeDpi(Context ctx) {
        return sp(ctx).getInt(KEY_NATIVE_DPI, DEFAULT_NATIVE_DPI);
    }

    public static void setNativeDpi(Context ctx, int dpi) {
        if (dpi >= 200 && dpi <= 640) {
            sp(ctx).edit().putInt(KEY_NATIVE_DPI, dpi).apply();
        }
    }

    public static float getZoomScale(Context ctx) {
        return sp(ctx).getFloat(KEY_ZOOM_SCALE, DEFAULT_ZOOM_SCALE);
    }

    public static void setZoomScale(Context ctx, float scale) {
        float clamped = Math.max(2.0f, Math.min(5.0f, scale));
        sp(ctx).edit().putFloat(KEY_ZOOM_SCALE, clamped).apply();
    }

    public static boolean isOverlayEnabled(Context ctx) {
        return sp(ctx).getBoolean(KEY_OVERLAY_ENABLED, true);
    }

    public static void setOverlayEnabled(Context ctx, boolean enabled) {
        sp(ctx).edit().putBoolean(KEY_OVERLAY_ENABLED, enabled).apply();
    }

    public static boolean isUniversalModeEnabled(Context ctx) {
        return sp(ctx).getBoolean(KEY_UNIVERSAL_MODE, false);
    }

    public static void setUniversalModeEnabled(Context ctx, boolean enabled) {
        sp(ctx).edit().putBoolean(KEY_UNIVERSAL_MODE, enabled).apply();
    }

    public static int getPillEdge(Context ctx) {
        return sp(ctx).getInt(KEY_PILL_EDGE, 0);
    }

    public static void setPillEdge(Context ctx, int edge) {
        sp(ctx).edit().putInt(KEY_PILL_EDGE, ((edge % 4) + 4) % 4).apply();
    }
}
