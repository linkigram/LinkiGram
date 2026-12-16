package app.exteraless.player;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

public class MotionTest {
    static final String CDN = "https://mvod.itunes.apple.com/itunes-assets/";
    static final class Fake implements MotionCatalog.Network {
        final List<String> calls = new ArrayList<>();
        boolean stopped;
        String file;
        String reply;
        boolean offline;
        public boolean cancelled() { return stopped; }
        public String read(String url) throws IOException {
            calls.add(url);
            if (offline || url.contains("boidu")) throw new IOException();
            return reply;
        }
        public boolean download(String url) { file = url; return true; }
    }

    public static void main(String[] args) throws Exception {
        MotionCatalog.Track t = new MotionCatalog.Track("Ёлка", "Прованс", "Альбом", 210, 0, true);
        assert t.matches("елка", " ПРОВАНС!", "альбом", 212);
        assert !t.matches("елка", "Прованс (live)", "", 210);
        assert !t.matches("елка", "Прованс", "", 235);
        assert !t.matches("елка", "Прованс", "Другой", 210);
        assert !new MotionCatalog.Track(null, "Track", "", 0, 0, false).valid();
        Fake f = new Fake();
        f.reply = "{\"album\":\"Альбом\",\"artist\":\"Елка\",\"url_tall\":\"" + CDN + "t.mp4\"}";
        assert MotionCatalog.resolve(t, 1, f);
        assert f.calls.size() == 2 && f.file.endsWith("t.mp4");
        f.stopped = true;
        assert !MotionCatalog.resolve(t, 1, f) && f.calls.size() == 2;
        f.stopped = false;
        f.offline = true;
        try {
            MotionCatalog.resolve(t, 3, f);
            throw new AssertionError();
        } catch (IOException expected) {}
        assert !MotionCatalog.allowed("https://mvod.itunes.apple.com.evil.example/itunes-assets/a.mp4");
        List<String> autoCalls = new ArrayList<>();
        String clip = CDN + "artwork.mp4";
        MotionCatalog.Network auto = new MotionCatalog.Network() {
            public boolean cancelled() { return false; }
            public String read(String url) {
                autoCalls.add(url);
                if (url.startsWith("https://itunes.apple.com/")) {
                    return "{\"results\":[{\"artistName\":\"The Weeknd\",\"trackName\":\"Blinding Lights\","
                            + "\"collectionName\":\"After Hours\",\"trackTimeMillis\":200046,"
                            + "\"collectionViewUrl\":\"https://music.apple.com/us/album/blinding-lights/1499378108?i=1499378607\"}]}";
                }
                assert url.startsWith("https://music.apple.com/");
                return "{\"motionDetailSquare\":{\"video\":\"" + clip + "\"}}";
            }
            public boolean download(String url) { return url.equals(clip); }
        };
        assert MotionCatalog.resolve(new MotionCatalog.Track("The Weeknd", "Blinding Lights", "After Hours", 200, 1, false), 0, auto);
        assert autoCalls.size() == 2 && autoCalls.get(0).startsWith("https://itunes.apple.com/");
        File dir = Files.createTempDirectory("motion-test").toFile();
        MotionCache cache = new MotionCache(dir);
        for (String id : new String[]{"a", "b", "c"}) {
            File tmp = File.createTempFile("clip", ".part", dir);
            Files.write(tmp.toPath(), new byte[8]);
            cache.commit(tmp, id, 24);
        }
        cache.file("a").setLastModified(1000);
        cache.file("b").setLastModified(2000);
        assert cache.lookup("a") != null;
        assert cache.trim(16) == 16 && cache.lookup("b") == null;
        assert cache.trim(0) == 0 && dir.delete();
        if (args.length > 0) {
            for (int source = 1; source <= 4; source++) {
                final int choice = source;
                MotionCatalog.Network real = new MotionCatalog.Network() {
                    public boolean cancelled() { return false; }
                    public String read(String url) throws Exception {
                        String name = url.contains("itunes-assets") ? (url.contains("default") ? "hls" : "variant720")
                                : url.contains("music.apple.com") ? "track" : new String[]{"", "album", "m8", "nop", "itunes"}[choice];
                        return Files.readString(new File(args[0],name + ".out").toPath());
                    }
                    public boolean download(String url) {
                        System.out.println(choice + " " + url);
                        return url.endsWith(".mp4");
                    }
                };
                assert MotionCatalog.resolve(new MotionCatalog.Track("The Weeknd", "Blinding Lights", "After Hours", 200, 1, false), source, real);
            }
        }
        System.out.println("Motion tests passed");
    }
}
