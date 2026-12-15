#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"

# Auto-detect JAVA_HOME if not already set
if [ -z "${JAVA_HOME:-}" ]; then
  if [ -d "/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home" ]; then
    export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
  elif [ -d "/opt/homebrew/Cellar/openjdk@17" ]; then
    JDK_DIR=$(ls -d /opt/homebrew/Cellar/openjdk@17/*/libexec/openjdk.jdk/Contents/Home 2>/dev/null | tail -n 1 || true)
    [ -n "$JDK_DIR" ] && export JAVA_HOME="$JDK_DIR"
  elif command -v /usr/libexec/java_home >/dev/null 2>&1 && /usr/libexec/java_home >/dev/null 2>&1; then
    export JAVA_HOME="$(/usr/libexec/java_home)"
  fi
fi

if [ -n "${JAVA_HOME:-}" ]; then
  export PATH="$JAVA_HOME/bin:$PATH"
fi

# Auto-detect Android SDK
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK" ]; then
  if [ -d "$HOME/Library/Android/sdk" ]; then
    SDK="$HOME/Library/Android/sdk"
  elif [ -d "$HOME/Android/Sdk" ]; then
    SDK="$HOME/Android/Sdk"
  else
    echo "Error: Set ANDROID_HOME or ANDROID_SDK_ROOT to your Android SDK path." >&2
    exit 1
  fi
fi

BUILD_TOOLS=$(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -V | tail -n 1)
if [ -f "$SDK/platforms/android-35/android.jar" ]; then
  PLATFORM_JAR="$SDK/platforms/android-35/android.jar"
else
  PLATFORM_JAR=$(ls "$SDK"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -n 1)
fi

if [ -z "${BUILD_TOOLS:-}" ] || [ -z "${PLATFORM_JAR:-}" ]; then
  echo "Error: Could not find Android SDK build-tools or platform android.jar under $SDK" >&2
  exit 1
fi

rm -rf build
mkdir -p build/gen build/obj build/dex build/compiled_res

echo "[1/6] Compiling resources with aapt2..."
"$BUILD_TOOLS/aapt2" compile --dir res -o build/compiled_res/res.zip

echo "[2/6] Linking resources and generating R.java..."
"$BUILD_TOOLS/aapt2" link \
  -o build/unsigned.apk \
  -I "$PLATFORM_JAR" \
  --manifest AndroidManifest.xml \
  --java build/gen \
  build/compiled_res/res.zip

echo "[3/6] Compiling Java sources..."
javac -source 8 -target 8 \
  -bootclasspath "$PLATFORM_JAR:$BUILD_TOOLS/core-lambda-stubs.jar" \
  -classpath "$PLATFORM_JAR" \
  -d build/obj \
  $(find src build/gen -name "*.java")

echo "[4/6] Dexing bytecode with d8..."
"$BUILD_TOOLS/d8" \
  --lib "$PLATFORM_JAR" \
  --min-api 27 \
  --output build/dex \
  $(find build/obj -name "*.class")

cp build/dex/classes.dex .
zip -q -j build/unsigned.apk classes.dex
rm -f classes.dex

echo "[5/6] Aligning APK..."
"$BUILD_TOOLS/zipalign" -f 4 build/unsigned.apk build/aligned.apk

if [ ! -f debug.keystore ]; then
  echo "Generating local signing keystore..."
  keytool -genkeypair -v \
    -keystore debug.keystore \
    -storepass android \
    -keypass android \
    -alias androiddebugkey \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi

echo "[6/6] Signing APK..."
"$BUILD_TOOLS/apksigner" sign \
  --ks debug.keystore \
  --ks-pass pass:android \
  --key-pass pass:android \
  --out discord-watch-helper.apk \
  build/aligned.apk

"$BUILD_TOOLS/apksigner" verify discord-watch-helper.apk
ls -lh discord-watch-helper.apk
echo "Build complete!"
