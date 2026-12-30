#!/usr/bin/env bash
# Builds Jarvis's small sherpa-onnx: same version and speed settings as the official one, but only with the parts Jarvis
# calls (live listening, "my voice" speech, voice ID).
# Usage: build-sherpa.sh <abi: arm64-v8a | x86_64 | host> <folder with libonnxruntime.so> <output folder>
set -euo pipefail
ABI=$1; ORT=$(cd "$2" && pwd); OUT=$(mkdir -p "$3" && cd "$3" && pwd)
WORK=${WORK:-$PWD/sherpa-work}; mkdir -p "$WORK"; cd "$WORK"
[ -d sherpa-onnx ] || git clone -q --depth 1 -b v1.12.33 https://github.com/k2-fsa/sherpa-onnx
if [ ! -d ort-headers ]; then
  curl -fsSL --retry 4 -o ort.aar https://repo1.maven.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/1.23.2/onnxruntime-android-1.23.2.aar
  mkdir ort-headers && unzip -q -j ort.aar 'headers/*' -d ort-headers
fi
# Only the Java entry points Jarvis uses; the linker then drops everything they don't reach.
python3 - sherpa-onnx/sherpa-onnx/jni/CMakeLists.txt <<'PY'
import re, sys
p = sys.argv[1]; s = open(p).read()
keep = "set(sources\n  common.cc\n  jni.cc\n  online-recognizer.cc\n  online-stream.cc\n  speaker-embedding-extractor.cc\n  version.cc\n)"
s, n = re.subn(r"set\(sources\n.*?\n\)", keep, s, count=1, flags=re.S)
assert n == 1
open(p, "w").write(s)
PY
export SHERPA_ONNXRUNTIME_LIB_DIR=$ORT SHERPA_ONNXRUNTIME_INCLUDE_DIR=$WORK/ort-headers
ARGS=(-G Ninja -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=ON -DSHERPA_ONNX_ENABLE_JNI=ON -DSHERPA_ONNX_ENABLE_TTS=ON
      -DSHERPA_ONNX_ENABLE_SPEAKER_DIARIZATION=OFF -DSHERPA_ONNX_ENABLE_C_API=OFF -DSHERPA_ONNX_ENABLE_BINARY=OFF
      -DSHERPA_ONNX_ENABLE_WEBSOCKET=OFF -DSHERPA_ONNX_ENABLE_PORTAUDIO=OFF -DSHERPA_ONNX_ENABLE_PYTHON=OFF
      -DSHERPA_ONNX_ENABLE_TESTS=OFF -DSHERPA_ONNX_ENABLE_CHECK=OFF -DBUILD_ESPEAK_NG_EXE=OFF -DBUILD_ESPEAK_NG_TESTS=OFF
      -DBUILD_PIPER_PHONMIZE_EXE=OFF -DBUILD_PIPER_PHONMIZE_TESTS=OFF -DSHERPA_ONNX_LINK_LIBSTDCPP_STATICALLY=OFF
      "-DCMAKE_C_FLAGS=-ffunction-sections -fdata-sections" "-DCMAKE_CXX_FLAGS=-ffunction-sections -fdata-sections"
      )
# Only Jarvis's Java entry points are visible from outside, so the linker can drop everything they don't reach.
echo '{ global: Java_*; JNI_OnLoad*; local: *; };' > "$WORK/java-only.map"
LINK="-Wl,--gc-sections -Wl,--version-script=$WORK/java-only.map"
STRIP=strip
if [ "$ABI" != host ]; then
  LINK+=" -Wl,--pack-dyn-relocs=android -Wl,--icf=all -Wl,-O2" # see build-onnxruntime.sh
  ARGS+=(-DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" -DANDROID_ABI="$ABI" -DANDROID_PLATFORM=android-26)
  STRIP=$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip
fi
cmake -S sherpa-onnx -B "build-$ABI" "${ARGS[@]}" "-DCMAKE_SHARED_LINKER_FLAGS=$LINK"
cmake --build "build-$ABI" --target sherpa-onnx-jni
cp "$(find "build-$ABI" -name libsherpa-onnx-jni.so | head -1)" "$OUT/"
if [ "$ABI" != host ]; then T="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
  "$T/llvm-readelf" -SW "$OUT/libsherpa-onnx-jni.so"; "$T/llvm-nm" --size-sort -r -C -S "$OUT/libsherpa-onnx-jni.so" | head -60 || true
fi
"$STRIP" --strip-unneeded "$OUT/libsherpa-onnx-jni.so"
ls -l "$OUT"
