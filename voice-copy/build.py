"""Makes the files the app downloads for the copied voice, from the public model and dictionary. See README.md.

    pip install -r requirements.txt
    python build.py out

What it does: gets the model at one fixed version (checked by SHA-256), writes its three small networks (nets.py) as ONNX
files with whole numbers (int8), its words as one small file, and the English words in Telugu letters (spell.py).
"""
import hashlib
import json
import os
import struct
import sys
import urllib.request
import warnings

import numpy as np
import onnx
import torch
from onnxruntime.quantization import QuantType, quantize_dynamic
from onnxruntime.quantization.shape_inference import quant_pre_process
from sentencepiece import sentencepiece_model_pb2

from nets import Say, Sound, Voice
import spell

HERE = os.path.dirname(os.path.abspath(__file__))
MODEL = 'https://huggingface.co/Thanushttk/pocket-tts-multilingual/resolve/80c7f2835138c62750d76a93d4333c5c5bb6a754/'
WORDS = 'https://raw.githubusercontent.com/cmusphinx/cmudict/74790861f652b15e4ac49015a90074ad62a27690/'
SOURCES = {
    'config.yaml': (MODEL, '80788a8610630185fc4d83769bdfac52c4c5ec39d46134726ee1f3599a48973b'),
    'tokenizer.model': (MODEL, '7cdecfa73a9476e4ef7c009ceacfa1d461bbcbc23b185113879855cde23be9cf'),
    'model.safetensors': (MODEL, '0b30651a2efc229386076c85e241ded3059d9257652b86572a1a16e7550be09f'),
    'cmudict.dict': (WORDS, '81917843c7f44ce2b094ac63873c2c7a4cf802040792c455ba3ca406891c3d22'),
}


def sha(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for block in iter(lambda: f.read(1 << 20), b''):
            h.update(block)
    return h.hexdigest()


def sources(folder):
    """the model and the dictionary, downloaded unless they are there"""
    os.makedirs(folder, exist_ok=True)
    for name, (base, want) in SOURCES.items():
        path = os.path.join(folder, name)
        if not (os.path.exists(path) and sha(path) == want):
            urllib.request.urlretrieve(base + name, path)
        if sha(path) != want:
            raise SystemExit(f'{name} is not the file this was made for')


def load(folder):
    warnings.filterwarnings('ignore')
    before = os.getcwd()
    os.chdir(folder)  # the paths in its config.yaml are relative
    try:
        from pocket_tts import TTSModel
        model = TTSModel.load_model(config='config.yaml')
    finally:
        os.chdir(before)
    torch.set_grad_enabled(False)
    return model


def save(net, args, path, ins, outs, sizes):
    torch.onnx.export(net.eval(), args, path, input_names=ins, output_names=outs, dynamic_axes=sizes, opset_version=17, dynamo=False, do_constant_folding=True)


def streamed(net, first, path, into, axis, result):
    state = net.start()
    names = ['k0', 'k1', 'v0', 'v1'] + [f's{i}' for i in range(len(state) - 4)]
    save(net, (first, torch.tensor(5), torch.arange(32).float(), *state), path, [into, 'seen', 'pos'] + names, [result] + ['n' + a for a in names], {into: {axis: 'a'}, 'pos': {0: 'b'}, result: {0: 'c'}})


def sounding(net, out):
    streamed(net, torch.zeros(1, 2, 32), os.path.join(out, 'sound.onnx'), 'z', 1, 'out')


def networks(model, out):
    lm, layers, room = model.flow_lm, len(model.flow_lm.transformer.layers), 64
    past = [torch.zeros(16, 64, room)] * layers + [torch.zeros(16, room, 64)] * layers
    k, v = [f'k{i}' for i in range(layers)], [f'v{i}' for i in range(layers)]
    save(Say(lm), (torch.zeros(1, 3, 1024), torch.arange(3).float(), torch.zeros(room), torch.zeros(1, 32), *past), os.path.join(out, 'say.onnx'), ['x', 'pos', 'mask', 'noise'] + k + v, ['z', 'end'] + ['n' + a for a in k + v],
         {'x': {1: 't'}, 'pos': {0: 't'}, 'mask': {0: 'n'}, **{a: {2: 'n'} for a in k}, **{a: {1: 'n'} for a in v}, **{'n' + a: {2: 't'} for a in k}, **{'n' + a: {1: 't'} for a in v}})
    sounding(Sound(model.mimi, lm.emb_mean, lm.emb_std), out)
    streamed(Voice(model.mimi, lm.speaker_proj_weight), torch.zeros(1920 * 2), os.path.join(out, 'voice.onnx'), 'sound', 0, 'rows')


def small(out, name):
    """the large tables of a network as whole numbers: a quarter of the size, and quicker on a phone"""
    full, ready = os.path.join(out, name), os.path.join(out, 'copy_' + name)
    quant_pre_process(full, full + '.pre', skip_symbolic_shape=True)
    graph = onnx.load(full + '.pre').graph
    fixed = {i.name for i in graph.initializer}
    moving = [n.name for n in graph.node if n.op_type == 'MatMul' and not any(i in fixed for i in n.input)]
    quantize_dynamic(full + '.pre', ready, op_types_to_quantize=['MatMul', 'Gemm'], per_channel=True, reduce_range=False, weight_type=QuantType.QInt8, nodes_to_exclude=moving, extra_options={'MatMulConstBOnly': True})
    os.remove(full + '.pre')


def words(model, tokenizer, path):
    """copy_words.bin: the pieces of words the model knows, in the order of their numbers, and what each of them means to it"""
    spm = sentencepiece_model_pb2.ModelProto()
    with open(tokenizer, 'rb') as f:
        spm.ParseFromString(f.read())
    assert spm.trainer_spec.model_type == 2 and spm.normalizer_spec.name == 'nmt_nfkc' and all(abs(p.score + i) < 1e-3 for i, p in enumerate(spm.pieces[3:]))  # the rules CopyWords.java follows
    lm = model.flow_lm
    table = lm.conditioner.embed.weight.numpy()
    scale = np.abs(table).max(1) / 127
    rows = np.rint(table / np.maximum(scale, 1e-12)[:, None]).astype(np.int8)
    with open(path, 'wb') as f:
        f.write(struct.pack('<4sii', b'JCW1', len(spm.pieces), table.shape[1]))
        for i, p in enumerate(spm.pieces):
            b = p.piece.encode() if i >= 3 else b''
            f.write(struct.pack('<B', len(b)) + b)
        f.write(scale[:len(spm.pieces)].astype('<f4').tobytes() + rows[:len(spm.pieces)].tobytes())
        for extra in (lm.input_linear.weight, lm.bos_emb, lm.bos_before_voice):  # [1024,32], [32], [1024]
            f.write(extra.numpy().astype('<f4').tobytes())


def main(out):
    out = os.path.abspath(out)
    source = os.path.join(out, 'source')
    sources(source)
    model = load(source)
    networks(model, out)
    for name in ('say.onnx', 'sound.onnx', 'voice.onnx'):
        small(out, name)
    words(model, os.path.join(source, 'tokenizer.model'), os.path.join(out, 'copy_words.bin'))
    table = spell.spelled(os.path.join(source, 'cmudict.dict'), os.path.join(HERE, 'words.txt'))
    with open(os.path.join(out, 'copy_english.txt'), 'w', encoding='utf-8', newline='\n') as f:
        f.writelines(f'{w}\t{table[w]}\n' for w in sorted(table))
    made = {n: [os.path.getsize(os.path.join(out, n)), sha(os.path.join(out, n))] for n in sorted(os.listdir(out)) if n.startswith('copy_')}
    with open(os.path.join(out, 'files.json'), 'w') as f:
        json.dump(made, f, indent=1)
    for n, (size, digest) in made.items():
        print(f'{{"{n}", "{size}", "{digest}"}},')


if __name__ == '__main__':
    main(sys.argv[1] if len(sys.argv) > 1 else 'out')
