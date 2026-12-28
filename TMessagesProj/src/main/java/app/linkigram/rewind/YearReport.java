package app.linkigram.rewind;

import androidx.annotation.Keep;

import java.util.ArrayList;

/** Only the finished aggregates go to disk. Gson field names are part of the on-device format. */
@Keep
final class YearReport {
    int year;
    int stickerFormat;
    String zone;
    long generatedAt;
    int scannedChats, remoteAdded;
    boolean requestedHistory, historyError, localError, musicError;
    long floodUntil;
    int sent, received, activeDays;
    int photos, videos, voice, round, stickers;
    double voiceSeconds;
    int longestLength, longestMessage;
    long longestDialog;
    int[] months = new int[12];
    int[] days = new int[366];
    int[] hours = new int[24];
    ArrayList<Rank> contacts = new ArrayList<>();
    Rank group;
    ArrayList<Rank> emoji = new ArrayList<>();
    ArrayList<Rank> words = new ArrayList<>();
    ArrayList<Rank> stickerList = new ArrayList<>();
    long[] listening = new long[12];
    long listenedMs;
    int trackCount;
    Rank track, artist;

    @Keep
    static final class Rank {
        long id;
        String label;
        long value;
        byte[] stickerDocument;

        Rank(long id, String label, long value) {
            this.id = id;
            this.label = label;
            this.value = value;
        }
    }

    enum Title { NIGHT, STICKERS, VOICE, MUSIC, SOCIAL, OBSERVER, WRITER, REGULAR }

    Title title() {
        if (listenedMs >= 3_600_000L && listenedMs / 60_000L >= sent) return Title.MUSIC;
        if (sent == 0) return received > 0 ? Title.OBSERVER : listenedMs > 0 ? Title.MUSIC : null;
        if (stickers >= 5 && stickers >= sent * .25) return Title.STICKERS;
        if (voice >= 5 && voice >= sent * .20) return Title.VOICE;
        if (sent >= 10 && periods()[0] >= sent * .40) return Title.NIGHT;
        if (sent >= 10000 || sent >= 500 && sent >= activeDays * 80L) return Title.WRITER;
        if (contacts.size() >= 5 && sent >= 100) return Title.SOCIAL;
        if (received >= 100 && sent * 20L < received) return Title.OBSERVER;
        return Title.REGULAR;
    }

    int[] periods() {
        int[] periods = new int[4];
        for (int h = 0; h < hours.length; h++) periods[h / 6] += hours[h];
        return periods;
    }

    static int peak(int[] values) {
        int index = 0;
        for (int i = 1; i < values.length; i++) {
            if (values[i] > values[index]) index = i;
        }
        return index;
    }
}
