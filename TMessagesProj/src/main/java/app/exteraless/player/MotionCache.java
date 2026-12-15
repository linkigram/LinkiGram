package app.exteraless.player;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;

/** All operations run on the artwork queue. */
final class MotionCache {
    final File directory;

    MotionCache(File directory) {
        this.directory = directory;
    }

    File file(String key) {
        return new File(directory, key + ".mp4");
    }

    File lookup(String key) {
        File file = file(key);
        if (file.length() <= 0) return null;
        file.setLastModified(System.currentTimeMillis());
        return file;
    }

    void commit(File temp, String key, long limit) throws IOException {
        if (temp.length() <= 0 || temp.length() > limit || !temp.renameTo(file(key))) {
            throw new IOException("Cannot store motion cover");
        }
        trim(limit);
    }

    long trim(long limit) {
        File[] files = directory.listFiles();
        if (files == null) return 0;
        long bytes = 0;
        for (File file : files) {
            if (file.getName().endsWith(".part")) file.delete();
            else bytes += file.length();
        }
        if (bytes > limit) {
            Arrays.sort(files, Comparator.comparingLong(File::lastModified));
            for (File file : files) {
                if (bytes <= limit) break;
                long length = file.length();
                if (file.delete()) bytes -= length;
            }
        }
        return bytes;
    }
}
