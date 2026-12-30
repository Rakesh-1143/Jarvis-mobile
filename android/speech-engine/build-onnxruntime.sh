#!/usr/bin/env bash
# Builds Jarvis's small ONNX Runtime: same version, same speed settings (-O3, LTO, XNNPACK) as the official one, but only
# with the operations in required_operators.config and without NNAPI, which Jarvis does not use.
# Needs cmake, ninja and Python 3 with flatbuffers and numpy.
# Usage: build-onnxruntime.sh <abi: arm64-v8a | x86_64 | host> <output folder>
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd); ABI=$1; OUT=$(mkdir -p "$2" && cd "$2" && pwd)
WORK=${WORK:-$PWD/ort-work}; mkdir -p "$WORK"
[ -d "$WORK/onnxruntime" ] || git clone -q --depth 1 -b v1.23.2 https://github.com/microsoft/onnxruntime "$WORK/onnxruntime"
ARGS=(--build_dir "$WORK/build-$ABI" --config Release --parallel --cmake_generator Ninja --skip_tests --build_shared_lib
      --use_xnnpack --enable_lto --disable_ml_ops --disable_types sparsetensor float8 optional --disable_rtti
      --enable_reduced_operator_type_support --include_ops_by_config "$HERE/required_operators.config" --compile_no_warning_as_error
      --cmake_extra_defines onnxruntime_BUILD_UNIT_TESTS=OFF)
[ "$(id -u)" != 0 ] || ARGS+=(--allow_running_as_root)
if [ "$ABI" != host ]; then
  # Smaller, same code: the addresses Android fills in while loading are kept packed (Android 6 and newer), functions
  # with exactly the same machine code are kept once, and so are text pieces that end the same way.
  export LDFLAGS="-Wl,--pack-dyn-relocs=android -Wl,--icf=all -Wl,-O2"
  ARGS+=(--android --android_abi "$ABI" --android_api 26 --android_sdk_path "$ANDROID_HOME" --android_ndk_path "$ANDROID_NDK_HOME" --build_java)
fi
python3 "$WORK/onnxruntime/tools/ci_build/build.py" --update --build "${ARGS[@]}"
B="$WORK/build-$ABI/Release"
cp "$(readlink -f "$B/libonnxruntime.so")" "$OUT/libonnxruntime.so"
if [ "$ABI" = host ]; then strip --strip-unneeded "$OUT/libonnxruntime.so"
else
  cp "$(find "$B" -name libonnxruntime4j_jni.so | head -1)" "$OUT/"
  "$ANDROID_NDK_HOME"/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip --strip-unneeded "$OUT"/*.so
fi
ls -l "$OUT"
if [ "$ABI" != host ]; then T="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
  "$T/llvm-readelf" -SW "$OUT/libonnxruntime.so"; "$T/llvm-readelf" -d "$OUT/libonnxruntime.so" | head -40
  L=$(ninja -C "$B" -t commands libonnxruntime.so | tail -1); echo "LINK: ${L:0:3000}"
  ( cd "$B"; eval "${L//libonnxruntime.so/libort-map.so} -Wl,-Map=$WORK/ort.map" ) || true
  "$T/llvm-nm" --size-sort -r -C -S "$B/libort-map.so" 2>/dev/null | head -80 || true
  python3 - "$WORK/ort.map" <<'PY' || true
import re,sys,collections
out=collections.Counter(); cur=None
for l in open(sys.argv[1],errors='replace'):
    m=re.match(r'\s*([0-9a-f]+)\s+([0-9a-f]+)\s+([0-9a-f]+)\s+(\d+) (\S.*)$',l)
    if m: out[m[5][:60]]+=int(m[3],16); continue
    m=re.match(r'\s*([0-9a-f]+)\s+([0-9a-f]+)\s+([0-9a-f]+)\s+(\d+)\s+(\S.*):\((.*)\)$',l)
    if m:
        f=re.sub(r'.*/','',m[5]); sec=m[6].split('.')[1] if '.' in m[6] else m[6]
        out['FILE '+f[:60]+' '+sec]+=int(m[3],16)
for k,v in out.most_common(120): print(v,k)
PY
fi
