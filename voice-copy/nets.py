"""The copied-voice model (Pocket TTS, Indian languages) rewritten as three small networks a phone can run step by step.

say    one step of speech: reads the words and the voice, gives the next 80 ms as 32 numbers
sound  turns those numbers into 24 kHz sound, a few steps at a time
voice  turns a recording into what "say" reads as the voice
The weights are the model's own; only the bookkeeping is different: what was said before lives in the app's memory
(fixed buffers) and is never copied from step to step."""
import math
import torch
from torch import nn
from torch.nn import functional as F

KEEP = 250  # the sound networks look back at most this many of their own steps (200 a second)


def freqs(d, period): return torch.exp(torch.arange(d // 2, dtype=torch.float32) * (-math.log(period) * 2 / d))


class Attention(nn.Module):
    """Attention over a fixed memory plus the new steps. The memory is only read; the new keys and values go out."""
    def __init__(self, a, period):
        super().__init__()
        d, h = a.embed_dim, a.num_heads; self.h, self.w = h, d // h
        w = a.in_proj.weight.data; order = torch.arange(self.w).view(-1, 2).t().reshape(-1)  # pairs to halves: same numbers, cheaper turns
        idx = (torch.arange(h)[:, None] * self.w + order[None]).reshape(-1)
        self.q = nn.Linear(d, d, bias=False); self.k = nn.Linear(d, d, bias=False); self.v = nn.Linear(d, d, bias=False); self.o = nn.Linear(d, d, bias=False)
        self.q.weight.data = w[:d][idx].clone(); self.k.weight.data = w[d:2 * d][idx].clone(); self.v.weight.data = w[2 * d:].clone(); self.o.weight.data = a.out_proj.weight.data.clone()
        self.register_buffer('f', freqs(self.w, period), persistent=False)

    def forward(self, x, pos, K, V, mask, new):
        t = x.shape[1]; h, w = self.h, self.w
        q, k, v = (l(x).reshape(t, h, w).permute(1, 0, 2) for l in (self.q, self.k, self.v))
        a = pos[:, None] * self.f[None]; c, s = torch.cos(a), torch.sin(a)
        turn = lambda y: torch.cat([y[..., :w // 2] * c - y[..., w // 2:] * s, y[..., :w // 2] * s + y[..., w // 2:] * c], -1)
        q = turn(q) / math.sqrt(w); k = turn(k).permute(0, 2, 1)
        p = torch.softmax(torch.cat([q @ K + mask, q @ k + new], -1), -1); n = K.shape[-1]
        y = p[..., :n] @ V + p[..., n:] @ v
        return self.o(y.permute(1, 0, 2).reshape(1, t, h * w)), k, v


class Layer(nn.Module):
    def __init__(self, l, period):
        super().__init__()
        self.a = Attention(l.self_attn, period); self.n1, self.n2, self.l1, self.l2 = l.norm1, l.norm2, l.linear1, l.linear2
        self.s1 = getattr(l.layer_scale_1, 'scale', None); self.s2 = getattr(l.layer_scale_2, 'scale', None)

    def forward(self, x, *a):
        y, k, v = self.a(self.n1(x), *a); x = x + (y if self.s1 is None else y * self.s1)
        y = self.l2(F.gelu(self.l1(self.n2(x)), approximate='tanh')); return x + (y if self.s2 is None else y * self.s2), k, v


def causal(t):
    """0 where a new step may look at a new step, a very low number where it may not"""
    i = torch.arange(t); return torch.where(i[None, :] <= i[:, None], 0.0, -1e9)


class Say(nn.Module):
    """in: x [1,T,1024] words, voice or the last sound; pos [T]; mask [N] 0 = known, -1e9 = empty; noise [1,32]; K and V of each layer
    out: the next 32 numbers, how sure it is that the sentence ended, the new K and V"""
    def __init__(self, m, period=10000.0):
        super().__init__()
        self.layers = nn.ModuleList(Layer(l, period) for l in m.transformer.layers); self.norm, self.end = m.out_norm, m.out_eos
        f = m.flow_net; self.inp, self.cond, self.blocks, self.last = f.input_proj, f.cond_embed, f.res_blocks, f.final_layer
        with torch.no_grad(): self.register_buffer('time', (f.time_embed[0](torch.zeros(1, 1)) + f.time_embed[1](torch.ones(1, 1))) / 2)

    def forward(self, x, pos, mask, noise, *kv):
        n = len(self.layers); new = causal(x.shape[1]); out = []
        for i, l in enumerate(self.layers): x, k, v = l(x, pos, kv[i], kv[n + i], mask, new); out += [(k, v)]
        c = self.norm(x[:, -1]); y = self.cond(c) + self.time; z = self.inp(noise)
        for b in self.blocks: z = b(z, y)
        return (noise + self.last(z, y), self.end(c), *[k for k, _ in out], *[v for _, v in out])


def elu(x): return torch.relu(x) + torch.exp(-torch.relu(-x)) - 1  # the app's engine has no Elu of its own


def conv(c, x, past):
    x = torch.cat([past, x], -1); return F.conv1d(x, c.weight, c.bias, c.stride, 0, c.dilation, c.groups), x[..., -past.shape[-1]:]


def up(c, x, past):
    """a layer that makes the sound longer; past = the tail that still has to be added to the next piece"""
    y = F.conv_transpose1d(x, c.weight, None, c.stride); n = past.shape[-1]
    return torch.cat([y[..., :n] + past, y[..., n:-n]], -1) + c.bias[:, None], y[..., -n:]


class Sound(nn.Module):
    """in: z [1,T,32]; seen = steps said before (0..KEEP); K and V of its two layers; the tails of its filters. out: sound, the same again"""
    def __init__(self, mimi, mean, std, period=10000.0):
        super().__init__()
        self.register_buffer('mean', mean.clone()); self.register_buffer('std', std.clone()); self.proj = mimi.quantizer.output_proj
        w = mimi.upsample.convtr.convtr.weight.data; self.s = w.shape[-1] // 2  # [512,1,32]: one number per step and channel
        self.register_buffer('w0', w[:, 0, None, :self.s].clone()); self.register_buffer('w1', w[:, 0, None, self.s:].clone())
        t = mimi.decoder_transformer; assert t.input_proj is None; self.layers = nn.ModuleList(Layer(l, period) for l in t.transformer.layers)
        self.m = mimi.decoder.model

    def forward(self, z, seen, pos, K0, K1, V0, V1, *s):
        x = self.proj((z * self.std + self.mean).transpose(1, 2))[0]; t = x.shape[1]  # [512,T]
        before = torch.cat([s[0], x[:, :-1]], 1); tails = [x[:, -1:]]
        x = (x[:, :, None] * self.w0 + before[:, :, None] * self.w1).reshape(1, 512, t * self.s).transpose(1, 2); n = t * self.s
        i = torch.arange(KEEP); q = torch.arange(n); mask = torch.where((i[None] >= KEEP - seen) & (q[:, None] + KEEP - i[None] < KEEP), 0.0, -1e9)
        new = torch.where((q[None] <= q[:, None]) & (q[:, None] - q[None] < KEEP), 0.0, -1e9); KV = []
        for l, K, V in zip(self.layers, (K0, K1), (V0, V1)):
            x, k, v = l(x, pos, K, V, mask, new); KV += [(torch.cat([K, k], -1)[..., -KEEP:], torch.cat([V, v], 1)[:, -KEEP:])]
        x = x.transpose(1, 2); j = 1
        for l in self.m:
            if isinstance(l, nn.ELU): x = elu(x)
            elif hasattr(l, 'convtr'): x, e = up(l.convtr, x, s[j]); tails += [e]; j += 1
            elif hasattr(l, 'block'):
                y, e = conv(l.block[1].conv, elu(x), s[j]); tails += [e]; j += 1; x = x + F.conv1d(elu(y), l.block[3].conv.weight, l.block[3].conv.bias)
            else: x, e = conv(l.conv, x, s[j]); tails += [e]; j += 1
        return (x[0, 0], KV[0][0], KV[1][0], KV[0][1], KV[1][1], *tails)

    def start(self):
        """the empty memory before the first piece"""
        s = [torch.zeros(512, 1)]
        for l in self.m:
            if hasattr(l, 'convtr'): s += [torch.zeros(1, l.convtr.out_channels, l.convtr.kernel_size[0] - l.convtr.stride[0])]
            elif hasattr(l, 'block'): s += [torch.zeros(1, l.block[1].conv.in_channels, l.block[1].conv.kernel_size[0] - 1)]
            elif hasattr(l, 'conv'): s += [torch.zeros(1, l.conv.in_channels, l.conv.kernel_size[0] - 1)]
        h = self.layers[0].a; return [torch.zeros(h.h, h.w, KEEP)] * 2 + [torch.zeros(h.h, KEEP, h.w)] * 2 + s


class Voice(nn.Module):
    """in: sound [n*1920] of a recording, a piece at a time; out: one row of 1024 numbers for each 80 ms, and the memory"""
    def __init__(self, mimi, speaker, period=10000.0):
        super().__init__()
        self.m = mimi.encoder.model; t = mimi.encoder_transformer; assert t.input_proj is None
        self.layers = nn.ModuleList(Layer(l, period) for l in t.transformer.layers); self.down = mimi.downsample.conv.conv; self.register_buffer('sp', speaker.detach().clone())

    def forward(self, x, seen, pos, K0, K1, V0, V1, *s):
        x = x[None, None]; tails = []; j = 0
        for l in self.m:
            if isinstance(l, nn.ELU): x = elu(x)
            elif hasattr(l, 'block'):
                y, e = conv(l.block[1].conv, elu(x), s[j]); tails += [e]; j += 1; x = x + F.conv1d(elu(y), l.block[3].conv.weight, l.block[3].conv.bias)
            else: x, e = conv(l.conv, x, s[j]); tails += [e]; j += 1
        x = x.transpose(1, 2); n = x.shape[1]; i = torch.arange(KEEP); q = torch.arange(n)
        mask = torch.where((i[None] >= KEEP - seen) & (q[:, None] + KEEP - i[None] < KEEP), 0.0, -1e9); new = torch.where((q[None] <= q[:, None]) & (q[:, None] - q[None] < KEEP), 0.0, -1e9); KV = []
        for l, K, V in zip(self.layers, (K0, K1), (V0, V1)):
            x, k, v = l(x, pos, K, V, mask, new); KV += [(torch.cat([K, k], -1)[..., -KEEP:], torch.cat([V, v], 1)[:, -KEEP:])]
        x = x.transpose(1, 2); past = torch.where(seen > 0, s[j], x[..., :1].expand(-1, -1, s[j].shape[-1]))  # the very first piece starts from its own first value
        x, e = conv(self.down, x, past); tails += [e]
        return (F.linear(x[0].t(), self.sp), KV[0][0], KV[1][0], KV[0][1], KV[1][1], *tails)

    def start(self):
        s = []
        for l in self.m:
            if hasattr(l, 'block'): c = l.block[1].conv; s += [torch.zeros(1, c.in_channels, c.kernel_size[0] - 1)]
            elif hasattr(l, 'conv'): c = l.conv; s += [torch.zeros(1, c.in_channels, c.kernel_size[0] - c.stride[0])]
        s += [torch.zeros(1, self.down.in_channels, self.down.kernel_size[0] - self.down.stride[0])]
        h = self.layers[0].a; return [torch.zeros(h.h, h.w, KEEP)] * 2 + [torch.zeros(h.h, KEEP, h.w)] * 2 + s
