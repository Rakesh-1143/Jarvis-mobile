#!/usr/bin/env bash
set -uo pipefail
cd "$(dirname "$0")/../android"
PKG=com.growthos.jarvis; mkdir -p phone-test-output
adb wait-for-device
adb shell 'while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 1; done'
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r -e class "$PKG.OnlineAnswersOnPhoneTest" "$PKG.test/androidx.test.runner.AndroidJUnitRunner" > phone-test-output/o.txt 2>&1
grep -aE "jarvis-e2e=|^OK|FAILURES|Tests run|crash|Error" phone-test-output/o.txt | cut -c1-600
adb logcat -d | grep -aA25 "FATAL EXCEPTION" | head -80
