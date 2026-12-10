// Playback clock, mixing, resampling, speaking levels, and allocation checks.

#include "BroadcastAudioCore.h"
#include "BroadcastAudioLevels.h"
#include "TestRunner.h"

#include <algorithm>
#include <atomic>
#include <cmath>
#include <new>
#include <cstdlib>
#include <map>
#include <memory>
#include <vector>

using namespace broadcast_audio;

namespace {

std::atomic<int64_t> countedAllocations{0};
std::atomic<bool> countAllocations{false};

class AllocationCounter {
public:
    AllocationCounter() {
        countedAllocations = 0;
        countAllocations = true;
    }

    ~AllocationCounter() {
        countAllocations = false;
    }

    int64_t allocations() const {
        return countedAllocations;
    }
};

constexpr int64_t kStartUs = 1000000; // 48 000 on the sample axis
constexpr size_t kBlock = Core::kBlockSamples;

struct CoreFixture {
    int64_t nowUs = kStartUs;
    Core core{[this] { return nowUs; }};

    CoreFixture() {
        core.setActive(true);
    }

    // One 48 kHz mono block at the current time; the clock then moves 10 ms.
    std::vector<int16_t> renderBlock() {
        std::vector<int16_t> out(kBlock, 12345);
        EXPECT_TRUE(core.render(out.data(), kBlock, 1, 48000));
        nowUs += 10000;
        return out;
    }

    std::vector<int16_t> renderBlocks(size_t count) {
        std::vector<int16_t> result;
        for (size_t i = 0; i < count; i++) {
            const auto block = renderBlock();
            result.insert(result.end(), block.begin(), block.end());
        }
        return result;
    }

    void enqueue(int64_t timestampMs, uint32_t ssrc, std::vector<int16_t> const &samples, size_t startSample = 0) {
        ChannelSamples entry;
        entry.ssrc = ssrc;
        entry.samples = samples.data();
        entry.count = samples.size();
        entry.startSample = startSample;
        EXPECT_TRUE(core.enqueueSegment(timestampMs, &entry, 1));
    }
};

// A segment whose every sample says where it is: seed + position, wrapped into int16.
std::vector<int16_t> marked(int seed, size_t count = 48000) {
    std::vector<int16_t> result(count);
    for (size_t i = 0; i < count; i++) {
        result[i] = (int16_t)((seed + (int)i) % 30000 - 15000);
    }
    return result;
}

size_t countDifferent(std::vector<int16_t> const &actual, size_t from, std::vector<int16_t> const &expected, size_t expectedFrom, size_t count) {
    size_t different = 0;
    for (size_t i = 0; i < count; i++) {
        if (actual[from + i] != expected[expectedFrom + i]) {
            different++;
        }
    }
    return different;
}

bool allZero(std::vector<int16_t> const &samples, size_t from, size_t count) {
    for (size_t i = 0; i < count; i++) {
        if (samples[from + i] != 0) {
            return false;
        }
    }
    return true;
}

} // namespace

TEST(inactiveCoreLeavesTheBufferAlone) {
    CoreFixture f;
    f.core.setActive(false);
    std::vector<int16_t> out(kBlock, 7);
    EXPECT_FALSE(f.core.render(out.data(), kBlock, 1, 48000));
    EXPECT_EQ(7, (int)out[0]);
}

TEST(onlyTenMillisecondBlocksRender) {
    CoreFixture f;
    std::vector<int16_t> out(2048, 7);
    EXPECT_FALSE(f.core.render(out.data(), 512, 1, 48000));
    EXPECT_FALSE(f.core.render(out.data(), 441, 1, 44000));
    EXPECT_FALSE(f.core.render(out.data(), 480, 9, 48000));
    EXPECT_EQ(7, (int)out[0]);
}

TEST(nothingDueRendersSilence) {
    CoreFixture f;
    const auto out = f.renderBlock();
    EXPECT_TRUE(allZero(out, 0, kBlock));
}

TEST(playStartsOnItsSample) {
    CoreFixture f;
    const auto segment = marked(0);
    f.enqueue(1000, 100, segment);
    // 5 ms into the first block: 240 samples of silence, then the segment from its start
    EXPECT_TRUE(f.core.play(1000, kStartUs + 5000, 0));
    const auto out = f.renderBlocks(2);
    EXPECT_TRUE(allZero(out, 0, 240));
    EXPECT_EQ(size_t(0), countDifferent(out, 240, segment, 0, 2 * kBlock - 240));
}

TEST(offsetSkipsIntoTheSegment) {
    CoreFixture f;
    const auto segment = marked(0);
    f.enqueue(1000, 100, segment);
    f.core.play(1000, kStartUs, 250);
    const auto out = f.renderBlocks(3);
    EXPECT_EQ(size_t(0), countDifferent(out, 0, segment, 12000, 3 * kBlock));
}

TEST(segmentsPlayedBackToBackHaveNoGap) {
    CoreFixture f;
    const auto first = marked(0);
    const auto second = marked(7777);
    f.enqueue(1000, 100, first);
    f.enqueue(2000, 100, second);
    // 3 ms into a block, so the block at the seam straddles both plays
    f.core.play(1000, kStartUs + 3000, 0);
    f.core.play(2000, kStartUs + 1003000, 0);
    const auto out = f.renderBlocks(110);
    EXPECT_TRUE(allZero(out, 0, 144));
    EXPECT_EQ(size_t(0), countDifferent(out, 144, first, 0, 48000));
    EXPECT_EQ(size_t(0), countDifferent(out, 144 + 48000, second, 0, 110 * kBlock - 48000 - 144));
}

TEST(laterPlayTakesOverMidBlock) {
    CoreFixture f;
    const auto first = marked(0);
    const auto second = marked(5000);
    f.enqueue(1000, 100, first);
    f.enqueue(2000, 100, second);
    f.core.play(1000, kStartUs, 0);
    // a resync 2.5 ms into the first block jumps to the second segment's 400 ms
    f.core.play(2000, kStartUs + 2500, 400);
    const auto out = f.renderBlocks(2);
    EXPECT_EQ(size_t(0), countDifferent(out, 0, first, 0, 120));
    EXPECT_EQ(size_t(0), countDifferent(out, 120, second, 400 * 48, 2 * kBlock - 120));
}

TEST(burstyPullsKeepTheCursorWithinTolerance) {
    CoreFixture f;
    const auto segment = marked(0);
    f.enqueue(1000, 100, segment);
    f.core.play(1000, kStartUs, 0);
    std::vector<int16_t> out;
    // the device pulls three blocks at once, then waits: the cursor runs ahead by up to 20 ms, under 40 ms
    for (int burst = 0; burst < 5; burst++) {
        for (int i = 0; i < 3; i++) {
            std::vector<int16_t> block(kBlock);
            f.core.render(block.data(), kBlock, 1, 48000);
            out.insert(out.end(), block.begin(), block.end());
        }
        f.nowUs += 30000;
    }
    EXPECT_EQ(size_t(0), countDifferent(out, 0, segment, 0, out.size()));
}

TEST(driftBeyondToleranceResyncsToTheClock) {
    CoreFixture f;
    const auto segment = marked(0);
    f.enqueue(1000, 100, segment);
    f.core.play(1000, kStartUs, 0);
    f.renderBlock();
    // the device stalls 100 ms: the next block plays what is due now, not what came next
    f.nowUs += 100000;
    const auto out = f.renderBlock();
    EXPECT_EQ(size_t(0), countDifferent(out, 0, segment, 110 * 48, kBlock));
}

TEST(entryStartsAtItsStartSample) {
    CoreFixture f;
    const auto samples = marked(0, 1000);
    f.enqueue(1000, 100, samples, 960);
    f.core.play(1000, kStartUs, 0);
    const auto out = f.renderBlocks(5);
    EXPECT_TRUE(allZero(out, 0, 960));
    EXPECT_EQ(size_t(0), countDifferent(out, 960, samples, 0, 1000));
    EXPECT_TRUE(allZero(out, 1960, 5 * kBlock - 1960));
}

TEST(ssrcsMixByAddition) {
    CoreFixture f;
    std::vector<int16_t> a(48000, 1000);
    std::vector<int16_t> b(48000, -300);
    ChannelSamples entries[2];
    entries[0].ssrc = 100;
    entries[0].samples = a.data();
    entries[0].count = a.size();
    entries[1].ssrc = 200;
    entries[1].samples = b.data();
    entries[1].count = b.size();
    EXPECT_TRUE(f.core.enqueueSegment(1000, entries, 2));
    f.core.play(1000, kStartUs, 0);
    const auto out = f.renderBlock();
    EXPECT_EQ(700, (int)out[0]);
    EXPECT_EQ(700, (int)out[kBlock - 1]);
}

TEST(volumeAppliesToQueuedAndLaterSegments) {
    CoreFixture f;
    std::vector<int16_t> samples(48000, 2000);
    f.enqueue(1000, 100, samples);
    f.core.setVolume(100, 0.5f);
    f.enqueue(2000, 100, samples);
    f.core.play(1000, kStartUs, 0);
    f.core.play(2000, kStartUs + 1000000, 0);
    auto out = f.renderBlock();
    EXPECT_EQ(1000, (int)out[0]);
    f.nowUs = kStartUs + 1000000;
    out = f.renderBlock();
    EXPECT_EQ(1000, (int)out[0]);
    // an unchanged volume queues nothing; muting reaches the playing segment
    f.core.setVolume(100, 0.5f);
    f.core.setVolume(100, 0.0f);
    out = f.renderBlock();
    EXPECT_EQ(0, (int)out[0]);
}

TEST(resetForgetsSegmentsAndPlays) {
    CoreFixture f;
    f.enqueue(1000, 100, marked(0));
    f.core.play(1000, kStartUs, 0);
    f.renderBlock();
    f.core.reset();
    const auto out = f.renderBlock();
    EXPECT_TRUE(allZero(out, 0, kBlock));
}

TEST(resetRemovesQueuedAudioWhenTheDeviceHasNotPulled) {
    CoreFixture f;
    f.enqueue(0, 1, std::vector<int16_t>(48000, 800));
    EXPECT_TRUE(f.core.play(0, kStartUs, 0));
    // The device is temporarily asleep while volume updates fill the queue.
    for (uint32_t ssrc = 1; ssrc < 500; ssrc++) {
        f.core.setVolume(ssrc, 0.5f);
    }
    f.core.reset();
    EXPECT_TRUE(allZero(f.renderBlock(), 0, kBlock));
}

TEST(segmentCapacityIsBoundedAndFreedByReset) {
    CoreFixture f;
    std::vector<int16_t> samples(480, 1);
    size_t accepted = 0;
    for (int i = 0; i < 70; i++) {
        ChannelSamples entry;
        entry.ssrc = 1;
        entry.samples = samples.data();
        entry.count = samples.size();
        if (f.core.enqueueSegment(1000 * (i + 1), &entry, 1)) {
            accepted++;
        }
    }
    EXPECT_EQ(Core::kSegmentCapacity, accepted);
    f.core.reset();
    // the device thread takes the reset and hands the segments back
    f.renderBlock();
    f.enqueue(999000, 1, samples);
}

TEST(stereoDeviceGetsTheSameSamplesOnBothChannels) {
    CoreFixture f;
    const auto segment = marked(0);
    f.enqueue(1000, 100, segment);
    f.core.play(1000, kStartUs, 0);
    std::vector<int16_t> out(kBlock * 2);
    EXPECT_TRUE(f.core.render(out.data(), kBlock, 2, 48000));
    size_t different = 0;
    for (size_t i = 0; i < kBlock; i++) {
        if (out[i * 2] != segment[i] || out[i * 2 + 1] != segment[i]) {
            different++;
        }
    }
    EXPECT_EQ(size_t(0), different);
}

TEST(otherDeviceRatesAreResampled) {
    CoreFixture f;
    std::vector<int16_t> tone(48000);
    for (size_t i = 0; i < tone.size(); i++) {
        tone[i] = (int16_t)(8000 * std::sin(2 * M_PI * 1000 * (double)i / 48000));
    }
    f.enqueue(1000, 100, tone);
    f.core.play(1000, kStartUs, 0);
    double energy = 0;
    for (int block = 0; block < 20; block++) {
        std::vector<int16_t> out(441 * 2);
        EXPECT_TRUE(f.core.render(out.data(), 441, 2, 44100));
        f.nowUs += 10000;
        if (block >= 5) {
            for (size_t i = 0; i < 441; i++) {
                EXPECT_TRUE(out[i * 2] == out[i * 2 + 1]);
                energy += (double)out[i * 2] * out[i * 2];
            }
        }
    }
    // a full-scale-ish sine keeps its power through 48 -> 44.1 kHz: rms ≈ 8000 / √2
    const double rms = std::sqrt(energy / (15 * 441));
    EXPECT_TRUE(rms > 5300 && rms < 6000);
}

TEST(allocationCounterSeesAllocations) {
    int64_t allocations = 0;
    {
        AllocationCounter counter;
        std::vector<int> vector(16);
        auto pointer = std::make_unique<int>(1);
        // kept observable, or the compiler may drop a new/delete pair
        static void *volatile sink;
        sink = vector.data();
        sink = pointer.get();
        (void)sink;
        allocations = counter.allocations();
    }
    // the check below means something only if operator new is really replaced,
    // in the app's archives too: enqueueing a segment allocates it
    EXPECT_EQ(int64_t(2), allocations);
    CoreFixture f;
    std::vector<int16_t> samples(480, 1);
    {
        AllocationCounter counter;
        f.enqueue(1000, 1, samples);
        allocations = counter.allocations();
    }
    EXPECT_TRUE(allocations > 0);
}

TEST(renderDoesNotAllocate) {
    CoreFixture f;
    const auto first = marked(0);
    const auto second = marked(3000);
    std::vector<int16_t> b(48000, 100);
    ChannelSamples entries[2];
    entries[0] = ChannelSamples{100, first.data(), first.size(), 0};
    entries[1] = ChannelSamples{200, b.data(), b.size(), 0};
    f.core.enqueueSegment(1000, entries, 2);
    entries[0] = ChannelSamples{100, second.data(), second.size(), 0};
    f.core.enqueueSegment(2000, entries, 2);
    f.core.setVolume(200, 0.3f);
    f.core.play(1000, kStartUs, 0);
    f.core.play(2000, kStartUs + 1000000, 0);
    std::vector<int16_t> out(441 * 2);
    // the resampler sets itself up on the first block at a new rate
    f.core.render(out.data(), 441, 2, 44100);
    f.nowUs += 10000;
    int64_t allocations = 0;
    {
        AllocationCounter counter;
        // across the seam, with levels, mixing, gain and resampling
        for (int i = 0; i < 150; i++) {
            f.core.render(out.data(), 441, 2, 44100);
            f.nowUs += 10000;
        }
        allocations = counter.allocations();
    }
    EXPECT_EQ(int64_t(0), allocations);
}

TEST(levelsReportThePeakDoubled) {
    CoreFixture f;
    std::vector<int16_t> samples(48000, 4000);
    f.enqueue(1000, 100, samples);
    f.core.play(1000, kStartUs, 0);
    f.renderBlocks(10);
    const auto levels = f.core.takeLevels();
    EXPECT_EQ(size_t(1), levels.size());
    if (!levels.empty()) {
        EXPECT_EQ(100u, levels[0].ssrc);
        // 4000 / 8000, reported × 2
        EXPECT_TRUE(std::fabs(levels[0].level - 1.0f) < 1e-6f);
        EXPECT_FALSE(levels[0].voice);
    }
    EXPECT_TRUE(f.core.takeLevels().empty());
}

TEST(levelIsThePeakOverEach4400SamplesHeldBetween) {
    Levels levels;
    std::vector<int16_t> quiet(kBlock, 800);
    std::vector<int16_t> loud(kBlock, -1600);
    std::pair<float, bool> value;
    for (int i = 0; i < 9; i++) {
        value = levels.update(1, quiet.data());
        EXPECT_EQ(0.0f, value.first);
    }
    // the 10th block crosses 4400 samples
    value = levels.update(1, quiet.data());
    EXPECT_EQ(0.1f, value.first);
    for (int i = 0; i < 9; i++) {
        value = levels.update(1, loud.data());
        EXPECT_EQ(0.1f, value.first);
    }
    value = levels.update(1, loud.data());
    EXPECT_EQ(0.2f, value.first);
}

TEST(silenceIsNeverVoice) {
    Levels levels;
    std::vector<int16_t> silence(kBlock, 0);
    bool anyVoice = false;
    for (int i = 0; i < 200; i++) {
        anyVoice = anyVoice || levels.update(5, silence.data()).second;
    }
    EXPECT_FALSE(anyVoice);
}

void *operator new(size_t size) {
    if (countAllocations) countedAllocations++;
    if (void *pointer = std::malloc(size ? size : 1)) return pointer;
    throw std::bad_alloc();
}

void *operator new[](size_t size) {
    return operator new(size);
}

void operator delete(void *pointer) noexcept {
    std::free(pointer);
}

void operator delete[](void *pointer) noexcept {
    std::free(pointer);
}

void operator delete(void *pointer, size_t) noexcept {
    std::free(pointer);
}

void operator delete[](void *pointer, size_t) noexcept {
    std::free(pointer);
}

int main() {
    return voip_test::runAll();
}
