#!/bin/bash
# Builds the listener mixer against the repo's WebRTC resampler and VAD.
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
voip="$(cd "$here/../.." && pwd)"
rtc="$voip/webrtc"
third_party="$(cd "$voip/../third_party" && pwd)"
out="$(mktemp -d)"
trap 'rm -rf -- "$out"' EXIT

flags=(-O1 -g -fsanitize=address,undefined -fno-omit-frame-pointer -ffunction-sections -fdata-sections)
sources=(
    "$here/BroadcastAudioCoreTest.cpp"
    "$voip/broadcast/"{BroadcastAudioClock,BroadcastAudioCore,BroadcastAudioLevels}.cpp
    "$rtc/common_audio/audio_util.cc"
    "$rtc/common_audio/resampler/"{push_resampler,push_sinc_resampler,sinc_resampler}.cc
    "$rtc/modules/audio_processing/agc2/"{cpu_features,vad_wrapper}.cc
    "$rtc/modules/audio_processing/agc2/rnn_vad/"{auto_correlation,features_extraction,lp_residual,pitch_search,pitch_search_internal,rnn,spectral_features,spectral_features_internal,rnn_fc,rnn_gru}.cc
    "$rtc/modules/audio_processing/utility/pffft_wrapper.cc"
    "$rtc/modules/audio_processing/agc2/biquad_filter.cc"
    "$rtc/rtc_base/checks.cc"
    "$rtc/rtc_base/memory/aligned_malloc.cc"
    "$rtc/system_wrappers/source/cpu_features.cc"
    "$third_party/rnnoise/src/rnn_vad_weights.cc"
)
case "$(uname -m)" in
    x86_64) sources+=("$rtc/common_audio/resampler/sinc_resampler_sse.cc") ;;
    aarch64) sources+=("$rtc/common_audio/resampler/sinc_resampler_neon.cc"); flags+=(-DWEBRTC_HAS_NEON) ;;
esac
for source in pffft fftpack; do
    "${CC:-cc}" "${flags[@]}" -c "$third_party/pffft/src/$source.c" -o "$out/$source.o"
done
"${CXX:-c++}" -std=c++17 "${flags[@]}" -DNDEBUG -DRTC_DISABLE_LOGGING -DWEBRTC_POSIX -DWEBRTC_LINUX \
    -Wno-deprecated-declarations -Wl,--gc-sections -I"$rtc" -I"$third_party/.." -I"$third_party/absl" \
    -I"$voip/broadcast" -I"$here/../common" "${sources[@]}" "$out/pffft.o" "$out/fftpack.o" \
    -pthread -o "$out/audio_core"
"$out/audio_core"
