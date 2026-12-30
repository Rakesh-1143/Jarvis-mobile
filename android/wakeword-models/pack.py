#!/usr/bin/env python3
"""Makes the small wake word models that go into the app (../app/src/main/assets/wakeword/*.bin) from the full ones here.

Each table of numbers is kept as whole numbers from -32767 to 32767 and the size of one step (16 bits a number instead
of 32), and the sine and cosine tables of the sound analysis are left out: the app works them out. WakeModels.java puts
the complete model together again when it is loaded; WakeModelsTest checks that it is this one. On 340 clips, with and
without noise, the scores were the same within 0.01 and "Hey Jarvis" was heard in the same ones.
Run it after changing a model:  python3 pack.py
"""
import math, os, struct

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "../app/src/main/assets/wakeword")
STEPS, COS, SIN = 1, 2, 3  # what stands in the app for a table of numbers


def number(b, i):
    n = shift = 0
    while True:
        n |= (b[i] & 127) << shift
        i, shift = i + 1, shift + 7
        if not b[i - 1] & 128:
            return n, i


def fields(b, i, end):
    """(field, start, end) of everything between i and end, by the rules of protocol buffers."""
    while i < end:
        key, i = number(b, i)
        kind = key & 7
        if kind == 0:
            start = i
            _, i = number(b, i)
        elif kind == 2:
            n, start = number(b, i)
            i = start + n
        else:
            start, i = i, i + (8 if kind == 1 else 4)
        yield key >> 3, start, i


def tables(b):
    """(name, start, end) of every table of 32-bit numbers in an ONNX model: model.graph.initializer.raw_data."""
    for f, s, e in fields(b, 0, len(b)):
        if f != 7:
            continue
        for g, s2, e2 in fields(b, s, e):
            if g != 5:
                continue
            t = {f3: (s3, e3) for f3, s3, e3 in fields(b, s2, e2)}
            if 9 in t and number(b, t[2][0])[0] == 1:
                yield b[slice(*t[8])].decode(), *t[9]


def wave(kind):
    """The table for 257 tones of 512 samples, seen through a 400 sample window (WakeModels.waves)."""
    f = math.cos if kind == COS else lambda x: -math.sin(x)
    window = [0.5 - 0.5 * math.cos(2 * math.pi * (n - 56) / 400) if 56 <= n < 456 else 0 for n in range(512)]
    return [f(2 * math.pi * (k * n % 512) / 512) * window[n] for k in range(257) for n in range(512)]


def pack(b):
    out, at = [struct.pack(">i", len(b))], 0
    for name, s, e in sorted(tables(b), key=lambda t: t[1]):
        n = (e - s) // 4
        if n < 64:
            continue
        v = struct.unpack("<%df" % n, b[s:e])
        kind = COS if name.endswith("conv_real.weight") else SIN if name.endswith("conv_imag.weight") else STEPS
        out.append(struct.pack(">i", s - at) + b[at:s] + struct.pack(">bi", kind, n))
        if kind == STEPS:
            step = max(map(abs, v)) / 32767
            h = struct.pack(">%dh" % n, *(round(x / step) for x in v))
            out.append(struct.pack(">f", step) + h[0::2] + h[1::2])  # first halves together: they repeat more, so the app is smaller
        else:
            assert max(abs(x - y) for x, y in zip(v, wave(kind))) < 1e-7, name
        at = e
    return b"".join(out) + struct.pack(">i", len(b) - at) + b[at:]


for f in sorted(os.listdir(HERE)):
    if f.endswith(".onnx"):
        full = open(os.path.join(HERE, f), "rb").read()
        small = pack(full)
        open(os.path.join(OUT, f[:-5] + ".bin"), "wb").write(small)
        print(f, len(full), "->", len(small))
