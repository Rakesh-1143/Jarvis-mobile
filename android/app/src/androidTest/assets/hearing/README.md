# Synthetic test clips

Every clip here is a computer voice made with espeak-ng (and noise made with ffmpeg) by
`scripts/make-hearing-clips.sh`. No person's voice is recorded here. 16 kHz, mono, 16-bit WAV.

- `wake_*.wav`: say "hey Jarvis" (some with a command after it). Several espeak voices and speeds.
- `speech_*.wav`: speech without the name ("what is the time", "hey there, how are you doing").
- `noise_*.wav`: no words: pink and brown noise, a fan-like hum, and babble of three voices talking at once.

`WakeWordOnAudioTest` feeds them to the app's wake-word engine, clean and with the noise clips mixed in at 20, 10
and 5 dB (HearingNoise.mix). espeak's voice may score lower than a person's, so the bars there are loose.
