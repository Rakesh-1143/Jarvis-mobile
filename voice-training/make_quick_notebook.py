# Builds jarvis_quick_voice.ipynb (run: python3 make_quick_notebook.py). Kept as a script so the notebook is easy to review.
import json, pathlib
here = pathlib.Path(__file__).parent
script = (here / "quick_voice.py").read_text(encoding="utf-8")

def md(s): return {"cell_type": "markdown", "metadata": {}, "source": s.strip("\n")}
def code(s): return {"cell_type": "code", "metadata": {"cellView": "form"}, "execution_count": None, "outputs": [], "source": s.strip("\n")}

cells = [
md("""
# Jarvis: a copy of my voice from a short recording (free)

1. **Record yourself** for 30 to 60 seconds with any recorder app: a quiet room, your normal voice, talking as you would to a friend.
   It does not matter what you say. Send the file to this device if you recorded it on another one.
2. In the menu here: **Runtime > Change runtime type > T4 GPU > Save**. Without it everything works too, but takes about 40 minutes. Step 2 shows how many minutes are left.
3. **Runtime > Run all**. When step 1 asks, tap **Choose files** and pick your recording.
4. At the end you hear a sample, and the file **jarvis-my-voice.json** is downloaded.
5. On the phone: **Jarvis setup > Jarvis's voice > Add my voice file**, and pick that file. Then say "talk in my voice".

Use only your own voice, or the voice of somebody who agreed to it. The recording stays in this notebook and is gone when you close it.
"""),
code("""
#@title 1. Choose your recording
from google.colab import files
chosen = files.upload()
assert chosen, "No file was chosen. Run this step again."
RECORDING = next(iter(chosen))
print("Thank you:", RECORDING)
"""),
code("%%writefile quick_voice.py\n" + script),
code("""
#@title 2. Learn the voice
!pip -q install onnx soundfile
!python -u quick_voice.py "$RECORDING" jarvis-my-voice.json
"""),
code("""
#@title 3. Hear it and download the file
import os
assert os.path.exists("jarvis-my-voice.json"), "Something went wrong in step 2. Its last lines say what."
from IPython.display import Audio, display
display(Audio("jarvis-my-voice-sample.wav"))
files.download("jarvis-my-voice.json")
"""),
]
book = {"cells": cells, "metadata": {"accelerator": "GPU", "colab": {"provenance": [], "gpuType": "T4"}, "kernelspec": {"display_name": "Python 3", "name": "python3"}, "language_info": {"name": "python"}}, "nbformat": 4, "nbformat_minor": 0}
(here / "jarvis_quick_voice.ipynb").write_text(json.dumps(book, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
print("written")
