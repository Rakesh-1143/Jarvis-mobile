"""Makes a voice file for Jarvis from a short recording (20 to 60 seconds of one person talking).

    python quick_voice.py recording.m4a jarvis-my-voice.json

Jarvis's voice engine (Supertonic 3) stays as it is. What is learned are the 50 x 256 numbers that tell it how a voice
sounds. It starts from the ready voice that is most like the recording, lets it say a few sentences, compares them with the
recording (four speaker recognition models, the pitch and the colour of the sound) and moves the numbers a little, over and
over. No text of the recording is needed, and it goes nowhere. About 20 minutes on 4 processor cores; a graphics card is much faster.

jarvis_quick_voice.ipynb runs this in Google Colab; make_quick_notebook.py builds that notebook.
"""
import argparse, hashlib, io, json, math, os, re, shutil, subprocess, sys, time, unicodedata, urllib.request, zipfile
import numpy as np, torch, torch.nn.functional as F

CPU, DEV = torch.device("cpu"), torch.device("cpu")
WORK = os.path.join(os.path.expanduser("~"), ".cache", "jarvis-quick-voice")
ENGINE = "https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/cca5a0e6c96e1d2c720986bf7e75fcc81dee3ae4/"
SPEAKER = "https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-recongition-models/"
FILES = {  # name: (from, SHA-256); the engine's files are the ones the app downloads (VoicePack.java)
    "voice.bin": (ENGINE, "67d5209b0ee8ce6c74105ffbe12fe6a7628aea3b4ba2fcb308a4a67938a93ce8"),
    "unicode_indexer.bin": (ENGINE, "8402ca48e5189a8950138580b0fff64db6f072f24ac07cd54ba8b2fbb9883b30"),
    "duration_predictor.int8.onnx": (ENGINE, "c3eb91414d5ff8a7a239b7fe9e34e7e2bf8a8140d8375ffb14718b1c639325db"),
    "text_encoder.int8.onnx": (ENGINE, "c7befd5ea8c3119769e8a6c1486c4edc6a3bc8365c67621c881bbb774b9902ff"),
    "vector_estimator.int8.onnx": (ENGINE, "20cd86fa5c6effedfda0e7cffe5b0569ca401c440a0c3a1d72bf39286c0db3fd"),
    "vocoder.int8.onnx": (ENGINE, "e923d60f53f95eb1ce235f1dc33ec56d9c057823c96fa6f8acf98f32b0da6152"),
    "wespeaker_en_voxceleb_resnet34_LM.onnx": (SPEAKER, "ce2c5db3fb2c438f1d58de35577c951bc27ea0d41ef74968de4a480a1a59e39b"),
    "3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx": (SPEAKER, "98daf9bcf1c8abf3db374fec4c27a5eda7c58705bb3f180d057b085a72a88bb5"),
    "nemo_en_titanet_small.onnx": (SPEAKER, "ad4a1802485d8b34c722d2a9d04249662f2ece5d28a7a039063ca22f515a789e"),
    "3dspeaker_speech_eres2net_sv_en_voxceleb_16k.onnx": (SPEAKER, "c4947caf150b8502fdd75bbe4089b971ab1ec42e90ee3ba547faca2cde44d9ee"),
}
RATE, VOICE_RATE, STEP = 16000, 44100, 3072
SENTENCES = ["Okay Boss, the alarm is set for seven.", "Good morning, how can I help you today?", "You have two new messages from your friends.",
             "It will rain this evening, so take an umbrella.", "Sure, I am playing your favourite song now.", "The meeting was moved to Thursday afternoon."]


# ---- Files ----

def sha(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for b in iter(lambda: f.read(1 << 20), b""): h.update(b)
    return h.hexdigest()


def get(name):
    """The file, downloaded once and checked."""
    at, (base, want) = os.path.join(WORK, name), FILES[name]
    if os.path.exists(at) and sha(at) == want: return at
    os.makedirs(WORK, exist_ok=True)
    for turn in range(3):
        try:
            with urllib.request.urlopen(base + name, timeout=60) as r, open(at + ".part", "wb") as o: shutil.copyfileobj(r, o, 1 << 20)
            if sha(at + ".part") == want: os.replace(at + ".part", at); return at
        except OSError as e: print("  again:", e)
        time.sleep(2 * turn + 1)
    raise SystemExit(f"Could not download {name}. Please try again later.")


def samples(path):
    """Any sound file as 16 kHz mono."""
    if shutil.which("ffmpeg"):
        r = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-ac", "1", "-ar", str(RATE), "-f", "f32le", "-"], capture_output=True)
        if r.returncode == 0 and r.stdout: return np.frombuffer(r.stdout, np.float32)
    import soundfile
    x, rate = soundfile.read(path, dtype="float32", always_2d=True)
    return resample(torch.from_numpy(x.mean(1).copy())[None], rate, RATE)[0].numpy()


def recording(path, most=40):
    """The recording without its long pauses, at most 40 seconds of talking. A zip made by the app's own recorder works too."""
    if zipfile.is_zipfile(path):
        z, parts = zipfile.ZipFile(path), []
        names = sorted((n for n in z.namelist() if n.lower().endswith(".wav")), key=lambda n: -z.getinfo(n).file_size)
        for n in names[:12]:
            os.makedirs(WORK, exist_ok=True)
            with open(os.path.join(WORK, "part.wav"), "wb") as o: o.write(z.read(n))
            parts.append(samples(os.path.join(WORK, "part.wav")))
        if not parts: raise SystemExit("There is no recording in this zip file.")
        x = np.concatenate(parts)
    else: x = samples(path)
    f = x[:len(x) // 320 * 320].reshape(-1, 320)
    loud = np.sqrt((f ** 2).mean(1) + 1e-12)
    on = loud > max(0.04 * np.percentile(loud, 95), 1e-4)
    keep = np.convolve(on, np.ones(15), "same") > 0  # with 150 ms around each word
    x = f[keep].reshape(-1)[:most * RATE]
    if on.sum() * 0.02 < 8: raise SystemExit("I need at least 10 seconds of talking, better 30. Please record a longer one.")
    return torch.from_numpy((x * (0.08 / np.sqrt((x ** 2).mean()))).astype(np.float32))[None]


def resample(x, a, b):
    """In the frequency domain; for sounds of a few seconds."""
    n = x.shape[-1]; m = n * b // a; X = torch.fft.rfft(x)
    return torch.fft.irfft(X[..., :m // 2 + 1], m) * (m / n)


# ---- The frozen models, run so that what is learned can flow back through them ----

def L(x): return [int(k) for k in x.reshape(-1).tolist()]
def whole(x): return not x.is_floating_point() and x.dtype != torch.bool

def o_slice(i, a, n):
    x, st, en = i[0], L(i[1]), L(i[2]); ax = L(i[3]) if len(i) > 3 and i[3] is not None else range(len(st)); by = L(i[4]) if len(i) > 4 and i[4] is not None else [1] * len(st)
    for b, e, d, p in zip(st, en, ax, by):
        m = x.shape[d]
        if p < 0: x = x.index_select(d, torch.tensor(list(range(m))[slice(b if b < m else None, None if e < -m else e, p)], dtype=torch.long, device=x.device)); continue
        b, e = max(0, min(m, b + m if b < 0 else b)), max(0, min(m, e + m if e < 0 else e)); cut = [slice(None)] * x.dim(); cut[d] = slice(b, max(b, e), p); x = x[tuple(cut)]
    return x

def o_pad(i, a, n):
    p, mode, x = L(i[1]), a.get("mode", "constant"), i[0]; k = len(p) // 2; fill = [v for d in reversed(range(k)) for v in (p[d], p[d + k])]
    if not any(fill): return x
    if mode == "constant": return F.pad(x, fill, value=0 if len(i) < 3 or i[2] is None else i[2].item())
    while len(fill) > 2 and fill[-1] == 0 and fill[-2] == 0: fill = fill[:-2]
    return F.pad(x, fill, mode={"edge": "replicate", "reflect": "reflect"}[mode])

def o_conv(i, a, n):
    x, w, b = i[0], i[1], i[2] if len(i) > 2 else None; k = w.dim() - 2; pad = a.get("pads", [0] * 2 * k)
    if pad[:k] != pad[k:]: x = F.pad(x, [v for d in reversed(range(k)) for v in (pad[d], pad[d + k])]); pad = [0] * 2 * k
    return (F.conv1d if k == 1 else F.conv2d)(x, w, b, a.get("strides", [1] * k), pad[:k], a.get("dilations", [1] * k), a.get("group", 1))

def o_reshape(i, a, n): return i[0].reshape([i[0].shape[k] if q == 0 and not a.get("allowzero") else q for k, q in enumerate(L(i[1]))])

def o_gather(i, a, n):
    x, ix = i[0], i[1].long().to(i[0].device); ax = a.get("axis", 0) % x.dim(); ix = torch.where(ix < 0, ix + x.shape[ax], ix)
    return x.index_select(ax, ix.reshape(-1)).reshape(list(x.shape[:ax]) + list(ix.shape) + list(x.shape[ax + 1:]))

def o_split(i, a, n):
    ax, x = a.get("axis", 0), i[0]
    return list(torch.split(x, L(i[1]) if len(i) > 1 and i[1] is not None else -(-x.shape[ax] // n), ax))

def o_squeeze(i, a, n):
    ax, x = L(i[1]) if len(i) > 1 and i[1] is not None else a.get("axes"), i[0]
    if ax is None: return x.squeeze()
    for d in sorted((q % x.dim() for q in ax), reverse=True): x = x.squeeze(d)
    return x

def o_unsqueeze(i, a, n):
    ax, x = L(i[1]) if len(i) > 1 else a["axes"], i[0]; r = x.dim() + len(ax)
    for d in sorted(q % r for q in ax): x = x.unsqueeze(d)
    return x

def over(f):
    def g(i, a, n):
        ax = L(i[1]) if len(i) > 1 and i[1] is not None else a.get("axes")
        return f(i[0], ax or list(range(i[0].dim())), bool(a.get("keepdims", 1)))
    return g

def o_norm(i, a, n):
    x, sc, b, m, v = i; sh = [1, -1] + [1] * (x.dim() - 2)
    return (x - m.reshape(sh)) * (sc / torch.sqrt(v + a.get("epsilon", 1e-5))).reshape(sh) + b.reshape(sh)

def o_gemm(i, a, n):
    r = a.get("alpha", 1.0) * ((i[0].t() if a.get("transA") else i[0]) @ (i[1].t() if a.get("transB") else i[1]))
    return r if len(i) < 3 or i[2] is None else r + a.get("beta", 1.0) * i[2]

def o_pool(i, a, n):
    k = a["kernel_shape"]; pad = a.get("pads", [0] * 2 * len(k))
    return (F.avg_pool1d if len(k) == 1 else F.avg_pool2d)(i[0], k, a.get("strides", [1] * len(k)), pad[:len(k)], bool(a.get("ceil_mode", 0)), bool(a.get("count_include_pad", 0)))

def o_clip(i, a, n):
    x = i[0]
    for k, (name, f) in enumerate((("min", torch.maximum), ("max", torch.minimum)), 1):
        v = i[k] if len(i) > k and i[k] is not None else torch.tensor(a[name]) if name in a else None
        if v is not None: x = f(x, v.to(x.device, x.dtype))
    return x

def o_fill(i, a, n):
    v = torch.from_numpy(np.array(a["value"])).reshape(-1)[0] if "value" in a else torch.tensor(0.0)
    return torch.full(L(i[0]), v.item(), dtype=v.dtype)

TYPES = {1: torch.float32, 6: torch.int32, 7: torch.int64, 9: torch.bool, 10: torch.float32, 11: torch.float32}
OPS = dict(Slice=o_slice, Pad=o_pad, Conv=o_conv, Reshape=o_reshape, Gather=o_gather, Split=o_split, Squeeze=o_squeeze, Unsqueeze=o_unsqueeze, BatchNormalization=o_norm, Gemm=o_gemm, AveragePool=o_pool, Clip=o_clip, ConstantOfShape=o_fill,
    LayerNormalization=lambda i, a, n: F.layer_norm(i[0], list(i[0].shape[a.get("axis", -1) % i[0].dim():]), i[1], i[2] if len(i) > 2 else None, a.get("epsilon", 1e-5)),
    Div=lambda i, a, n: torch.div(i[0], i[1], rounding_mode="trunc") if whole(i[0]) and whole(i[1]) else i[0] / i[1],
    Expand=lambda i, a, n: i[0].expand(torch.broadcast_shapes(tuple(i[0].shape), tuple(L(i[1])))), Tile=lambda i, a, n: i[0].repeat(L(i[1])),
    Add=lambda i, a, n: i[0] + i[1], Sub=lambda i, a, n: i[0] - i[1], Mul=lambda i, a, n: i[0] * i[1], MatMul=lambda i, a, n: i[0] @ i[1], Pow=lambda i, a, n: i[0] ** i[1],
    Erf=lambda i, a, n: torch.erf(i[0]), Exp=lambda i, a, n: torch.exp(i[0]), Log=lambda i, a, n: torch.log(i[0]), Tanh=lambda i, a, n: torch.tanh(i[0]), Sigmoid=lambda i, a, n: torch.sigmoid(i[0]), Sin=lambda i, a, n: torch.sin(i[0]), Cos=lambda i, a, n: torch.cos(i[0]),
    Sqrt=lambda i, a, n: torch.sqrt(i[0]), Relu=lambda i, a, n: F.relu(i[0]), Softplus=lambda i, a, n: F.softplus(i[0]), Reciprocal=lambda i, a, n: 1 / i[0], Neg=lambda i, a, n: -i[0], Abs=lambda i, a, n: i[0].abs(), Identity=lambda i, a, n: i[0],
    Ceil=lambda i, a, n: torch.ceil(i[0]), Floor=lambda i, a, n: torch.floor(i[0]), PRelu=lambda i, a, n: torch.where(i[0] < 0, i[0] * i[1], i[0]), LeakyRelu=lambda i, a, n: F.leaky_relu(i[0], a.get("alpha", 0.01)), Softmax=lambda i, a, n: F.softmax(i[0], a.get("axis", -1)),
    Transpose=lambda i, a, n: i[0].permute(a.get("perm", list(range(i[0].dim()))[::-1])), Concat=lambda i, a, n: torch.cat([x.to(i[0].dtype) for x in i], a["axis"]), Flatten=lambda i, a, n: i[0].reshape(math.prod(i[0].shape[:a.get("axis", 1)]), -1),
    Shape=lambda i, a, n: torch.tensor(i[0].shape, dtype=torch.int64)[a.get("start", 0):a.get("end", None)], Cast=lambda i, a, n: i[0].to(TYPES[a["to"]]), Range=lambda i, a, n: torch.arange(i[0].item(), i[1].item(), i[2].item(), dtype=i[0].dtype),
    Equal=lambda i, a, n: i[0] == i[1], Greater=lambda i, a, n: i[0] > i[1], Less=lambda i, a, n: i[0] < i[1], Not=lambda i, a, n: ~i[0], And=lambda i, a, n: i[0] & i[1], Where=lambda i, a, n: torch.where(i[0].bool(), i[1], i[2]),
    Max=lambda i, a, n: torch.maximum(i[0], i[1]), Min=lambda i, a, n: torch.minimum(i[0], i[1]), ReduceSum=over(lambda x, d, k: x.sum(d, k)), ReduceMean=over(lambda x, d, k: x.mean(d, k)), ReduceProd=over(lambda x, d, k: x.prod(d[0], k)),
    ReduceMax=over(lambda x, d, k: x.amax(d, k)), ReduceMin=over(lambda x, d, k: x.amin(d, k)), GlobalMaxPool=lambda i, a, n: i[0].amax(list(range(2, i[0].dim())), True), GlobalAveragePool=lambda i, a, n: i[0].mean(list(range(2, i[0].dim())), True))
SIZES = {"Slice", "Pad", "Reshape", "Gather", "Split", "Squeeze", "Unsqueeze", "Expand", "Tile", "ConstantOfShape", "Shape", "Range"}  # these read their whole numbers wherever they are


class Net:
    """A small ONNX interpreter in PyTorch. Weights kept in 8 bits become floats; rounding in between is left out."""

    def __init__(self, path):
        import onnx
        from onnx import numpy_helper as nh
        g = onnx.load(path).graph
        self.c = {i.name: torch.from_numpy(np.array(nh.to_array(i))) for i in g.initializer}
        self.out = [o.name for o in g.output]
        read = {1: lambda x: x.f, 2: lambda x: x.i, 3: lambda x: x.s.decode(), 4: lambda x: nh.to_array(x.t), 6: lambda x: list(x.floats), 7: lambda x: list(x.ints)}
        self.nodes = [(n.op_type, list(n.input), list(n.output), {x.name: read[x.type](x) for x in n.attribute}) for n in g.node]
        self.fold(); self.floats(); self.fold()
        self.last = {x: k for k, (_, i, _, _) in enumerate(self.nodes) for x in i}
        for k, v in self.c.items():
            if v.is_floating_point(): self.c[k] = v.to(DEV)  # whole numbers are mostly sizes and stay where Python reads them quickly

    def fold(self):
        """What only depends on constants is worked out once."""
        rest = []
        for op, i, o, a in self.nodes:
            if op == "Constant": self.c[o[0]] = torch.from_numpy(np.array(a["value"])); continue
            if op not in ("DequantizeLinear", "Shape") and i and all(x == "" or x in self.c for x in i):
                r = OPS[op]([self.c.get(x) for x in i], a, len(o))
                self.c.update(zip(o, r if isinstance(r, (list, tuple)) else [r]))
            else: rest.append((op, i, o, a))
        self.nodes = rest

    def floats(self):
        rest, same = [], {}
        for op, i, o, a in self.nodes:
            i = [same.get(x, x) for x in i]
            if op == "DequantizeLinear" and i[0] in self.c:
                w, sc = self.c[i[0]].float(), self.c[i[1]].float(); z = self.c[i[2]].float() if len(i) > 2 and i[2] else torch.zeros(())
                sh = [1] * w.dim()
                if sc.numel() > 1: sh[a.get("axis", 1)] = -1
                self.c[o[0]] = (w - z.reshape(sh if z.numel() > 1 else [1] * w.dim())) * sc.reshape(sh)
            elif op in ("DequantizeLinear", "QuantizeLinear"): same[o[0]] = i[0]
            elif op == "DynamicQuantizeLinear": same[o[0]] = i[0]; self.c[o[1]] = torch.tensor(1.0)
            elif op == "MatMulInteger":
                self.c[i[1] + ".float"] = self.c[i[1]].float() - (self.c[i[3]].float() if len(i) > 3 and i[3] else 0.0)
                rest.append(("MatMul", [i[0], i[1] + ".float"], o, {}))
            else: rest.append((op, i, o, a))
        self.nodes, self.out = rest, [same.get(x, x) for x in self.out]

    def __call__(self, **v):
        for k, (op, i, o, a) in enumerate(self.nodes):
            x = [None if n == "" else v[n] if n in v else self.c[n] for n in i]
            if op not in SIZES and any(t is not None and t.device != CPU for t in x): x = [None if t is None else t.to(DEV) for t in x]
            r = OPS[op](x, a, len(o))
            v.update(zip(o, r if isinstance(r, (list, tuple)) else [r]))
            for n in i:
                if self.last.get(n) == k and n in v and n not in self.out: del v[n]
        r = [v[x] if x in v else self.c[x] for x in self.out]
        return r[0] if len(r) == 1 else r


# ---- The voice engine ----

class Voice:
    def __init__(self):
        b = open(get("voice.bin"), "rb").read()
        size = np.frombuffer(b[:48], np.int64); a = np.frombuffer(b[48:], np.float32); k = int(np.prod(size[:3]))
        self.tones, self.paces = torch.from_numpy(a[:k].reshape(size[:3]).copy()), torch.from_numpy(a[k:].reshape(size[3:]).copy())
        self.table = np.frombuffer(open(get("unicode_indexer.bin"), "rb").read(), np.int32)
        self.time, self.text, self.flow, self.wave = (Net(get(n + ".int8.onnx")) for n in ("duration_predictor", "text_encoder", "vector_estimator", "vocoder"))

    def say(self, words, tone, pace, seed=0, rounds=5):
        t = re.sub(r"\s+", " ", unicodedata.normalize("NFKD", words)).strip()
        ids = torch.tensor([[int(self.table[ord(c)]) for c in f"<en>{t}</en>"]]); mask = torch.ones(1, 1, ids.shape[1], device=DEV)
        with torch.no_grad(): seconds = self.time(text_ids=ids.to(DEV), style_dp=pace, text_mask=mask)[0].item() / 1.05
        n = math.ceil(seconds * VOICE_RATE / STEP); every = torch.ones(1, 1, n, device=DEV)
        x = torch.from_numpy(np.random.default_rng(seed).standard_normal((1, 144, n)).astype(np.float32)).to(DEV)
        e = self.text(text_ids=ids.to(DEV), style_ttl=tone, text_mask=mask)
        for k in range(rounds): x = self.flow(noisy_latent=x, text_emb=e, style_ttl=tone, latent_mask=every, text_mask=mask, current_step=torch.tensor([float(k)], device=DEV), total_step=torch.tensor([float(rounds)], device=DEV))
        return self.wave(latent=x)[:, :int(seconds * VOICE_RATE)]


# ---- What is compared ----


class Ears:
    """Four speaker recognition models that were trained to tell people apart, the pitch, and the colour of the sound."""

    def __init__(self):
        self.models = {n: Net(get(n + ".onnx")) for n in ("wespeaker_en_voxceleb_resnet34_LM", "3dspeaker_speech_campplus_sv_en_voxceleb_16k", "nemo_en_titanet_small", "3dspeaker_speech_eres2net_sv_en_voxceleb_16k")}
        mel = lambda f: 1127.0 * math.log(1 + f / 700.0)
        kaldi, d = torch.zeros(80, 257), (mel(8000) - mel(20)) / 81
        for b in range(80):
            l, c, r = (mel(20) + (b + k) * d for k in range(3))
            for k in range(256):
                q = mel(k * RATE / 512)
                if l < q < r: kaldi[b, k] = (q - l) / (c - l) if q <= c else (r - q) / (r - c)
        up = lambda f: f / (200 / 3) if f < 1000 else 15 + math.log(f / 1000) / (math.log(6.4) / 27)
        down = lambda m: m * (200 / 3) if m < 15 else 1000 * math.exp((m - 15) * (math.log(6.4) / 27))
        p, slaney = [down(k * up(8000) / 81) for k in range(82)], torch.zeros(80, 257)
        for b in range(80):
            for k in range(257):
                f = k * RATE / 512; slaney[b, k] = max(0, min((f - p[b]) / (p[b + 1] - p[b]), (p[b + 2] - f) / (p[b + 2] - p[b + 1]))) * 2 / (p[b + 2] - p[b])
        turn = torch.cos(2 * math.pi * torch.arange(400) / 399)
        self.kaldi, self.slaney, self.povey, self.hamming = kaldi.t().to(DEV), slaney.t().to(DEV), ((0.5 - 0.5 * turn) ** 0.85).to(DEV), (0.54 - 0.46 * turn).to(DEV)
        self.hann = F.pad(torch.hann_window(400, periodic=False), (56, 56)).to(DEV)
        self.wide = torch.hann_window(800, periodic=True).to(DEV); own = torch.fft.irfft(torch.fft.rfft(self.wide, 2048).abs() ** 2)[:400]; self.own = own / own[0]
        self.band = (40, 266)

    def bank(self, x, window, scale):
        f = (x * scale).unfold(-1, 400, 160); f = f - f.mean(-1, keepdim=True); f = torch.cat([f[..., :1] * 0.03, f[..., 1:] - 0.97 * f[..., :-1]], -1) * window
        e = torch.log(torch.clamp(torch.fft.rfft(f, 512).abs() ** 2 @ self.kaldi, min=1.1920929e-07))
        return e - e.mean(1, keepdim=True)

    def nemo(self, x):
        x = torch.cat([x[:, :1], x[:, 1:] - 0.97 * x[:, :-1]], 1)
        e = torch.log(torch.fft.rfft(F.pad(x, (256, 256)).unfold(-1, 512, 160) * self.hann, 512).abs() ** 2 @ self.slaney + 2 ** -24).transpose(1, 2)
        return (e - e.mean(2, keepdim=True)) / (e.std(2, keepdim=True) + 1e-5)

    def who(self, x, names=None):
        """One direction per model: the same person's are close together."""
        out = {}
        for n in names or self.models:
            m = self.models[n]
            e = m(audio_signal=self.nemo(x), length=torch.tensor([x.shape[1] // 160 + 1], device=DEV))[1] if "nemo" in n else m(feats=self.bank(x, self.hamming, 32768.0)) if "wespeaker" in n else m(x=self.bank(x, self.povey, 1.0))
            out[n] = F.normalize(e.reshape(1, -1), dim=-1)
        return out

    def colour(self, x):
        """How strong each band is on average in the loud parts, and how much it moves."""
        f = torch.log(torch.clamp(torch.fft.rfft(x.unfold(-1, 400, 160) * self.hamming, 512).abs() ** 2 @ self.kaldi, min=1e-7))
        v = f.mean(-1, keepdim=True); w = torch.sigmoid((v - v.amax(1, keepdim=True) + 6) * 2); m = (f * w).sum(1) / w.sum(1)
        return m - m.mean(), torch.sqrt(((f - m[:, None]) ** 2 * w).sum(1) / w.sum(1) + 1e-4)

    def echo(self, x):
        f = x.unfold(-1, 800, 200)[0]; f = f - f.mean(-1, keepdim=True); r = torch.fft.irfft(torch.fft.rfft(f * self.wide, 2048).abs() ** 2)[:, :400]
        return r / (r[:, :1] + 1e-9) / self.own, (f * f).mean(-1)

    def pitch(self, x):
        """Average and spread of the pitch (as logarithms) where there is a voice, smooth enough to learn from."""
        r, p = self.echo(x); lo, hi = self.band; z = r[:, lo:hi]; k = z.argmax(-1, keepdim=True); g = torch.arange(lo, hi, device=DEV)[None].float()
        lag = (torch.softmax(z * 60 - ((g - (k + lo)).abs() > 6) * 1e4, -1) * g).sum(-1); top = torch.gather(z, 1, k)[:, 0]
        v = ((top > 0.6) & (p > 0.05 * p.max()) & (k[:, 0] > 0) & (k[:, 0] < hi - lo - 1)).float(); t = torch.log(RATE / lag); n = v.sum().clamp(min=1); m = (t * v).sum() / n
        return m, torch.sqrt((((t - m) ** 2) * v).sum() / n + 1e-5)

    def tune(self, x):
        """Looks for a pitch only near the recording's own one, so that none is taken for one an octave away. Returns it in Hz."""
        r, p = self.echo(x); z = r[:, 40:266] - 0.0008 * torch.arange(226, device=DEV)[None]; k = z.argmax(-1) + 40; v = (z.amax(-1) > 0.6) & (p > 0.05 * p.max())
        if v.sum() < 20: raise SystemExit("I can't hear a clear voice in this recording. Please record again in a quiet room.")
        mid = k[v].float().median().item(); self.band = (max(32, int(mid / 1.65)), min(300, int(mid * 1.65)))
        return RATE / mid


# ---- Learning ----

def learn(path, out, first=240, second=160, log=print):
    log("Getting the voice engine and the listening models (about 270 MB, once)...")
    for n in FILES: get(n)
    x = recording(path).to(DEV); log(f"Your recording: {x.shape[1] / RATE:.0f} seconds of talking.")
    voice, ears = Voice(), Ears()
    hz = ears.tune(x)
    with torch.no_grad(): me, colour, pitch = ears.who(x), ears.colour(x), ears.pitch(x)
    log(f"Its pitch: {hz:.0f} Hz.")

    def far(made, names, by_pitch, by_colour):
        """How far what was said is from the recording; 0 = the same."""
        w = resample(made, VOICE_RATE, RATE); said = ears.who(w, names); like = [(said[n] * me[n]).sum() for n in names]; c, p = ears.colour(w), ears.pitch(w)
        return sum(1 - q for q in like) / len(like) + by_colour * ((c[0] - colour[0]).abs().mean() + (c[1] - colour[1]).abs().mean()) + by_pitch * (p[0] - pitch[0]).abs() + by_pitch / 2 * (p[1] - pitch[1]).abs(), like, p[0].exp().item()

    names = list(ears.models)
    with torch.no_grad(): ready = [far(voice.say(SENTENCES[0], voice.tones[k:k + 1].to(DEV), voice.paces[k:k + 1].to(DEV)), names[:2], 1.5, 0.05)[0].item() for k in range(len(voice.tones))]
    k = int(np.argmin(ready)); tone, pace = voice.tones[k:k + 1].to(DEV).clone().requires_grad_(True), voice.paces[k:k + 1].to(DEV)
    log("Learning your voice. It gets closer with every step; 1.00 would be the recording itself.")
    begun, total, done = time.time(), first + second, 0
    for steps, rate, use, by_pitch, by_colour in ((first, 1.5e-3, names[:2], 1.5, 0.05), (second, 3e-4, names, 1.0, 0.08)):
        opt, last = torch.optim.Adam([tone], lr=rate, betas=(0.9, 0.99)), []
        for it in range(steps):
            for g in opt.param_groups: g["lr"] = rate * min(1, (it + 1) / 10) * (0.1 + 0.45 * (1 + math.cos(math.pi * it / steps)))
            j = it % len(SENTENCES); d, like, p = far(voice.say(SENTENCES[j], tone, pace, j), use, by_pitch, by_colour)
            opt.zero_grad(); d.backward(); torch.nn.utils.clip_grad_norm_([tone], 1.0); opt.step()
            with torch.no_grad(): tone.copy_(F.normalize(tone, dim=-1))
            last = (last + [(float(np.mean([q.item() for q in like])), p)])[-len(SENTENCES):]; done += 1
            if done % 20 == 0 or done == total: a = np.mean(last, 0); left = (time.time() - begun) / done * (total - done); log(f"  {100 * done // total:3d}%   likeness {a[0]:.2f}   pitch {a[1]:.0f} Hz   {left / 60:.0f} min left")
    numbers = lambda t: np.round(t.detach().cpu().numpy().astype(np.float64), 6).tolist()
    with open(out, "w") as f: json.dump({"style_ttl": {"data": numbers(tone), "dims": [1, 50, 256], "type": "float32"}, "style_dp": {"data": numbers(pace), "dims": [1, 8, 16], "type": "float32"}, "metadata": {"for": "Jarvis"}}, f, separators=(",", ":"))
    with torch.no_grad(): heard = {"jarvis-my-voice-sample.wav": torch.cat([voice.say(t, tone, pace, 7) for t in ("Hello Boss, this is your own voice.", "Your train to Chennai leaves at a quarter past nine, so you should leave home soon.")], 1)}
    import wave
    for n, w in heard.items():
        with wave.open(os.path.join(os.path.dirname(os.path.abspath(out)), n), "wb") as o: o.setnchannels(1); o.setsampwidth(2); o.setframerate(VOICE_RATE); o.writeframes((w[0].clamp(-1, 1).cpu().numpy() * 32767).astype("<i2").tobytes())
    log(f"Done: {out}")


def main():
    global DEV
    p = argparse.ArgumentParser(description="Makes a voice file for Jarvis from a short recording."); p.add_argument("recording"); p.add_argument("out", nargs="?", default="jarvis-my-voice.json"); p.add_argument("--first", type=int, default=240); p.add_argument("--second", type=int, default=160); p.add_argument("--threads", type=int, default=0)
    a = p.parse_args()
    if a.threads: torch.set_num_threads(a.threads)
    if torch.cuda.is_available():
        DEV = torch.device("cuda")
        try: learn(a.recording, a.out, a.first, a.second); return
        except RuntimeError as e: print("The graphics card can't do this (", str(e).splitlines()[0], "). Going on with the processor: about 40 minutes."); DEV = CPU
    learn(a.recording, a.out, a.first, a.second)


if __name__ == "__main__": main()
