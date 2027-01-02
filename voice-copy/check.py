"""Checks the files of the copied voice. See README.md.

    python check.py speaks out     the files build.py made can copy a voice and say a sentence in it
    python check.py same out       they (or the release, if only its files.json is there) are the ones the app asks for
    python check.py words out      the list of English words there is the one spell.py makes now
"""
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
APP = os.path.join(HERE, '..', 'android', 'app', 'src', 'main', 'java', 'com', 'growthos', 'jarvis', 'VoicePack.java')
SENTENCE = 'నమస్తే, ఈ రోజు సాయంత్రం వర్షం పడేలా ఉంది.'


def speaks(out):
    """the steps of CopyModel.java in few lines: hears four seconds of the model's own Telugu sample, then speaks"""
    import urllib.request
    import numpy as np
    import onnxruntime as ort
    import sentencepiece
    from scipy.io import wavfile
    import build

    def run(name):
        return ort.InferenceSession(os.path.join(out, name), providers=['CPUExecutionProvider'])

    def memory(net):
        return {i.name: np.zeros(i.shape, np.float32) for i in net.get_inputs() if len(i.name) in (2, 3) and i.name[0] in 'kvs' and i.name != 'pos'}

    def streamed(net, into, piece, state, seen, steps):
        o = net.run(None, {into: piece, 'seen': np.array(min(seen, 250), np.int64), 'pos': np.arange(seen, seen + steps, dtype=np.float32), **state})
        return o[0], dict(zip(state, o[1:])), seen + steps

    wav = os.path.join(out, 'telugu.wav')
    urllib.request.urlretrieve(build.MODEL + 'samples/telugu.wav', wav)
    rate, x = wavfile.read(wav)
    x = x.astype(np.float32) / (32768 if x.dtype == np.int16 else 1)
    assert rate == 24000, rate
    x = (x if x.ndim == 1 else x.mean(1))[:50 * 1920]
    x = x * 0.05 / np.sqrt((x ** 2).mean())
    say, sound, voice = run('copy_say.onnx'), run('copy_sound.onnx'), run('copy_voice.onnx')
    rows, state, seen = [], memory(voice), 0
    for a in range(0, len(x), 12 * 1920):
        r, state, seen = streamed(voice, 'sound', x[a:a + 12 * 1920], state, seen, len(x[a:a + 12 * 1920]) // 120)
        rows.append(r)
    with open(os.path.join(out, 'copy_words.bin'), 'rb') as f:
        b = f.read()
    n, at = int.from_bytes(b[4:8], 'little'), 12
    for _ in range(n):
        at += 1 + b[at]
    scale = np.frombuffer(b, '<f4', n, at)
    table = np.frombuffer(b, np.int8, n * 1024, at + 4 * n).reshape(n, 1024)
    back, first, before = np.split(np.frombuffer(b, '<f4', offset=at + 4 * n + 1024 * n), [1024 * 32, 1024 * 32 + 32])
    keys, values, mask, here = [np.zeros((16, 64, 512), np.float32) for _ in range(6)], [np.zeros((16, 512, 64), np.float32) for _ in range(6)], np.full(512, -1e9, np.float32), 0

    def step(x, noise):
        nonlocal here
        t = x.shape[1]
        o = say.run(None, {'x': x.astype(np.float32), 'pos': np.arange(here, here + t, dtype=np.float32), 'mask': mask, 'noise': noise, **{f'k{i}': k for i, k in enumerate(keys)}, **{f'v{i}': v for i, v in enumerate(values)}})
        for i in range(6):
            keys[i][:, :, here:here + t], values[i][:, here:here + t] = o[2 + i], o[8 + i]
        mask[here:here + t] = 0
        here += t
        return o[0], float(o[1][0, 0])
    ids = sentencepiece.SentencePieceProcessor(os.path.join(out, 'source', 'tokenizer.model')).encode(SENTENCE)
    step(np.concatenate([before[None], *rows, table[ids] * scale[ids, None]])[None], np.zeros((1, 32), np.float32))
    chance, z, said = np.random.default_rng(1), first[None], []
    for i in range(120):
        z, end = step((z @ back.reshape(1024, 32).T)[None], chance.standard_normal((1, 32)).astype(np.float32) * 0.3 ** 0.5)
        said.append(z[0])
        if i >= 3 and end > 0:
            break
    y, _, _ = streamed(sound, 'z', np.stack(said)[None], memory(sound), 0, 16 * len(said))
    seconds, loud = len(y) / 24000, float(np.sqrt((y ** 2).mean()))
    print(f'said "{SENTENCE}" in {seconds:.1f} s, loudness {loud:.3f}')
    assert 1.5 < seconds < 6, 'it lost its way'
    assert 0.01 < loud < 0.3, 'it is not speech'


def same(out):
    with open(os.path.join(out, 'files.json')) as f, open(APP, encoding='utf-8') as g:
        made, app = json.load(f), g.read()
    wrong = [n for n, (size, sha) in made.items() if f'"{size}", "{sha}"' not in app]
    for n, (size, sha) in made.items():
        print(f'{n}: "{size}", "{sha}"' + ('  <- not in VoicePack.java' if n in wrong else ''))
    with open(os.path.join(HERE, 'VERSION')) as f:
        assert f'/{f.read().strip()}/' in app, 'VoicePack.java asks for another release'
    assert len(made) == 5 and not wrong, 'the app asks for other files'


def words(out):
    import spell
    table = spell.spelled(os.path.join(out, 'cmudict.dict'), os.path.join(HERE, 'words.txt'))
    with open(os.path.join(out, 'copy_english.txt'), encoding='utf-8') as f:
        there = f.read()
    assert there == ''.join(f'{w}\t{table[w]}\n' for w in sorted(table)), 'words.txt or spell.py changed: give the release a new name in VERSION, and VoicePack.java its files'
    print(len(table), 'English words, as released')


if __name__ == '__main__':
    {'speaks': speaks, 'same': same, 'words': words}[sys.argv[1]](os.path.abspath(sys.argv[2]))
