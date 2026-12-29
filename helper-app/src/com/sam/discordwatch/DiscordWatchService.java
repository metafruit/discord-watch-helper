package com.sam.discordwatch;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.MagnificationConfig;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.List;

public class DiscordWatchService extends AccessibilityService {
    private static final String TAG = "DiscordWatch";
    public static final String DISCORD_PKG = "com.discord";
    public static final String ACTION_REFRESH_PREFS = "com.sam.discordwatch.REFRESH_PREFS";

    private static WeakReference<DiscordWatchService> sInstance = new WeakReference<>(null);

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private WindowManager mWm;
    private int mPhysWidth = 480;
    private int mPhysHeight = 480;

    private boolean mDiscordActive = false;
    private boolean mIsZoomed = false;
    private float mCurrentScale = 1.0f;
    private float mCurrentCenterX = 240f;
    private float mCurrentCenterY = 240f;
    private boolean mPadVisible = false;

    private TextView mPillView;
    private WindowManager.LayoutParams mPillParams;

    private FrameLayout mPadContainer;
    private WindowManager.LayoutParams mPadParams;

    private final Runnable mExitDebounceRunnable = new Runnable() {
        @Override
        public void run() {
            String topPkg = findTopApplicationPackage();
            if (topPkg != null && shouldActivateForPackage(topPkg)) {
                return;
            }
            exitDiscordMode("debounced top=" + topPkg);
        }
    };

    private final BroadcastReceiver mReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String action = intent.getAction();
            if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                resetZoom(false);
                hidePad();
            } else if (ACTION_REFRESH_PREFS.equals(action)) {
                evaluateForeground(null);
                if (mDiscordActive) {
                    if (Prefs.isAutoDpiEnabled(DiscordWatchService.this)) {
                        DpiController.applyDpi(
                                DiscordWatchService.this,
                                Prefs.getDiscordDpi(DiscordWatchService.this));
                    } else {
                        DpiController.resetDpi(DiscordWatchService.this);
                    }
                    if (Prefs.isOverlayEnabled(DiscordWatchService.this)) {
                        showPill();
                        updatePillPosition();
                    } else {
                        hidePad();
                        hidePill();
                    }
                }
            }
        }
    };

    public static boolean isRunning() {
        return sInstance.get() != null;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        sInstance = new WeakReference<>(this);
        mWm = (WindowManager) getSystemService(WINDOW_SERVICE);
        detectPhysicalScreenSize();
        DpiController.queryPhysicalDensity(this);

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(ACTION_REFRESH_PREFS);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(mReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(mReceiver, filter);
        }

        try {
            getMagnificationController().addListener(
                    new MagnificationController.OnMagnificationChangedListener() {
                        @Override
                        public void onMagnificationChanged(
                                MagnificationController controller,
                                android.graphics.Region region,
                                float scale,
                                float centerX,
                                float centerY) {
                            onMagStateUpdated(scale > 1.05f, scale, centerX, centerY);
                        }

                        @Override
                        public void onMagnificationChanged(
                                MagnificationController controller,
                                android.graphics.Region region,
                                MagnificationConfig config) {
                            if (config != null) {
                                boolean zoomed = config.isActivated() && config.getScale() > 1.05f;
                                onMagStateUpdated(
                                        zoomed,
                                        zoomed ? config.getScale() : 1.0f,
                                        config.getCenterX(),
                                        config.getCenterY());
                            }
                        }
                    });
        } catch (Throwable t) {
            Log.w(TAG, "Magnification listener setup warning: " + t);
        }

        Log.i(TAG, "DiscordWatchService connected (" + mPhysWidth + "x" + mPhysHeight + ")");
        evaluateForeground(null);
    }

    private void detectPhysicalScreenSize() {
        try {
            Display d = mWm.getDefaultDisplay();
            Display.Mode mode = d.getMode();
            if (mode != null && mode.getPhysicalWidth() > 0) {
                mPhysWidth = mode.getPhysicalWidth();
                mPhysHeight = mode.getPhysicalHeight();
                return;
            }
            DisplayMetrics dm = new DisplayMetrics();
            d.getRealMetrics(dm);
            if (dm.widthPixels > 0) {
                mPhysWidth = dm.widthPixels;
                mPhysHeight = dm.heightPixels;
            }
        } catch (Throwable t) {
            Log.w(TAG, "Using default 480x480 physical size: " + t);
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        evaluateForeground(event);
    }

    private void evaluateForeground(AccessibilityEvent event) {
        String topAppPkg = findTopApplicationPackage();

        if (topAppPkg == null && event != null
                && event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && event.getPackageName() != null) {
            String evPkg = event.getPackageName().toString();
            if (!isIgnoredTransientPackage(evPkg)) {
                topAppPkg = evPkg;
            }
        }

        if (topAppPkg == null) {
            return;
        }

        if (shouldActivateForPackage(topAppPkg)) {
            mHandler.removeCallbacks(mExitDebounceRunnable);
            enterDiscordMode();
        } else if (mDiscordActive && !isIgnoredTransientPackage(topAppPkg)) {
            mHandler.removeCallbacks(mExitDebounceRunnable);
            mHandler.postDelayed(mExitDebounceRunnable, 280);
        }
    }

    private boolean shouldActivateForPackage(String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        if (DISCORD_PKG.equals(pkg)) return true;
        if (!Prefs.isUniversalModeEnabled(this)) return false;
        if (pkg.equals(getPackageName())) return false;
        if (isIgnoredTransientPackage(pkg)) return false;
        if (isWatchHomeOrSystemLauncher(pkg)) return false;
        return true;
    }

    private boolean isWatchHomeOrSystemLauncher(String pkg) {
        String lower = pkg.toLowerCase();
        if (pkg.equals("com.samsung.android.wearable.sysui")
                || pkg.equals("com.google.android.wearable.sysui")
                || pkg.equals("com.google.android.apps.wearable.systemui")
                || pkg.equals("com.google.android.wearable.app")
                || pkg.equals("com.samsung.android.apps.wearable.recent")
                || lower.contains("watchface")) {
            return true;
        }
        try {
            Intent home = new Intent(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = getPackageManager().resolveActivity(home, 0);
            if (ri != null && ri.activityInfo != null && pkg.equals(ri.activityInfo.packageName)) {
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private boolean isIgnoredTransientPackage(String pkg) {
        if (pkg == null || pkg.isEmpty()) return true;
        String lower = pkg.toLowerCase();
        return pkg.equals("android")
                || pkg.equals("com.android.systemui")
                || lower.contains("inputmethod")
                || lower.contains("honeyboard")
                || lower.contains("keyboard")
                || lower.contains("permissioncontroller");
    }

    private String findTopApplicationPackage() {
        try {
            List<AccessibilityWindowInfo> windows = getWindows();
            if (windows == null || windows.isEmpty()) return null;

            AccessibilityWindowInfo best = null;
            for (AccessibilityWindowInfo w : windows) {
                if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) {
                    continue;
                }
                if (best == null || w.getLayer() > best.getLayer() || (w.isActive() && !best.isActive())) {
                    best = w;
                }
            }
            if (best != null) {
                AccessibilityNodeInfo root = null;
                try {
                    if (Build.VERSION.SDK_INT >= 33) {
                        root = best.getRoot(0);
                    } else {
                        root = best.getRoot();
                    }
                    if (root != null && root.getPackageName() != null) {
                        return root.getPackageName().toString();
                    }
                } finally {
                    if (root != null) {
                        try {
                            root.recycle();
                        } catch (Throwable ignored) {}
                    }
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "findTopApplicationPackage error: " + t);
        }
        return null;
    }

    private void enterDiscordMode() {
        if (!mDiscordActive) {
            mDiscordActive = true;
            Log.i(TAG, "Entering Discord mode");
        }
        if (Prefs.isAutoDpiEnabled(this)) {
            DpiController.applyDpi(this, Prefs.getDiscordDpi(this));
        }
        if (Prefs.isOverlayEnabled(this)) {
            showPill();
        }
    }

    private void exitDiscordMode(String reason) {
        if (!mDiscordActive) return;
        mDiscordActive = false;
        Log.i(TAG, "Exiting Discord mode (" + reason + ")");
        hidePad();
        hidePill();
        resetZoom(false);
        if (Prefs.isAutoDpiEnabled(this)) {
            DpiController.resetDpi(this);
        }
    }

    private void onMagStateUpdated(boolean zoomed, float scale, float cx, float cy) {
        mIsZoomed = zoomed;
        mCurrentScale = zoomed ? Math.max(1.0f, scale) : 1.0f;
        mCurrentCenterX = zoomed ? cx : (mPhysWidth / 2f);
        mCurrentCenterY = zoomed ? cy : (mPhysHeight / 2f);
        mHandler.post(() -> {
            updatePillAppearance();
            updatePillPosition();
        });
    }

    // ---------------- Corner Pan & Magnification ----------------

    private void panToNormalized(float nx, float ny, boolean animate) {
        // nx, ny in [0..1] across the 480x480 logical screen
        float scale = Prefs.getZoomScale(this);
        float targetX = nx * mPhysWidth;
        float targetY = ny * mPhysHeight;
        applyZoomCenter(scale, targetX, targetY, animate);
    }

    private void applyZoomCenter(float scale, float targetX, float targetY, boolean animate) {
        try {
            float halfSpanX = mPhysWidth / (2f * scale);
            float halfSpanY = mPhysHeight / (2f * scale);
            float cx = Math.max(halfSpanX, Math.min(mPhysWidth - halfSpanX, targetX));
            float cy = Math.max(halfSpanY, Math.min(mPhysHeight - halfSpanY, targetY));

            MagnificationConfig cfg = new MagnificationConfig.Builder()
                    .setMode(MagnificationConfig.MAGNIFICATION_MODE_FULLSCREEN)
                    .setActivated(true)
                    .setScale(scale)
                    .setCenterX(cx)
                    .setCenterY(cy)
                    .build();
            boolean ok = getMagnificationController().setMagnificationConfig(cfg, animate);
            if (!ok) {
                getMagnificationController().setScale(scale, animate);
                getMagnificationController().setCenter(cx, cy, animate);
            }
            onMagStateUpdated(true, scale, cx, cy);
        } catch (Throwable t) {
            Log.e(TAG, "applyZoomCenter failed", t);
        }
    }

    private void resetZoom(boolean animate) {
        try {
            getMagnificationController().resetCurrentMagnification(animate);
        } catch (Throwable t) {
            try {
                getMagnificationController().reset(animate);
            } catch (Throwable ignored) {}
        }
        onMagStateUpdated(false, 1.0f, mPhysWidth / 2f, mPhysHeight / 2f);
    }

    // ---------------- Floating Pill Overlay ----------------

    private static final int PHYS_PILL_W = 68;
    private static final int PHYS_PILL_H = 36;

    private GradientDrawable roundedRect(int fillColor, int strokeColor, int strokePx, float radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(fillColor);
        gd.setCornerRadius(radiusPx);
        if (strokePx > 0) {
            gd.setStroke(strokePx, strokeColor);
        }
        return gd;
    }

    private void showPill() {
        if (mPillView != null) {
            updatePillAppearance();
            updatePillPosition();
            return;
        }
        TextView tv = new TextView(this);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(Color.WHITE);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, 19f);

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                PHYS_PILL_W,
                PHYS_PILL_H,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        computePillEdgeCoords(lp);

        tv.setOnTouchListener(new View.OnTouchListener() {
            private float downRawX;
            private float downRawY;
            private boolean swiping;
            private boolean longPressed;

            private final Runnable longPressRunnable = new Runnable() {
                @Override
                public void run() {
                    if (!swiping) {
                        longPressed = true;
                        try {
                            tv.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                        } catch (Throwable ignored) {}
                        openHelperMenu();
                    }
                }
            };

            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                float effScale = (mIsZoomed && mCurrentScale > 1.05f) ? mCurrentScale : 1.0f;
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downRawX = ev.getRawX();
                        downRawY = ev.getRawY();
                        swiping = false;
                        longPressed = false;
                        mHandler.removeCallbacks(longPressRunnable);
                        mHandler.postDelayed(
                                longPressRunnable, ViewConfiguration.getLongPressTimeout());
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (longPressed) {
                            return true;
                        }
                        float physDx = (ev.getRawX() - downRawX) * effScale;
                        float physDy = (ev.getRawY() - downRawY) * effScale;
                        if (Math.hypot(physDx, physDy) > 22f) {
                            mHandler.removeCallbacks(longPressRunnable);
                            if (!mIsZoomed && !swiping) {
                                swiping = true;
                                hidePad();
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        mHandler.removeCallbacks(longPressRunnable);
                        if (longPressed) {
                            return true;
                        }
                        if (!mIsZoomed && swiping) {
                            // Flick ✥ in any direction to jump straight to that corner/edge!
                            float dx = ev.getRawX() - downRawX;
                            float dy = ev.getRawY() - downRawY;
                            float scale = Prefs.getZoomScale(DiscordWatchService.this);
                            float gain = 4.5f;
                            float cx = (mPhysWidth / 2f) + dx * gain;
                            float cy = (mPhysHeight / 2f) + dy * gain;
                            applyZoomCenter(scale, cx, cy, true);
                        } else {
                            onPillTapped();
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        mHandler.removeCallbacks(longPressRunnable);
                        return true;
                }
                return false;
            }
        });

        try {
            mWm.addView(tv, lp);
            mPillView = tv;
            mPillParams = lp;
            updatePillAppearance();
            updatePillPosition();
        } catch (Throwable t) {
            Log.e(TAG, "Failed to add overlay pill", t);
        }
    }

    private void computePillEdgeCoords(WindowManager.LayoutParams lp) {
        int edge = Prefs.getPillEdge(this);
        int physX;
        int physY;
        switch (edge) {
            case 1: // Right edge center
                physX = mPhysWidth - PHYS_PILL_W - 6;
                physY = (mPhysHeight - PHYS_PILL_H) / 2;
                break;
            case 2: // Bottom edge center
                physX = (mPhysWidth - PHYS_PILL_W) / 2;
                physY = mPhysHeight - PHYS_PILL_H - 6;
                break;
            case 3: // Left edge center
                physX = 6;
                physY = (mPhysHeight - PHYS_PILL_H) / 2;
                break;
            case 0: // Top edge center
            default:
                physX = (mPhysWidth - PHYS_PILL_W) / 2;
                physY = 6;
                break;
        }

        if (mIsZoomed && mCurrentScale > 1.05f) {
            // TYPE_ACCESSIBILITY_OVERLAY is transformed by fullscreen magnification:
            // screenPos = physCenter + (logicalPos - magCenter) * scale
            // Invert so the 1x reset pill stays pinned at the exact same physical bezel spot!
            float s = mCurrentScale;
            lp.width = Math.max(16, Math.round(PHYS_PILL_W / s));
            lp.height = Math.max(10, Math.round(PHYS_PILL_H / s));
            lp.x = Math.round(mCurrentCenterX + (physX - (mPhysWidth / 2f)) / s);
            lp.y = Math.round(mCurrentCenterY + (physY - (mPhysHeight / 2f)) / s);
        } else {
            lp.width = PHYS_PILL_W;
            lp.height = PHYS_PILL_H;
            lp.x = physX;
            lp.y = physY;
        }
    }

    private void updatePillPosition() {
        if (mPillView == null || mPillParams == null) return;
        computePillEdgeCoords(mPillParams);
        try {
            mWm.updateViewLayout(mPillView, mPillParams);
        } catch (Throwable ignored) {}
    }

    private void updatePillAppearance() {
        if (mPillView == null) return;
        float s = (mIsZoomed && mCurrentScale > 1.05f) ? mCurrentScale : 1.0f;
        int strokePx = Math.max(1, Math.round(2f / s));
        float radiusPx = 18f / s;
        mPillView.setPadding(0, 0, 0, 0);
        mPillView.setIncludeFontPadding(false);

        if (mIsZoomed) {
            mPillView.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(5f, 18f / s));
            mPillView.setText("1\u00D7");
            mPillView.setBackground(roundedRect(
                    Color.parseColor("#EE5865F2"),
                    Color.parseColor("#FFFFFFFF"),
                    strokePx,
                    radiusPx));
        } else if (mPadVisible) {
            mPillView.setTextSize(TypedValue.COMPLEX_UNIT_PX, 18f);
            mPillView.setText("\u2715"); // ✕ tap floating button again to close popup
            mPillView.setBackground(roundedRect(
                    Color.parseColor("#DD3B3D44"),
                    Color.parseColor("#FFFFFFFF"),
                    2,
                    18f));
        } else {
            mPillView.setTextSize(TypedValue.COMPLEX_UNIT_PX, 19f);
            mPillView.setText("\u2725"); // ✥ four club-spoked asterisk / pan icon
            mPillView.setBackground(roundedRect(
                    Color.parseColor("#99232428"),
                    Color.parseColor("#BB5865F2"),
                    2,
                    18f));
        }
    }

    private void hidePill() {
        if (mPillView != null) {
            try {
                mWm.removeView(mPillView);
            } catch (Throwable ignored) {}
            mPillView = null;
            mPillParams = null;
        }
    }

    private void onPillTapped() {
        if (mIsZoomed) {
            hidePad();
            resetZoom(true);
        } else if (mPadVisible) {
            hidePad();
        } else {
            showPad();
        }
    }

    private void openHelperMenu() {
        mHandler.removeCallbacks(mExitDebounceRunnable);
        exitDiscordMode("long-press open helper menu");
        try {
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
        } catch (Throwable t) {
            Log.e(TAG, "Failed to open Discord Helper menu", t);
        }
    }

    // ---------------- 4-Corner / 9-Point Quick Jump Pad ----------------

    private void showPad() {
        if (mPadVisible || mPadContainer != null) return;

        FrameLayout root = new FrameLayout(this);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(12, 12, 12, 12);
        card.setBackground(roundedRect(
                Color.parseColor("#F01E1F22"),
                Color.parseColor("#AA5865F2"),
                2,
                32f));
        card.setClickable(true);

        String[][] labels = {
                {"\u2196", "\u2191", "\u2197"},
                {"\u2190", "\u25CE", "\u2192"},
                {"\u2199", "\u2193", "\u2198"}
        };
        float[][][] coords = {
                {{0f, 0f}, {0.5f, 0f}, {1f, 0f}},
                {{0f, 0.5f}, {0.5f, 0.5f}, {1f, 0.5f}},
                {{0f, 1f}, {0.5f, 1f}, {1f, 1f}}
        };

        for (int r = 0; r < 3; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER);
            for (int c = 0; c < 3; c++) {
                final String lbl = labels[r][c];
                final float nx = coords[r][c][0];
                final float ny = coords[r][c][1];
                final boolean isCenter = (r == 1 && c == 1);

                TextView btn = new TextView(this);
                btn.setText(lbl);
                btn.setGravity(Gravity.CENTER);
                btn.setTextColor(Color.WHITE);
                btn.setTypeface(Typeface.DEFAULT_BOLD);
                btn.setTextSize(TypedValue.COMPLEX_UNIT_PX, 24f);

                btn.setBackground(roundedRect(
                        Color.parseColor("#DD5865F2"),
                        isCenter ? Color.parseColor("#99FFFFFF") : Color.TRANSPARENT,
                        isCenter ? 2 : 0,
                        18f));

                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(66, 56);
                blp.setMargins(5, 5, 5, 5);
                btn.setOnClickListener(v -> {
                    hidePad();
                    panToNormalized(nx, ny, true);
                });
                row.addView(btn, blp);
            }
            card.addView(row);
        }

        // Edge mover button so the ✥ pill never blocks anything permanently
        TextView edgeBtn = new TextView(this);
        edgeBtn.setText("Move \u2725 Edge");
        edgeBtn.setGravity(Gravity.CENTER);
        edgeBtn.setTextColor(Color.parseColor("#FFDCDDDE"));
        edgeBtn.setTextSize(TypedValue.COMPLEX_UNIT_PX, 15f);
        edgeBtn.setBackground(roundedRect(
                Color.parseColor("#CC2B2D31"),
                Color.parseColor("#66FFFFFF"),
                1,
                14f));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(170, 34);
        elp.topMargin = 6;
        edgeBtn.setOnClickListener(v -> {
            Prefs.setPillEdge(this, Prefs.getPillEdge(this) + 1);
            updatePillPosition();
        });
        card.addView(edgeBtn, elp);

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
        root.addView(card, clp);

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.CENTER;

        try {
            mWm.addView(root, lp);
            mPadContainer = root;
            mPadParams = lp;
            mPadVisible = true;
            updatePillAppearance();
        } catch (Throwable t) {
            Log.e(TAG, "Failed to show corner pad", t);
        }
    }

    private void hidePad() {
        if (mPadContainer != null) {
            try {
                mWm.removeView(mPadContainer);
            } catch (Throwable ignored) {}
            mPadContainer = null;
            mPadParams = null;
        }
        if (mPadVisible) {
            mPadVisible = false;
            updatePillAppearance();
        }
    }

    @Override
    public void onInterrupt() {}

    @Override
    public void onDestroy() {
        sInstance = new WeakReference<>(null);
        mHandler.removeCallbacksAndMessages(null);
        try {
            unregisterReceiver(mReceiver);
        } catch (Throwable ignored) {}
        hidePad();
        hidePill();
        resetZoom(false);
        DpiController.resetDpi(this);
        super.onDestroy();
    }
}
