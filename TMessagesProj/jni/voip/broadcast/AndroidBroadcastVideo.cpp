#include "AndroidBroadcastVideo.h"

#include "BroadcastAudioClock.h"
#include "BroadcastPartHeader.h"
#include "BroadcastVideoDecoder.h"

#include "api/video/i420_buffer.h"
#include "rtc_base/logging.h"
#include "rtc_base/thread.h"
#include "rtc_base/time_utils.h"

namespace tgcalls {

namespace {

// A 60 Hz refresh is enough for frame choice by play time.
constexpr int kTickMs = 16;

webrtc::VideoRotation toVideoRotation(int32_t rotation) {
    switch (((rotation % 360) + 360) % 360) {
        case 90: return webrtc::kVideoRotation_90;
        case 180: return webrtc::kVideoRotation_180;
        case 270: return webrtc::kVideoRotation_270;
        default: return webrtc::kVideoRotation_0;
    }
}

} // namespace

AndroidBroadcastVideo::AndroidBroadcastVideo() :
_thread(rtc::Thread::Create()) {
    _thread->SetName("BroadcastVideo", nullptr);
    _thread->Start();
}

AndroidBroadcastVideo::~AndroidBroadcastVideo() {
    stop();
}

void AndroidBroadcastVideo::stop() {
    if (_thread) {
        _thread->Stop();
    }
}

void AndroidBroadcastVideo::post(std::function<void(AndroidBroadcastVideo &)> task) {
    const auto weak = std::weak_ptr<AndroidBroadcastVideo>(shared_from_this());
    _thread->PostTask([weak, task = std::move(task)] {
        if (const auto strong = weak.lock()) {
            task(*strong);
        }
    });
}

void AndroidBroadcastVideo::setSink(std::string const &endpointId, std::shared_ptr<rtc::VideoSinkInterface<webrtc::VideoFrame>> sink) {
    std::lock_guard<std::mutex> lock(_sinksMutex);
    _sinks[endpointId] = std::move(sink);
}

void AndroidBroadcastVideo::removeSink(std::string const &endpointId) {
    std::lock_guard<std::mutex> lock(_sinksMutex);
    _sinks.erase(endpointId);
}

void AndroidBroadcastVideo::clearSinks() {
    std::lock_guard<std::mutex> lock(_sinksMutex);
    _sinks.clear();
}

std::shared_ptr<rtc::VideoSinkInterface<webrtc::VideoFrame>> AndroidBroadcastVideo::sinkFor(std::string const &endpointId) {
    std::lock_guard<std::mutex> lock(_sinksMutex);
    const auto it = _sinks.find(endpointId);
    return it != _sinks.end() ? it->second : nullptr;
}

void AndroidBroadcastVideo::deliver(int64_t timestampMs, std::vector<uint8_t> &&data) {
    const uint64_t generation = _generation.load();
    post([timestampMs, generation, data = std::move(data)](AndroidBroadcastVideo &self) {
        if (generation != self._generation.load()) return;
        const auto header = broadcast_media::parsePartHeader(data.data(), data.size());
        if (!header) {
            RTC_LOG(LS_WARNING) << "AndroidBroadcastVideo: unreadable part " << timestampMs;
            return;
        }
        if (!self.sinkFor(header->endpointId)) return;
        auto &endpoint = self._endpoints[header->endpointId];
        if (!endpoint.decoder) {
            endpoint.decoder = std::make_shared<broadcast_media::VideoDecoder>(false);
        }
        auto part = broadcast_media::VideoPart::open(endpoint.decoder, data.data(), data.size());
        if (!part) {
            // a codec that cannot be set up yields no frames and leaves the playing part alone
            RTC_LOG(LS_WARNING) << "AndroidBroadcastVideo: no video in part " << timestampMs << " for " << header->endpointId;
            return;
        }
        endpoint.parts[timestampMs] = std::move(part);
        if (endpoint.shownTimestampMs == timestampMs) {
            // re-delivered at another quality: show it from its frame for the current time
            endpoint.shownIndex = -1;
        }
        self.ensureTicking();
    });
}

void AndroidBroadcastVideo::play(int64_t timestampMs, int64_t startUs, int32_t offsetMs) {
    const uint64_t generation = _generation.load();
    post([timestampMs, startUs, offsetMs, generation](AndroidBroadcastVideo &self) {
        if (generation != self._generation.load()) return;
        Play play;
        play.timestampMs = timestampMs;
        play.startUs = startUs;
        play.offsetMs = offsetMs;
        self._plays.push_back(play);
        self.ensureTicking();
    });
}

void AndroidBroadcastVideo::reset() {
    _generation.fetch_add(1);
    post([](AndroidBroadcastVideo &self) {
        self._plays.clear();
        self._endpoints.clear();
    });
}

void AndroidBroadcastVideo::ensureTicking() {
    if (_ticking) {
        return;
    }
    _ticking = true;
    const auto weak = std::weak_ptr<AndroidBroadcastVideo>(shared_from_this());
    _thread->PostDelayedTask([weak] {
        if (const auto strong = weak.lock()) {
            strong->_ticking = false;
            strong->tick();
        }
    }, webrtc::TimeDelta::Millis(kTickMs));
}

void AndroidBroadcastVideo::tick() {
    if (_plays.empty()) {
        return;
    }
    const int64_t now = broadcast_audio::defaultClockMicroseconds();
    // the play in effect is the latest one whose host time has been reached
    while (_plays.size() > 1 && _plays[1].startUs <= now) {
        _plays.pop_front();
    }
    const Play current = _plays.front();
    if (current.startUs > now) {
        if (!_endpoints.empty()) {
            ensureTicking();
        }
        return;
    }
    const double seconds = (double)(now - current.startUs) / 1000000.0 + (double)current.offsetMs / 1000.0;

    for (auto it = _endpoints.begin(); it != _endpoints.end();) {
        const auto sink = sinkFor(it->first);
        if (!sink) {
            it = _endpoints.erase(it);
            continue;
        }
        auto &endpoint = it->second;
        // played-out parts go
        while (!endpoint.parts.empty() && endpoint.parts.begin()->first < current.timestampMs) {
            endpoint.parts.erase(endpoint.parts.begin());
        }
        if (endpoint.parts.empty()) {
            if (endpoint.shownTimestampMs >= 0 && endpoint.shownTimestampMs < current.timestampMs) {
                // no longer delivered: retired with its decoder at this play
                it = _endpoints.erase(it);
            } else {
                ++it;
            }
            continue;
        }
        const auto partIt = endpoint.parts.find(current.timestampMs);
        if (partIt == endpoint.parts.end()) {
            ++it;
            continue;
        }
        const auto frame = partIt->second->frameAt(seconds);
        if (frame && !(endpoint.shownTimestampMs == current.timestampMs && endpoint.shownIndex == frame->index)) {
            endpoint.shownTimestampMs = current.timestampMs;
            endpoint.shownIndex = frame->index;
            if (!frame->y.empty() && frame->width > 0 && frame->height > 0) {
                const auto buffer = webrtc::I420Buffer::Copy(
                    frame->width, frame->height,
                    frame->y.data(), frame->strideY,
                    frame->u.data(), frame->strideU,
                    frame->v.data(), frame->strideV);
                sink->OnFrame(webrtc::VideoFrame::Builder()
                    .set_video_frame_buffer(buffer)
                    .set_rotation(toVideoRotation(frame->rotation))
                    .set_timestamp_us(rtc::TimeMicros())
                    .build());
            }
        }
        ++it;
    }
    // A scheduled next play or an in-progress part needs ticks. New parts
    // and play events will wake the worker after a pause.
    if (!_endpoints.empty() && (_plays.size() > 1 || seconds < 1.0)) {
        ensureTicking();
    }
}

} // namespace tgcalls
