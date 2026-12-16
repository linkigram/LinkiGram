package app.exteraless.player;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.text.Normalizer;
import java.util.Iterator;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only music tags cross this boundary. No MessageObject or account state. */
final class MotionCatalog {
    interface Network {
        String read(String url) throws Exception;
        boolean download(String url) throws Exception;
        boolean cancelled();
    }

    interface Provider {
        String find(Track track, Network net) throws Exception;
    }

    static final class Track {
        final String artist, title, album;
        final int seconds, pixels;
        final boolean tall;

        Track(String artist, String title, String album, int seconds, int quality, boolean tall) {
            this.artist = clean(artist);
            this.title = clean(title);
            this.album = clean(album);
            this.seconds = seconds;
            this.pixels = quality == 0 ? 360 : quality == 2 ? 1080 : 720;
            this.tall = tall;
        }

        boolean valid() {
            return !normal(artist).isEmpty() && !normal(title).isEmpty();
        }

        String key(int source) {
            return normal(artist) + "|" + normal(title) + "|" + normal(album) + "|" + seconds
                    + "|" + pixels + "|" + tall + "|" + source;
        }

        boolean matches(String performer, String song, String collection, int duration) {
            return normal(artist).equals(normal(performer)) && normal(title).equals(normal(song))
                    && (album.isEmpty() || collection.isEmpty() || normal(album).equals(normal(collection)))
                    && (seconds <= 0 || duration <= 0 || Math.abs(seconds - duration) <= 5);
        }
    }

    private static String clean(String s) {
        if (s == null || s.length() > 160 || s.contains("://") || s.contains("\n")) return "";
        return s.trim();
    }

    private static String normal(String s) {
        return Normalizer.normalize(clean(s), Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replace('ё', 'е').replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    private static String encode(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8");
    }

    private static String apple(Track t, Network net) throws Exception {
        JSONArray rows = new JSONObject(net.read("https://itunes.apple.com/search?entity=song&limit=8&term="
                + encode(t.artist + " " + t.title))).optJSONArray("results");
        for (int i = 0; rows != null && i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null || !t.matches(row.optString("artistName"), row.optString("trackName"),
                    row.optString("collectionName"), row.optInt("trackTimeMillis") / 1000)) continue;
            URI page = URI.create(row.optString("collectionViewUrl"));
            if (!"https".equals(page.getScheme()) || !"music.apple.com".equals(page.getHost())
                    || page.getPort() != -1 || page.getUserInfo() != null || !page.getPath().contains("/album/")) continue;
            String html = net.read(page.toString());
            String square = detail(html, "motionDetailSquare");
            String tall = detail(html, "motionDetailTall");
            if (t.tall && tall != null) return tall;
            return square != null ? square : tall;
        }
        return null;
    }

    private static String detail(String html, String field) {
        int start = html.indexOf("\"" + field + "\":{");
        if (start < 0) return null;
        int end = html.indexOf("}}", start);
        if (end < 0 || end - start > 8192) return null;
        String marker = "\"video\":\"";
        int pos = html.indexOf(marker, start);
        if (pos < 0 || pos >= end) return null;
        pos += marker.length();
        int last = html.indexOf('"', pos);
        if (last <= pos || last > end) return null;
        String url = html.substring(pos, last);
        return allowed(url) ? url : null;
    }

    private static String boidu(Track t, Network net) throws Exception {
        String url = "https://artwork.boidu.dev/?s=" + encode(t.title) + "&a=" + encode(t.artist);
        if (!t.album.isEmpty()) url += "&al=" + encode(t.album);
        if (t.seconds > 0) url += "&d=" + t.seconds;
        JSONObject obj = new JSONObject(net.read(url));
        if (!t.matches(obj.optString("artist"), obj.optString("name"), "", 0)) return null;
        return choose(obj, t.tall, "animated", "animatedVertical", "videoUrl", "videoUrlVertical");
    }

    private static String m8(Track t, Network net) throws Exception {
        if (t.album.isEmpty()) return null;
        JSONObject obj = new JSONObject(net.read("https://artwork.m8tec.top/api/v1/artwork/search?artist="
                + encode(t.artist) + "&album=" + encode(t.album)));
        if (!normal(obj.optString("artist")).equals(normal(t.artist))
                || !normal(obj.optString("album")).equals(normal(t.album))) return null;
        return choose(obj, t.tall, "url", "url_tall", "url", "url_tall");
    }

    private static String choose(JSONObject obj, boolean tall, String square, String portrait, String mp4, String vertical) {
        for (String key : tall ? new String[]{portrait, vertical, square, mp4} : new String[]{square, mp4, portrait, vertical}) {
            String url = obj.optString(key);
            if (allowed(url)) return url;
        }
        return null;
    }

    private static String nop(Track t, Network net) throws Exception {
        JSONArray rows = new JSONObject(net.read("https://apple-music-artwork.nopxx.site/api/search?limit=5&term="
                + encode(t.artist + " " + t.title))).optJSONArray("results");
        for (int i = 0; rows != null && i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null || !t.matches(row.optString("artist"), row.optString("track"),
                    row.optString("album"), row.optInt("trackTimeMillis") / 1000)) continue;
            JSONObject animation = row.optJSONObject("animation");
            if (animation == null) continue;
            for (boolean tall : new boolean[]{t.tall, !t.tall}) {
                JSONObject options = animation.optJSONObject(tall ? "tall" : "square");
                int distance = Integer.MAX_VALUE;
                String best = null;
                if (options != null) {
                    Iterator<String> keys = options.keys();
                    while (keys.hasNext()) {
                        String key = keys.next();
                        if (!key.matches("[0-9]{2,4}p")) continue;
                        int delta = Math.abs(Integer.parseInt(key.substring(0, key.length() - 1)) - t.pixels);
                        if (delta < distance && allowed(options.optString(key))) {
                            best = options.optString(key);
                            distance = delta;
                        }
                    }
                }
                if (best != null) return best;
                String fallback = animation.optString(tall ? "bestTall" : "best");
                if (allowed(fallback)) return fallback;
            }
        }
        return null;
    }

    static boolean allowed(String url) {
        try {
            URI uri = URI.create(url);
            return "https".equals(uri.getScheme()) && "mvod.itunes.apple.com".equals(uri.getHost())
                    && uri.getPort() == -1 && uri.getUserInfo() == null && uri.getPath().startsWith("/itunes-assets/")
                    && (uri.getPath().endsWith(".mp4") || uri.getPath().endsWith(".m3u8"));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static final Pattern SIZE = Pattern.compile("RESOLUTION=(\\d{2,4})x(\\d{2,4})");
    private static final Pattern MAP = Pattern.compile("#EXT-X-MAP:URI=\"([^\"]+)\"");

    // Apple delivers VOD as byte ranges in one fragmented MP4, including the init segment.
    static String media(String url, int target, Network net) throws Exception {
        for (int depth = 0; depth < 3 && allowed(url); depth++) {
            URI base = URI.create(url);
            if (base.getPath().endsWith(".mp4")) return url;
            String playlist = net.read(url);
            if (!playlist.startsWith("#EXTM3U") || playlist.contains("#EXT-X-KEY:")) return null;
            String[] lines = playlist.split("\\r?\\n");
            int distance = Integer.MAX_VALUE;
            String selected = null;
            for (int i = 0; i + 1 < lines.length; i++) {
                String line = lines[i];
                if (!line.startsWith("#EXT-X-STREAM-INF:") || !line.contains("avc1")) continue;
                Matcher size = SIZE.matcher(line);
                if (!size.find()) continue;
                int delta = Math.abs(Integer.parseInt(size.group(1)) - target);
                if (delta < distance) {
                    selected = base.resolve(lines[i + 1].trim()).toString();
                    distance = delta;
                }
            }
            if (selected == null) {
                Matcher map = MAP.matcher(playlist);
                if (!map.find() || !playlist.contains("#EXT-X-ENDLIST") || !playlist.contains("#EXT-X-BYTERANGE")) return null;
                selected = base.resolve(map.group(1)).toString();
                for (String line : lines) {
                    if (!line.isEmpty() && !line.startsWith("#") && !selected.equals(base.resolve(line.trim()).toString())) return null;
                }
            }
            url = selected;
        }
        return null;
    }

    private static final Provider[] SOURCES = {MotionCatalog::boidu, MotionCatalog::m8, MotionCatalog::nop, MotionCatalog::apple};

    static boolean resolve(Track track, int preferred, Network net) throws IOException {
        if (!track.valid()) return false;
        // Try the primary catalog before sending a lookup to third-party mirrors in Auto.
        int first = preferred >= 1 && preferred <= SOURCES.length ? preferred - 1 : SOURCES.length - 1;
        boolean temporary = false;
        for (int i = 0; i < SOURCES.length && !net.cancelled(); i++) {
            try {
                String url = SOURCES[(first + i) % SOURCES.length].find(track, net);
                if (url == null) continue;
                String file = media(url, track.pixels, net);
                if (file != null && net.download(file)) return true;
            } catch (Exception e) {
                temporary = true;
            }
        }
        if (temporary) throw new IOException("Artwork lookup incomplete");
        return false;
    }
}
