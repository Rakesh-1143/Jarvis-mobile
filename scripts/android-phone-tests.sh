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
MAX_FAST_EARS_LEFT_KB=20000 # memory still in use after the listening model is let go
MAX_FAST_EARS_KEPT_KB=30000 # the same plus freed memory Android's allocator keeps for reuse (about 16 MB, does not grow)

adb wait-for-device
adb shell 'while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 1; done'
adb install -r -g app/build/outputs/apk/debug/app-debug.apk || fail "install"
adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || fail "install tests"

why() { # class: which tests failed and their first lines, on one line, so the run's own page says it
  tr -d '\r' < "$OUT/$1.txt" | awk '
    /^INSTRUMENTATION_STATUS: test=/ { t = substr($0, 30) }
    /^INSTRUMENTATION_STATUS: stack=/ { s = substr($0, 31); keep = 1; at = 0; next }
    /^INSTRUMENTATION_/ { keep = 0 }
    keep && /^Caused by|at com\.growthos/ && at < 4 { sub(/^[ \t]*/, ""); s = s " | " $0; at++ }
    /^INSTRUMENTATION_STATUS_CODE: -[12]/ { printf "%s: %s; ", t, substr(s, 1, 900) }
    /^INSTRUMENTATION_RESULT: (shortMsg|longMsg)=/ { printf "%s; ", substr($0, 25, 600) }'
}

run_tests() { # class
  adb shell am instrument -w -r -e class "$PKG.$1" "$PKG.test/androidx.test.runner.AndroidJUnitRunner" > "$OUT/$1.txt" 2>&1
  grep -E "jarvis-perf|OK \(|FAILURES|Tests run|AssumptionViolated|Assumption|Error|at com.growthos" "$OUT/$1.txt" | head -40
  if grep -q "^OK (" "$OUT/$1.txt" && ! grep -q "FAILURES!!!" "$OUT/$1.txt"; then note "$1: passed"; else fail "$1 failed: $(why "$1")(see $OUT/$1.txt)"; fi
  grep -o "jarvis-perf=[a-z_]*=[0-9-]*" "$OUT/$1.txt" | sed 's/jarvis-perf=//' >> "$OUT/numbers.txt" || true
}

run_with_pictures() { # class: a test that also takes pictures of the screen, kept in $OUT/look
  run_tests "$1"
  adb exec-out run-as $PKG tar cf - -C files look | tar xf - -C "$OUT" || fail "$1 left no pictures"
  adb shell run-as $PKG rm -rf files/look
}

# Android gives up on an app's notification listener when the app is stopped twice before the listener was connected again. The start
# and the end of a test class stop the app, so that happened now and then; a real phone can get there too. Here it happens on purpose:
# this run of the class only ends the app while Android connects the listener again, 10 seconds after the start stopped it.
lose_notifications() {
  sleep 12 # connected again after the last test class
  adb shell am instrument -w -e drop yes -e class "$PKG.OnlineAnswersOnPhoneTest" "$PKG.test/androidx.test.runner.AndroidJUnitRunner" > "$OUT/lose_notifications.txt" 2>&1 || true
}

fake_web_lines() { # what Jarvis said in OnlineAnswersOnPhoneTest, or in one test of it (OnlineAnswersOnPhoneTest#i_controlOff)
  grep -oE "jarvis-e2e=(PASS|FAIL|SKIP) .*" "$OUT/$1.txt" | sed 's/jarvis-e2e=/  /' | tee -a "$OUT/summary.txt" || true
}

online_answers() { # waits for slow and silent web services on purpose, about 12 minutes
  echo "== The real news, Wikipedia, dictionary and exchange rate, read by the app =="
  run_tests RealLookUpsOnPhoneTest
  grep -oE "jarvis-e2e=(PASS|FAIL|SKIP|NOTE) .*" "$OUT/RealLookUpsOnPhoneTest.txt" | sed 's/jarvis-e2e=/  /' | tee -a "$OUT/summary.txt" || true
  echo "== Weather, news, prices, AI answers and Jarvis control when the internet, the AI key or the control is missing (fake web, made-up keys) =="
  lose_notifications
  run_tests OnlineAnswersOnPhoneTest
  fake_web_lines OnlineAnswersOnPhoneTest
  adb shell input keyevent KEYCODE_HOME
}

morning_brief() { # locks and unlocks the phone, about 3 minutes
  run_tests MorningBriefOnPhoneTest
  adb shell locksettings clear --old 1357 >/dev/null 2>&1 || true # the test's own lock, should it have been cut off
  adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard
  grep -oE "jarvis-e2e=(PASS|FAIL|SKIP|NOTE) .*" "$OUT/MorningBriefOnPhoneTest.txt" | sed 's/jarvis-e2e=/  /' | tee -a "$OUT/summary.txt" || true
}

alarms() { # waits for alarms to ring, about 5 minutes
  echo "== Alarms and timers of the phone's own Clock app, changed by voice and stopped while they ring =="
  adb logcat -c || true
  run_tests AlarmsOnPhoneTest
  grep -oE "jarvis-e2e=(PASS|FAIL|SKIP|NOTE) .*" "$OUT/AlarmsOnPhoneTest.txt" | sed 's/jarvis-e2e=/  /' | tee -a "$OUT/summary.txt" || true
  if grep -q "^FAIL: AlarmsOnPhoneTest" "$OUT/summary.txt"; then
    echo "== What the Clock app did meanwhile =="
    adb logcat -d -v time | tr -d '\r' | grep -iE "deskclock|alarmclock|activity start" | grep -v "jarvis-e2e" | cut -c1-300 | tail -250 || true
  fi
}

place_access() { # Android's own questions for the location, which a test phone has already allowed
  local p all="ACCESS_BACKGROUND_LOCATION ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION"
  for p in $all; do adb shell pm revoke $PKG android.permission.$p; done
  run_tests PlaceAccessOnPhoneTest
  for p in $all; do adb shell pm grant $PKG android.permission.$p; done
}

if [ -n "${ONLY:-}" ]; then # started by hand for a few classes
  for c in $ONLY; do
    case "$c" in AlarmsOnPhoneTest) alarms ;; PlaceAccessOnPhoneTest) place_access ;; MorningBriefOnPhoneTest) morning_brief ;; OnlineAnswersOnPhoneTest*) adb shell cmd notification allow_listener $PKG/$PKG.JarvisNotifications; lose_notifications; run_tests "$c"; fake_web_lines "$c" ;; ScreensLookOnPhoneTest|LiveCaptionOnPhoneTest|LiveTypingOnPhoneTest|EyesOnPhoneTest|InterpreterOnPhoneTest) run_with_pictures "$c" ;; *) run_tests "$c" ;; esac
  done
  exit $FAIL
fi

# PART: on GitHub two phones share the work. "web" has the slow online answers, "phone" everything else, which takes
# about as long. Without PART one phone does it all.
if [ "${PART:-}" = web ]; then
  adb shell cmd notification allow_listener $PKG/$PKG.JarvisNotifications || note "could not give notification access"
  online_answers
  alarms
  echo; echo "== Summary =="; cat "$OUT/summary.txt"
  exit $FAIL
fi

echo "== Everyday commands on the phone =="
run_tests CoreCommandsOnPhoneTest
run_tests MessageTidyOnPhoneTest
run_tests RemindersOnPhoneTest

echo "== The plan of the day, told by itself at the first unlock of the morning (fake web) =="
morning_brief

echo "== The owner's Google Sheet: open, fill, change, undo, without internet, and the reminder that asks what to write (a made-up sheet) =="
run_tests SheetsOnPhoneTest
grep -oE "jarvis-e2e=(PASS|FAIL|SKIP|NOTE) .*" "$OUT/SheetsOnPhoneTest.txt" | sed 's/jarvis-e2e=/  /' | tee -a "$OUT/summary.txt" || true
adb shell input keyevent KEYCODE_HOME

echo "== Reminders at a place: a made-up location leaves and comes home; then Android's own questions for the location =="
run_tests PlacesOnPhoneTest
grep -oE "jarvis-e2e=.*" "$OUT/PlacesOnPhoneTest.txt" | sed 's/jarvis-e2e=/  /' | tee -a "$OUT/summary.txt" || true
place_access
adb shell input keyevent KEYCODE_HOME

echo "== A real incoming call, answered and then ended with \"call cut karo\" =="
adb emu gsm call 5551234
sleep 4
run_tests PhoneCallOnPhoneTest
sleep 2
if adb emu gsm list | grep -qiE "incoming|active|held"; then fail "a call is still up after \"call cut karo\""; adb emu gsm cancel 5551234; else note "call ended by \"call cut karo\": yes"; fi

echo "== Start-up time =="
times=()
for i in 1 2 3; do
  adb shell am force-stop $PKG; sleep 2
  t=$(adb shell am start -W -n $PKG/.MainActivity | tr -d '\r' | awk -F': ' '/TotalTime/{print $2}')
  times+=("${t:-99999}"); sleep 3
done
COLD=$(printf "%s\n" "${times[@]}" | sort -n | sed -n 2p)
note "cold_start_ms=$COLD (runs: ${times[*]})"
[ "$COLD" -le "$MAX_COLD_START_MS" ] || fail "start-up took ${COLD} ms (limit $MAX_COLD_START_MS)"

pss() { adb shell dumpsys meminfo $PKG | tr -d '\r' | awk '/TOTAL PSS:/{print $3; exit} /^ *TOTAL /{print $2; exit}'; }
sleep 10
OPEN=$(pss); note "open_pss_kb=$OPEN"
[ "${OPEN:-999999999}" -le "$MAX_OPEN_PSS_KB" ] || fail "memory with the app open ${OPEN} kB (limit $MAX_OPEN_PSS_KB)"

echo "== In the background =="
adb shell input keyevent KEYCODE_HOME
sleep 30
PID=$(adb shell pidof $PKG | tr -d '\r')
if [ -n "$PID" ]; then
  ticks() { adb shell run-as $PKG cat /proc/$PID/stat | tr -d '\r' | awk '{print $14+$15}'; }
  a=$(ticks); sleep 30; b=$(ticks)
  CPU=$(( (b - a) * 100 / (30 * 100) ))  # clock ticks are 1/100 s
  note "background_cpu_pct=$CPU (ticks $a -> $b)"
  [ "$CPU" -le "$MAX_BACKGROUND_CPU_PCT" ] || fail "background CPU ${CPU}% (limit $MAX_BACKGROUND_CPU_PCT%)"
  BG=$(pss); note "background_pss_kb=$BG"
  [ "${BG:-999999999}" -le "$MAX_BACKGROUND_PSS_KB" ] || fail "background memory ${BG} kB (limit $MAX_BACKGROUND_PSS_KB)"
else
  note "background: Android already closed the app (0 memory, 0 CPU)"
fi
WL=$(adb shell dumpsys power | tr -d '\r' | sed -n '/Wake Locks:/,/^$/p' | grep -ci "kalki\|$PKG" || true)
note "wake_locks_held_in_background=$WL"
[ "$WL" -eq 0 ] || fail "Jarvis holds $WL wake lock(s) while idle"
AL=$(adb shell dumpsys alarm | tr -d '\r' | grep -c "$PKG" || true)
note "alarm_entries=$AL"

echo "== Pause and resume reach a playing app (any player, through its media session) =="
adb shell cmd notification allow_listener $PKG/$PKG.JarvisNotifications || note "could not give notification access"
sleep 2
run_tests MediaOnPhoneTest

echo "== \"What did I miss\" names a missed call and a new message =="
adb emu gsm call 5559876 || true; sleep 4; adb emu gsm cancel 5559876 || true; sleep 2
adb shell cmd notification post -S bigtext -t Ravi jarvis-catch-up "On my way, see you at 6" || note "could not post a test message"
sleep 2
run_tests CatchUpOnPhoneTest
adb shell cmd notification cancel jarvis-catch-up >/dev/null 2>&1 || true

echo "== \"Click on ...\" taps in another app (Jarvis control on) =="
adb shell settings put secure enabled_accessibility_services $PKG/$PKG.WhatsAppSender
adb shell settings put secure accessibility_enabled 1
sleep 3
run_tests TapOnPhoneTest
adb shell input keyevent KEYCODE_HOME

echo "== Screen basics: open apps by name, icon-only buttons, type hi and send, scroll, go back =="
run_tests ScreenBasicsOnPhoneTest
adb shell input keyevent KEYCODE_HOME

echo "== Spoken commands end to end (the words the microphone hands over): Settings, Clock, Calculator, wifi, the test screen =="
run_tests SpokenCommandsOnPhoneTest
grep -oE "jarvis-e2e=(PASS|FAIL|SKIP) .*" "$OUT/SpokenCommandsOnPhoneTest.txt" | sed 's/jarvis-e2e=/  /' | tee -a "$OUT/summary.txt" || true
adb shell input keyevent KEYCODE_HOME

echo "== The live words over an app: listening, the owner's words, thinking, what Jarvis says; not in Jarvis's screenshots =="
run_with_pictures LiveCaptionOnPhoneTest
adb shell input keyevent KEYCODE_HOME

echo "== Live typing: the words are in another app's text box while they are said, never in a password box; its pill ends it =="
run_with_pictures LiveTypingOnPhoneTest
adb shell input keyevent KEYCODE_HOME

echo "== More real apps by voice: Chrome, Phone, Contacts, Messages, dark mode, Bluetooth, brightness, volume, ringer, torch =="
run_tests RealAppsOnPhoneTest
grep -oE "jarvis-e2e=(PASS|FAIL|SKIP) .*" "$OUT/RealAppsOnPhoneTest.txt" | sed 's/jarvis-e2e=/  /' | tee -a "$OUT/summary.txt" || true
# How long each spoken command took: to the first visible sign, to the job being done, and the whole turn (ms).
{
  echo "### Spoken commands: time to first sign and to done (ms)"
  echo
  echo "| Command | First sign | What | Done | Turn |"
  echo "|---|---:|---|---:|---:|"
  grep -ohE "jarvis-e2e=jarvis-time=.*" "$OUT/RealAppsOnPhoneTest.txt" | sed 's/^jarvis-e2e=jarvis-time=//' \
    | awk -F'|' '{printf "| %s | %s | %s | %s | %s |\n", $1, $2, $3, $4, $5}'
} > "$OUT/timings.md"
cat "$OUT/timings.md"
[ -n "${GITHUB_STEP_SUMMARY:-}" ] && cat "$OUT/timings.md" >> "$GITHUB_STEP_SUMMARY"
adb shell input keyevent KEYCODE_HOME

echo "== Smart lights by voice, with a pretend bulb: found, named, switched, dimmed, unplugged =="
run_tests HomeOnPhoneTest
grep -oE "jarvis-e2e=(PASS|FAIL|SKIP|NOTE) .*" "$OUT/HomeOnPhoneTest.txt" | sed 's/jarvis-e2e=/  /' | tee -a "$OUT/summary.txt" || true
adb shell input keyevent KEYCODE_HOME

echo "== Help, setup check, corrections and follow-ups, a notification read and replied to, Hindi and Telugu wifi =="
adb shell cmd notification allow_listener $PKG/$PKG.JarvisNotifications >/dev/null 2>&1 || note "could not give notification access"
run_tests HelpAndFollowUpsOnPhoneTest
grep -oE "jarvis-e2e=(PASS|FAIL|SKIP) .*" "$OUT/HelpAndFollowUpsOnPhoneTest.txt" | sed 's/jarvis-e2e=/  /' | tee -a "$OUT/summary.txt" || true
adb shell input keyevent KEYCODE_HOME

echo "== The screen agent end to end with a scripted AI: Settings (dark theme, Android version), Clock, Contacts, Chrome, back and home, scrolling, a form and a password box, a dead button, Pay now =="
run_tests AgentOnPhoneTest
grep -oE "jarvis-e2e=(PASS|FAIL|SKIP) .*" "$OUT/AgentOnPhoneTest.txt" | sed 's/jarvis-e2e=/  /' | tee -a "$OUT/summary.txt" || true
{
  echo "### Screen agent steps (scripted AI): ms since the AI's last reply = acting, waiting for the screen and looking again"
  echo
  echo "| Job | Step | ms | Screen | Last result | Reply |"
  echo "|---|---:|---:|---|---|---|"
  grep -ohE "jarvis-agent=.*" "$OUT/AgentOnPhoneTest.txt" | sed 's/^jarvis-agent=//' \
    | awk -F'|' '{printf "| %s | %s | %s | %s | %s | %s |\n", $1, $2, $3, $4, $5, $6}'
  echo
  echo "### Screen agent jobs (scripted AI): AI calls, ms to the AI's last reply, ms for the whole turn"
  echo
  echo "| Job | AI calls | Agent ms | Turn ms | End |"
  echo "|---|---:|---:|---:|---|"
  grep -ohE "jarvis-job=.*" "$OUT/AgentOnPhoneTest.txt" | sed 's/^jarvis-job=//' \
    | awk -F'|' '{printf "| %s | %s | %s | %s | %s |\n", $1, $2, $3, $4, $5}'
} > "$OUT/agent-steps.md"
cat "$OUT/agent-steps.md"
[ -n "${GITHUB_STEP_SUMMARY:-}" ] && cat "$OUT/agent-steps.md" >> "$GITHUB_STEP_SUMMARY"
adb shell input keyevent KEYCODE_HOME

echo "== Screen time for one app and data used today (usage access allowed by the test) =="
run_tests ScreenTimeOnPhoneTest
adb shell input keyevent KEYCODE_HOME

[ "${PART:-}" = phone ] || { online_answers; alarms; }

echo "== Code written and changed by talking: the code screen, cut-off answers, no key, no internet (fake web, made-up keys) =="
run_tests CodeByVoiceOnPhoneTest
grep -oE "jarvis-e2e=(PASS|FAIL|SKIP) .*" "$OUT/CodeByVoiceOnPhoneTest.txt" | sed 's/jarvis-e2e=/  /' | tee -a "$OUT/summary.txt" || true
adb shell input keyevent KEYCODE_HOME

echo "== How Jarvis setup, the AI key boxes, the code and the voice screens look, with normal, large and the largest text (made-up keys); its switches turn =="
run_with_pictures ScreensLookOnPhoneTest
adb shell input keyevent KEYCODE_HOME

echo "== How soon Jarvis answers after the last spoken word (a pretend recognizer gives the words) =="
adb shell am force-stop $PKG; sleep 2 # a fresh process: the first command after Jarvis starts is the slow one
adb shell settings put secure enabled_accessibility_services $PKG/$PKG.WhatsAppSender
adb shell settings put secure accessibility_enabled 1
sleep 3
run_tests SpeedOnPhoneTest
adb shell input keyevent KEYCODE_HOME
adb shell input keyevent KEYCODE_HOME

echo "== Jarvis's voice in real-time talk: starts soon, says it all, stops at once =="
run_tests TalkVoiceOnPhoneTest

echo "== Jarvis's eyes: what the phone's camera sees, a question about it (made-up AI), and the camera is free again =="
run_with_pictures EyesOnPhoneTest
adb shell input keyevent KEYCODE_HOME

echo "== The live translator's screen: two people, two languages, the microphone given back =="
run_with_pictures InterpreterOnPhoneTest
adb shell input keyevent KEYCODE_HOME

echo "== \"Hey Jarvis\" on real sound: synthetic clips, clean and with noise at 20/10/5 dB, and noise or speech without the name =="
run_tests WakeWordOnAudioTest
grep -o "jarvis-perf=wake_[a-z0-9_]*=[0-9]*" "$OUT/WakeWordOnAudioTest.txt" | sed 's/jarvis-perf=/  /' | tee -a "$OUT/summary.txt" || true

echo "== All offline speech with Jarvis's own small speech libraries: my voice, wake word, fast listening, voice ID =="
VOICE=$(mktemp -d)
if curl -fsSL --retry 4 https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-en_US-amy-low.tar.bz2 | tar xj -C "$VOICE" --strip-components=1; then
  mv "$VOICE/en_US-amy-low.onnx" "$VOICE/model.onnx"
  tar cf "$VOICE.tar" -C "$VOICE" model.onnx tokens.txt espeak-ng-data
  adb push "$VOICE.tar" /data/local/tmp/my_voice.tar >/dev/null
  adb shell "run-as $PKG mkdir -p files/my_voice && cat /data/local/tmp/my_voice.tar | run-as $PKG tar xf - -C files/my_voice" || fail "could not put the test voice on the phone"
  run_tests SpeechEngineOnPhoneTest
  adb shell "run-as $PKG rm -rf files/my_voice; rm -f /data/local/tmp/my_voice.tar"
else
  fail "could not download the test voice"
fi
rm -rf "$VOICE" "$VOICE.tar"

echo "== Jarvis's voices: the real download, each word understood, other voices in one answer, stopped at once, let go when idle =="
run_tests JarvisVoicesOnPhoneTest
grep -o "jarvis-perf=voices_[a-z0-9_]*=-*[0-9]*" "$OUT/JarvisVoicesOnPhoneTest.txt" | sed 's/jarvis-perf=/  /' | tee -a "$OUT/summary.txt" || true

echo "== The copy of a voice: the real download, a ready voice reads five sentences, the phone copies it and speaks Telugu, Hindi and English with it =="
run_tests VoiceCopyOnPhoneTest
grep -o "jarvis-perf=copy_[a-z0-9_]*=-*[0-9]*" "$OUT/VoiceCopyOnPhoneTest.txt" | sed 's/jarvis-perf=/  /' | tee -a "$OUT/summary.txt" || true

echo "== Speech model memory, and that it is let go when idle =="
run_tests MemoryOnPhoneTest
LEFT=$(awk -F= '$1=="fast_ears_live_after_free_kb"{print $2}' "$OUT/numbers.txt" | tail -1)
KEPT=$(awk -F= '$1=="fast_ears_ram_after_free_kb"{print $2}' "$OUT/numbers.txt" | tail -1)
[ -z "$KEPT" ] || [ "$KEPT" -le "$MAX_FAST_EARS_KEPT_KB" ] || fail "after letting the model go, ${KEPT} kB kept in all (limit $MAX_FAST_EARS_KEPT_KB)"
[ -z "$LEFT" ] || [ "$LEFT" -le "$MAX_FAST_EARS_LEFT_KB" ] || fail "after letting the model go, ${LEFT} kB still in use (limit $MAX_FAST_EARS_LEFT_KB)"

echo; echo "== Numbers =="; cat "$OUT/numbers.txt" 2>/dev/null; cat "$OUT/summary.txt"
exit $FAIL
