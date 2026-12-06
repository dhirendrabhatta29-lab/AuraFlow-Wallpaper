#!/data/data/com.termux/files/usr/bin/bash
set -e

echo "==> AuraFlow Termux Builder"

if ! command -v java >/dev/null 2>&1; then
  echo "ERROR: java not found. Install: pkg install openjdk-17"
  exit 1
fi

AAPT2_BIN=$(command -v aapt2 || true)
if [ -z "$AAPT2_BIN" ]; then
  echo "ERROR: aapt2 not found in PATH. Install: pkg install aapt2"
  exit 1
fi

if [ -z "$ANDROID_HOME" ] && [ -z "$ANDROID_SDK_ROOT" ]; then
  echo "WARNING: ANDROID_HOME is not set. Make sure local.properties has sdk.dir=..."
fi

GRADLE_CMD="gradle"
if [ -x "./gradlew" ]; then
  GRADLE_CMD="./gradlew"
fi

echo "==> Using aapt2: $AAPT2_BIN"
echo "==> Running assembleDebug..."

"$GRADLE_CMD" assembleDebug \
  -Pandroid.aapt2FromMavenOverride="$AAPT2_BIN" \
  --no-daemon

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
echo "==> Build succeeded! APK: $APK_PATH"

if [ "$1" = "--install" ]; then
  if command -v su >/dev/null 2>&1; then
    echo "==> Installing via su pm install..."
    su -c "pm install -r $(pwd)/$APK_PATH"
  elif command -v adb >/dev/null 2>&1; then
    echo "==> Installing via adb..."
    adb install -r "$APK_PATH"
  else
    echo "Copy $APK_PATH to /sdcard/Download to install manually."
  fi
fi
