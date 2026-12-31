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
  # 0.9 MB less on the phone, same code: the addresses Android fills in while loading are kept packed (Android 6 and newer).
  export LDFLAGS="-Wl,--pack-dyn-relocs=android -Wl,-O2"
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
