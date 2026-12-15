package com.sam.discordwatch;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.util.Log;
import android.view.Surface;

public final class RotationController {
    private static final String TAG = "DiscordWatch";

    // Surface.ROTATION_0 = 0 (Normal 0 deg)
    // Surface.ROTATION_270 = 3 (Watch turned 90 deg clockwise / right; buttons down)
    // Surface.ROTATION_180 = 2 (180 deg)
    // Surface.ROTATION_90 = 1 (Watch turned 90 deg counter-clockwise / left; buttons up)

    private RotationController() {}

    public static boolean canWriteSettings(Context ctx) {
        return Settings.System.canWrite(ctx);
    }

    public static void requestWriteSettingsPermission(Context ctx) {
        try {
            Intent i = new Intent(
                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:" + ctx.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable t) {
            Log.w(TAG, "Unable to launch ACTION_MANAGE_WRITE_SETTINGS: " + t);
        }
    }

    public static boolean isAutoRotateEnabled(Context ctx) {
        try {
            return Settings.System.getInt(
                    ctx.getContentResolver(),
                    Settings.System.ACCELEROMETER_ROTATION,
                    0) == 1;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean setAutoRotate(Context ctx, boolean enabled) {
        if (!canWriteSettings(ctx)) {
            return false;
        }
        try {
            boolean ok = Settings.System.putInt(
                    ctx.getContentResolver(),
                    Settings.System.ACCELEROMETER_ROTATION,
                    enabled ? 1 : 0);
            Log.i(TAG, "Set watch accelerometer_rotation=" + (enabled ? 1 : 0) + " ok=" + ok);
            return ok;
        } catch (Throwable t) {
            Log.e(TAG, "Failed to set auto-rotate", t);
            return false;
        }
    }

    public static int getCurrentRotation(Context ctx) {
        try {
            return Settings.System.getInt(
                    ctx.getContentResolver(),
                    Settings.System.USER_ROTATION,
                    Surface.ROTATION_0);
        } catch (Throwable t) {
            return Surface.ROTATION_0;
        }
    }

    public static boolean setRotation(Context ctx, int surfaceRotation) {
        if (!canWriteSettings(ctx)) {
            return false;
        }
        try {
            ContentResolver cr = ctx.getContentResolver();
            Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, 0);
            boolean ok = Settings.System.putInt(cr, Settings.System.USER_ROTATION, surfaceRotation);
            Log.i(TAG, "Set watch user_rotation=" + surfaceRotation + " ok=" + ok);
            return ok;
        } catch (Throwable t) {
            Log.e(TAG, "Failed to set watch rotation", t);
            return false;
        }
    }

    public static String describeRotation(int rot) {
        switch (rot) {
            case Surface.ROTATION_90:
                return "90\u00B0 Right";
            case Surface.ROTATION_270:
                return "90\u00B0 Left";
            case Surface.ROTATION_180:
                return "180\u00B0";
            case Surface.ROTATION_0:
            default:
                return "0\u00B0 Normal";
        }
    }
}
