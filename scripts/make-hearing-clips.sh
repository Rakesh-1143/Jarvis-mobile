#!/usr/bin/env bash
# Makes the synthetic test clips in android/app/src/androidTest/assets/hearing (used by WakeWordOnAudioTest).
# Needs espeak-ng and ffmpeg. Every voice here is a computer voice (espeak-ng); no person's recording is used.
# Output: 16 kHz, mono, 16-bit WAV. wake_*  say "hey Jarvis", speech_* are speech without the name, noise_* have no words.
set -euo pipefail
OUT="$(dirname "$0")/../android/app/src/androidTest/assets/hearing"
mkdir -p "$OUT"; rm -f "$OUT"/*.wav
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
say() { # name voice speed text
  espeak-ng -v "$2" -s "$3" -w "$TMP/x.wav" "$4" < /dev/null
  ffmpeg -loglevel error -y -i "$TMP/x.wav" -ar 16000 -ac 1 -sample_fmt s16 -af "adelay=400,apad=pad_dur=0.4" "$OUT/$1.wav"
}
say wake_us_fast      en-us          165 "hey jarvis"
say wake_us_f_torch   en-us+f3       150 "hey jarvis, turn on the torch"
say wake_gb_youtube   en-gb          165 "hey jarvis, open youtube"
say wake_rp_time      en-gb-x-rp     150 "hey jarvis, what is the time"
say wake_scot         en-gb-scotland 160 "hey jarvis"
say wake_m3_volume    en-us+m3       145 "hey jarvis, volume up"
say wake_hi_alarm     hi             165 "hey jarvis, set an alarm for six am"
say wake_nyc          en-us-nyc      150 "hey jarvis"
say speech_time       en-us          160 "what is the time"
say speech_torch      en-gb          150 "turn on the torch please"
say speech_youtube    en-us+f3       160 "open youtube and play some music"
say speech_amma       en-gb-x-rp     150 "hey, can you call amma"
say speech_hello      en-gb-scotland 160 "hey there, how are you doing"
f="-ar 16000 -ac 1 -sample_fmt s16"
ffmpeg -loglevel error -y -f lavfi -i "anoisesrc=color=pink:amplitude=0.3:duration=2.5:seed=11" $f "$OUT/noise_pink.wav"
ffmpeg -loglevel error -y -f lavfi -i "anoisesrc=color=brown:amplitude=0.5:duration=2.5:seed=12" $f "$OUT/noise_brown.wav"
ffmpeg -loglevel error -y -f lavfi -i "anoisesrc=color=pink:amplitude=0.15:duration=2.5:seed=13" -f lavfi -i "sine=frequency=100:duration=2.5" \
  -filter_complex "[1]volume=0.2[h];[0][h]amix=inputs=2:normalize=0" $f "$OUT/noise_fan.wav"
espeak-ng -v en-gb -s 170 -w "$TMP/b1.wav" "I was telling them about the meeting yesterday and they said it was fine" < /dev/null
espeak-ng -v en-us+f3 -s 160 -w "$TMP/b2.wav" "we should buy vegetables and milk on the way back home tonight" < /dev/null
espeak-ng -v hi -s 165 -w "$TMP/b3.wav" "the train was late again so I took an auto to the office" < /dev/null
ffmpeg -loglevel error -y -i "$TMP/b1.wav" -i "$TMP/b2.wav" -i "$TMP/b3.wav" -filter_complex "amix=inputs=3:duration=longest:normalize=0,volume=0.6" -t 2.5 $f "$OUT/noise_babble.wav"
du -ch "$OUT"/*.wav | tail -1
