#!/usr/bin/env bash
# Jarvis on a virtual phone: device tests, a real call ended by voice command, and speed/memory limits.
# Run by .github/workflows/android-phone-tests.yml inside the emulator runner (adb already connected).
set -uo pipefail
cd "$(dirname "$0")/../android"
PKG=com.growthos.jarvis
OUT=phone-test-output
mkdir -p "$OUT"
FAIL=0
fail() { echo "::error::$*"; echo "FAIL: $*" >> "$OUT/summary.txt"; FAIL=1; }
note() { echo "$*"; echo "$*" >> "$OUT/summary.txt"; }

# Limits. A new feature only lands if these still hold. Virtual phones are slower than real ones, so these are
# generous for the emulator; what matters is that a change doesn't push them up.
MAX_COLD_START_MS=4500      # tap on the icon to first screen
MAX_OPEN_PSS_KB=260000      # the app's own memory with its screen open (the web page runs in a separate process)
MAX_BACKGROUND_PSS_KB=200000
MAX_BACKGROUND_CPU_PCT=2    # in the background, over 30 seconds
MAX_FAST_EARS_LEFT_KB=20000 # memory still held after the listening model is let go

adb wait-for-device
adb shell 'while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 1; done'
adb install -r -g app/build/outputs/apk/debug/app-debug.apk || fail "install"
adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || fail "install tests"

run_tests() { # class
  adb shell am instrument -w -r -e class "$PKG.$1" "$PKG.test/androidx.test.runner.AndroidJUnitRunner" > "$OUT/$1.txt" 2>&1
  grep -E "jarvis-perf|OK \(|FAILURES|Tests run|AssumptionViolated|Assumption|Error|at com.growthos" "$OUT/$1.txt" | head -40
  if grep -q "^OK (" "$OUT/$1.txt" && ! grep -q "FAILURES!!!" "$OUT/$1.txt"; then note "$1: passed"; else fail "$1 failed (see $OUT/$1.txt)"; fi
  grep -o "jarvis-perf=[a-z_]*=[0-9-]*" "$OUT/$1.txt" | sed 's/jarvis-perf=//' >> "$OUT/numbers.txt" || true
}

adb shell cmd notification allow_listener $PKG/$PKG.JarvisNotifications
adb shell settings put secure enabled_accessibility_services $PKG/$PKG.WhatsAppSender
adb shell settings put secure accessibility_enabled 1
sleep 3
echo "== Help, setup check, corrections and follow-ups, a notification read and replied to, Hindi and Telugu wifi =="
adb shell cmd notification allow_listener $PKG/$PKG.JarvisNotifications >/dev/null 2>&1 || note "could not give notification access"
run_tests HelpAndFollowUpsOnPhoneTest
grep -oE "jarvis-e2e=(PASS|FAIL|SKIP) .*" "$OUT/HelpAndFollowUpsOnPhoneTest.txt" | sed 's/jarvis-e2e=/  /' | tee -a "$OUT/summary.txt" || true
adb shell input keyevent KEYCODE_HOME

echo; echo "== Numbers =="; cat "$OUT/numbers.txt" 2>/dev/null; cat "$OUT/summary.txt"
exit $FAIL
