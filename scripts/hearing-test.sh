#!/usr/bin/env bash
# Runs Jarvis's hearing test on a phone connected by USB (adb) and prints its result line:
#   JARVIS_HEARING passed=X total=Y mode=recorded|synthetic|synthetic_noise10 engine=... [others=...]
# Usage: scripts/hearing-test.sh [run|synthetic] [noise]
#   run        your own recordings (record them first in Jarvis setup > Advanced > Hearing test); a computer voice if none
#   synthetic  always the phone's computer voice; add "noise" for background noise at about 10 dB
# The phone plays and listens for a few minutes: keep it quiet and don't touch it. Nothing is run or sent.
set -uo pipefail
MODE=${1:-run}
NOISE=${2:-}
PKG=com.growthos.jarvis
WAIT_S=${WAIT_S:-900}
case "$MODE" in run|synthetic) ;; *) echo "usage: $0 [run|synthetic] [noise]"; exit 2 ;; esac
EXTRA=()
[ "$NOISE" = noise ] && EXTRA=(--ez hearing_noise true)
adb get-state >/dev/null 2>&1 || { echo "No phone found. Connect it with USB debugging on."; exit 2; }
adb logcat -c
adb shell am start -n "$PKG/.AssistantSetupActivity" --es hearing_test "$MODE" "${EXTRA[@]}" >/dev/null || { echo "Could not start Jarvis setup."; exit 1; }
echo "Hearing test started ($MODE${NOISE:+ with noise}). Waiting up to ${WAIT_S} s…"
LINE=$(timeout "$WAIT_S" adb logcat -s JarvisHearing:I -v raw | grep -m1 "JARVIS_HEARING" | tr -d '\r')
if [ -z "$LINE" ]; then echo "No result within ${WAIT_S} s."; exit 1; fi
echo "$LINE"
