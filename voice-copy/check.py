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


class Engine:
    """the steps of CopyModel.java in few lines. own = a folder whose networks for speaking and for sound are used instead"""

    def __init__(self, out, own=None):
        import numpy as np
        import onnxruntime as ort
        import sentencepiece
        self.np = np
        self.net = {n: ort.InferenceSession(os.path.join(own if own and n != 'voice' else out, f'copy_{n}.onnx'), providers=['CPUExecutionProvider']) for n in ('say', 'sound', 'voice')}
        self.cut = sentencepiece.SentencePieceProcessor(os.path.join(out, 'source', 'tokenizer.model')).encode
        with open(os.path.join(out, 'copy_words.bin'), 'rb') as f:
            b = f.read()
        n, at = int.from_bytes(b[4:8], 'little'), 12
        for _ in range(n):
            at += 1 + b[at]
        self.table = np.frombuffer(b, np.int8, n * 1024, at + 4 * n).reshape(n, 1024) * np.frombuffer(b, '<f4', n, at)[:, None]
        back, self.first, self.before = np.split(np.frombuffer(b, '<f4', offset=at + 4 * n + 1024 * n), [1024 * 32, 1024 * 32 + 32])
        self.back = back.reshape(1024, 32).T

    def streamed(self, name, pieces, steps):
        """the networks that go through a sound piece by piece; steps = how many of their own steps a piece has"""
        np, net = self.np, self.net[name]
        state = {i.name: np.zeros(i.shape, np.float32) for i in net.get_inputs() if len(i.name) in (2, 3) and i.name[0] in 'kvs' and i.name != 'pos'}
        out, seen = [], 0
        for p in pieces:
            o = net.run(None, {net.get_inputs()[0].name: p, 'seen': np.array(min(seen, 250), np.int64), 'pos': np.arange(seen, seen + steps(p), dtype=np.float32), **state})
            state, seen = dict(zip(state, o[1:])), seen + steps(p)
            out.append(o[0])
        return np.concatenate(out)

    def hear(self, x):
        """a voice, from up to five seconds of it at 24 kHz"""
        x = x[:len(x) // 1920 * 1920]
        x = (x * 0.05 / self.np.sqrt((x ** 2).mean())).astype(self.np.float32)
        return self.streamed('voice', [x[a:a + 12 * 1920] for a in range(0, len(x), 12 * 1920)], lambda p: len(p) // 120)

    def say(self, voice, sentence, alive=0.3, most=120):
        """the sentence in that voice as sound, and whether the engine found its end"""
        np = self.np
        keys, values, mask, here = [np.zeros((16, 64, 512), np.float32) for _ in range(6)], [np.zeros((16, 512, 64), np.float32) for _ in range(6)], np.full(512, -1e9, np.float32), 0

        def step(x, noise):
            nonlocal here
            t = x.shape[1]
            o = self.net['say'].run(None, {'x': x.astype(np.float32), 'pos': np.arange(here, here + t, dtype=np.float32), 'mask': mask, 'noise': noise, **{f'k{i}': k for i, k in enumerate(keys)}, **{f'v{i}': v for i, v in enumerate(values)}})
            for i in range(6):
                keys[i][:, :, here:here + t], values[i][:, here:here + t] = o[2 + i], o[8 + i]
            mask[here:here + t] = 0
            here += t
            return o[0], float(o[1][0, 0])
        step(np.concatenate([self.before[None], voice, self.table[self.cut(sentence)]])[None], np.zeros((1, 32), np.float32))
        chance, z, said, end = np.random.default_rng(1), self.first[None], [], -1
        while len(said) < most and not (len(said) > 3 and end > 0):
            z, end = step((z @ self.back)[None], chance.standard_normal((1, 32)).astype(np.float32) * alive ** 0.5)
            said.append(z[0])
        return self.streamed('sound', [np.stack(said)[None]], lambda p: 16 * p.shape[1]), end > 0


def speaks(out):
    """hears four seconds of the model's own Telugu sample, then speaks"""
    import urllib.request
    import numpy as np
    from scipy.io import wavfile
    import build

    wav = os.path.join(out, 'telugu.wav')
    urllib.request.urlretrieve(build.MODEL + 'samples/telugu.wav', wav)
    rate, x = wavfile.read(wav)
    x = x.astype(np.float32) / (32768 if x.dtype == np.int16 else 1)
    assert rate == 24000, rate
    engine = Engine(out)
    y, _ = engine.say(engine.hear((x if x.ndim == 1 else x.mean(1))[:50 * 1920]), SENTENCE)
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
