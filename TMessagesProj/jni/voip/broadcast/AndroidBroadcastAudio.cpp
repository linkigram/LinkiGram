#include "AndroidBroadcastAudio.h"

#include "BroadcastListenerAudio.h"

namespace tgcalls {

// The core's default clock is steady_clock (CLOCK_MONOTONIC on Android), the
// same clock as Java's System.nanoTime(), which the listener controller uses.
AndroidBroadcastAudio::AndroidBroadcastAudio() :
_core(std::make_unique<broadcast_audio::Core>()) {
}

void AndroidBroadcastAudio::render(int16_t *samples, size_t frames, size_t channels, uint32_t sampleRate) {
    _core->render(samples, frames, channels, sampleRate);
}

bool AndroidBroadcastAudio::deliver(int64_t timestampMs, const uint8_t *data, size_t size) {
    uint64_t generation;
    {
        std::lock_guard<std::mutex> lock(_mutex);
        generation = _generation;
    }
    const auto decoded = broadcast_media::decodeListenerAudio(data, size);
    if (!decoded) {
        return false;
    }
    std::vector<broadcast_audio::ChannelSamples> channels;
    channels.reserve(decoded->ssrcs.size());
    for (const auto &ssrc : decoded->ssrcs) {
        broadcast_audio::ChannelSamples channel;
        channel.ssrc = ssrc.ssrc;
        channel.samples = ssrc.samples.data();
        channel.count = ssrc.samples.size();
        channel.startSample = ssrc.startSample;
        channels.push_back(channel);
    }
    std::lock_guard<std::mutex> lock(_mutex);
    return generation == _generation && _core->isActive()
        && _core->enqueueSegment(timestampMs, channels.data(), channels.size());
}

bool AndroidBroadcastAudio::play(int64_t timestampMs, int64_t startUs, int32_t offsetMs) {
    std::lock_guard<std::mutex> lock(_mutex);
    return _core->isActive() && _core->play(timestampMs, startUs, offsetMs);
}

void AndroidBroadcastAudio::setActive(bool active) {
    std::lock_guard<std::mutex> lock(_mutex);
    _core->setActive(active);
}

void AndroidBroadcastAudio::reset() {
    std::lock_guard<std::mutex> lock(_mutex);
    _generation++;
    _core->reset();
}

void AndroidBroadcastAudio::setVolume(uint32_t ssrc, float gain) {
    std::lock_guard<std::mutex> lock(_mutex);
    _core->setVolume(ssrc, gain);
}

std::vector<broadcast_audio::Level> AndroidBroadcastAudio::takeLevels() {
    std::lock_guard<std::mutex> lock(_mutex);
    return _core->takeLevels();
}

bool AndroidBroadcastAudio::isActive() {
    std::lock_guard<std::mutex> lock(_mutex);
    return _core->isActive();
}

} // namespace tgcalls
