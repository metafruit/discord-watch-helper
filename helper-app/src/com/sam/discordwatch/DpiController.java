package com.sam.discordwatch;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Process;
import android.provider.Settings;
import android.util.Log;
import android.view.Display;

import java.lang.reflect.Method;

public final class DpiController {
    private static final String TAG = "DiscordWatch";
    private static int sCurrentOverrideDpi = -1; // -1 = native/reset

    private DpiController() {}

    public static boolean hasSecureSettingsPermission(Context ctx) {
        return ctx.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS")
                == PackageManager.PERMISSION_GRANTED;
    }

    private static int getUserId() {
        return Process.myUserHandle().hashCode();
    }

    private static Object getWindowManagerService() throws Exception {
        Class<?> wmg = Class.forName("android.view.WindowManagerGlobal");
        Method getWms = wmg.getMethod("getWindowManagerService");
        return getWms.invoke(null);
    }

    public static int queryPhysicalDensity(Context ctx) {
        try {
            Object wms = getWindowManagerService();
            Method getInitial = wms.getClass().getMethod("getInitialDisplayDensity", int.class);
            Object res = getInitial.invoke(wms, Display.DEFAULT_DISPLAY);
            if (res instanceof Integer && ((Integer) res) > 0) {
                int phys = (Integer) res;
                Prefs.setNativeDpi(ctx, phys);
                return phys;
            }
        } catch (Throwable t) {
            Log.w(TAG, "queryPhysicalDensity fallback: " + t);
        }
        return Prefs.getNativeDpi(ctx);
    }

    public static synchronized boolean applyDpi(Context ctx, int targetDpi) {
        if (sCurrentOverrideDpi == targetDpi) {
            return true;
        }
        try {
            Object wms = getWindowManagerService();
            int userId = getUserId();
            try {
                Method m = wms.getClass().getMethod(
                        "setForcedDisplayDensityForUser", int.class, int.class, int.class);
                m.invoke(wms, Display.DEFAULT_DISPLAY, targetDpi, userId);
                sCurrentOverrideDpi = targetDpi;
                Log.i(TAG, "Applied forced DPI via WMS: " + targetDpi);
                return true;
            } catch (NoSuchMethodException nsme) {
                for (Method m : wms.getClass().getMethods()) {
                    if (m.getName().startsWith("setForcedDisplayDensity")) {
                        Class<?>[] pts = m.getParameterTypes();
                        if (pts.length == 2) {
                            m.invoke(wms, Display.DEFAULT_DISPLAY, targetDpi);
                            sCurrentOverrideDpi = targetDpi;
                            Log.i(TAG, "Applied forced DPI (2-arg): " + targetDpi);
                            return true;
                        } else if (pts.length == 3) {
                            m.invoke(wms, Display.DEFAULT_DISPLAY, targetDpi, userId);
                            sCurrentOverrideDpi = targetDpi;
                            Log.i(TAG, "Applied forced DPI (3-arg): " + targetDpi);
                            return true;
                        }
                    }
                }
            }
        } catch (Throwable t) {
            Log.e(TAG, "WMS setForcedDisplayDensity failed, trying Settings.Secure", t);
        }

        try {
            boolean ok = Settings.Secure.putString(
                    ctx.getContentResolver(), "display_density_forced", String.valueOf(targetDpi));
            if (ok) {
                sCurrentOverrideDpi = targetDpi;
                Log.i(TAG, "Wrote display_density_forced via Settings.Secure: " + targetDpi);
                return true;
            }
        } catch (Throwable t) {
            Log.e(TAG, "Settings.Secure fallback failed", t);
        }
        return false;
    }

    public static synchronized boolean resetDpi(Context ctx) {
        try {
            Object wms = getWindowManagerService();
            int userId = getUserId();
            try {
                Method m = wms.getClass().getMethod(
                        "clearForcedDisplayDensityForUser", int.class, int.class);
                m.invoke(wms, Display.DEFAULT_DISPLAY, userId);
                sCurrentOverrideDpi = -1;
                Log.i(TAG, "Cleared forced DPI via WMS (reset to native)");
                return true;
            } catch (NoSuchMethodException nsme) {
                for (Method m : wms.getClass().getMethods()) {
                    if (m.getName().startsWith("clearForcedDisplayDensity")) {
                        Class<?>[] pts = m.getParameterTypes();
                        if (pts.length == 1) {
                            m.invoke(wms, Display.DEFAULT_DISPLAY);
                            sCurrentOverrideDpi = -1;
                            Log.i(TAG, "Cleared forced DPI (1-arg)");
                            return true;
                        } else if (pts.length == 2) {
                            m.invoke(wms, Display.DEFAULT_DISPLAY, userId);
                            sCurrentOverrideDpi = -1;
                            Log.i(TAG, "Cleared forced DPI (2-arg)");
                            return true;
                        }
                    }
                }
            }
        } catch (Throwable t) {
            Log.e(TAG, "WMS clearForcedDisplayDensity failed, trying Settings.Secure", t);
        }

        try {
            Settings.Secure.putString(ctx.getContentResolver(), "display_density_forced", null);
            sCurrentOverrideDpi = -1;
            return true;
        } catch (Throwable t) {
            Log.e(TAG, "Settings.Secure clear failed", t);
        }
        return false;
    }

    public static synchronized void invalidateCache() {
        sCurrentOverrideDpi = -999;
    }
}
