package org.telegram.messenger.voip.broadcast;

import android.os.Handler;
import android.os.HandlerThread;

import org.telegram.messenger.broadcast.BroadcastController;
import org.telegram.messenger.broadcast.BroadcastNetwork;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.voip.NativeInstance;
import org.telegram.tgnet.TLRPC;
import org.webrtc.VideoSink;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One listener-format broadcast playback (a large group call or an RTC live
 * story we listen to): the controller fetches and schedules, the call's native
 * audio core decodes and plays through the call's own audio device. A fresh
 * session for every play. After stop() returns, no native call goes through,
 * so the engine may be stopped right after it.
 */
public final class BroadcastListenerSession implements BroadcastController.Host {

    public interface Listener {
        /** The call must rejoin, then call rejoined(). On the session's thread. */
        void onRejoinRequested(BroadcastListenerSession session);
    }

    private static final String TAG = "[BroadcastListener] ";

    private final HandlerThread thread;
    private final Handler handler;
    private final BroadcastNetwork network;
    private final BroadcastController controller;
    private final BroadcastHardwareVideo hardwareVideo;
    private final NativeInstance instance;
    private final Listener listener;
    private final Object nativeLock = new Object();
    private boolean stopped;

    public BroadcastListenerSession(int currentAccount, TLRPC.InputGroupCall inputCall, int datacenterId, NativeInstance instance, Listener listener) {
        this.instance = instance;
        this.listener = listener;
        thread = new HandlerThread("BroadcastListener");
        thread.start();
        handler = new Handler(thread.getLooper());
        network = new BroadcastNetwork(currentAccount, inputCall, datacenterId, false, handler::post, null);
        controller = new BroadcastController(this, true);
        hardwareVideo = new BroadcastHardwareVideo(handler, this::deliverSoftwareVideo);
    }

    public void start() {
        handler.post(controller::start);
    }

    public void rejoined() {
        handler.post(controller::rejoined);
    }

    public void setNetworkClass(boolean wifi) {
        handler.post(() -> controller.setNetworkClass(wifi ? BroadcastController.NETWORK_WIFI : BroadcastController.NETWORK_CELLULAR));
    }

    public void stop() {
        synchronized (nativeLock) {
            if (stopped) return;
            stopped = true;
            hardwareVideo.stopFrames();
        }
        handler.post(() -> {
            hardwareVideo.release();
            controller.stop();
            network.close();
            thread.quitSafely();
        });
    }

    // region BroadcastController.Host

    @Override
    public long nowMs() {
        // System.nanoTime() is CLOCK_MONOTONIC, the audio core's steady_clock
        return System.nanoTime() / 1_000_000L;
    }

    @Override
    public BroadcastController.Cancellable schedule(long delayMs, Runnable action) {
        final Runnable guarded = () -> {
            if (!isStopped()) {
                action.run();
            }
        };
        handler.postDelayed(guarded, Math.max(0, delayMs));
        return () -> handler.removeCallbacks(guarded);
    }

    @Override
    public void requestLiveEdge(BroadcastController.LiveEdgeCallback callback) {
        network.requestLiveEdge(callback);
    }

    @Override
    public BroadcastController.Cancellable loadPart(BroadcastController.PartRequest request, BroadcastController.PartCallback callback) {
        return network.loadPart(request, answer -> {
            if (answer.type == BroadcastController.PartAnswer.DATA && request.videoChannel == 0) {
                // the controller needs the audio's duration (0 when nobody speaks) and its
                // endpoint -> channel map, read without decoding
                callback.onAnswer(withAudioInfo(answer));
            } else {
                callback.onAnswer(answer);
            }
        });
    }

    private static BroadcastController.PartAnswer withAudioInfo(BroadcastController.PartAnswer answer) {
        final String info = answer.length > 0 ? NativeInstance.probeListenerAudio(answer.data, answer.length) : null;
        if (info == null) {
            return answer.withDuration(0);
        }
        final String[] lines = info.split("\n");
        int duration = 0;
        try {
            duration = Integer.parseInt(lines[0]);
        } catch (NumberFormatException ignore) {
        }
        final HashMap<String, Integer> channels = new HashMap<>();
        for (int i = 1; i < lines.length; i++) {
            final int separator = lines[i].lastIndexOf('=');
            if (separator > 0) {
                try {
                    channels.put(lines[i].substring(0, separator), Integer.parseInt(lines[i].substring(separator + 1)));
                } catch (NumberFormatException ignore) {
                }
            }
        }
        return answer.withAudioInfo(Math.max(duration, 0), channels);
    }

    /** The participants the UI shows, with their tiles' quality range. */
    public void setRequestedVideoChannels(List<BroadcastController.VideoChannelRequest> requests, Map<String, VideoSink> sinks) {
        final ArrayList<BroadcastController.VideoChannelRequest> copy = new ArrayList<>(requests);
        final HashMap<String, VideoSink> sinkSnapshot = new HashMap<>(sinks);
        handler.post(() -> {
            if (isStopped()) return;
            hardwareVideo.setRequests(copy, sinkSnapshot);
            controller.setRequestedVideoChannels(copy);
        });
    }

    @Override
    public void setUnifiedPosition(long positionMs) {
    }

    @Override
    public void deliver(BroadcastController.Segment segment) {
        synchronized (nativeLock) {
            if (stopped) {
                return;
            }
            if (segment.length > 0 && !instance.deliverListenerAudio(segment.timestampMs, segment.data, segment.length)) {
                log("segment " + segment.timestampMs + " was not queued");
            }
            for (BroadcastController.VideoPart part : segment.videoParts) {
                if (!hardwareVideo.deliver(segment.timestampMs, part)) {
                    instance.deliverListenerVideo(segment.timestampMs, part.data, part.length);
                }
            }
        }
    }

    private void deliverSoftwareVideo(long timestampMs, BroadcastController.VideoPart part) {
        synchronized (nativeLock) {
            if (!stopped) instance.deliverListenerVideo(timestampMs, part.data, part.length);
        }
    }

    @Override
    public void play(long timestampMs, long hostTimeMs, int offsetMs) {
        synchronized (nativeLock) {
            if (stopped) {
                return;
            }
            instance.playListenerAudio(timestampMs, hostTimeMs * 1000L, offsetMs);
            hardwareVideo.play(timestampMs, hostTimeMs, offsetMs);
        }
    }

    @Override
    public void requestRejoin() {
        if (listener != null && !isStopped()) {
            listener.onRejoinRequested(this);
        }
    }

    @Override
    public void log(String message) {
        if (BuildVars.LOGS_ENABLED) {
            FileLog.d(TAG + message);
        }
    }

    // endregion

    private boolean isStopped() {
        synchronized (nativeLock) {
            return stopped;
        }
    }
}
