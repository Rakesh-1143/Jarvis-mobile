# Jarvis's small speech engine

Jarvis listens and speaks offline with two native libraries. The ready-made ones hold support for every kind of AI
model; these builds keep only what Jarvis's own models use, which makes the app much smaller. The speech code that
stays is the same, so results and speed stay the same.

| File | What it is |
|---|---|
| `libs/<abi>/` | The native libraries for one phone type. Not in git: GitHub builds them and keeps them in its cache (`.github/actions/speech-engine`) |
| `java/*.jar` | The unchanged Java parts from the official releases |
| `required_operators.config` | The model operations and number types that are kept |
| `build-onnxruntime.sh`, `build-sherpa.sh` | The builds |
| `compare/compare.sh` | Runs all four speech features with the official and the small library: same results, not slower |

- **ONNX Runtime 1.23.2** (MIT licence) and **sherpa-onnx 1.12.33** (Apache-2.0) must stay a pair: Android refuses to
  load sherpa-onnx with any other ONNX Runtime version, and offline listening, "my voice" and voice ID go silent.
- **Rebuilding** happens by itself: when a build script or the config changes, the next app build on GitHub builds the
  libraries again (about 20 minutes) and keeps them for later builds.
- **On your own computer:** `build-onnxruntime.sh arm64-v8a libs/arm64-v8a`, then
  `build-sherpa.sh arm64-v8a libs/arm64-v8a libs/arm64-v8a` (needs the Android NDK).
- **A new or changed model** may need operations that are not kept. It then fails to load with "Could not find an
  implementation for ...". Add the operation to `required_operators.config` and rebuild. ("My voice" models are Piper
  VITS voices, which all use the same operations.)
- **Old 32-bit phones** (`-PJARVIS_ABIS=arm64-v8a,armeabi-v7a`): build `libs/armeabi-v7a` the same way first.
- `SpeechEngineOnPhoneTest` checks every speech feature on the virtual phone, `JarvisVoicesOnPhoneTest` Jarvis's ready
  voices (Supertonic 3, run by ONNX Runtime without sherpa-onnx).
