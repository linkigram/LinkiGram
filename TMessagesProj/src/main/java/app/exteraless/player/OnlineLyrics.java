package app.exteraless.player;

import android.os.SystemClock;
import android.text.TextUtils;
import android.util.AtomicFile;
import android.util.Base64;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;

import app.exteraless.appearance.AppearanceConfig;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class OnlineLyrics {

    public static final int OK = 0;
    public static final int NOT_FOUND = 1;
    public static final int ERROR = 2;
    public static final int PARTIAL = 3;
    public static final int SEARCHING = 4;

    public interface Callback {
        void onResult(List<Lyrics> sources, int status);
    }

    public static final class Query {
        public final String artist;
        public final String title;
        final String originalTitle;
        public final String album;
        public final int duration;

        public Query(String artist, String title, String album, int duration) {
            String a = clean(artist);
            String t = clean(title);
            if (t != null) {
                t = AUDIO_EXT.matcher(t).replaceFirst("").replace('_', ' ').trim();
            }
            if (TextUtils.isEmpty(a) && t != null) {
                int dash = t.indexOf(" - ");
                if (dash > 0) {
                    a = t.substring(0, dash).trim();
                    t = t.substring(dash + 3).trim();
                }
            }
            this.artist = a;
            this.originalTitle = t;
            this.title = stripDecorations(t);
            this.album = clean(album);
            this.duration = duration;
        }

        public String key() {
            return legacyKey() + "\u0001" + keyPart(originalTitle) + "\u0001" + keyPart(album);
        }

        private static String keyPart(String value) {
            return value == null ? "" : value.toLowerCase(Locale.ROOT);
        }

        public String legacyKey() {
            return (artist == null ? "" : artist.toLowerCase(Locale.ROOT)) + "\u0001" + (title == null ? "" : title.toLowerCase(Locale.ROOT)) + "\u0001" + duration;
        }

        public boolean valid() {
            return !TextUtils.isEmpty(title);
        }
    }

    private static final class Found {
        final Lyrics lyrics;
        final List<Lyrics> sources;
        final boolean partial;

        Found(Lyrics lyrics) {
            this(Collections.singletonList(lyrics));
        }

        Found(List<Lyrics> sources) {
            this(sources, false);
        }

        Found(List<Lyrics> sources, boolean partial) {
            this.sources = sources;
            this.partial = partial;
            lyrics = sources.get(0);
        }
    }

    private interface Source {
        Found request(Query query) throws Exception;
    }

    private static final class HttpStatus extends IOException {
        final int code;

        HttpStatus(int code, String url) {
            super("lyrics http " + code + " " + url);
            this.code = code;
        }
    }

    private static final String LRCLIB = "https://lrclib.net/api/";
    private static final String LRCMUX = "https://api.lrcmux.dev/get";
    private static final String BETTER_LYRICS = "https://lyrics-api.boidu.dev/getLyrics";
    private static final String PAXSENIX = "https://lyrics.paxsenix.org/apple-music/lyrics";
    private static final String BINIMUM = "https://lyrics-api.binimum.org/";
    private static final String LYRICS_PLUS = "https://lyricsplus.binimum.org/v2/lyrics/get";
    private static final String APPLE_WEB = "https://beta.music.apple.com";
    private static final String APPLE_SEARCH = "https://amp-api.music.apple.com/v1/catalog/us/search";
    private static final String BROWSER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36";
    private static final String LIRIQO = "https://api.liriqo-alfarrizi.my.id/v1/lyrics";
    private static final String LIRIQO_PROVIDER = "LiriQo · ";
    private static final long MAX_TIMING_MS = 86_400_000L;
    private static final String NETEASE = "https://music.163.com/api/";
    private static final String QQ_SEARCH = "https://c.y.qq.com/soso/fcgi-bin/search_for_qq_cp";
    private static final String QQ_LYRIC = "https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg";
    private static final String KUGOU_SEARCH = "https://krcs.kugou.com/search";
    private static final String KUGOU_DOWNLOAD = "https://lyrics.kugou.com/download";
    private static final String LRC_RED_SEARCH = "https://lrc.red/search.json?q=";
    private static final String LRC_RED_TRACK = "https://lrc.red/s/";
    private static final String UNISON = "https://unison.betterlyrics.org/lyrics";
    private static final String NETEASE_NAME = "NetEase";
    private static final String QQ_NAME = "QQ Music";
    private static final String KUGOU_NAME = "Kugou";
    private static final String LRC_RED_NAME = "LRC.RED";
    private static final String UNISON_NAME = "Unison";
    private static final String LRCLIB_NAME = "LRCLIB";
    private static final int CACHE_VERSION = 14;
    private static final int MIN_PROVIDER_FILTER_VERSION = 3;
    private static final int MAX_BODY = 2 * 1024 * 1024;
    private static final int MAX_SCRIPT = 8 * 1024 * 1024;
    private static final int MAX_APPLE_CANDIDATES = 2;
    private static final int LATE_LYRICS_SECONDS = 5;
    private static final long RESOLVE_TIMEOUT_MS = 12_000;
    private static final Pattern APPLE_SCRIPT = Pattern.compile("/assets/index~[^/\"']+\\.js");
    private static final Pattern JWT = Pattern.compile("eyJ[A-Za-z0-9_=-]+\\.[A-Za-z0-9_=-]+\\.[A-Za-z0-9_=-]+");
    private static final Pattern PARENTHESES = Pattern.compile("\\s*[(\\[][^)\\]]*[)\\]]");
    private static final Source[] SOURCES = {
            OnlineLyrics::requestBetterLyrics,
            OnlineLyrics::requestPaxsenix,
            OnlineLyrics::requestLrclib,
            OnlineLyrics::requestLrcmux,
            OnlineLyrics::requestBinimum,
            OnlineLyrics::requestLyricsPlus,
            OnlineLyrics::requestLrcRed,
            OnlineLyrics::requestUnison,
            OnlineLyrics::requestNetease,
            OnlineLyrics::requestQq,
            OnlineLyrics::requestKugou,
            OnlineLyrics::requestLiriqo,
            OnlineLyrics::requestLrcmuxAlternatives,
    };
    private static final int MAX_CONCURRENT_SOURCES = 6;
    private static final int LRCLIB_INDEX = 2;
    private static final int LRCMUX_INDEX = 3;
    private static final ExecutorService workers = createWorkers();
    private static final int MAX_DURATION_DIFF = 3;
    private static final int MAX_FALLBACK_DURATION_DIFF = 5;
    private static final int ALIGN_WINDOW = 4;
    private static final float MIN_ALIGNED = 0.9f;
    private static final Pattern NOT_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern AUDIO_EXT = Pattern.compile("\\.(mp3|m4a|flac|ogg|oga|opus|wav|aac|alac|wma)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern DECORATION = Pattern.compile("\\s*[(\\[][^)\\]]*(official|lyric|video|audio|visualizer|remaster|hq|hd)[^)\\]]*[)\\]]", Pattern.CASE_INSENSITIVE);
    private static final DispatchQueue queue = new DispatchQueue("lyrics");
    private static final DispatchQueue lookupQueue = new DispatchQueue("lyrics-lookup");
    private static final int MAX_ARTWORK_SIZE = 1200;
    private static final int ARTWORK_NO_ARTIST_DURATION_DIFF = 3;
    private static final int ATTEMPTS = 3;
    private static final long[] RETRY_DELAYS = {700, 2000};
    private static final long MAX_RETRY_AFTER = 5000;
    private static final LruCache<String, Results> memory = new LruCache<>(24);
    private static final long FULL_TTL_MS = 15 * 60_000L;
    private static final long PARTIAL_TTL_MS = 2 * 60_000L;

    private static final class Results {
        final List<Lyrics> sources;
        final int status;
        final long savedAt;

        Results(List<Lyrics> sources, int status, long savedAt) {
            this.sources = Collections.unmodifiableList(new ArrayList<>(sources));
            this.status = status;
            this.savedAt = savedAt;
        }

        boolean fresh() {
            long age = System.currentTimeMillis() - savedAt;
            return age >= 0 && age < (status == OK ? FULL_TTL_MS : PARTIAL_TTL_MS);
        }
    }
    private static volatile String appleToken;

    private OnlineLyrics() {
    }

    private static String clean(String s) {
        if (s == null) {
            return null;
        }
        s = s.trim();
        return s.isEmpty() ? null : s;
    }

    private static String stripDecorations(String s) {
        if (s == null) {
            return null;
        }
        String out = DECORATION.matcher(s).replaceAll("").trim();
        return out.isEmpty() ? s : out;
    }

    public static void loadCached(Query query, Callback callback) {
        String key = query.key();
        Results hit = memory.get(key);
        if (hit != null && hit.fresh()) {
            callback.onResult(hit.sources, hit.status);
            return;
        }
        queue.postRunnable(() -> {
            Results disk = readCached(query);
            AndroidUtilities.runOnUIThread(() -> {
                if (disk != null && disk.fresh()) {
                    memory.put(key, disk);
                }
                callback.onResult(disk == null ? Collections.emptyList() : disk.sources, disk == null ? NOT_FOUND : disk.status);
            });
        });
    }

    public static Runnable fetch(Query query, boolean refresh, Callback callback) {
        AtomicBoolean cancelled = new AtomicBoolean();
        Runnable task = () -> {
            if (cancelled.get()) return;
            if (!AppearanceConfig.lrclibAllowed.Bool()) {
                AndroidUtilities.runOnUIThread(() -> callback.onResult(Collections.emptyList(), NOT_FOUND));
                return;
            }
            String key = query.key();
            Results result = refresh ? null : memory.get(key);
            if (result == null || !result.fresh()) {
                result = resolve(query, preview -> deliver(callback, preview, cancelled), cancelled);
                if (cancelled.get()) return;
                ArrayList<Lyrics> cacheable = new ArrayList<>(result.sources);
                cacheable.removeIf(lyrics -> !canCache(lyrics));
                if (!cacheable.isEmpty() && AppearanceConfig.lrclibAllowed.Bool()) {
                    Results entry = new Results(cacheable, cacheable.size() == result.sources.size() ? result.status : PARTIAL, result.savedAt);
                    memory.put(key, entry);
                    queue.postRunnable(() -> writeDisk(key, entry));
                }
            }
            deliver(callback, result, cancelled);
        };
        lookupQueue.postRunnable(task);
        return () -> {
            cancelled.set(true);
            lookupQueue.cancelRunnable(task);
        };
    }

    private static void deliver(Callback callback, Results result, AtomicBoolean cancelled) {
        AndroidUtilities.runOnUIThread(() -> {
            if (!cancelled.get() && AppearanceConfig.lrclibAllowed.Bool()) callback.onResult(result.sources, result.status);
        });
    }

    private static boolean canCache(Lyrics lyrics) {
        return lyrics.provider == null || !lyrics.provider.startsWith(LIRIQO_PROVIDER);
    }

    private static ExecutorService createWorkers() {
        AtomicInteger counter = new AtomicInteger();
        ThreadPoolExecutor executor = new ThreadPoolExecutor(MAX_CONCURRENT_SOURCES, MAX_CONCURRENT_SOURCES, 30, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(), runnable -> {
                    Thread thread = new Thread(runnable, "lyrics-" + counter.incrementAndGet());
                    thread.setDaemon(true);
                    return thread;
                });
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    private static final class ProviderResult {
        final int index;
        final Found result;
        final boolean failed;

        ProviderResult(int index, Found result, boolean failed) {
            this.index = index;
            this.result = result;
            this.failed = failed;
        }
    }

    private static Results resolve(Query query, Consumer<Results> preview, AtomicBoolean cancelled) {
        ExecutorCompletionService<ProviderResult> completed = new ExecutorCompletionService<>(workers);
        ArrayList<Future<ProviderResult>> tasks = new ArrayList<>(SOURCES.length);
        try {
            for (int i = 0; i < SOURCES.length; i++) {
                int index = i;
                tasks.add(completed.submit(() -> {
                    try {
                        Found result = SOURCES[index].request(query);
                        return new ProviderResult(index, result, result != null && result.partial);
                    } catch (Exception e) {
                        if (BuildVars.LOGS_ENABLED) FileLog.d("lyrics source " + index + ": " + e);
                        return new ProviderResult(index, null, true);
                    }
                }));
            }
            return collect(query, completed, preview, tasks.size(), cancelled);
        } finally {
            for (Future<ProviderResult> task : tasks) {
                if (!task.isDone()) task.cancel(true);
            }
        }
    }

    private static Results collect(Query query, ExecutorCompletionService<ProviderResult> completed,
                                   Consumer<Results> preview, int count, AtomicBoolean cancelled) {
        Found[] found = new Found[count];
        long deadline = SystemClock.elapsedRealtime() + RESOLVE_TIMEOUT_MS;
        boolean partial = false;
        boolean previewSent = false;
        int received = 0;
        while (received < count && !cancelled.get()) {
            try {
                long remaining = Math.max(0, deadline - SystemClock.elapsedRealtime());
                Future<ProviderResult> task = completed.poll(Math.min(250, remaining), TimeUnit.MILLISECONDS);
                if (task == null) {
                    if (remaining == 0) {
                        partial = true;
                        break;
                    }
                    continue;
                }
                received++;
                ProviderResult outcome = task.get();
                partial |= outcome.failed;
                found[outcome.index] = outcome.result;
                if (!previewSent && received < count && outcome.result != null) {
                    List<Lyrics> candidates = rankCandidates(query, found);
                    if (!candidates.isEmpty()) {
                        preview.accept(new Results(candidates, SEARCHING, System.currentTimeMillis()));
                        previewSent = true;
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                partial = true;
                break;
            } catch (java.util.concurrent.ExecutionException e) {
                partial = true;
                FileLog.e(e);
            }
        }
        List<Lyrics> candidates = rankCandidates(query, found);
        int status = candidates.isEmpty() ? (partial ? ERROR : NOT_FOUND) : (partial ? PARTIAL : OK);
        return new Results(candidates, status, System.currentTimeMillis());
    }

    private static List<Lyrics> rankCandidates(Query query, Found[] found) {
        ArrayList<Lyrics> candidates = new ArrayList<>();
        Lyrics timed = null;
        Lyrics plain = null;
        for (int i = 0; i < found.length; i++) {
            Found result = found[i];
            if (result == null) continue;
            for (Lyrics lyrics : result.sources) {
                if (!fits(query, lyrics)) continue;
                candidates.add(lyrics);
                if (i == LRCLIB_INDEX) plain = lyrics;
                if (i == LRCMUX_INDEX) timed = lyrics;
            }
        }
        candidates.sort((left, right) -> Integer.compare(rank(right), rank(left)));
        if (timed != null && !candidates.isEmpty() && candidates.get(0) == timed && timed.synced
                && !timed.wordSynced && plain != null && !plain.synced && !plain.instrumental) {
            Lyrics punctuated = punctuate(timed, plain);
            if (punctuated != null) candidates.set(0, punctuated);
        }
        HashSet<String> presented = new HashSet<>();
        candidates.removeIf(lyrics -> !presented.add(lyrics.choiceId()));
        return candidates;
    }

    private static int rank(Lyrics lyrics) {
        if (lyrics.wordSynced) {
            return 3;
        }
        return lyrics.synced || lyrics.instrumental ? 2 : 1;
    }

    private static boolean fits(Query q, Lyrics lyrics) {
        if (q.duration <= 0 || !lyrics.synced || lyrics.lines.isEmpty()) {
            return true;
        }
        return lyrics.lines.get(lyrics.lines.size() - 1).time / 1000 <= q.duration + LATE_LYRICS_SECONDS;
    }

    private static String titleKey(String title) {
        return wordKey(PARENTHESES.matcher(title).replaceAll(""));
    }

    private static boolean sameTrack(Query q, String title, String artist, int seconds) {
        if (TextUtils.isEmpty(title) || TextUtils.isEmpty(artist) || TextUtils.isEmpty(q.artist)) {
            return false;
        }
        if (q.duration > 0 && seconds > 0 && Math.abs(q.duration - seconds) > MAX_FALLBACK_DURATION_DIFF) {
            return false;
        }
        String wanted = titleKey(q.title);
        String actual = titleKey(title);
        if (wanted.isEmpty() || actual.isEmpty() || !wanted.contains(actual) && !actual.contains(wanted)) {
            return false;
        }
        String wantedArtist = wordKey(q.artist);
        String actualArtist = wordKey(artist);
        return !wantedArtist.isEmpty() && !actualArtist.isEmpty() && (wantedArtist.contains(actualArtist) || actualArtist.contains(wantedArtist));
    }

    private static Found foundOrNull(Lyrics lyrics) {
        return lyrics == null ? null : new Found(lyrics);
    }

    private static Found requestBetterLyrics(Query q) throws Exception {
        if (TextUtils.isEmpty(q.artist)) {
            return null;
        }
        StringBuilder url = new StringBuilder(BETTER_LYRICS).append("?s=").append(enc(q.title)).append("&a=").append(enc(q.artist));
        if (q.duration > 0) {
            url.append("&d=").append(q.duration);
        }
        if (!TextUtils.isEmpty(q.album)) {
            url.append("&al=").append(enc(q.album));
        }
        String body = fetchOnce(url.toString(), MAX_BODY, "application/json", null);
        if (body == null) {
            return null;
        }
        return foundOrNull(LyricsFormats.parseTtml(optString(new JSONObject(body), "ttml"), Lyrics.SOURCE_ONLINE, "Better Lyrics"));
    }

    private static Found requestPaxsenix(Query q) throws Exception {
        if (TextUtils.isEmpty(q.artist)) {
            return null;
        }
        JSONArray songs = searchApple(PARENTHESES.matcher(q.title).replaceAll("") + " " + q.artist);
        Found best = null;
        int tried = 0;
        for (int i = 0; songs != null && i < songs.length() && tried < MAX_APPLE_CANDIDATES; i++) {
            JSONObject song = songs.optJSONObject(i);
            JSONObject attributes = song != null ? song.optJSONObject("attributes") : null;
            if (attributes == null || !sameTrack(q, attributes.optString("name"), attributes.optString("artistName"), (int) (attributes.optLong("durationInMillis") / 1000))) {
                continue;
            }
            tried++;
            String body = fetchOnce(PAXSENIX + "?id=" + enc(song.optString("id")), MAX_BODY, "application/json", null);
            Found found = body == null ? null : fromPaxsenix(new JSONObject(body));
            if (found != null && (best == null || rank(found.lyrics) > rank(best.lyrics))) {
                best = found;
            }
            if (best != null && best.lyrics.wordSynced) {
                break;
            }
        }
        return best;
    }

    private static Found fromPaxsenix(JSONObject o) throws Exception {
        String provider = "Apple Music · Paxsenix";
        Lyrics ttml = LyricsFormats.parseTtml(optString(o, "ttmlContent"), Lyrics.SOURCE_ONLINE, provider);
        if (ttml != null) {
            return new Found(ttml);
        }
        Lyrics enhanced = Lyrics.parse(optString(o, "elrc"), Lyrics.SOURCE_ONLINE, provider);
        if (enhanced != null) {
            return new Found(enhanced);
        }
        JSONArray content = o.optJSONArray("content");
        if ("Syllable".equalsIgnoreCase(o.optString("type")) && content != null) {
            ArrayList<Lyrics.Line> lines = new ArrayList<>(content.length());
            for (int i = 0; i < content.length(); i++) {
                JSONObject line = content.optJSONObject(i);
                JSONArray parts = line != null ? line.optJSONArray("text") : null;
                if (parts == null || line.optBoolean("background", false)) {
                    continue;
                }
                Lyrics.LineBuilder builder = new Lyrics.LineBuilder();
                for (int j = 0; j < parts.length(); j++) {
                    JSONObject part = parts.optJSONObject(j);
                    if (part == null) {
                        continue;
                    }
                    builder.add(part.optString("text"), part.optLong("timestamp"), part.optLong("endtime"));
                    if (!part.optBoolean("part", false)) {
                        builder.space();
                    }
                }
                lines.add(builder.build(line.optLong("timestamp")));
            }
            if (Lyrics.hasTiming(lines)) {
                return foundOrNull(Lyrics.fromTimed(lines, Lyrics.SOURCE_ONLINE, provider));
            }
        }
        return foundOrNull(Lyrics.parse(optString(o, "plain"), Lyrics.SOURCE_ONLINE, provider));
    }

    static String findArtwork(Query q) throws Exception {
        JSONArray songs = searchApple(TextUtils.isEmpty(q.artist) ? q.title : q.artist + " " + q.title);
        for (int i = 0; songs != null && i < songs.length(); i++) {
            JSONObject song = songs.optJSONObject(i);
            JSONObject attributes = song != null ? song.optJSONObject("attributes") : null;
            if (attributes == null || !sameArtworkTrack(q, attributes.optString("name"), attributes.optString("artistName"),
                    (int) (attributes.optLong("durationInMillis") / 1000))) {
                continue;
            }
            JSONObject artwork = attributes.optJSONObject("artwork");
            String url = artwork != null ? artwork.optString("url") : "";
            if (url.startsWith("https://")) {
                int size = Math.max(1, Math.min(MAX_ARTWORK_SIZE, Math.min(artwork.optInt("width", MAX_ARTWORK_SIZE), artwork.optInt("height", MAX_ARTWORK_SIZE))));
                return url.replace("{w}", String.valueOf(size)).replace("{h}", String.valueOf(size)).replace("{f}", "jpg");
            }
        }
        return null;
    }

    private static boolean sameArtworkTrack(Query q, String title, String artist, int seconds) {
        if (!TextUtils.isEmpty(q.artist)) {
            return sameTrack(q, title, artist, seconds);
        }
        return q.duration > 0 && seconds > 0 && Math.abs(q.duration - seconds) <= ARTWORK_NO_ARTIST_DURATION_DIFF
                && !TextUtils.isEmpty(title) && titleKey(q.title).equals(titleKey(title));
    }

    private static JSONArray searchApple(String term) throws Exception {
        String url = APPLE_SEARCH + "?term=" + enc(term) + "&types=songs&limit=10&l=en-US&platform=web";
        String body;
        try {
            body = appleGet(url, appleToken(false));
        } catch (HttpStatus e) {
            if (e.code != 401) {
                throw e;
            }
            body = appleGet(url, appleToken(true));
        }
        if (body == null) {
            return null;
        }
        JSONObject results = new JSONObject(body).optJSONObject("results");
        JSONObject songs = results != null ? results.optJSONObject("songs") : null;
        return songs != null ? songs.optJSONArray("data") : null;
    }

    private static String appleGet(String url, String token) throws Exception {
        HttpURLConnection connection = openConnection(url, "application/json", BROWSER_AGENT);
        try {
            connection.setRequestProperty("Authorization", "Bearer " + token);
            connection.setRequestProperty("Origin", "https://music.apple.com");
            connection.setRequestProperty("Referer", "https://music.apple.com/");
            return readResponse(connection, url, MAX_BODY);
        } finally {
            connection.disconnect();
        }
    }

    private static File appleTokenFile() {
        File dir = new File(ApplicationLoader.applicationContext.getCacheDir(), "lrclib");
        return dir.exists() || dir.mkdirs() ? new File(dir, "apple_token") : null;
    }

    private static String appleToken(boolean refresh) throws Exception {
        File file = appleTokenFile();
        if (!refresh) {
            if (appleToken != null) {
                return appleToken;
            }
            if (file != null && file.exists()) {
                try (FileInputStream in = new FileInputStream(file)) {
                    String saved = readLimited(in, MAX_BODY).trim();
                    if (!saved.isEmpty()) {
                        appleToken = saved;
                        return saved;
                    }
                }
            }
        }
        String page = fetchOnce(APPLE_WEB, MAX_BODY, "text/html", BROWSER_AGENT);
        Matcher script = page == null ? null : APPLE_SCRIPT.matcher(page);
        if (script == null || !script.find()) {
            throw new IOException("lyrics: apple script not found");
        }
        String code = fetchOnce(APPLE_WEB + script.group(), MAX_SCRIPT, "*/*", BROWSER_AGENT);
        Matcher jwt = code == null ? null : JWT.matcher(code);
        if (jwt == null || !jwt.find()) {
            throw new IOException("lyrics: apple token not found");
        }
        String token = jwt.group();
        appleToken = token;
        if (file != null) {
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(token.getBytes(StandardCharsets.UTF_8));
            }
        }
        return token;
    }

    private static Found requestBinimum(Query q) throws Exception {
        if (TextUtils.isEmpty(q.artist)) {
            return null;
        }
        StringBuilder url = new StringBuilder(BINIMUM).append("?track=").append(enc(q.title)).append("&artist=").append(enc(q.artist));
        if (!TextUtils.isEmpty(q.album)) {
            url.append("&album=").append(enc(q.album));
        }
        if (q.duration > 0) {
            url.append("&duration=").append(q.duration);
        }
        String body = fetchOnce(url.toString(), MAX_BODY, "application/json", null);
        JSONArray results = body == null ? null : new JSONObject(body).optJSONArray("results");
        if (results == null) {
            return null;
        }
        String wordUrl = null;
        String lineUrl = null;
        for (int i = 0; i < results.length(); i++) {
            JSONObject result = results.optJSONObject(i);
            String link = result != null ? optString(result, "lyricsUrl") : null;
            if (link == null || !link.startsWith("https://") || !sameTrack(q, result.optString("track_name"), result.optString("artist_name"), result.optInt("duration"))) {
                continue;
            }
            String timing = result.optString("timing_type");
            if (wordUrl == null && "word".equalsIgnoreCase(timing)) {
                wordUrl = link;
            } else if (lineUrl == null && "line".equalsIgnoreCase(timing)) {
                lineUrl = link;
            }
        }
        String link = wordUrl != null ? wordUrl : lineUrl;
        if (link == null) {
            return null;
        }
        String ttml = fetchOnce(link, MAX_BODY, "application/ttml+xml", null);
        return ttml == null ? null : foundOrNull(LyricsFormats.parseTtml(ttml, Lyrics.SOURCE_ONLINE, "Binimum"));
    }

    private static Found requestLyricsPlus(Query q) throws Exception {
        if (TextUtils.isEmpty(q.artist)) {
            return null;
        }
        StringBuilder url = new StringBuilder(LYRICS_PLUS).append("?title=").append(enc(q.title)).append("&artist=").append(enc(q.artist));
        if (q.duration > 0) {
            url.append("&duration=").append(q.duration);
        }
        if (!TextUtils.isEmpty(q.album)) {
            url.append("&album=").append(enc(q.album));
        }
        String body = fetchOnce(url.toString(), MAX_BODY, "application/json", null);
        if (body == null) {
            return null;
        }
        JSONObject o = new JSONObject(body);
        JSONArray rows = o.optJSONArray("lyrics");
        String type = o.optString("type");
        boolean words = "Word".equalsIgnoreCase(type);
        if (rows == null || !words && !"Line".equalsIgnoreCase(type)) {
            return null;
        }
        ArrayList<Lyrics.Line> lines = new ArrayList<>(rows.length());
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) {
                continue;
            }
            long time = row.optLong("time");
            JSONArray syllables = words ? row.optJSONArray("syllabus") : null;
            Lyrics.LineBuilder builder = new Lyrics.LineBuilder();
            for (int j = 0; syllables != null && j < syllables.length(); j++) {
                JSONObject syllable = syllables.optJSONObject(j);
                if (syllable != null && !syllable.optBoolean("isBackground", false)) {
                    long start = syllable.optLong("time");
                    builder.add(syllable.optString("text"), start, start + syllable.optLong("duration"));
                }
            }
            if (builder.hasWords()) {
                lines.add(builder.build(time));
            } else if (!words) {
                lines.add(new Lyrics.Line(time, row.optString("text").trim()));
            }
        }
        return Lyrics.hasTiming(lines) ? foundOrNull(Lyrics.fromTimed(lines, Lyrics.SOURCE_ONLINE, "LyricsPlus")) : null;
    }

    private static Found requestLrclib(Query q) throws Exception {
        if (!TextUtils.isEmpty(q.artist)) {
            StringBuilder url = new StringBuilder(LRCLIB).append("get?artist_name=").append(enc(q.artist))
                    .append("&track_name=").append(enc(q.title));
            if (!TextUtils.isEmpty(q.album)) {
                url.append("&album_name=").append(enc(q.album));
            }
            if (q.duration > 0) {
                url.append("&duration=").append(q.duration);
            }
            String body = get(url.toString());
            if (body != null) {
                Found found = fromLrclib(new JSONObject(body));
                if (found != null) {
                    return found;
                }
            }
        }
        StringBuilder url = new StringBuilder(LRCLIB).append("search?track_name=").append(enc(q.title));
        if (!TextUtils.isEmpty(q.artist)) {
            url.append("&artist_name=").append(enc(q.artist));
        }
        String body = get(url.toString());
        if (body == null) {
            return null;
        }
        JSONArray arr = new JSONArray(body);
        Found best = null;
        int bestScore = Integer.MIN_VALUE;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            Found found = o == null ? null : fromLrclib(o);
            if (found == null) {
                continue;
            }
            int score = found.lyrics.wordSynced ? 50 : found.lyrics.synced ? 40 : 0;
            if (q.duration > 0 && o.has("duration")) {
                int diff = (int) Math.abs(Math.round(o.optDouble("duration", 0)) - q.duration);
                score -= diff <= MAX_DURATION_DIFF ? diff : 20 + Math.min(diff, 60);
            }
            if (score > bestScore) {
                bestScore = score;
                best = found;
            }
        }
        return best;
    }

    private static String optString(JSONObject o, String name) {
        if (o == null || o.isNull(name)) {
            return null;
        }
        String s = o.optString(name, null);
        return TextUtils.isEmpty(s) ? null : s;
    }

    private static Found fromLrclib(JSONObject o) {
        if (o.optBoolean("instrumental", false)) {
            return new Found(Lyrics.instrumental(Lyrics.SOURCE_ONLINE, LRCLIB_NAME));
        }
        if (o.optBoolean("hasWordSync", false)) {
            try {
                Lyrics words = LyricsFormats.parseLyricsFile(optString(o, "lyricsfile"), Lyrics.SOURCE_ONLINE, LRCLIB_NAME);
                if (words != null && words.wordSynced) {
                    return new Found(words);
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
        Lyrics synced = Lyrics.parse(optString(o, "syncedLyrics"), Lyrics.SOURCE_ONLINE, LRCLIB_NAME);
        if (synced != null && synced.synced) {
            return new Found(synced);
        }
        Lyrics plain = Lyrics.parse(optString(o, "plainLyrics"), Lyrics.SOURCE_ONLINE, LRCLIB_NAME);
        if (plain != null) {
            return new Found(plain);
        }
        return synced != null ? new Found(synced) : null;
    }

    private static Found requestLrcmuxAlternatives(Query query) throws Exception {
        ArrayList<Lyrics> sources = new ArrayList<>();
        Exception failure = null;
        for (String id : new String[]{"deezer", "ytmusic", "kugou"}) {
            try {
                Found source = requestLrcmux(query, id);
                if (source != null) sources.add(source.lyrics);
            } catch (InterruptedException e) {
                throw e;
            } catch (Exception e) {
                failure = e;
                if (e instanceof HttpStatus && ((HttpStatus) e).code == 429) break;
            }
        }
        if (!sources.isEmpty()) return new Found(sources, failure != null);
        if (failure != null) throw failure;
        return null;
    }

    private static Found requestLrcmux(Query query) throws Exception {
        return requestLrcmux(query, null);
    }

    private static Found requestLrcmux(Query q, String selectedSource) throws Exception {
        StringBuilder url = new StringBuilder(LRCMUX).append("?title=").append(enc(q.originalTitle)).append("&level=word&format=json");
        if (selectedSource != null) url.append("&sources=").append(enc(selectedSource));
        if (!TextUtils.isEmpty(q.artist)) {
            url.append("&artist=").append(enc(q.artist));
        }
        if (!TextUtils.isEmpty(q.album)) {
            url.append("&album=").append(enc(q.album));
        }
        if (q.duration > 0) {
            url.append("&duration=").append(q.duration);
        }
        String body = get(url.toString());
        if (body == null) {
            return null;
        }
        JSONObject o = new JSONObject(body);
        JSONObject track = o.optJSONObject("track");
        JSONObject meta = o.optJSONObject("meta");
        if (q.duration > 0 && track != null) {
            int duration = track.optInt("duration", 0);
            if (duration > 0 && Math.abs(duration - q.duration) > MAX_FALLBACK_DURATION_DIFF) {
                return null;
            }
        }
        JSONObject source = meta != null ? meta.optJSONObject("source") : null;
        String id = optString(source, "id");
        if (selectedSource != null && !selectedSource.equalsIgnoreCase(id)) return null;
        String sourceName = optString(source, "name");
        if (sourceName == null) sourceName = id;
        String provider = sourceName != null ? "lrcmux · " + sourceName : "lrcmux";
        if (meta != null && meta.optBoolean("instrumental", false)) {
            return lrcmuxResult(Lyrics.instrumental(Lyrics.SOURCE_ONLINE, provider), source);
        }
        JSONArray lines = o.optJSONArray("lines");
        if (lines == null || lines.length() == 0) {
            return null;
        }
        boolean synced = meta != null && !"none".equals(meta.optString("level"));
        if (!synced) {
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < lines.length(); i++) {
                JSONObject line = lines.optJSONObject(i);
                if (line != null) {
                    text.append(line.optString("text", "")).append('\n');
                }
            }
            return lrcmuxResult(Lyrics.parse(text.toString(), Lyrics.SOURCE_ONLINE, provider), source);
        }
        ArrayList<Lyrics.Line> timed = new ArrayList<>(lines.length());
        for (int i = 0; i < lines.length(); i++) {
            JSONObject line = lines.optJSONObject(i);
            if (line == null) {
                continue;
            }
            long start = Math.max(0, line.optLong("start", 0));
            String text = line.optString("text", "").trim();
            JSONArray words = line.optJSONArray("words");
            if (words == null || words.length() == 0) {
                timed.add(new Lyrics.Line(start, text));
                continue;
            }
            Lyrics.LineBuilder builder = new Lyrics.LineBuilder();
            for (int j = 0; j < words.length(); j++) {
                JSONObject word = words.optJSONObject(j);
                if (word != null) {
                    builder.add(word.optString("text", ""), word.optLong("start", 0), word.optLong("end", 0));
                }
            }
            timed.add(builder.build(start));
        }
        return lrcmuxResult(Lyrics.fromTimed(timed, Lyrics.SOURCE_ONLINE, provider), source);
    }

    private static Found lrcmuxResult(Lyrics lyrics, JSONObject source) {
        if (lyrics == null) return null;
        lyrics.sourceId = optString(source, "id");
        lyrics.sourceUrl = optString(source, "url");
        return new Found(lyrics);
    }

    private static String wordKey(String word) {
        return NOT_WORD.matcher(word.toLowerCase(Locale.ROOT)).replaceAll("");
    }

    private static int firstLetter(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetter(s.charAt(i))) {
                return i;
            }
        }
        return -1;
    }

    private static String withCase(String token, String original) {
        int t = firstLetter(token);
        int o = firstLetter(original);
        if (t < 0 || o < 0) {
            return token;
        }
        boolean upper = Character.isUpperCase(original.charAt(o));
        char c = token.charAt(t);
        if (Character.isUpperCase(c) == upper) {
            return token;
        }
        return token.substring(0, t) + (upper ? Character.toUpperCase(c) : Character.toLowerCase(c)) + token.substring(t + 1);
    }

    private static void appendWord(StringBuilder sb, String word) {
        if (word.isEmpty()) {
            return;
        }
        if (sb.length() > 0) {
            sb.append(' ');
        }
        sb.append(word);
    }

    private static Lyrics punctuate(Lyrics timed, Lyrics plain) {
        ArrayList<String> tokens = new ArrayList<>();
        ArrayList<String> keys = new ArrayList<>();
        for (Lyrics.Line line : plain.lines) {
            for (String word : line.text.split("\\s+")) {
                String key = wordKey(word);
                if (!key.isEmpty()) {
                    tokens.add(word);
                    keys.add(key);
                }
            }
        }
        if (keys.isEmpty()) {
            return null;
        }
        int pos = 0;
        int total = 0;
        int matched = 0;
        ArrayList<Lyrics.Line> out = new ArrayList<>(timed.lines.size());
        for (Lyrics.Line line : timed.lines) {
            StringBuilder sb = new StringBuilder();
            for (String word : line.text.split("\\s+")) {
                String key = wordKey(word);
                if (key.isEmpty()) {
                    appendWord(sb, word);
                    continue;
                }
                total++;
                int hit = -1;
                for (int j = pos, end = Math.min(pos + ALIGN_WINDOW, keys.size()); j < end; j++) {
                    if (keys.get(j).equals(key)) {
                        hit = j;
                        break;
                    }
                }
                if (hit < 0) {
                    appendWord(sb, word);
                    continue;
                }
                matched++;
                appendWord(sb, withCase(tokens.get(hit), word));
                pos = hit + 1;
            }
            out.add(new Lyrics.Line(line.time, sb.toString()));
        }
        if (total == 0 || matched < total * MIN_ALIGNED) {
            return null;
        }
        Lyrics lyrics = Lyrics.synced(out, timed.source, timed.provider + " + " + LRCLIB_NAME);
        lyrics.sourceId = timed.sourceId;
        lyrics.sourceUrl = timed.sourceUrl;
        return lyrics;
    }

    private static Found requestLiriqo(Query query) throws Exception {
        if (TextUtils.isEmpty(query.artist) || query.duration <= 0) {
            return null;
        }
        JSONObject response = providerJson(LIRIQO + "?title=" + enc(query.originalTitle)
                + "&artist=" + enc(query.artist) + "&duration=" + query.duration, null);
        if (response.length() == 0) {
            return null;
        }
        List<Lyrics> candidates = parseLiriqo(response, query);
        return candidates.isEmpty() ? null : new Found(candidates);
    }

    private static ArrayList<Lyrics> parseLiriqo(JSONObject response, Query query) throws Exception {
        ArrayList<Lyrics> results = new ArrayList<>();
        if (!response.isNull("error")) throw new org.json.JSONException("LiriQo lookup error");
        JSONArray tracks = response.optJSONArray("tracks");
        JSONObject primary = response.optJSONObject("primary");
        if (tracks == null && primary == null) throw new org.json.JSONException("Missing LiriQo tracks");
        JSONObject metadata = response.optJSONObject("metadata");
        HashSet<String> seen = new HashSet<>();
        int count = tracks == null ? 0 : tracks.length();
        for (int i = 0; i <= count; i++) {
            JSONObject track = i == count ? primary : tracks.optJSONObject(i);
            if (track == null) continue;
            String id = optString(track, "provider");
            if (id == null || seen.contains(id)) continue;
            String name;
            switch (id) {
                case "apple_music_liriqo": name = "Apple Music"; break;
                case "lrclib": name = "LRCLIB"; break;
                default: continue;
            }
            JSONObject match = track.optJSONObject("metadata");
            if (match == null) match = track.has("title") || track.has("artist") || track.has("duration") ? track : metadata;
            if (match == null || match.optDouble("duration", 0) <= 0 ||
                    candidateScore(optString(match, "title"), optString(match, "artist"), match.optDouble("duration", 0), query) < 0) {
                continue;
            }
            String provider = LIRIQO_PROVIDER + name;
            JSONArray timed = track.optJSONArray("timed");
            String granularity = track.optString("syncLevel");
            boolean nativeWords = track.optBoolean("nativeWordTiming")
                    && ("word".equals(granularity) || "syllable".equals(granularity) || "character".equals(granularity));
            Lyrics lyrics = parseTimedLines(timed, !"plain".equals(granularity), nativeWords, provider);
            if (lyrics == null) lyrics = Lyrics.parse(optString(track, "plain"), Lyrics.SOURCE_ONLINE, provider);
            if (lyrics == null) continue;
            lyrics.sourceId = "apple_music_liriqo".equals(id) ? "apple_music" : "lrclib";
            lyrics.timing = lyrics.wordSynced ? granularity : null;
            lyrics.upstreamProvider = optString(track, "upstreamProvider");
            if (lyrics.upstreamProvider == null) lyrics.upstreamProvider = optString(track, "lyricsSource");
            lyrics.sourceUrl = "https://github.com/AlFarrizi-Studio/LiriQo";
            seen.add(id);
            results.add(lyrics);
        }
        return results;
    }

    private static Lyrics parseTimedLines(JSONArray rows, boolean synced, boolean nativeWords, String provider) {
        if (rows == null) return null;
        ArrayList<Lyrics.Line> lines = new ArrayList<>();
        StringBuilder plain = new StringBuilder();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) continue;
            String text = row.optString("text", "");
            if (text.trim().isEmpty() && !synced) {
                plain.append('\n');
                continue;
            }
            plain.append(text).append('\n');
            long start = row.optLong("start", -1);
            if (!synced || start < 0 || start > MAX_TIMING_MS) continue;
            long end = row.optLong("end", -1);
            if (end <= start || end > MAX_TIMING_MS) end = -1;
            ArrayList<Lyrics.Word> words = new ArrayList<>();
            JSONArray tokens = nativeWords ? row.optJSONArray("words") : null;
            int cursor = 0;
            long previous = start;
            if (tokens != null) for (int j = 0; j < tokens.length(); j++) {
                JSONObject token = tokens.optJSONObject(j);
                String word = token == null ? "" : token.optString("text", "");
                long time = token == null ? -1 : token.optLong("start", -1);
                long wordEnd = token == null ? -1 : token.optLong("end", -1);
                int offset = word.trim().isEmpty() ? -1 : text.indexOf(word, cursor);
                if (offset < 0 || time < previous || time > MAX_TIMING_MS || (end >= 0 && time >= end)
                        || (wordEnd != -1 && (wordEnd <= time || wordEnd > MAX_TIMING_MS || (end >= 0 && wordEnd > end)))) {
                    words.clear();
                    break;
                }
                words.add(new Lyrics.Word(time, wordEnd, offset, offset + word.length()));
                cursor = offset + word.length();
                previous = time;
            }
            lines.add(new Lyrics.Line(start, text, words));
        }
        return !lines.isEmpty() && lines.stream().anyMatch(line -> !line.text.trim().isEmpty())
                ? Lyrics.synced(lines, Lyrics.SOURCE_ONLINE, provider)
                : Lyrics.parse(plain.toString(), Lyrics.SOURCE_ONLINE, provider);
    }

    private static String artistNames(JSONArray artists) {
        if (artists == null) return null;
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < artists.length(); i++) {
            String name = optString(artists.optJSONObject(i), "name");
            if (name == null) continue;
            if (names.length() > 0) names.append(", ");
            names.append(name);
        }
        return names.toString();
    }

    private static Found requestNetease(Query q) throws Exception {
        if (TextUtils.isEmpty(q.title)) {
            return null;
        }
        String keyword = (TextUtils.isEmpty(q.artist) ? "" : q.artist + " ") + q.title;
        StringBuilder url = new StringBuilder(NETEASE).append("search/get?s=").append(enc(keyword))
                .append("&type=1&limit=12&offset=0");
        JSONObject o = providerJson(url.toString(), "https://music.163.com/");
        JSONObject result = o.optJSONObject("result");
        JSONArray songs = result == null ? null : result.optJSONArray("songs");
        if (songs == null || songs.length() == 0) {
            return null;
        }
        JSONObject best = null;
        int bestScore = -1;
        for (int i = 0; i < songs.length(); i++) {
            JSONObject s = songs.optJSONObject(i);
            if (s == null) {
                continue;
            }
            int score = candidateScore(optString(s, "name"), artistNames(s.optJSONArray("artists")), s.optLong("duration", 0) / 1000.0, q);
            if (score > bestScore) {
                bestScore = score;
                best = s;
            }
        }
        if (best == null) {
            return null;
        }
        long id = best.optLong("id", 0);
        if (id == 0) {
            return null;
        }
        int duration = (int) Math.round(best.optLong("duration", 0) / 1000.0);
        if (q.duration > 0 && duration > 0 && Math.abs(duration - q.duration) > MAX_FALLBACK_DURATION_DIFF) {
            return null;
        }
        JSONObject lo = providerJson(NETEASE + "song/lyric?id=" + id + "&lv=1&kv=1&tv=-1", "https://music.163.com/");
        JSONObject lrc = lo.optJSONObject("lrc");
        String text = lrc == null ? null : optString(lrc, "lyric");
        if (TextUtils.isEmpty(text)) {
            return null;
        }
        Lyrics lyrics = Lyrics.parse(text, Lyrics.SOURCE_ONLINE, NETEASE_NAME);
        return lyrics != null ? new Found(lyrics) : null;
    }

    private static Found requestQq(Query q) throws Exception {
        if (TextUtils.isEmpty(q.title)) {
            return null;
        }
        String keyword = (TextUtils.isEmpty(q.artist) ? "" : q.artist + " ") + q.title;
        StringBuilder url = new StringBuilder(QQ_SEARCH).append("?w=").append(enc(keyword))
                .append("&format=json&n=12&p=1&g_tk=5381");
        JSONObject o = providerJson(url.toString(), "https://y.qq.com/");
        JSONObject data = o.optJSONObject("data");
        JSONObject song = data == null ? null : data.optJSONObject("song");
        JSONArray list = song == null ? null : song.optJSONArray("list");
        if (list == null || list.length() == 0) {
            return null;
        }
        JSONObject best = null;
        int bestScore = -1;
        for (int i = 0; i < list.length(); i++) {
            JSONObject s = list.optJSONObject(i);
            if (s == null) {
                continue;
            }
            int score = candidateScore(optString(s, "songname"), artistNames(s.optJSONArray("singer")), s.optInt("interval", 0), q);
            if (score > bestScore) {
                bestScore = score;
                best = s;
            }
        }
        if (best == null) {
            return null;
        }
        int duration = best.optInt("interval", 0);
        if (q.duration > 0 && duration > 0 && Math.abs(duration - q.duration) > MAX_FALLBACK_DURATION_DIFF) {
            return null;
        }
        String mid = optString(best, "songmid");
        if (mid == null) {
            return null;
        }
        StringBuilder lyricUrl = new StringBuilder(QQ_LYRIC).append("?songmid=").append(enc(mid))
                .append("&format=json&nobase64=1&g_tk=5381");
        JSONObject lo = providerJson(lyricUrl.toString(), "https://y.qq.com/portal/player.html");
        String text = optString(lo, "lyric");
        if (TextUtils.isEmpty(text)) {
            return null;
        }
        Lyrics lyrics = Lyrics.parse(text, Lyrics.SOURCE_ONLINE, QQ_NAME);
        return lyrics != null ? new Found(lyrics) : null;
    }

    private static Found requestKugou(Query q) throws Exception {
        if (TextUtils.isEmpty(q.title)) {
            return null;
        }
        String keyword = (TextUtils.isEmpty(q.artist) ? "" : q.artist + " ") + q.title;
        StringBuilder url = new StringBuilder(KUGOU_SEARCH).append("?ver=1&man=yes&client=mobi&keyword=").append(enc(keyword));
        JSONObject o = providerJson(url.toString(), null);
        JSONArray candidates = o.optJSONArray("candidates");
        if (candidates == null || candidates.length() == 0) {
            return null;
        }
        JSONObject best = null;
        int bestScore = -1;
        for (int i = 0; i < candidates.length(); i++) {
            JSONObject c = candidates.optJSONObject(i);
            if (c == null) {
                continue;
            }
            long raw = c.optLong("duration", 0);
            int score = candidateScore(optString(c, "song"), optString(c, "singer"), raw > 10000 ? raw / 1000.0 : raw, q);
            if (score > bestScore) {
                bestScore = score;
                best = c;
            }
        }
        if (best == null) {
            return null;
        }
        long raw = best.optLong("duration", 0);
        int duration = raw > 10000 ? (int) Math.round(raw / 1000.0) : (int) raw;
        if (q.duration > 0 && duration > 0 && Math.abs(duration - q.duration) > MAX_FALLBACK_DURATION_DIFF) {
            return null;
        }
        Object id = best.opt("id");
        Object accesskey = best.opt("accesskey");
        if (id == null || accesskey == null) {
            return null;
        }
        StringBuilder download = new StringBuilder(KUGOU_DOWNLOAD).append("?ver=1&client=pc&id=").append(enc(String.valueOf(id)))
                .append("&accesskey=").append(enc(String.valueOf(accesskey))).append("&fmt=lrc&charset=utf8");
        JSONObject d = providerJson(download.toString(), null);
        String content = optString(d, "content");
        if (TextUtils.isEmpty(content)) {
            return null;
        }
        byte[] bytes;
        try {
            bytes = Base64.decode(content, Base64.DEFAULT);
        } catch (IllegalArgumentException e) {
            return null;
        }
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (text.trim().isEmpty()) {
            return null;
        }
        Lyrics lyrics = Lyrics.parse(text, Lyrics.SOURCE_ONLINE, KUGOU_NAME);
        return lyrics != null ? new Found(lyrics) : null;
    }

    private static Found requestLrcRed(Query q) throws Exception {
        if (TextUtils.isEmpty(q.title)) {
            return null;
        }
        String keyword = TextUtils.isEmpty(q.artist) ? q.title : q.artist + " " + q.title;
        String body = fetchProvider(LRC_RED_SEARCH + enc(keyword), "https://lrc.red/", "application/json");
        if (body == null) {
            return null;
        }
        JSONArray hits = new JSONObject(body).optJSONArray("hits");
        if (hits == null || hits.length() == 0) {
            return null;
        }
        String isrc = null;
        int bestScore = -1;
        for (int i = 0; i < hits.length(); i++) {
            JSONObject hit = hits.optJSONObject(i);
            if (hit == null) {
                continue;
            }
            int score = candidateScore(optString(hit, "title"), optString(hit, "artist"), hit.optDouble("duration", 0), q);
            if (score > bestScore) {
                bestScore = score;
                isrc = optString(hit, "isrc");
            }
        }
        if (isrc == null) {
            return null;
        }
        String ttml = fetchProvider(LRC_RED_TRACK + enc(isrc) + ".ttml", "https://lrc.red/", "application/ttml+xml, application/xml, text/xml, */*");
        if (ttml == null) {
            return null;
        }
        Lyrics lyrics = LyricsFormats.parseTtml(ttml, Lyrics.SOURCE_ONLINE, LRC_RED_NAME);
        if (lyrics != null) lyrics.sourceUrl = "https://lrc.red/";
        return lyrics != null ? new Found(lyrics) : null;
    }

    private static Found requestUnison(Query q) throws Exception {
        if (TextUtils.isEmpty(q.title) || TextUtils.isEmpty(q.artist)) {
            return null;
        }
        StringBuilder url = new StringBuilder(UNISON).append("?song=").append(enc(q.title))
                .append("&artist=").append(enc(q.artist));
        if (!TextUtils.isEmpty(q.album)) {
            url.append("&album=").append(enc(q.album));
        }
        String body = fetchProvider(url.toString(), "https://unison.betterlyrics.org/", "application/json");
        if (body == null) {
            return null;
        }
        JSONObject o = new JSONObject(body);
        JSONObject data = o.optJSONObject("data");
        if (!o.optBoolean("success", false) || data == null) {
            return null;
        }
        if (candidateScore(optString(data, "song"), optString(data, "artist"), 0, q) < 0) {
            return null;
        }
        String text = optString(data, "lyrics");
        if (text == null) {
            return null;
        }
        Lyrics lyrics = Lyrics.parse(text, Lyrics.SOURCE_ONLINE, UNISON_NAME);
        return lyrics != null ? new Found(lyrics) : null;
    }

    /** Higher is a better match; negative means the candidate is a different song. */
    private static int candidateScore(String title, String artist, double duration, Query q) {
        String candidateTitle = normalize(stripDecorations(title));
        String queryTitle = normalize(q.title);
        if (candidateTitle.isEmpty() || !candidateTitle.equals(queryTitle) ||
                !versionTags(title).equals(versionTags(q.originalTitle))) return -1;
        if (!TextUtils.isEmpty(q.artist)) {
            String candidateArtist = normalize(artist);
            String queryArtist = normalize(q.artist);
            if (queryArtist.isEmpty() || !candidateArtist.equals(queryArtist)) return -1;
        } else if (q.duration <= 0 || duration <= 0) {
            return -1;
        }
        int score = TextUtils.isEmpty(q.artist) ? 40 : 60;
        if (q.duration > 0 && duration > 0) {
            int diff = (int) Math.abs(Math.round(duration) - q.duration);
            if (diff <= MAX_DURATION_DIFF) {
                score += 30 - diff * 5;
            } else if (diff <= MAX_FALLBACK_DURATION_DIFF) {
                score += 5;
            } else {
                return -1;
            }
        }
        return score;
    }

    private static HashSet<String> versionTags(String title) {
        HashSet<String> tags = new HashSet<>();
        String normalized = normalize(title);
        for (String tag : new String[]{"live", "cover", "remix", "instrumental", "acoustic", "demo", "karaoke", "sped up", "slowed"}) {
            if ((" " + normalized + " ").contains(" " + tag + " ")) tags.add(tag);
        }
        return tags;
    }

    private static String normalize(String value) {
        return value == null ? "" : NOT_WORD.matcher(value.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }


    private static JSONObject providerJson(String url, String referer) throws Exception {
        String body = fetchProvider(url, referer, "application/json");
        return body == null ? new JSONObject() : new JSONObject(body);
    }

    private static String fetchProvider(String url, String referer, String accept) throws Exception {
        HttpURLConnection connection = openConnection(url, accept, null);
        if (referer != null) {
            connection.setRequestProperty("Referer", referer);
        }
        try {
            return readResponse(connection, url, MAX_BODY);
        } finally {
            connection.disconnect();
        }
    }

    private static String enc(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
    }

    private static String get(String url) throws Exception {
        Exception failure = null;
        long delay = 0;
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException();
            }
            if (delay > 0) {
                Thread.sleep(delay);
            }
            delay = RETRY_DELAYS[Math.min(attempt, RETRY_DELAYS.length - 1)];
            HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
            try {
                connection.setConnectTimeout(8_000);
                connection.setReadTimeout(10_000 + attempt * 5_000);
                connection.setRequestProperty("User-Agent", userAgent());
                connection.setRequestProperty("Accept", "application/json");
                int code = connection.getResponseCode();
                if (code == 404) {
                    return null;
                }
                if (code >= 200 && code < 300) {
                    String body;
                    try (InputStream in = connection.getInputStream()) {
                        body = readAll(in);
                    }
                    if (looksLikeJson(body)) {
                        return body;
                    }
                    failure = new IOException("lyrics: not json " + url);
                } else if (isTransient(code)) {
                    failure = new IllegalStateException("lyrics http " + code + " " + url);
                    long retryAfter = connection.getHeaderFieldInt("Retry-After", -1) * 1000L;
                    if (retryAfter > 0) {
                        delay = Math.min(retryAfter, MAX_RETRY_AFTER);
                    }
                } else {
                    throw new IllegalStateException("lyrics http " + code + " " + url);
                }
            } catch (IOException e) {
                failure = e;
            } finally {
                connection.disconnect();
            }
        }
        throw failure;
    }

    private static HttpURLConnection openConnection(String url, String accept, String agent) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(6_000);
        connection.setReadTimeout(8_000);
        connection.setRequestProperty("User-Agent", agent != null ? agent : userAgent());
        connection.setRequestProperty("Accept", accept);
        return connection;
    }

    private static String readResponse(HttpURLConnection connection, String url, int limit) throws Exception {
        int code = connection.getResponseCode();
        if (code == 404) {
            return null;
        }
        if (code < 200 || code >= 300) {
            throw new HttpStatus(code, url);
        }
        try (InputStream in = connection.getInputStream()) {
            return readLimited(in, limit);
        }
    }

    private static String fetchOnce(String url, int limit, String accept, String agent) throws Exception {
        HttpURLConnection connection = openConnection(url, accept, agent);
        try {
            return readResponse(connection, url, limit);
        } finally {
            connection.disconnect();
        }
    }

    private static String userAgent() {
        return "LinkiGram/" + BuildVars.BUILD_VERSION_STRING + " (+https://github.com/linkigram/LinkiGram)";
    }

    private static boolean isTransient(int code) {
        return code == 408 || code == 425 || code == 429 || code >= 500 && code < 600;
    }

    private static boolean looksLikeJson(String body) {
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (!Character.isWhitespace(c)) {
                return c == '{' || c == '[';
            }
        }
        return false;
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        return out.toString("UTF-8");
    }

    private static String readLimited(InputStream in, int limit) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            if (out.size() + n > limit) {
                throw new IOException("lyrics: response too large");
            }
            out.write(buf, 0, n);
        }
        return out.toString("UTF-8");
    }

    private static File cacheFile(String key) {
        File dir = new File(ApplicationLoader.applicationContext.getCacheDir(), "lrclib");
        if (!dir.exists() && !dir.mkdirs()) {
            return null;
        }
        return new File(dir, Utilities.MD5(key) + ".json");
    }

    private static Results readCached(Query query) {
        Results result = readDisk(query.key());
        return result != null ? result : readDisk(query.legacyKey());
    }

    private static Results readDisk(String key) {
        try {
            File f = cacheFile(key);
            if (f == null || !f.exists()) {
                return null;
            }
            JSONObject data;
            try (FileInputStream in = new AtomicFile(f).openRead()) {
                data = new JSONObject(readLimited(in, MAX_BODY));
            }
            int version = data.optInt("v", 1);
            if (version == CACHE_VERSION || version == 13) {
                JSONArray records = data.optJSONArray("sources");
                if (records == null) return null;
                ArrayList<Lyrics> sources = new ArrayList<>();
                for (int i = 0; i < Math.min(records.length(), 16); i++) {
                    JSONObject record = records.optJSONObject(i);
                    if (record == null) continue;
                    Lyrics lyrics = version == 13 ? readLegacySource(record) : readSource(record);
                    if (lyrics != null && canCache(lyrics)) sources.add(lyrics);
                }
                if (sources.isEmpty()) return null;
                long savedAt = data.optLong("savedAt");
                Results result = new Results(sources, data.optInt("status") == OK ? OK : PARTIAL, savedAt);
                return result.fresh() ? result : new Results(sources, PARTIAL, savedAt);
            }
            if (version < 1 || version > 4) return null;
            Lyrics lyrics;
            if (version == 1) {
                Found legacy = fromLrclib(data);
                lyrics = legacy != null && (legacy.lyrics.synced || legacy.lyrics.instrumental) ? legacy.lyrics : null;
            } else {
                String provider = optString(data, "provider");
                if (version < MIN_PROVIDER_FILTER_VERSION && provider != null && !LRCLIB_NAME.equals(provider)) return null;
                lyrics = readSource(data);
            }
            return lyrics == null || !canCache(lyrics) ? null : new Results(Collections.singletonList(lyrics), PARTIAL, 0);
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }

    private static Lyrics readSource(JSONObject record) {
        String provider = record.optString("provider", LRCLIB_NAME);
        Lyrics lyrics = record.optBoolean("instrumental")
                ? Lyrics.instrumental(Lyrics.SOURCE_ONLINE, provider)
                : Lyrics.parse(optString(record, "text"), Lyrics.SOURCE_ONLINE, provider);
        return restoreMetadata(record, lyrics);
    }

    private static Lyrics readLegacySource(JSONObject record) {
        if (record.optBoolean("instrumental")) return readSource(record);
        JSONArray rows = record.optJSONArray("lines");
        if (rows == null) return null;
        String provider = record.optString("provider", LRCLIB_NAME);
        boolean synced = record.optBoolean("synced");
        ArrayList<Lyrics.Line> lines = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) continue;
            String line = row.optString("text");
            if (!synced) {
                text.append(line).append('\n');
                continue;
            }
            long time = row.optLong("start", -1);
            if (time < 0 || time > MAX_TIMING_MS) continue;
            ArrayList<Lyrics.Word> words = new ArrayList<>();
            JSONArray tokens = row.optJSONArray("words");
            for (int j = 0; tokens != null && j < tokens.length(); j++) {
                JSONArray token = tokens.optJSONArray(j);
                if (token == null) continue;
                long start = token.optLong(0, -1);
                long end = token.optLong(1, -1);
                int from = token.optInt(2, -1);
                int to = token.optInt(3, -1);
                int cursor = words.isEmpty() ? 0 : words.get(words.size() - 1).to;
                if (start >= 0 && end > start && end <= MAX_TIMING_MS && from >= cursor && to > from && to <= line.length()) {
                    words.add(new Lyrics.Word(start, end, from, to));
                }
            }
            lines.add(new Lyrics.Line(time, line, words.isEmpty() ? null : words));
        }
        Lyrics lyrics = synced
                ? (lines.isEmpty() ? null : Lyrics.synced(lines, Lyrics.SOURCE_ONLINE, provider))
                : Lyrics.parse(text.toString(), Lyrics.SOURCE_ONLINE, provider);
        return restoreMetadata(record, lyrics);
    }

    private static Lyrics restoreMetadata(JSONObject record, Lyrics lyrics) {
        if (lyrics != null) {
            lyrics.sourceId = optString(record, "id");
            lyrics.sourceUrl = optString(record, "url");
            lyrics.timing = optString(record, "timing");
            lyrics.upstreamProvider = optString(record, "upstream");
        }
        return lyrics;
    }

    private static void writeDisk(String key, Results result) {
        File f = cacheFile(key);
        if (f == null) return;
        AtomicFile atomic = new AtomicFile(f);
        FileOutputStream out = null;
        try {
            JSONArray sources = new JSONArray();
            for (Lyrics lyrics : result.sources) {
                sources.put(new JSONObject().put("provider", lyrics.provider).put("id", lyrics.sourceId)
                        .put("url", lyrics.sourceUrl).put("timing", lyrics.timing).put("upstream", lyrics.upstreamProvider)
                        .put("instrumental", lyrics.instrumental).put("text", lyrics.toText()));
            }
            if (sources.length() == 0) return;
            JSONObject data = new JSONObject().put("v", CACHE_VERSION).put("savedAt", result.savedAt)
                    .put("status", result.status).put("sources", sources);
            byte[] bytes = data.toString().getBytes(StandardCharsets.UTF_8);
            if (bytes.length > MAX_BODY) return;
            out = atomic.startWrite();
            out.write(bytes);
            atomic.finishWrite(out);
        } catch (Exception e) {
            if (out != null) atomic.failWrite(out);
            FileLog.e(e);
        }
    }
}
