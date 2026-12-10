"""JVM regression checks for the hardware and software decoder handoff."""

import shutil
import subprocess
from pathlib import Path

import pytest


FIXTURE = r"""package org.telegram.messenger.voip.broadcast;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.telegram.messenger.broadcast.BroadcastController;
import org.telegram.messenger.broadcast.BroadcastPartHeader;

final class Handler {
    final ArrayDeque<Runnable> tasks = new ArrayDeque<>();
    void post(Runnable action) { tasks.add(action); }
    void drain() { while (!tasks.isEmpty()) tasks.remove().run(); }
}

interface VideoSink {}
final class BuildVars { static final boolean LOGS_ENABLED = false; }
final class FileLog { static void e(String message, Exception error) {} }

final class BroadcastHardwareVideo {
    /* ROUTING */

    static record Part(byte[] data, BroadcastPartHeader header) {}

    private final class Tile {
        final String endpointId;
        final TreeMap<Long, BroadcastController.VideoPart> accepted = new TreeMap<>();

        Tile(String endpointId) { this.endpointId = endpointId; }
        void deliver(long timestampMs, Part part) {}
        void start() {}
        void wake() {}
        void release() { sessionHandler.post(() -> closingTiles--); }
    }

    private static void expect(boolean condition, String scenario) {
        if (!condition) throw new AssertionError(scenario);
    }

    private static BroadcastController.VideoPart part(String endpoint) throws Exception {
        byte[] raw = new byte[33];
        ByteBuffer b = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(BroadcastPartHeader.SIGNATURE).put(new byte[] {3, 'm', 'p', '4'});
        b.putInt(0).putInt(1).putInt(0).put(new byte[] {1, (byte) endpoint.charAt(0), 0, 0});
        b.putInt(0).putInt(0).put((byte) 1);
        var constructor = BroadcastController.VideoPart.class.getDeclaredConstructor(
                String.class, int.class, int.class, byte[].class, int.class);
        constructor.setAccessible(true);
        return constructor.newInstance(endpoint, 1, 2, raw, raw.length);
    }

    public static void main(String[] args) throws Exception {
        var handler = new Handler();
        var replayed = new ArrayList<Long>();
        var video = new BroadcastHardwareVideo(handler, (timestamp, part) -> replayed.add(timestamp));
        var sinks = new HashMap<String, VideoSink>();
        for (String id : List.of("a", "b", "c", "d", "e")) sinks.put(id, new VideoSink() {});
        var medium = new ArrayList<BroadcastController.VideoChannelRequest>();
        for (String id : List.of("a", "b", "c", "d", "e")) {
            medium.add(new BroadcastController.VideoChannelRequest(id, 0, 1));
        }

        expect(!video.deliver(1000, part("a")), "software owns the part before promotion");
        video.setRequests(medium, sinks);
        expect(!video.deliver(1000, part("a")), "promotion does not draw an already owned part");
        for (String id : List.of("a", "b", "c", "d")) {
            expect(video.deliver(2000, part(id)), "first four tiles use hardware");
        }
        expect(!video.deliver(2000, part("e")), "fifth tile uses software");
        expect(video.deliver(3000, part("a")), "failing decoder owns a later part too");
        var reduced = new ArrayList<>(medium);
        reduced.set(0, new BroadcastController.VideoChannelRequest("a", 0, 0));
        video.setRequests(reduced, sinks);
        expect(!video.deliver(1000, part("a")), "a retiring tile cannot claim an earlier software part");
        expect(video.deliver(2000, part("a")), "a retiring tile still owns its existing part");
        video.setRequests(medium, sinks);
        expect(video.deliver(3000, part("a")), "promotion retains hardware ownership of an accepted part");
        var old = video.tiles.get("a");
        video.play(2000, nowMs() - 3, 0);
        video.fallBack(old, new IllegalStateException("MediaCodec failed"));
        handler.drain();
        expect(replayed.equals(List.of(2000L, 3000L)), "fallback replays current and future parts");
        expect(!video.deliver(4000, part("a")), "later parts use software after failure");

        video.setRequests(medium, sinks);
        expect(video.deliver(3000, part("e")), "freed capacity can serve the next tile");
        var tile = video.tiles.get("e");
        video.stopFrames();
        video.fallBack(tile, new IllegalStateException("late decoder callback"));
        handler.drain();
        expect(replayed.equals(List.of(2000L, 3000L)), "stopped session discards late fallback");
        video.release();
        handler.drain();
        expect(video.tiles.isEmpty() && video.closingTiles == 0, "teardown releases all slots");
    }
}
"""


def test_broadcast_tile_decoder_handoff(tmp_path):
    javac = shutil.which("javac")
    java = shutil.which("java")
    if javac is None or java is None:
        pytest.skip("This test needs a JDK")

    java_root = Path(__file__).resolve().parents[1] / "TMessagesProj/src/main/java/org/telegram/messenger"
    hardware = (java_root / "voip/broadcast/BroadcastHardwareVideo.java").read_text(encoding="utf-8")
    routing = hardware[hardware.index("    private static final String TAG"):hardware.index("    private static String findHardwareDecoder")]
    fixture = tmp_path / "BroadcastHardwareVideo.java"
    fixture.write_text(FIXTURE.replace("    /* ROUTING */", routing), encoding="utf-8")
    sources = [java_root / "broadcast" / name for name in (
        "BroadcastController.java", "BroadcastPartHeader.java", "EwmaBandwidthEstimator.java",
    )]
    subprocess.run([javac, "-d", str(tmp_path), str(fixture), *(str(path) for path in sources)],
                   check=True, timeout=30)
    subprocess.run([java, "-cp", str(tmp_path), "org.telegram.messenger.voip.broadcast.BroadcastHardwareVideo"],
                   check=True, timeout=30)
