package app.exteraless.speech;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import tw.nekomimi.nekogram.NekoConfig;
import tw.nekomimi.nekogram.utils.HttpClient;

public final class VoskManager {

    public interface DownloadListener {
        void onProgress(long done, long total);

        void onFinished(VoskModel model, Throwable error);
    }

    private static final String KEY_LANGUAGE = "OEVoskLanguage";
    private static final String READY_MARKER = ".ready";
    private static final int BUFFER_SIZE = 64 * 1024;

    private static final ExecutorService executor = Executors.newSingleThreadExecutor();
    private static final ArrayList<DownloadListener> listeners = new ArrayList<>();

    private static volatile Download activeDownload;
    private static volatile long downloadedBytes;
    private static volatile long totalBytes;
    private static final class Download {
        final VoskModel model;
        volatile boolean cancelled;
        volatile Call call;

        Download(VoskModel model) {
            this.model = model;
        }

        void checkCancelled() throws InterruptedException {
            if (cancelled) throw new InterruptedException("cancelled");
        }
    }

    private VoskManager() {
    }

    private static SharedPreferences preferences() {
        return NekoConfig.getPreferences();
    }

    public static String getLanguage() {
        SharedPreferences current = preferences();
        String selected = readLanguage(current);
        if (selected == null) {
            SharedPreferences legacy = ApplicationLoader.applicationContext.getSharedPreferences(
                    "nimarkoconfig", Context.MODE_PRIVATE);
            selected = readLanguage(legacy);
            if (selected != null) {
                current.edit().putString(KEY_LANGUAGE, selected).apply();
            }
        }
        if (selected != null) return selected;
        Locale locale = Locale.getDefault();
        VoskModel guessed = VoskModels.forCurrentLocale(locale.getLanguage(), locale.getCountry());
        return guessed != null ? guessed.code : "en-us";
    }

    private static String readLanguage(SharedPreferences preferences) {
        try {
            String code = preferences.getString(KEY_LANGUAGE, null);
            return VoskModels.byCode(code) != null ? code : null;
        } catch (ClassCastException ignored) {
            return null;
        }
    }

    public static void setLanguage(String code) {
        if (VoskModels.byCode(code) == null) return;
        preferences().edit().putString(KEY_LANGUAGE, code).apply();
        VoskTranscriber.releaseModel();
    }

    public static File getModelsDir() {
        return ApplicationLoader.getFilesDirFixed("vosk");
    }

    public static File getModelDir(String code) {
        if (VoskModels.byCode(code) == null) return null;
        File root = getModelsDir();
        return root == null ? null : new File(root, code);
    }

    public static boolean isInstalled(String code) {
        File dir = getModelDir(code);
        return dir != null && new File(dir, READY_MARKER).isFile();
    }

    public static boolean hasAnyModel() {
        for (VoskModel model : VoskModels.all()) {
            if (isInstalled(model.code)) {
                return true;
            }
        }
        return false;
    }

    public static long installedSize(String code) {
        File dir = getModelDir(code);
        return dir == null ? 0 : directorySize(dir);
    }

    public static String getDownloadingCode() {
        Download active = activeDownload;
        return active == null ? null : active.model.code;
    }

    public static long getDownloadedBytes() {
        return downloadedBytes;
    }

    public static long getTotalBytes() {
        return totalBytes;
    }

    public static void addListener(DownloadListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public static void removeListener(DownloadListener listener) {
        listeners.remove(listener);
    }

    public static synchronized void cancelDownload() {
        Download active = activeDownload;
        if (active == null) return;
        active.cancelled = true;
        Call call = active.call;
        if (call != null) call.cancel();
    }

    public static synchronized void download(VoskModel model) {
        if (model == null || activeDownload != null || VoskModels.byCode(model.code) == null
                || isInstalled(model.code)) {
            return;
        }
        Download download = new Download(model);
        downloadedBytes = 0;
        totalBytes = model.size;
        activeDownload = download;
        executor.submit(() -> executeDownload(download));
    }

    private static void executeDownload(Download download) {
        Throwable error = null;
        try {
            downloadInternal(download);
        } catch (Throwable e) {
            if (download.cancelled) {
                error = new InterruptedException("cancelled");
            } else {
                FileLog.e(e);
                error = e;
            }
        } finally {
            synchronized (VoskManager.class) {
                activeDownload = null;
            }
            Throwable result = error;
            AndroidUtilities.runOnUIThread(() -> notifyFinished(download.model, result));
        }
    }

    private static void downloadInternal(Download download) throws Exception {
        VoskModel model = download.model;
        File root = getModelsDir();
        if (root == null) throw new IOException("no models dir");

        File archive = new File(root, model.code + ".zip");
        File target = new File(root, model.code);
        File staging = new File(root, model.code + ".tmp");
        deleteRecursive(staging);

        try {
            downloadArchive(download, archive);
            unzipStripRoot(archive, staging, download);
            String[] files = staging.list();
            if (files == null || files.length == 0 || !new File(staging, READY_MARKER).createNewFile()) {
                throw new IOException("empty or incomplete model");
            }
            synchronized (VoskManager.class) {
                download.checkCancelled();
                if (isInstalled(model.code)) return;
                deleteRecursive(target);
                if (!staging.renameTo(target)) {
                    throw new IOException("cannot move model");
                }
            }
        } finally {
            archive.delete();
            deleteRecursive(staging);
        }
    }

    private static void downloadArchive(Download download, File archive) throws Exception {
        VoskModel model = download.model;
        OkHttpClient client = HttpClient.INSTANCE.getInstance().newBuilder()
                .callTimeout(0, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                .build();
        Call call = client.newCall(new Request.Builder().url(model.url).build());
        download.call = call;
        download.checkCancelled();

        MessageDigest digest = MessageDigest.getInstance("MD5");
        try (Response response = call.execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("http " + response.code());
            }
            ResponseBody body = response.body();
            if (body == null) throw new IOException("empty body");
            long contentLength = body.contentLength();
            if (contentLength > 0) totalBytes = contentLength;
            byte[] buffer = new byte[BUFFER_SIZE];
            long done = 0;
            long lastPublished = 0;
            try (InputStream input = body.byteStream();
                 OutputStream output = new FileOutputStream(archive)) {
                int read;
                while ((read = input.read(buffer)) != -1) {
                    download.checkCancelled();
                    output.write(buffer, 0, read);
                    digest.update(buffer, 0, read);
                    done += read;
                    downloadedBytes = done;
                    if (done - lastPublished > 512 * 1024) {
                        lastPublished = done;
                        long published = done;
                        long total = totalBytes;
                        AndroidUtilities.runOnUIThread(() -> {
                            if (activeDownload == download && !download.cancelled) {
                                notifyProgress(published, total);
                            }
                        });
                    }
                }
            }
        } finally {
            download.call = null;
        }

        if (!TextUtils.isEmpty(model.md5)) {
            StringBuilder hash = new StringBuilder();
            for (byte b : digest.digest()) {
                hash.append(String.format(Locale.US, "%02x", b));
            }
            if (!model.md5.equalsIgnoreCase(hash.toString())) {
                throw new IOException("checksum mismatch");
            }
        }
        download.checkCancelled();
    }

    private static void unzipStripRoot(File archive, File target, Download download) throws Exception {
        target.mkdirs();
        String canonicalTarget = target.getCanonicalPath() + File.separator;
        byte[] buffer = new byte[BUFFER_SIZE];
        try (ZipInputStream zip = new ZipInputStream(new java.io.BufferedInputStream(
                new java.io.FileInputStream(archive), BUFFER_SIZE))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                download.checkCancelled();
                String name = stripRoot(entry.getName());
                if (TextUtils.isEmpty(name)) continue;
                File out = new File(target, name);
                if (!out.getCanonicalPath().startsWith(canonicalTarget)) {
                    throw new IOException("bad model archive entry");
                }
                if (entry.isDirectory()) {
                    out.mkdirs();
                    continue;
                }
                File parent = out.getParentFile();
                if (parent != null) parent.mkdirs();
                try (OutputStream output = new FileOutputStream(out)) {
                    int read;
                    while ((read = zip.read(buffer)) != -1) {
                        download.checkCancelled();
                        output.write(buffer, 0, read);
                    }
                }
            }
        }
    }

    private static String stripRoot(String name) {
        if (name == null) {
            return null;
        }
        int slash = name.indexOf('/');
        if (slash < 0) {
            return "";
        }
        return name.substring(slash + 1);
    }

    public static void delete(String code) {
        VoskTranscriber.releaseModel();
        File dir = getModelDir(code);
        if (dir != null) {
            deleteRecursive(dir);
        }
    }

    private static void deleteRecursive(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteRecursive(child);
            }
        }
        file.delete();
    }

    private static long directorySize(File file) {
        if (file == null || !file.exists()) {
            return 0;
        }
        if (file.isFile()) {
            return file.length();
        }
        long size = 0;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                size += directorySize(child);
            }
        }
        return size;
    }

    private static void notifyProgress(long done, long total) {
        for (int i = 0; i < listeners.size(); i++) {
            listeners.get(i).onProgress(done, total);
        }
    }

    private static void notifyFinished(VoskModel model, Throwable error) {
        for (int i = 0; i < listeners.size(); i++) {
            listeners.get(i).onFinished(model, error);
        }
    }
}
