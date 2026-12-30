#!/usr/bin/env bash
# Compares Jarvis's small speech libraries with the official ONNX Runtime on this computer, with the real models:
# the results must be the same, and no feature may be more than 10% slower.
# Usage: compare.sh <folder with the small "host" libonnxruntime.so and libsherpa-onnx-jni.so> [work folder]
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd); NEW=$(cd "$1" && pwd); W=${2:-$PWD/compare-work}; mkdir -p "$W"; cd "$W"
APP=$HERE/../../app/src/main; PRE=$HERE/../java; M2=https://repo1.maven.org/maven2; REL=https://github.com/k2-fsa/sherpa-onnx/releases/download
get() { [ -s "$2" ] || { curl -fsSL --retry 4 -o "$2.part" "$1" && mv "$2.part" "$2"; }; }
get $M2/com/microsoft/onnxruntime/onnxruntime/1.23.2/onnxruntime-1.23.2.jar ort.jar
get $M2/org/jetbrains/kotlin/kotlin-stdlib/1.9.24/kotlin-stdlib-1.9.24.jar kotlin.jar
mkdir -p models/z models/p
get $REL/speaker-recongition-models/3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx models/cam.onnx
[ -s models/z/tokens.txt ] || curl -fsSL --retry 4 $REL/asr-models/sherpa-onnx-streaming-zipformer-en-20M-2023-02-17.tar.bz2 | tar xj -C models/z --strip-components=1
[ -s models/p/tokens.txt ] || curl -fsSL --retry 4 $REL/tts-models/vits-piper-en_US-amy-low.tar.bz2 | tar xj -C models/p --strip-components=1
case $(uname -m) in aarch64) N=linux-aarch64;; *) N=linux-x64;; esac
rm -rf off new stub out; mkdir -p off new stub/com/growthos/jarvis stub/android/content/res out
unzip -q -j ort.jar "ai/onnxruntime/native/$N/*" -d off
cp "$NEW/libonnxruntime.so" new/; cp off/libonnxruntime4j_jni.so new/
for d in off new; do cp "$NEW/libsherpa-onnx-jni.so" $d/; ln -sf libonnxruntime.so $d/libonnxruntime.so.1; done
echo 'package com.growthos.jarvis; final class ErrorLog { static void ignored(String w, Throwable t) { throw new RuntimeException(w, t); } }' > stub/com/growthos/jarvis/ErrorLog.java
echo 'package android.content.res; public final class AssetManager { }' > stub/android/content/res/AssetManager.java
CP="$PRE/onnxruntime-1.23.2.jar:$PRE/sherpa-onnx-1.12.33.jar:kotlin.jar"
javac -nowarn -cp "$CP" -d out "$HERE/Compare.java" "$APP/java/com/growthos/jarvis/WakeWordEngine.java" $(find stub -name '*.java')
# Taking turns evens out other load on the computer; the fastest round of each counts.
: > off.txt; : > new.txt
for i in 1 2 3; do for d in off new; do
  LD_LIBRARY_PATH=$PWD/$d java -Xmx1g -Djava.library.path="$PWD/$d" -Donnxruntime.native.path="$PWD/$d" -cp "out:$CP:ort.jar" Compare "$PWD/models" "$HERE/../../wakeword-models" >> $d.txt 2>$d.err || { tail -20 $d.txt $d.err; exit 1; }
done; done
grep -h INFO off.txt new.txt | sort -u
ls -l off/libonnxruntime.so new/libonnxruntime.so
if diff <(grep '^OUT' off.txt | sort -u) <(grep '^OUT' new.txt | sort -u); then echo "Results: the same for $(grep '^OUT' new.txt | sort -u | wc -l) checks"; else echo "Results differ"; exit 1; fi
awk '/^TIME/{k=$2; f=FILENAME; if(!((f,k) in b)||$3<b[f,k])b[f,k]=$3; n[k]=1}
  END{for(k in n){o=b["off.txt",k]; w=b["new.txt",k]; printf "%-32s official %8.1f ms   small %8.1f ms   %+5.1f%%\n",k,o,w,(w/o-1)*100; if(w>o*1.10)bad=1} exit bad}' off.txt new.txt
