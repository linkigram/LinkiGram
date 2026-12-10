#!/bin/bash
# Runs native listener decoder tests against the host FFmpeg on synthetic parts.
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
voip="$(cd "$here/../.." && pwd)"
out="$(mktemp -d)"
trap 'rm -rf -- "$out"' EXIT

read -r -a ffmpeg_flags <<< "$(pkg-config --cflags libavformat libavcodec libavutil)"
read -r -a ffmpeg_libs <<< "$(pkg-config --libs libavformat libavcodec libavutil)"
sources=(
    "$voip/broadcast/BroadcastListenerAudio.cpp"
    "$voip/broadcast/BroadcastMediaIO.cpp"
    "$voip/broadcast/BroadcastPartHeader.cpp"
    "$voip/broadcast/BroadcastVideoDecoder.cpp"
)

python3 "$here/make_fixtures.py" "$out"
"${CXX:-c++}" -std=c++17 -O1 -g -DNDEBUG -Wno-deprecated-declarations \
    -fsanitize=address,undefined -fno-omit-frame-pointer \
    -ffunction-sections -fdata-sections -Wl,--gc-sections \
    -I"$voip/webrtc" -I"$voip/../third_party/absl" \
    -I"$voip/broadcast" -I"$here/../common" \
    "${ffmpeg_flags[@]}" "${sources[@]}" \
    "$voip/webrtc/rtc_base/third_party/base64/base64.cc" "$here/BroadcastDecoderTest.cpp" \
    "${ffmpeg_libs[@]}" -o "$out/decoders"
"$out/decoders" "$out"
