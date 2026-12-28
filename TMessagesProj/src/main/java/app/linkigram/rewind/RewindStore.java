package app.linkigram.rewind;

import android.content.ContentValues;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Process;

import com.google.gson.Gson;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.UserConfig;

import java.io.File;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.concurrent.atomic.AtomicIntegerArray;

/** All I/O is serialized off the UI and Telegram storage queues. Never back up private reports. */
final class RewindStore {
    static final String COLLECT = "rewind.collect";
    static final String SHOW = "rewind.show";
    static final String FLOOD = "rewind.flood";
    static final String PENDING = "rewind.pending";
    private static final AtomicIntegerArray generations = new AtomicIntegerArray(UserConfig.MAX_ACCOUNT_COUNT);

    private static final class Worker {
        static final DispatchQueue queue = new DispatchQueue("LinkiRewind", true, Process.THREAD_PRIORITY_BACKGROUND);
        static final Gson gson = new Gson();
    }

    static DispatchQueue queue() {
        return Worker.queue;
    }

    final int account;
    final long owner;
    private final int generation;

    RewindStore(int account) {
        this.account = account;
        this.owner = UserConfig.getInstance(account).getClientUserId();
        this.generation = generations.get(account);
    }

    boolean valid() {
        return owner != 0 && generation == generations.get(account)
                && owner == UserConfig.getInstance(account).getClientUserId();
    }

    SharedPreferences prefs() {
        return UserConfig.getInstance(account).getPreferences();
    }

    boolean collecting() {
        return valid() && prefs().getBoolean(COLLECT, true);
    }

    private String prefix() {
        return "rewind-" + account + "-" + owner;
    }

    File exports() {
        return new File(ApplicationLoader.applicationContext.getCacheDir(), "rewind-export-" + account);
    }

    private File database() {
        return new File(ApplicationLoader.applicationContext.getNoBackupFilesDir(), prefix() + ".db");
    }

    private SQLiteDatabase open() {
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(database(), null);
        try {
            db.execSQL("CREATE TABLE IF NOT EXISTS reports(year INTEGER PRIMARY KEY, summary TEXT NOT NULL)");
            db.execSQL("CREATE TABLE IF NOT EXISTS listening(year INTEGER, month INTEGER, title TEXT, artist TEXT," +
                    " ms INTEGER NOT NULL, PRIMARY KEY(year, month, title, artist))");
            return db;
        } catch (RuntimeException e) {
            db.close();
            throw e;
        }
    }

    YearReport read(int year) {
        if (!valid() || !database().exists()) return null;
        try (SQLiteDatabase db = open();
             Cursor cursor = db.rawQuery("SELECT summary FROM reports WHERE year=?", args(year))) {
            if (!cursor.moveToFirst()) return null;
            YearReport data = Worker.gson.fromJson(cursor.getString(0), YearReport.class);
            return data != null && data.year == year && data.generatedAt > 0 ? data : null;
        }
    }

    void save(YearReport result) {
        if (!collecting()) return;
        try (SQLiteDatabase db = open()) {
            ContentValues row = new ContentValues();
            row.put("year", result.year);
            row.put("summary", Worker.gson.toJson(result));
            db.replaceOrThrow("reports", null, row);
        }
    }

    ArrayList<Integer> years() {
        ArrayList<Integer> years = new ArrayList<>();
        if (!valid() || !database().exists()) return years;
        try (SQLiteDatabase db = open();
             Cursor cursor = db.rawQuery("SELECT year FROM reports UNION SELECT year FROM listening ORDER BY year DESC", null)) {
            while (cursor.moveToNext()) years.add(cursor.getInt(0));
        }
        return years;
    }

    void listen(String title, String artist, long ms, long timestamp) {
        if (ms <= 0) return;
        queue().postRunnable(() -> {
            if (!collecting()) return;
            Calendar now = new GregorianCalendar();
            now.setTimeInMillis(timestamp);
            int year = now.get(Calendar.YEAR);
            int month = now.get(Calendar.MONTH);
            try (SQLiteDatabase db = open()) {
                // INSERT OR REPLACE also works on Android releases before SQLite UPSERT.
                db.execSQL("INSERT OR REPLACE INTO listening VALUES(?,?,?,?,? + COALESCE(" +
                                "(SELECT ms FROM listening WHERE year=? AND month=? AND title=? AND artist=?),0))",
                        new Object[]{year, month, title, artist, ms, year, month, title, artist});
            } catch (RuntimeException ignored) {
                // A full disk must never disrupt playback. Only committed time is reported.
            }
        });
    }

    private static String[] args(int year) {
        return new String[]{String.valueOf(year)};
    }

    void music(YearReport result) {
        if (!valid() || !database().exists()) return;
        try (SQLiteDatabase db = open()) {
            String[] year = args(result.year);
            try (Cursor cursor = db.rawQuery("SELECT month, sum(ms) FROM listening WHERE year=? GROUP BY month", year)) {
                while (cursor.moveToNext()) {
                    long duration = cursor.getLong(1);
                    result.listening[cursor.getInt(0)] = duration;
                    result.listenedMs += duration;
                }
            }
            try (Cursor cursor = db.rawQuery("SELECT title, artist, sum(ms) AS duration FROM listening " +
                    "WHERE year=? AND title<>'' GROUP BY title, artist ORDER BY duration DESC, title, artist", year)) {
                if (cursor.moveToFirst()) {
                    result.trackCount = cursor.getCount();
                    String artist = cursor.getString(1);
                    String name = cursor.getString(0) + (artist.isEmpty() ? "" : " · " + artist);
                    result.track = new YearReport.Rank(0, name, cursor.getLong(2));
                }
            }
            try (Cursor cursor = db.rawQuery("SELECT artist, sum(ms) AS duration FROM listening " +
                    "WHERE year=? AND artist<>'' GROUP BY artist ORDER BY duration DESC, artist LIMIT 1", year)) {
                if (cursor.moveToFirst()) {
                    result.artist = new YearReport.Rank(0, cursor.getString(0), cursor.getLong(1));
                }
            }
        }
    }

    void cleanExports(long olderThan) {
        File[] files = exports().listFiles();
        if (files == null) return;
        for (File file : files) {
            if (file.isFile() && file.lastModified() < olderThan) file.delete();
        }
    }

    void erase(Runnable done, Runnable failed) {
        if (!valid()) return;
        generations.incrementAndGet(account);
        prefs().edit().remove(PENDING).remove("rewind.page").remove("rewind.pageYear").apply();
        queue().postRunnable(() -> {
            boolean ok;
            try {
                cleanExports(Long.MAX_VALUE);
                File directory = exports();
                ok = !directory.exists() || directory.delete();
                File file = database();
                ok &= !file.exists() || SQLiteDatabase.deleteDatabase(file);
            } catch (RuntimeException e) {
                ok = false;
            }
            Runnable callback = ok ? done : failed;
            if (callback != null) AndroidUtilities.runOnUIThread(callback);
        });
    }
}
