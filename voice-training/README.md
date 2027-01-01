# Jarvis speaks in your own voice (free)

There are two ways. Start with the quick one.

## The quick way: a copy from a short recording

1. **Record** yourself talking for 30 to 60 seconds in a quiet room, in your normal voice. What you say does not matter.
2. **Open the notebook** [`jarvis_quick_voice.ipynb`](https://colab.research.google.com/github/Rakesh-1143/Jarvis-mobile/blob/main/voice-training/jarvis_quick_voice.ipynb)
   in Google Colab (free), choose Runtime > Change runtime type > **T4 GPU**, then **Runtime > Run all**, and pick your recording.
3. It downloads `jarvis-my-voice.json`. On the phone: Jarvis setup > **Jarvis's voice** > *Add my voice file* > pick it.

Or on a computer: `pip install torch onnx soundfile`, then `python quick_voice.py recording.m4a jarvis-my-voice.json`.

How it works: Jarvis's voice engine (Supertonic 3) stays as it is. `quick_voice.py` learns only the numbers that tell it how a
voice sounds, by comparing what it says with your recording: who it sounds like (four speaker recognition models), the pitch
and the colour of the sound. It needs no text of the recording. In a test with 19 seconds of talking, seven speaker models
took the copy for the same person (0.63 to 0.82; the ready voices get about 0, two halves of the recording 0.87 to 0.94).
It copies how you sound, less so your accent. Use only your own voice, or that of somebody who agreed.

`make_quick_notebook.py` builds the notebook from `quick_voice.py`. Run it after every change to the script.
`check_notebook.py` runs every step of the notebook with a few rounds of learning; GitHub does that when something here changes.

## The long way: a voice trained from 30 minutes (3 to 5 hours)

1. **Record.** Either record 20+ minutes of only your voice with any recorder app (quiet room, English, any topic),
   or use Jarvis setup > *Record my voice* and tap *Export* (saves `jarvis-voice-data.zip` in Downloads),
   or for a quick test record 1 minute and name it `short-clip` (lower quality).
2. **Put it in Google Drive** in a folder named `Jarvis` (inside My Drive).
3. **Open the notebook** `jarvis_my_voice.ipynb` in Google Colab (free):
   Runtime > Change runtime type > **T4 GPU** > Save, then **Runtime > Run all**. Allow Google Drive.
   It takes about 3 to 5 hours. If Colab stops, open it again and press Run all: it continues.
4. **Get the voice.** When it finishes, `jarvis-my-voice.zip` is in your Drive's Jarvis folder. It also plays a sample.
   Download it to your phone.
5. **Use it.** Jarvis setup > **Jarvis's voice** > *Add my voice file* > pick `jarvis-my-voice.zip`.

Everything is free: Google Colab's free GPU, Piper (training) and sherpa-onnx (on the phone). Your recordings stay
in your own Google Drive and phone. If your voice file can't load, Jarvis uses the phone voice instead.

`make_notebook.py` builds the notebook; `to_sherpa.py` converts a Piper voice for sherpa-onnx (tested).
