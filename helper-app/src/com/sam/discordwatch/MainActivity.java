package com.sam.discordwatch;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Surface;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class MainActivity extends Activity {

    private TextView mStatusView;
    private TextView mRotationToggleBtn;
    private TextView[] mRotPresetBtns;
    private static final int[] ROT_VALUES = {
            Surface.ROTATION_0,
            Surface.ROTATION_90,
            Surface.ROTATION_180,
            Surface.ROTATION_270
    };
    private static final String[] ROT_LABELS = {"0\u00B0", "90\u00B0R", "180\u00B0", "90\u00B0L"};

    private TextView mDpiValueView;
    private TextView mZoomValueView;
    private TextView mUniversalToggleBtn;
    private TextView mAutoToggleBtn;
    private TextView mOverlayToggleBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshState();
    }

    private GradientDrawable pillBg(String hexColor, float radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(Color.parseColor(hexColor));
        gd.setCornerRadius(dp(radiusDp));
        return gd;
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#111214"));
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        // Generous top/bottom/side padding for round Wear OS screen
        root.setPadding(dp(26), dp(34), dp(26), dp(44));

        TextView title = new TextView(this);
        title.setText("Discord Helper");
        title.setTextColor(Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        mStatusView = new TextView(this);
        mStatusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        mStatusView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        statusLp.topMargin = dp(4);
        statusLp.bottomMargin = dp(10);
        root.addView(mStatusView, statusLp);

        // Launch Discord button
        TextView openBtn = makeButton("Open Discord", "#5865F2", 14f);
        openBtn.setOnClickListener(v -> launchDiscord());
        LinearLayout.LayoutParams openLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        openLp.bottomMargin = dp(10);
        root.addView(openBtn, openLp);

        // Watch Rotation (Auto-Rotate toggle + 4-angle manual lock presets)
        root.addView(makeSectionLabel("Watch Rotation"));
        mRotationToggleBtn = makeButton("Auto-Rotate: ON", "#245C36", 12f);
        mRotationToggleBtn.setOnClickListener(v -> {
            if (!RotationController.canWriteSettings(this)) {
                Toast.makeText(this, "Allow Modify System Settings", Toast.LENGTH_SHORT).show();
                RotationController.requestWriteSettingsPermission(this);
                return;
            }
            boolean autoNow = RotationController.isAutoRotateEnabled(this);
            RotationController.setAutoRotate(this, !autoNow);
            refreshState();
        });
        LinearLayout.LayoutParams rotToggleLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(34));
        rotToggleLp.bottomMargin = dp(5);
        root.addView(mRotationToggleBtn, rotToggleLp);

        LinearLayout rotRow = new LinearLayout(this);
        rotRow.setOrientation(LinearLayout.HORIZONTAL);
        rotRow.setGravity(Gravity.CENTER);
        mRotPresetBtns = new TextView[ROT_VALUES.length];
        for (int i = 0; i < ROT_VALUES.length; i++) {
            final int rotVal = ROT_VALUES[i];
            TextView btn = makeButton(ROT_LABELS[i], "#2B2D31", 11f);
            btn.setOnClickListener(v -> applyWatchRotation(rotVal));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, dp(30), 1f);
            blp.setMargins(dp(2), 0, dp(2), 0);
            rotRow.addView(btn, blp);
            mRotPresetBtns[i] = btn;
        }
        LinearLayout.LayoutParams rotRowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rotRowLp.bottomMargin = dp(10);
        root.addView(rotRow, rotRowLp);

        // Discord DPI adjuster
        root.addView(makeSectionLabel("Discord DPI (Native: 340)"));
        LinearLayout dpiRow = new LinearLayout(this);
        dpiRow.setOrientation(LinearLayout.HORIZONTAL);
        dpiRow.setGravity(Gravity.CENTER);

        TextView dpiMinus = makeSmallButton("\u221210");
        dpiMinus.setOnClickListener(v -> {
            Prefs.setDiscordDpi(this, Prefs.getDiscordDpi(this) - 10);
            notifyServicePrefsChanged();
            refreshState();
        });

        mDpiValueView = new TextView(this);
        mDpiValueView.setTextColor(Color.WHITE);
        mDpiValueView.setTypeface(Typeface.DEFAULT_BOLD);
        mDpiValueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        mDpiValueView.setGravity(Gravity.CENTER);
        mDpiValueView.setMinWidth(dp(64));

        TextView dpiPlus = makeSmallButton("+10");
        dpiPlus.setOnClickListener(v -> {
            Prefs.setDiscordDpi(this, Prefs.getDiscordDpi(this) + 10);
            notifyServicePrefsChanged();
            refreshState();
        });

        dpiRow.addView(dpiMinus, new LinearLayout.LayoutParams(dp(46), dp(34)));
        dpiRow.addView(mDpiValueView);
        dpiRow.addView(dpiPlus, new LinearLayout.LayoutParams(dp(46), dp(34)));
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowLp.bottomMargin = dp(10);
        root.addView(dpiRow, rowLp);

        // Corner Zoom Scale adjuster
        root.addView(makeSectionLabel("Corner Move Zoom"));
        LinearLayout zoomRow = new LinearLayout(this);
        zoomRow.setOrientation(LinearLayout.HORIZONTAL);
        zoomRow.setGravity(Gravity.CENTER);

        TextView zoomMinus = makeSmallButton("\u2212");
        zoomMinus.setOnClickListener(v -> {
            Prefs.setZoomScale(this, Prefs.getZoomScale(this) - 0.5f);
            notifyServicePrefsChanged();
            refreshState();
        });

        mZoomValueView = new TextView(this);
        mZoomValueView.setTextColor(Color.WHITE);
        mZoomValueView.setTypeface(Typeface.DEFAULT_BOLD);
        mZoomValueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        mZoomValueView.setGravity(Gravity.CENTER);
        mZoomValueView.setMinWidth(dp(64));

        TextView zoomPlus = makeSmallButton("+");
        zoomPlus.setOnClickListener(v -> {
            Prefs.setZoomScale(this, Prefs.getZoomScale(this) + 0.5f);
            notifyServicePrefsChanged();
            refreshState();
        });

        zoomRow.addView(zoomMinus, new LinearLayout.LayoutParams(dp(46), dp(34)));
        zoomRow.addView(mZoomValueView);
        zoomRow.addView(zoomPlus, new LinearLayout.LayoutParams(dp(46), dp(34)));
        LinearLayout.LayoutParams zRowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        zRowLp.bottomMargin = dp(10);
        root.addView(zoomRow, zRowLp);

        // Toggles
        mUniversalToggleBtn = makeButton("Universal (All Apps): OFF", "#2B2D31", 12f);
        mUniversalToggleBtn.setOnClickListener(v -> {
            Prefs.setUniversalModeEnabled(this, !Prefs.isUniversalModeEnabled(this));
            notifyServicePrefsChanged();
            refreshState();
        });
        LinearLayout.LayoutParams t0Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(34));
        t0Lp.bottomMargin = dp(6);
        root.addView(mUniversalToggleBtn, t0Lp);

        mAutoToggleBtn = makeButton("Auto-DPI: ON", "#2B2D31", 12f);
        mAutoToggleBtn.setOnClickListener(v -> {
            Prefs.setAutoDpiEnabled(this, !Prefs.isAutoDpiEnabled(this));
            notifyServicePrefsChanged();
            refreshState();
        });
        LinearLayout.LayoutParams t1Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(34));
        t1Lp.bottomMargin = dp(6);
        root.addView(mAutoToggleBtn, t1Lp);

        mOverlayToggleBtn = makeButton("Corner Mover \u2725: ON", "#2B2D31", 12f);
        mOverlayToggleBtn.setOnClickListener(v -> {
            Prefs.setOverlayEnabled(this, !Prefs.isOverlayEnabled(this));
            notifyServicePrefsChanged();
            refreshState();
        });
        LinearLayout.LayoutParams t2Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(34));
        t2Lp.bottomMargin = dp(8);
        root.addView(mOverlayToggleBtn, t2Lp);

        // Safety Reset button
        TextView resetBtn = makeButton("Reset Watch to 340 DPI", "#3B2326", 11f);
        resetBtn.setOnClickListener(v -> {
            DpiController.invalidateCache();
            boolean ok = DpiController.resetDpi(this);
            Toast.makeText(this, ok ? "Reset to 340 DPI" : "Need ADB permission", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(32));
        root.addView(resetBtn, rLp);

        scroll.addView(root);
        setContentView(scroll);
    }

    private TextView makeSectionLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#B5BAC1"));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(4);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView makeButton(String text, String bgHex, float sp) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.WHITE);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(pillBg(bgHex, 18f));
        return tv;
    }

    private TextView makeSmallButton(String text) {
        return makeButton(text, "#2B2D31", 13f);
    }

    private void refreshState() {
        boolean hasPerm = DpiController.hasSecureSettingsPermission(this);
        boolean svcOn = DiscordWatchService.isRunning() || isAccessibilityEnabledInSettings();

        if (hasPerm && svcOn) {
            mStatusView.setText("\u2713 Ready & Auto-Switching");
            mStatusView.setTextColor(Color.parseColor("#57F287"));
            mStatusView.setOnClickListener(null);
        } else if (!hasPerm) {
            mStatusView.setText("\u26A0 Needs ADB WRITE_SECURE_SETTINGS");
            mStatusView.setTextColor(Color.parseColor("#FEE75C"));
        } else {
            mStatusView.setText("Tap to enable Accessibility Service");
            mStatusView.setTextColor(Color.parseColor("#FEE75C"));
            mStatusView.setOnClickListener((View v) -> {
                try {
                    startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                } catch (Throwable ignored) {}
            });
        }

        boolean autoRot = RotationController.isAutoRotateEnabled(this);
        int curRot = RotationController.getCurrentRotation(this);
        if (autoRot) {
            mRotationToggleBtn.setText("Auto-Rotate: ON");
            mRotationToggleBtn.setBackground(pillBg("#245C36", 17f));
        } else {
            mRotationToggleBtn.setText(
                    "Locked " + RotationController.describeRotation(curRot) + " (Tap Auto)");
            mRotationToggleBtn.setBackground(pillBg("#2B2D31", 17f));
        }
        if (mRotPresetBtns != null) {
            for (int i = 0; i < ROT_VALUES.length; i++) {
                boolean active = (!autoRot && curRot == ROT_VALUES[i]);
                mRotPresetBtns[i].setBackground(pillBg(active ? "#5865F2" : "#2B2D31", 15f));
            }
        }

        mDpiValueView.setText(String.valueOf(Prefs.getDiscordDpi(this)));
        mZoomValueView.setText(String.format(Locale.US, "%.1f\u00D7", Prefs.getZoomScale(this)));

        boolean univOn = Prefs.isUniversalModeEnabled(this);
        mUniversalToggleBtn.setText(
                univOn ? "Universal (All Apps): ON" : "Universal (Discord Only)");
        mUniversalToggleBtn.setBackground(pillBg(univOn ? "#245C36" : "#2B2D31", 17f));

        boolean autoOn = Prefs.isAutoDpiEnabled(this);
        mAutoToggleBtn.setText(autoOn ? "Auto-DPI: ON" : "Auto-DPI: OFF");
        mAutoToggleBtn.setBackground(pillBg(autoOn ? "#245C36" : "#2B2D31", 17f));

        boolean ovOn = Prefs.isOverlayEnabled(this);
        mOverlayToggleBtn.setText(ovOn ? "Corner Mover \u2725: ON" : "Corner Mover \u2725: OFF");
        mOverlayToggleBtn.setBackground(pillBg(ovOn ? "#245C36" : "#2B2D31", 17f));
    }

    private boolean isAccessibilityEnabledInSettings() {
        try {
            String enabled = Settings.Secure.getString(
                    getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            return enabled != null && enabled.contains(getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    private void notifyServicePrefsChanged() {
        Intent i = new Intent(DiscordWatchService.ACTION_REFRESH_PREFS);
        i.setPackage(getPackageName());
        sendBroadcast(i);
    }

    private void applyWatchRotation(int targetRot) {
        if (!RotationController.canWriteSettings(this)) {
            Toast.makeText(this, "Allow Modify System Settings", Toast.LENGTH_SHORT).show();
            RotationController.requestWriteSettingsPermission(this);
            return;
        }
        boolean ok = RotationController.setRotation(this, targetRot);
        if (!ok) {
            Toast.makeText(this, "Rotation update failed", Toast.LENGTH_SHORT).show();
        }
        refreshState();
    }

    private void launchDiscord() {
        if (Prefs.isAutoDpiEnabled(this) && DpiController.hasSecureSettingsPermission(this)) {
            DpiController.applyDpi(this, Prefs.getDiscordDpi(this));
        }
        Intent launch = getPackageManager().getLaunchIntentForPackage(DiscordWatchService.DISCORD_PKG);
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
        } else {
            Toast.makeText(this, "Discord not installed", Toast.LENGTH_SHORT).show();
        }
    }
}
