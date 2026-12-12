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

log "Waiting for emulator boot"
adb wait-for-device
for _ in $(seq 1 120); do
    if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then
        break
    fi
    sleep 3
done
if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" != "1" ]; then
    echo "Emulator did not finish booting"
    exit 1
fi

log "Disabling animations"
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0

log "Installing $APK"
adb install -r "$APK"
adb shell pm list packages | grep -q "^package:$PKG$"

log "Granting permissions"
adb shell pm grant "$PKG" android.permission.ACCESS_FINE_LOCATION
adb shell pm grant "$PKG" android.permission.ACCESS_COARSE_LOCATION
adb shell pm grant "$PKG" android.permission.ACCESS_BACKGROUND_LOCATION
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS
adb shell appops set "$PKG" SYSTEM_ALERT_WINDOW allow || true
adb shell appops set "$PKG" RUN_IN_BACKGROUND allow || true

adb logcat -c || true
adb shell am force-stop "$PKG"

log "Launching MainActivity"
adb shell am start -W -n "$ACTIVITY"
sleep 5

PID="$(adb shell pidof "$PKG" | tr -d '\r')"
if [ -z "$PID" ]; then
    echo "FAIL: app process not running"
    adb logcat -d | tail -200
    exit 1
fi
echo "App PID: $PID"

log "Verifying onboarding renders"
python3 scripts/uiauto.py exists "A few permissions help Focus Lock work reliably. Everything stays on your device." 30

log "Completing onboarding (8 pages)"
for _ in $(seq 1 7); do
    python3 scripts/uiauto.py tap "Continue" 25
    sleep 1
done
python3 scripts/uiauto.py tap "Get started" 25
sleep 8

log "Verifying home screen renders"
python3 scripts/uiauto.py exists "Create a focus place" 30

log "Verifying blocking foreground service"
adb shell dumpsys activity services "$PKG" > services.txt
if ! grep -q "BlockingForegroundService" services.txt; then
    echo "FAIL: BlockingForegroundService not running"
    cat services.txt
    exit 1
fi

log "Enabling accessibility service"
adb shell settings put secure enabled_accessibility_services "$AX_SERVICE"
adb shell settings put secure accessibility_enabled 1
sleep 6

adb shell dumpsys accessibility > accessibility.txt
if ! grep -q "com.focuslock.service.BlockingAccessibilityService" accessibility.txt; then
    echo "FAIL: accessibility service not registered"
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

log "Capturing evidence"
adb exec-out screencap -p > emulator-home.png || true
adb logcat -d > emulator-logcat.txt || true

log "PASS: install, onboarding, home, foreground service, accessibility verified"
