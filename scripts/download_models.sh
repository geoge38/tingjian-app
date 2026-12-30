#!/usr/bin/env bash
set -euo pipefail

mkdir -p app/libs app/src/main/assets/models/asr app/src/main/assets/models/speaker

echo "Downloading Sherpa-ONNX Android AAR v2.0.4..."
curl -fSL -o app/libs/sherpa-onnx-2.0.4.aar \
  "https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-2.0.4.aar"

echo "Downloading Mandarin Streaming Zipformer2 int8 model..."
TMP_DIR=$(mktemp -d)
curl -fSL -o "$TMP_DIR/asr.tar.bz2" \
  "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-streaming-zipformer-multi-zh-hans-int8-2023-12-13.tar.bz2"
tar -xjf "$TMP_DIR/asr.tar.bz2" -C "$TMP_DIR"
MODEL_DIR="$TMP_DIR/sherpa-onnx-streaming-zipformer-multi-zh-hans-int8-2023-12-13"
cp "$MODEL_DIR/encoder-epoch-20-avg-1-chunk-16-left-128.int8.onnx" app/src/main/assets/models/asr/encoder.int8.onnx
cp "$MODEL_DIR/decoder-epoch-20-avg-1-chunk-16-left-128.onnx" app/src/main/assets/models/asr/decoder.onnx
cp "$MODEL_DIR/joiner-epoch-20-avg-1-chunk-16-left-128.int8.onnx" app/src/main/assets/models/asr/joiner.int8.onnx
cp "$MODEL_DIR/tokens.txt" app/src/main/assets/models/asr/tokens.txt
rm -rf "$TMP_DIR"

echo "Downloading 3D-Speaker CAM++ Chinese voiceprint model..."
curl -fSL -o app/src/main/assets/models/speaker/campplus_zh.onnx \
  "https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-recongition-models/3dspeaker_speech_campplus_sv_zh-cn_16k-common.onnx"

echo "Done! All offline models and AAR are ready."
