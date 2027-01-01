"""Runs the steps of jarvis_quick_voice.ipynb one after the other, as Google Colab would, with a few rounds of learning
instead of all of them. The "recording" is made from a sample of a ready voice in the app, as an .m4a like a phone's recorder
writes it. Needs ffmpeg, torch, numpy and ipython. GitHub does this when something in this folder changes.

    python voice-training/check_notebook.py
"""
import json, os, subprocess, sys, tempfile, types

HERE = os.path.dirname(os.path.abspath(__file__))
CLIP = os.path.join(HERE, "..", "android", "app", "src", "main", "res", "raw", "voice_james.ogg")
NAME = "my recording (1).m4a"  # phones give such names

with open(os.path.join(HERE, "jarvis_quick_voice.ipynb"), encoding="utf-8") as f: cells = json.load(f)["cells"]
os.chdir(tempfile.mkdtemp())
subprocess.run(["ffmpeg", "-v", "error", "-stream_loop", "4", "-i", CLIP, "-c:a", "aac", NAME], check=True)

colab = types.ModuleType("google.colab")
given = []
colab.files = types.SimpleNamespace(upload=lambda: {NAME: b""}, download=given.append)
sys.modules["google"] = types.ModuleType("google")
sys.modules["google"].colab = sys.modules["google.colab"] = colab

from IPython.core.interactiveshell import InteractiveShell
shell = InteractiveShell.instance()
for cell in cells:
    if cell["cell_type"] != "code": continue
    step = "".join(cell["source"]).replace('"$RECORDING" jarvis-my-voice.json', '"$RECORDING" jarvis-my-voice.json --first 4 --second 2')
    print("==", step.split("\n")[0], flush=True)
    if not shell.run_cell(step).success: sys.exit("This step failed.")

assert given == ["jarvis-my-voice.json"], given
with open(given[0], encoding="utf-8") as f: voice = json.load(f)


def count(x): return sum(map(count, x)) if isinstance(x, list) else 1


assert count(voice["style_ttl"]["data"]) == 50 * 256 and count(voice["style_dp"]["data"]) == 8 * 16, "not a voice file for the app"
print("All steps ran, and the voice file is one the app takes.")
