"""Makes a voice file for the app ("Copy my voice", "Open a voice file") of a voice that was taught to the engine. See README.md.

    python own.py <folder of build.py> <voice> <how much the voice varies, 0 to 1> <file>

<voice> is a folder with
    say.pt       what the voice changes in the network that speaks: {name of a layer: (a, b)}, a @ b is added to what the layer does
    sound.pt     the numbers of the network that makes the sound (nets.Sound), after it learned this voice
    example.wav  the four or five seconds that were the example while it learned (24 kHz, one channel, 16 bit)

The file is somebody's voice: it belongs to that person alone, and never into this repository. What is in it, and how the phone
puts it together, is in CopyFile.java. The network that makes the sound comes whole. Of the large network that speaks only the
change comes: every large table gets the product of two narrow ones added."""
import hashlib
import os
import struct
import sys

import numpy as np
import onnx
import torch
from scipy.io import wavfile
from torch import nn

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build  # noqa: E402
from check import Engine  # noqa: E402
from nets import Say, Sound  # noqa: E402

MARK, TAKES = b'JVF1', b'JCV2'
LINES = 'నమస్తే, నేను జార్విస్. ఈ రోజు మీకు ఎలా సహాయం చేయగలను?', 'యువర్ మీటింగ్ స్టార్ట్స్ ఎట్ టెన్, అండ్ ఇట్ మే రెయిన్ లేటర్.'


def tables(net):
    """the large tables of the network, as its file has them: [what comes in, what goes out]"""
    return {name: m.weight.detach().numpy().T.copy() for name, m in net.named_modules() if isinstance(m, nn.Linear)}


def narrow(change, rank):
    """two narrow tables whose product is the change; each row as a step and whole numbers of two bytes"""
    some, _ = np.linalg.qr(change @ np.random.default_rng(0).standard_normal((change.shape[1], rank + 8)))
    u, s, v = np.linalg.svd(some.T @ change, full_matrices=False)
    keep = max(1, int((s > s[0] * 1e-4).sum()))
    a, b = (some @ u[:, :keep] * np.sqrt(s[:keep])).T, v[:keep] * np.sqrt(s[:keep])[:, None]
    if keep > rank or np.abs(a.T @ b - change).max() > 1e-3 * np.abs(change).max():
        raise SystemExit(f'a change of more than rank {rank}')
    parts = []
    for t in (a, b):
        step = np.maximum(np.abs(t).max(1) / 32767, 1e-30).astype('>f4').astype('f4')
        parts.append((step, np.clip(np.rint(t / step[:, None]), -32767, 32767).astype('i2')))
    return parts


def added(q, parts):
    """what the phone does with them (CopyFile.add), number for number"""
    (sa, a), (sb, b) = parts
    a, b = sa[:, None] * a.astype('f4'), sb[:, None] * b.astype('f4')
    d = np.zeros(q.shape, 'f4')
    for r in range(len(a)):
        d += a[r][:, None] * b[r][None]
    return np.clip(np.floor(q.astype('f4') + d + np.float32(.5)), -127, 127).astype('i1')


def speaking(model, taught, public, rank=32):
    """the changes of the speaking network as bytes, and the SHA-256 of what they make of the public file"""
    lm = model.flow_lm
    before = tables(Say(lm))
    for name, (a, b) in taught.items():
        lm.get_submodule(name).weight += (a @ b).T
    after = tables(Say(lm))
    with open(public, 'rb') as f:
        data = bytearray(f.read())
    numbers = {i.name: i for i in onnx.load(public).graph.initializer}
    out, many, over, off = b'', 0, 0, []
    for name, t in numbers.items():
        if t.data_type != onnx.TensorProto.INT8 or len(t.dims) != 2:
            continue
        q, scale = np.frombuffer(t.raw_data, 'i1').reshape(t.dims), onnx.numpy_helper.to_array(numbers[name[:-len('quantized')] + 'scale'])
        same = [k for k, w in before.items() if w.shape == q.shape and np.abs(w[:8] - q[:8] * scale).max() <= scale.max() * .51]
        if len(same) != 1:
            raise SystemExit(f'{name} is not a table of this engine')
        change = after[same[0]] - before[same[0]]
        if not change.any():
            continue
        parts, at = narrow(change / scale, rank), data.find(t.raw_data)
        now = added(q, parts)
        off.append(np.sqrt(np.mean((now * scale - after[same[0]]) ** 2)) / np.sqrt(np.mean(change ** 2)))
        over += int((np.abs(now) == 127).sum() - (np.abs(q) == 127).sum())
        data[at:at + now.size] = now.tobytes()
        out += struct.pack('>iiii', at, *q.shape, len(parts[0][0]))
        for step, whole in parts:
            out += b''.join(struct.pack('>f', s) + row.astype('>i2').tobytes() for s, row in zip(step, whole))
        many += 1
    print(f'{many} tables change, {len(out) / 1e6:.1f} MB, {over} more numbers at the edge; rounding is {np.mean(off):.2f} of the change')
    return struct.pack('>i', many) + out, bytes(data)


def takes(public, voice, alive):
    """what the app keeps of a copied voice (CopyVoice.write): what the engine heard, and how loud it speaks with it"""
    rate, x = wavfile.read(os.path.join(voice, 'example.wav'))
    if rate != 24000 or x.ndim != 1 or x.dtype != np.int16:
        raise SystemExit('example.wav has to be 24 kHz, one channel, 16 bit')
    engine = Engine(public, voice)
    rows = engine.hear(x / 32768)
    said = [engine.say(rows, line, alive) for line in LINES]
    if not all(end for _, end in said):
        raise SystemExit('the voice finds no end of a sentence')
    loud = np.concatenate([(y[:len(y) // 480 * 480].reshape(-1, 480) ** 2).mean(1) for y, _ in said])
    level = np.sqrt(loud[loud > loud.max() / 100].mean())
    print(f'{len(rows)} rows, level {level:.4f}, {[round(len(y) / 24000, 2) for y, _ in said]} s')
    return TAKES + struct.pack('>iiff', 1, len(rows), level, 1) + rows.astype('>f4').tobytes()


def text(s):
    b = s.encode()
    return struct.pack('>H', len(b)) + b


def main(public, voice, alive, file):
    public, voice = os.path.abspath(public), os.path.abspath(voice)
    model = build.load(os.path.join(public, 'source'))
    sound = Sound(model.mimi, model.flow_lm.emb_mean, model.flow_lm.emb_std)
    for name, value in torch.load(os.path.join(voice, 'sound.pt')).items():
        sound.get_parameter(name).copy_(value)
    build.sounding(sound, voice)
    build.small(voice, 'sound.onnx')
    os.remove(os.path.join(voice, 'sound.onnx'))
    changes, say = speaking(model, torch.load(os.path.join(voice, 'say.pt')), os.path.join(public, 'copy_say.onnx'))
    with open(os.path.join(voice, 'copy_say.onnx'), 'wb') as f:
        f.write(say)
    with open(os.path.join(voice, 'copy_sound.onnx'), 'rb') as f:
        sound = f.read()
    out = MARK + text(build.sha(os.path.join(public, 'copy_say.onnx'))) + text(hashlib.sha256(say).hexdigest()) + struct.pack('>f', float(alive))
    for part in (takes(public, voice, float(alive)), sound, changes):
        out += struct.pack('>i', len(part)) + part
    with open(file, 'wb') as f:
        f.write(out + hashlib.sha256(out).digest())
    print(f'{file}: {os.path.getsize(file) / 1e6:.1f} MB')


if __name__ == '__main__':
    main(*sys.argv[1:5])
