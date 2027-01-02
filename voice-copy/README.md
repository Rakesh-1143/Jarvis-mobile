# The copy of the owner's voice

What the app downloads when the owner taps **Copy my voice** (`VoiceCopyActivity`), and how it is made. The app then copies a voice
on the phone itself: it hears a few sentences once and speaks like that, in Telugu, Hindi and English. Nobody trains anything,
no recording and nothing learned from one ever leaves the phone, and none of it is in this repository.

| File | What it is |
|---|---|
| `copy_voice.onnx` (20 MB) | Hears a voice: a row of 1,024 numbers for each 80 ms of a recording |
| `copy_say.onnx` (85 MB) | Reads the voice, the words and what it said so far, and says the next 80 ms (32 numbers), step by step |
| `copy_sound.onnx` (22 MB) | Turns those numbers into sound, 24,000 samples a second |
| `copy_words.bin` (4 MB) | The 4,000 pieces of words the model knows, and what each means to it |
| `copy_english.txt` (4 MB) | 118,000 English words, names and short forms in Telugu letters, the way they are said in India |

**The model** is [Pocket TTS Multilingual](https://huggingface.co/Thanushttk/pocket-tts-multilingual) by Thanush: Kyutai's
[Pocket TTS](https://huggingface.co/kyutai/pocket-tts) ([paper](https://arxiv.org/abs/2509.06926)) taught seven more languages. Both are
CC-BY-4.0. Kyutai asks that nobody's voice is copied without their consent; the app says so where a voice is copied.

**Why English in Telugu letters:** with an Indian voice as the example, the model keeps the voice far better that way. Measured
with a speaker check that had no part in the choice (WavLM), 20 sentences: likeness 0.94, and 0.70 when the same words came in
Latin letters. In the same test the older way (numbers fitted to a ready voice) gave 0.64 to 0.71. To read these numbers: the
same person scores 0.99 on this scale and two other Telugu men about 0.85. The voice ID model of the app is stricter: same person
0.86, other men 0.38, this copy 0.58. So the copy is clearly that voice, and still not the person. The words come from the
CMU pronouncing dictionary with rules for the Indian way (`spell.py`); `words.txt` has about 1,050 that are better by hand: apps,
places, names, food, and Telugu and Hindi words people write in Latin letters. What is in neither list gets rules in the app.

**Made smaller:** the networks are written anew in `nets.py` so that they run on the phone's ONNX Runtime with their memory in
plain arrays, and their large tables are whole numbers (int8). 20 sentences said with them had no more wrong words than with the
full model.

## Making the files

```
pip install torch==2.16.0 --index-url https://download.pytorch.org/whl/cpu && pip install -r requirements.txt
python build.py out            # gets the model (420 MB, checked by SHA-256) and writes the five files and files.json
python check.py speaks out     # copies the model's own sample voice and says a sentence with it
```

`.github/workflows/voice-copy.yml` does this on GitHub and puts the files into the release named in `VERSION`, once. The app
(`VoicePack.COPY`) downloads them from there and checks their SHA-256. A release is never changed: who changes a file here gives
`VERSION` a new name and writes the new sizes and SHA-256 (the build prints them) into `VoicePack.java`. The same workflow fails
when the three don't fit together.

## A voice file: the closest copy

A phone only listens to a voice for a few seconds. A computer can teach the engine a voice, which comes much closer, and the app
opens the result: **Copy my voice**, **Open a voice file** (`CopyFile`). Such a file is somebody's voice. It is made from that
person's own recording, only that person gets it, and nothing of it is in this repository or in a release.

```
python own.py out voice 0.12 "my voice"     # out = the folder of build.py, voice = what was taught (see own.py), 27 MB
```

What was learned on the way, with 20 seconds of a voice and no text of them:

- The network that makes the sound loses most of a voice: the person's own recording, only taken apart and put together again by it,
  scores 0.72 instead of 1.07 (ERes2Net v2; 1 = the same person, 0 = another man). So that network learns the voice first, from the
  recording and 13 minutes of public speech that a large free voice converter (Seed-VC) turned into the voice: the spectrum, and what
  two speaker models notice on their way, have to be as in the real sound. Then it also hears what the engine itself says, which has
  to sound like the owner to three speaker models. That was the biggest step: TitaNet 0.75 to 0.92.
- Nearer alone spoils single letters. In 48 sentences full of l, said twice, l became n in 40 of 96 takes ("vartalu" was heard as
  "vartanu"); the 98 test sentences did not show it. So in a last short stage a recogniser of Telugu letters (Vakyansh wav2vec2) reads
  along on those takes and has to read what it reads with the public network: 5 of 96, and no l of 69 in sentences it never saw.
- The network that speaks learns the voice's way of speaking from the same sound without its text, and then from itself: it says 136
  everyday sentences six times each, and of every sentence the take stays that a recogniser understands best and that is nearest to
  the voice. Public speakers with their text keep it from forgetting. A change of rank 16 in every large table is enough.
- Spoken with less chance (0.12 instead of 0.3) it is nearer to the voice and clearer.

Measured on 98 sentences as the app says them, with two speaker checks that had no part in the training (WavLM, TitaNet; 1 = the same
person, 0 = another man): the phone's own copy 0.69 and 0.30, the voice file 0.89 and 0.91. For recognisers it is as clear as the
phone's own copy: English words wrong 6% and 6% (Parakeet), Telugu letters 13% and 11% (Omnilingual), 2.0% and 1.6% (Vakyansh).

In the app: `CopyVoice` (the recording, and which part of it gives the best copy), `CopyModel` (the steps above), `CopyWords`
(cuts a sentence into the model's pieces), `CopySpell` and `SayTelugu` (numbers, short forms and English words as they are
spoken), `CopySound` (sound in and out), `CopyFile` (a voice file), `VoiceTalk` (an answer, sentence by sentence).
