package app.exteraless.player;

import android.util.LruCache;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.Utilities;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.util.HashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import app.exteraless.appearance.AppearanceConfig;
import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

final class MotionLoader implements MotionCatalog.Network {
    private static final DispatchQueue queue = new DispatchQueue("motionArtwork");
    private static final LruCache<String, Long> misses = new LruCache<>(256);
    private static final HashMap<String, Long> cooldown = new HashMap<>();
    private static final long MB = 1024L * 1024;
    private static final class Http {
        static final OkHttpClient client = new OkHttpClient.Builder()
                .followRedirects(false).retryOnConnectionFailure(false)
                .connectTimeout(4, TimeUnit.SECONDS).readTimeout(6, TimeUnit.SECONDS)
                .callTimeout(15, TimeUnit.SECONDS).build();
    }

    private static MotionCache cache() {
        return new MotionCache(new File(ApplicationLoader.applicationContext.getCacheDir(), "player_motion"));
    }

    static int limit() {
        return Math.max(32, Math.min(512, AppearanceConfig.motionLimit.Int()));
    }

    static void usage(boolean clear, Consumer<Long> callback) {
        queue.postRunnable(() -> {
            if (clear) misses.evictAll();
            long size = cache().trim(clear ? 0 : limit() * MB);
            AndroidUtilities.runOnUIThread(() -> callback.accept(size));
        });
    }

    private volatile boolean stopped;
    private volatile Call call;
    private final String key;
    private final boolean wifi;
    private long deadline;

    MotionLoader(MotionCatalog.Track track, int source, boolean wifi, Consumer<File> ready) {
        key = Utilities.MD5(track.key(source));
        this.wifi = wifi;
        queue.postRunnable(() -> {
            if (stopped) return;
            File file = cache().lookup(key);
            if (file == null) {
                deadline = System.currentTimeMillis() + 25000;
                Long until = misses.get(key);
                if (cancelled() || until != null && until > System.currentTimeMillis()) return;
                try {
                    if (!MotionCatalog.resolve(track, source, this)) {
                        if (!cancelled()) misses.put(key, System.currentTimeMillis() + 6 * 3600000L);
                        return;
                    }
                    file = cache().lookup(key);
                } catch (IOException e) {
                    if (!cancelled()) misses.put(key, System.currentTimeMillis() + 60000);
                    return;
                }
            }
            File result = file;
            if (result != null && !stopped) AndroidUtilities.runOnUIThread(() -> {
                if (!stopped) ready.accept(result);
            });
        });
    }

    void cancel() {
        stopped = true;
        Call active = call;
        if (active != null) active.cancel();
    }

    void broken() {
        cancel();
        queue.postRunnable(() -> {
            cache().file(key).delete();
            misses.put(key, System.currentTimeMillis() + 60000);
        });
    }

    public boolean cancelled() {
        return stopped || System.currentTimeMillis() > deadline || wifi && !ApplicationLoader.isConnectedToWiFi();
    }

    private void copy(String url, OutputStream output, long max) throws IOException {
        String host = URI.create(url).getHost();
        Long until = cooldown.get(host);
        if (cancelled() || until != null && until > System.currentTimeMillis()) throw new IOException();
        call = Http.client.newCall(new Request.Builder().url(url).build());
        if (stopped) throw new IOException();
        try (Response response = call.execute()) {
            if (response.code() == 429 || response.code() == 503) {
                long seconds = 90;
                try {
                    seconds = Long.parseLong(response.header("Retry-After", "90"));
                } catch (NumberFormatException ignored) {}
                cooldown.put(host, System.currentTimeMillis() + Math.max(60, Math.min(seconds, 86400)) * 1000);
            }
            if (!response.isSuccessful() || response.body() == null || response.body().contentLength() > max) throw new IOException();
            InputStream in = response.body().byteStream();
            byte[] buf = new byte[32768];
            long checkAt = 0;
            for (int n; (n = in.read(buf)) != -1;) {
                if (System.currentTimeMillis() >= checkAt) {
                    if (cancelled()) throw new IOException();
                    checkAt = System.currentTimeMillis() + 250;
                }
                max -= n;
                if (stopped || max < 0) throw new IOException();
                output.write(buf, 0, n);
            }
        } finally {
            call = null;
        }
    }

    public String read(String url) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        copy(url, bytes, 2 * MB);
        return bytes.toString("UTF-8");
    }

    public boolean download(String url) throws IOException {
        MotionCache cache = cache();
        cache.directory.mkdirs();
        File temp = File.createTempFile("motion", ".part", cache.directory);
        try {
            try (FileOutputStream stream = new FileOutputStream(temp)) {
                copy(url, stream, 28 * MB);
            }
            try (java.io.RandomAccessFile input = new java.io.RandomAccessFile(temp, "r")) {
                input.seek(4);
                if (input.readInt() != 0x66747970 || cancelled()) return false;
            }
            cache.commit(temp, key, limit() * MB);
            return true;
        } finally {
            temp.delete();
        }
    }
}
