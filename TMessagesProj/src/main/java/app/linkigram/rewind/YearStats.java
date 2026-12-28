package app.linkigram.rewind;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.linkigram.rewind.YearReport.Rank;

/** Streaming analysis. Ranks are exact or omitted, never estimated from a truncated dictionary. */
final class YearStats {
    private static final Pattern TOKENS = Pattern.compile("\\S+");
    private static final Pattern WORDS = Pattern.compile("\\p{L}[\\p{L}\\p{M}]*");
    private static final Comparator<Rank> BEST = Comparator.comparingLong((Rank r) -> r.value)
            .reversed().thenComparing(r -> r.label).thenComparingLong(r -> r.id);
    private final Frequency<String> words = new Frequency<>(48000);
    private final Frequency<String> emoji = new Frequency<>(6000);
    private final Frequency<Long> stickers = new Frequency<>(8000);
    private final RewindYear period;
    private final ArrayList<Rank> topStickers = new ArrayList<>();
    final YearReport result = new YearReport();
    private int exchanged;
    private int outgoing;

    YearStats(RewindYear period) {
        this.period = period;
        result.year = period.year;
        result.zone = period.calendar.getTimeZone().getID();
    }

    boolean message(long dialog, int id, int date, boolean sent, String originalText) {
        if (id <= 0 || !period.contains(date)) return false;
        exchanged++;
        if (!sent) {
            result.received++;
            return true;
        }
        outgoing++;
        result.sent++;
        Calendar calendar = period.calendar;
        calendar.setTimeInMillis(date * 1000L);
        result.months[calendar.get(Calendar.MONTH)]++;
        if (result.days[calendar.get(Calendar.DAY_OF_YEAR) - 1]++ == 0) result.activeDays++;
        result.hours[calendar.get(Calendar.HOUR_OF_DAY)]++;
        if (originalText == null || originalText.isEmpty()) return true;
        int length = originalText.codePointCount(0, originalText.length());
        if (length > result.longestLength) {
            result.longestLength = length;
            result.longestDialog = dialog;
            result.longestMessage = id;
        }
        if (words.available) {
            Matcher tokens = TOKENS.matcher(originalText);
            Matcher matches = WORDS.matcher(originalText);
            while (tokens.find()) {
                String token = tokens.group();
                if (token.indexOf('@') >= 0 || token.contains("://") || token.startsWith("www.")) continue;
                matches.region(tokens.start(), tokens.end());
                while (matches.find()) {
                    int size = matches.end() - matches.start();
                    if (size > 32) continue;
                    String word = matches.group().toLowerCase(Locale.ROOT);
                    words.add(word, 0, word);
                }
            }
        }
        return true;
    }

    void emoji(String code) {
        if (!code.isEmpty() && code.length() <= 64) emoji.add(code, 0, code);
    }

    void sticker(long documentId, java.util.function.Supplier<byte[]> media) {
        result.stickers++;
        if (documentId == 0) return;
        Rank rank = stickers.add(documentId, documentId, "");
        if (rank == null) {
            topStickers.clear();
            return;
        }
        topStickers.remove(rank);
        Rank removed = addTop(topStickers, rank);
        if (removed != null) removed.stickerDocument = null;
        if (removed != rank && rank.stickerDocument == null) rank.stickerDocument = media.get();
    }

    void endDialog(long id, String label) {
        if (exchanged > 0) {
            result.scannedChats++;
            // A read-only subscription should not win a conversation ranking.
            if (outgoing > 0 && label != null && !label.isEmpty()) {
                Rank rank = new Rank(id, label, exchanged);
                if (id > 0) addTop(result.contacts, rank);
                else if (result.group == null || BEST.compare(rank, result.group) < 0) result.group = rank;
            }
        }
        exchanged = outgoing = 0;
    }

    YearReport finish() {
        result.words = words.top();
        result.emoji = emoji.top();
        result.stickerFormat = 1;
        result.stickerList = topStickers;
        result.generatedAt = System.currentTimeMillis();
        return result;
    }

    private static Rank addTop(ArrayList<Rank> top, Rank rank) {
        if (top.size() == 5 && BEST.compare(top.get(4), rank) <= 0) return rank;
        top.add(rank);
        top.sort(BEST);
        return top.size() > 5 ? top.remove(5) : null;
    }

    private static final class Frequency<T> {
        final Map<T, Rank> counts = new HashMap<>();
        final int limit;
        boolean available = true;

        Frequency(int limit) {
            this.limit = limit;
        }

        Rank add(T key, long id, String label) {
            if (!available) return null;
            Rank rank = counts.get(key);
            if (rank != null) {
                rank.value++;
            } else if (counts.size() < limit) {
                rank = new Rank(id, label, 1);
                counts.put(key, rank);
            } else {
                available = false;
                counts.clear();
            }
            return rank;
        }

        ArrayList<Rank> top() {
            ArrayList<Rank> top = new ArrayList<>();
            for (Rank rank : counts.values()) addTop(top, rank);
            counts.clear();
            return top;
        }
    }
}
