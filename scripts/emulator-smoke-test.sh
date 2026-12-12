#!/usr/bin/env bash
# Real-device smoke test that runs on the GitHub Actions Android emulator.
# Verifies: install -> onboarding -> home screen -> foreground service ->
# accessibility service connects -> no app crash.
set -euo pipefail

APK="${1:-ci/FocusLock-debug.apk}"
PKG="com.focuslock.debug"
ACTIVITY="$PKG/com.focuslock.presentation.ui.MainActivity"
AX_SERVICE="$PKG/com.focuslock.service.BlockingAccessibilityService"

log() { echo; echo "==> $*"; }

log "Waiting for emulator"
adb wait-for-device
for _ in $(seq 1 180); do
    if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then
        break
    fi
    sleep 2
done
if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" != "1" ]; then
    echo "Emulator did not finish booting"
    exit 1
fi

log "Disabling animations for stable UI automation"
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0

log "Installing $APK"
adb install -r "$APK"
adb shell pm list packages | grep -q "^package:$PKG$"

log "Granting runtime permissions"
for permission in \
    ACCESS_FINE_LOCATION \
    ACCESS_COARSE_LOCATION \
    ACCESS_BACKGROUND_LOCATION \
    POST_NOTIFICATIONS; do
    adb shell pm grant "$PKG" "android.permission.$permission" >/dev/null 2>&1 || true
done
adb shell appops set "$PKG" SYSTEM_ALERT_WINDOW allow || true
adb shell appops set "$PKG" RUN_IN_BACKGROUND allow || true

adb logcat -c || true
adb shell am force-stop "$PKG"

log "Launching MainActivity"
adb shell am start -W -n "$ACTIVITY"
sleep 4

PID="$(adb shell pidof "$PKG" | tr -d '\r')"
if [ -z "$PID" ]; then
    echo "FAIL: app process is not running after launch"
    adb logcat -d | tail -200
    exit 1
fi
echo "App PID: $PID"

log "Verifying onboarding renders"
python3 scripts/uiauto.py exists "Welcome to Focus Lock" 30

log "Completing onboarding"
for _ in $(seq 1 7); do
    python3 scripts/uiauto.py tap "Next" 20
    sleep 1
done
python3 scripts/uiauto.py tap "Get Started" 20
sleep 5

log "Verifying home screen renders"
python3 scripts/uiauto.py exists "Current Streak" 30

log "Verifying blocking foreground service is running"
adb shell dumpsys activity services "$PKG" > services.txt
if ! grep -q "BlockingForegroundService" services.txt; then
    echo "FAIL: BlockingForegroundService is not running"
    cat services.txt
    exit 1
fi

log "Enabling the accessibility service like a user would"
adb shell settings put secure enabled_accessibility_services "$AX_SERVICE"
adb shell settings put secure accessibility_enabled 1
sleep 5

adb shell dumpsys accessibility > accessibility.txt
if ! grep -q "com.focuslock.service.BlockingAccessibilityService" accessibility.txt; then
    echo "FAIL: accessibility service did not register"
    tail -100 accessibility.txt
    exit 1
fi

if ! adb logcat -d | grep -q "BlockingAccessibilityService.*connected"; then
    echo "FAIL: accessibility service connected log not found"
    adb logcat -d -s BlockingAccessibilityService:* | tail -50
    exit 1
fi

log "Checking for app crashes"
adb logcat -d -b crash > crash.txt
if grep -q "com.focuslock.debug" crash.txt; then
    echo "FAIL: app crash detected"
    cat crash.txt
    exit 1
fi

log "Capturing screenshot and logs"
adb exec-out screencap -p > emulator-home.png || true
adb logcat -d > emulator-logcat.txt || true

log "PASS: install, onboarding, home, foreground service and accessibility all verified"
