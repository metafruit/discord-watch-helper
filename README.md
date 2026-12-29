# Discord Watch Helper (Wear OS Auto-DPI & Corner Mover)

A lightweight (~29 KB), zero-root Wear OS companion utility designed to make the official Android **Discord** app usable on round smartwatches—and a particularly strong match for **Discord's new Rust-based Project Phoenix client**.

Because it runs completely alongside the unmodified official Discord Play Store APK rather than logging in with an unofficial third-party user-token wrapper or patching Discord's binary, it carries **zero account-ban risk**.

---

## Why This Pairs So Well with Discord Phoenix (Rust)

Historically, sideloading the official Discord Android app onto a Wear OS smartwatch was painful: the legacy React Native runtime consumed heavy RAM and CPU on watch hardware, leading to slow cold starts, UI stutter, and background OOM kills—while unofficial third-party watch clients using personal user tokens violated Discord's Terms of Service.

With **Project Phoenix**—Discord's official rewrite replacing React Native with native Android views powered by a shared **Rust** core—memory usage and startup times drop dramatically, making the official Android app genuinely fast and responsive on Wear OS hardware.

Once Phoenix solves performance, only **two form-factor problems** remain on a round watch screen—and **Discord Watch Helper** fixes both:

### 1. Automatic Per-App DPI Switching
* **The problem:** Discord's phone layout overflows a `480×480` watch display at stock Wear OS screen density (e.g., `340` DPI). Lowering `wm density` globally over ADB fixes Discord, but shrinks your watch face, tiles, notifications, and system UI into tiny text.
* **The fix:** Uses a lightweight, event-driven `AccessibilityService` + one-time ADB-granted `WRITE_SECURE_SETTINGS` permission to **automatically switch DPI only while `com.discord` is in the foreground** (default `135` DPI, configurable from `90`–`300` DPI on the watch).
  * Ignores transient overlays like the soft keyboard (`TYPE_INPUT_METHOD`) and system popups (`TYPE_SYSTEM`) so typing messages never flickers back to stock DPI.
  * Automatically restores native watch density (`340` DPI) the moment you return to your watch face or switch apps.
  * Runs 100% locally on the watch—**Wireless Debugging can be turned completely off** after one-time installation.

### 2. Movable Viewport for Clipped Round-Screen Corners (`✥` Overlay)
* **The problem:** Even at lower DPI, a rectangular app rendered on a circular OLED watch screen has all four corners physically cut off by the round bezel—hiding Discord's server drawer / back button, top-right search & call controls, bottom-left `+` attachment button, Send button, and User Settings cog.
* **The fix:** Displays a small, physical-pixel-sized **`✥`** edge pill *only* while Discord is open:
  * **Quick flick:** Swipe **`✥`** toward any corner or edge (`↖`, `↗`, `↙`, `↘`) to pan and zoom that hidden corner out from behind the round bezel into the center of your watch face, with native Android touch coordinate remapping (similar to panning around a page in a smartwatch web browser).
  * **9-point jump pad:** Or tap **`✥`** once for a centered `↖ ↑ ↗ / ← ◎ → / ↙ ↓ ↘` zoom pad—where **`◎`** zooms straight into the center of the screen, **Move `✥` Edge** cycles the floating button between Top/Right/Bottom/Left bezels, and tapping the floating button again (`✕`) closes the popup. Two-finger dragging also pans freely while zoomed.
  * **Long-press shortcut to settings:** Long-pressing the floating **`✥`** button from inside Discord immediately restores stock watch DPI/zoom and jumps back to **Discord Helper's** menu so you can tweak DPI, zoom, or wrist rotation and jump right back in.
  * **Pinned `1×` reset:** Automatically counter-scales the **`1×`** reset pill against fullscreen magnification transforms so it stays pinned at the exact same physical bezel spot for a single-tap return to normal `1×` view.

### 3. On-Watch Auto-Rotate & 90° Wrist Lock Controls
* **The problem:** Wear OS / Samsung One UI Watch hides hardware auto-rotation and only exposes `0°` or `180°` in Settings—making it awkward to wear the watch at `90°` on the inside of your wrist or switch freely between front-of-wrist and inside-wrist positions.
* **The fix:** Pairs Android's hidden `wm set-ignore-orientation-request true` + `wm fixed-to-user-rotation enabled_if_no_auto_rotation` flags (which unlock the watch's built-in 0.01 mA hardware orientation sensor across the watch face, tiles, and apps) with an on-watch **`Auto-Rotate: ON / OFF`** toggle plus `[ 0° ] [ 90°R ] [ 180° ] [ 90°L ]` manual lock presets inside **Discord Helper**.

### 4. Universal Mode (Float & Scale Over Any Sideloaded App)
* Toggle **`Universal (All Apps): ON`** inside **Discord Helper** to activate the floating **`✥`** corner/zoom pad (and Auto-DPI, if enabled) across **any app** you open on your watch—such as sideloaded **YouTube**, browsers, or utilities—while still automatically reverting to native `340` DPI and hiding the overlay whenever you return to your watch face or **Discord Helper's** menu.

---

## Practical Notes for Sideloading Discord Phoenix on Wear OS

1. **Enable Phoenix inside Official Discord:** Once logged in, head to **User Settings → Phoenix** and switch to the Rust-powered Phoenix client (available on eligible accounts / Nitro rollout).
2. **Watch CPU Architecture (`armeabi-v7a` vs. `arm64-v8a`):** Many Wear OS watches (including recent Samsung Galaxy Watch models) run a 32-bit `armeabi-v7a` OS image even on 64-bit hardware. Check `adb shell getprop ro.product.cpu.abi` before pushing split APKs—if your watch reports `armeabi-v7a`, grab an unmodified universal/32-bit split bundle rather than pulling a 64-bit-only split from your phone, and install with `adb install-multiple`.
3. **MFA / Passkeys on Wear OS:** Wear OS's stripped-down Google Play Services lacks the full phone Passkey/FIDO2 security-key dialog (failing with *"User canceled the activity"*). On Discord's MFA prompt, tap **Verify another way** and sign in with an **Authenticator App** code or an 8-character **Backup Code**.

---

## Build & One-Time Watch Setup

### Prerequisites
* JDK 17+ and Android SDK (`build-tools` + `platforms/android-35` or `33+`)
* Wireless Debugging temporarily enabled on your Wear OS watch (**Settings → Developer options → Wireless debugging**)

### 1. Build the APK
```bash
./helper-app/build.sh
```
Produces a signed `helper-app/discord-watch-helper.apk` using `aapt2`, `javac`, `d8`, `zipalign`, and `apksigner` (no Gradle wrapper download required).

### 2. Install & Grant One-Time Permissions via Wireless ADB
```bash
WATCH="<watch-ip>:<port>"

# Install (--bypass-low-target-sdk-block allows targetSdk 27 access to WindowManager density APIs on Android 14+)
adb -s "$WATCH" install -r --bypass-low-target-sdk-block helper-app/discord-watch-helper.apk

# Grant permission to toggle display density & system rotation locally without ADB/root
adb -s "$WATCH" shell pm grant com.sam.discordwatch android.permission.WRITE_SECURE_SETTINGS
adb -s "$WATCH" shell appops set com.sam.discordwatch WRITE_SETTINGS allow
adb -s "$WATCH" shell wm set-ignore-orientation-request true
adb -s "$WATCH" shell wm fixed-to-user-rotation enabled_if_no_auto_rotation

# Enable the Accessibility Service
adb -s "$WATCH" shell settings put secure enabled_accessibility_services \
  com.sam.discordwatch/com.sam.discordwatch.DiscordWatchService
adb -s "$WATCH" shell settings put secure accessibility_enabled 1
```

### 3. Turn Off Wireless Debugging & Customize
* Turn **Wireless debugging** off on your watch to save battery.
* Open **Discord Helper** on your watch anytime to tune **Discord DPI** (`90`–`300`), **Corner Move Zoom** (`2.0×`–`5.0×`), toggle either feature, or hit **Reset Watch to 340 DPI**.
