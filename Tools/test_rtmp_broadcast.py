"""Deterministic JVM checks for broadcast scheduling and MTProto part headers."""

import shutil
import subprocess
from pathlib import Path

import pytest


JAVA_FIXTURE = r"""package org.telegram.messenger.broadcast;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

final class RtmpFixture {
    record Pending(BroadcastController.PartRequest request, BroadcastController.PartCallback reply) {}
    static final class Job {
        long when, sequence;
        Runnable action;
        boolean cancelled;
    }
    static final class Host implements BroadcastController.Host {
        long now = 100_000, sequence = 0;
        int cancelledLoads, rejoins;
        final PriorityQueue<Job> jobs = new PriorityQueue<>(
                Comparator.comparingLong((Job j) -> j.when).thenComparingLong(j -> j.sequence));
        final ArrayDeque<BroadcastController.LiveEdgeCallback> edges = new ArrayDeque<>();
        final ArrayList<Pending> pending = new ArrayList<>();
        final ArrayList<Long> segments = new ArrayList<>();
        final ArrayList<Long> starts = new ArrayList<>();
        public long nowMs() { return now; }
        public BroadcastController.Cancellable schedule(long delay, Runnable task) {
            var job = new Job();
            job.when = now + delay;
            job.sequence = sequence++;
            job.action = task;
            jobs.add(job);
            return () -> job.cancelled = true;
        }
        public void requestLiveEdge(BroadcastController.LiveEdgeCallback cb) { edges.add(cb); }
        public BroadcastController.Cancellable loadPart(BroadcastController.PartRequest req, BroadcastController.PartCallback cb) {
            var loaded = new Pending(req, cb);
            pending.add(loaded);
            return () -> {
                if (pending.remove(loaded)) cancelledLoads++;
            };
        }
        public void setUnifiedPosition(long position) { starts.add(position); }
        public void deliver(BroadcastController.Segment segment) { segments.add(segment.timestampMs); }
        public void requestRejoin() { rejoins++; }
        public void log(String message) {}
        void advance(long millis) {
            long until = now + millis;
            while (!jobs.isEmpty() && jobs.peek().when <= until) {
                var job = jobs.remove();
                now = job.when;
                if (!job.cancelled) job.action.run();
            }
            now = until;
        }
        void edge(long ms) {
            edges.remove().onLiveEdge(ms);
            advance(0);
        }
        void answer(Pending load, BroadcastController.PartAnswer answer) {
            pending.remove(load);
            load.reply.onAnswer(answer);
            advance(0);
        }
    }

    static int checks;
    static void expect(boolean condition, String scenario) {
        if (!condition) throw new AssertionError(scenario);
        checks++;
    }

    public static void main(String[] args) {
        var host = new Host();
        var controller = new BroadcastController(host);
        controller.start();
        controller.start();
        expect(host.edges.size() == 1, "idempotent start");
        host.edge(0);
        expect(host.pending.isEmpty() && host.edges.isEmpty(), "empty edge waits");
        host.advance(BroadcastController.EDGE_RETRY_MS);
        expect(host.edges.size() == 1, "scheduled edge retry");
        host.edge(50_000);
        expect(host.pending.size() == 2, "bounded startup fetch");
        var first = host.pending.get(0);
        var second = host.pending.get(1);
        expect(first.request.timestampMs == 47_000 && second.request.timestampMs == 48_000, "start behind live edge");
        expect(first.request.videoChannel == 1, "unified channel");
        var bytes = new byte[] {1};
        var part = BroadcastController.PartAnswer.data(bytes, bytes.length, 1000);
        host.answer(second, part);
        expect(host.starts.isEmpty() && host.segments.isEmpty(), "second part cannot start out of order");
        host.answer(first, part);
        expect(host.starts.equals(List.of(47_000L)), "player starts after buffer");
        expect(host.segments.equals(List.of(47_000L, 48_000L)), "contiguous playback");
        expect(!host.pending.isEmpty(), "continues fetching");

        var late = host.pending.get(0);
        host.answer(late, BroadcastController.PartAnswer.rejoin());
        expect(host.rejoins == 1 && host.pending.isEmpty(), "lost join pauses network");
        controller.recoverPlayback();
        expect(host.edges.isEmpty(), "recovery waits for rejoin");
        controller.rejoined();
        expect(!host.pending.isEmpty() && host.rejoins == 1, "resume on confirmed rejoin");
        var outdated = host.pending.get(0);
        controller.recoverPlayback();
        expect(host.pending.isEmpty() && host.cancelledLoads > 0 && host.edges.size() == 1, "decoder failure reanchors");
        host.answer(outdated, part);
        expect(host.segments.size() == 2, "late part ignored after reanchor");
        host.edge(55_000);
        expect(host.pending.get(0).request.timestampMs == 52_000, "new anchor uses latest edge");
        controller.stop();
        expect(host.pending.isEmpty(), "stop cancels outstanding parts");
        host.advance(15_000);
        expect(host.pending.isEmpty() && host.edges.isEmpty(), "stop cancels timers");

        var data = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN);
        data.putInt(BroadcastPartHeader.SIGNATURE).put((byte) 3).put((byte) 'm').put((byte) 'p').put((byte) '4');
        data.putInt(0).putInt(1).putInt(0);
        data.put((byte) 2).put((byte) 'i').put((byte) 'd').put((byte) 0);
        data.putInt(90).putInt(0);
        byte[] raw = java.util.Arrays.copyOf(data.array(), 35);
        var header = BroadcastPartHeader.parse(raw, raw.length);
        expect(header != null && header.sliceOffset == 32 && header.sliceLength == 3 && header.rotation == 90, "valid part header");
        expect(BroadcastPartHeader.parse(raw, raw.length + 1) == null, "claimed length beyond buffer");
        expect(BroadcastPartHeader.parse(raw, 18) == null, "truncated event");
        expect(BroadcastPartHeader.parse(null, 4) == null, "absent payload");
        raw[4] = (byte) 255;
        expect(BroadcastPartHeader.parse(raw, raw.length) == null, "reserved TL string");
        System.out.println(checks + " broadcast controller and part assertions passed");
    }
}
"""


def test_broadcast_controller_and_part_header(tmp_path):
    javac = shutil.which("javac")
    java = shutil.which("java")
    if javac is None or java is None:
        pytest.skip("This test needs a JDK")

    fixture = tmp_path / "RtmpFixture.java"
    fixture.write_text(JAVA_FIXTURE, encoding="utf-8")
    root = Path(__file__).resolve().parents[1]
    source_dir = root / "TMessagesProj/src/main/java/org/telegram/messenger/broadcast"
    sources = [source_dir / name for name in (
        "BroadcastController.java", "BroadcastPartHeader.java", "EwmaBandwidthEstimator.java",
    )]
    subprocess.run([javac, "-d", str(tmp_path), str(fixture), *(str(path) for path in sources)],
                   check=True, timeout=30)
    subprocess.run([java, "-cp", str(tmp_path), "org.telegram.messenger.broadcast.RtmpFixture"],
                   check=True, timeout=30)


VIDEO_OUTPUT_FIXTURE = r"""import java.util.ArrayDeque;

final class VideoOutputFixture {
    static final class Surface {}

    static final class VideoOutput {
        final Surface surface = new Surface();
        int width, height, rotation;

        Surface getSurface() { return surface; }

        void onVideoSizeChanged(int width, int height, int rotation) {
            this.width = width;
            this.height = height;
            this.rotation = rotation;
        }
    }

    static final class VideoSize {
        int width = 1280, height = 720, unappliedRotationDegrees = 90;
    }

    static final class Player {
        Surface surface;
        int switches;
        final VideoSize size = new VideoSize();

        void setVideoSurface(Surface surface) {
            this.surface = surface;
            switches++;
        }

        VideoSize getVideoSize() { return size; }
    }

    static final class Handler {
        final ArrayDeque<Runnable> tasks = new ArrayDeque<>();
        boolean stopped;

        boolean post(Runnable runnable) {
            return !stopped && tasks.offer(runnable);
        }

        void drain() {
            while (!tasks.isEmpty()) tasks.remove().run();
        }
    }

    final Handler handler = new Handler();
    final Player player = new Player();
    VideoOutput fallbackVideoOutput, videoOutput;
    boolean released, videoEnabled = true;

    /* PLAYER_METHODS */

    private static void expect(boolean condition, String scenario) {
        if (!condition) throw new AssertionError(scenario);
    }

    public static void main(String[] args) {
        var fixture = new VideoOutputFixture();
        var pip = new VideoOutput();
        var fullscreen = new VideoOutput();
        var reopened = new VideoOutput();
        var newPip = new VideoOutput();
        fixture.setFallbackVideoOutput(pip);
        fixture.attachVideoOutput(fullscreen);
        fixture.handler.drain();
        expect(fixture.player.surface == fullscreen.surface, "visible screen owns decoder");
        expect(fullscreen.width == 1280 && fullscreen.height == 720 && fullscreen.rotation == 90,
                "new output gets current video geometry");

        fixture.attachVideoOutput(reopened);
        fixture.setFallbackVideoOutput(newPip);
        int[] callbacks = {0};
        fixture.detachVideoOutput(fullscreen, () -> {
            expect(fixture.player.surface == reopened.surface, "old detach preserves reopened output");
            callbacks[0]++;
        });
        expect(callbacks[0] == 0, "surface still waits for actor");
        fixture.handler.drain();
        expect(fixture.player.switches == 3, "fallback change did not replace active output");

        fixture.detachVideoOutput(reopened, () -> {
            expect(fixture.player.surface == newPip.surface, "callback follows the switch to PiP");
            callbacks[0]++;
        });
        fixture.handler.drain();
        expect(callbacks[0] == 2, "each detach completes once");
        fixture.setFallbackVideoOutput(pip);
        fixture.handler.drain();
        expect(fixture.player.surface == pip.surface, "changing active PiP updates the decoder");

        fixture.videoEnabled = false;
        fixture.attachVideoOutput(fullscreen);
        fixture.detachVideoOutput(fullscreen, () -> {
            expect(fixture.videoOutput == pip && fixture.player.surface == null, "hidden video stays detached");
            callbacks[0]++;
        });
        fixture.handler.drain();

        fixture.released = true;
        fixture.attachVideoOutput(reopened);
        fixture.handler.drain();
        expect(fixture.videoOutput == pip, "released player ignores late attach");
        fixture.handler.stopped = true;
        fixture.detachVideoOutput(pip, () -> callbacks[0]++);
        expect(callbacks[0] == 4, "dead actor still releases the surface once");
    }
}
"""


def test_video_output_handoff(tmp_path):
    javac = shutil.which("javac")
    java = shutil.which("java")
    if javac is None or java is None:
        pytest.skip("This test needs a JDK")

    root = Path(__file__).resolve().parents[1]
    source = (root / "TMessagesProj/src/main/java/org/telegram/messenger/broadcast/RtmpStreamPlayer.java").read_text(
        encoding="utf-8"
    )
    output_methods = source[source.index("    /** Sets the output shared by PiP"):source.index("    /** Stops the stream")]
    dispatch = source[source.index("    private void post(Runnable"):source.index("    private void createPlayer()")]
    fixture = tmp_path / "VideoOutputFixture.java"
    fixture.write_text(VIDEO_OUTPUT_FIXTURE.replace("    /* PLAYER_METHODS */", output_methods + dispatch),
                       encoding="utf-8")
    subprocess.run([javac, "-d", str(tmp_path), str(fixture)], check=True, timeout=30)
    subprocess.run([java, "-cp", str(tmp_path), "VideoOutputFixture"], check=True, timeout=30)
