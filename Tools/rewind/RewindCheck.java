package app.linkigram.rewind;

import java.util.Calendar;
import java.util.EnumSet;
import java.util.GregorianCalendar;
import java.util.TimeZone;

public final class RewindCheck {
    private static void check(boolean value, String test) {
        if (!value) throw new AssertionError(test);
    }

    private static void calendar() {
        Calendar date = new GregorianCalendar(2031, Calendar.DECEMBER, 24);
        check(!RewindYear.inSeason(date), "Dec 24");
        date.add(Calendar.DAY_OF_YEAR, 1);
        check(RewindYear.inSeason(date) && RewindYear.featured(date) == 2031, "Dec 25");
        date.add(Calendar.DAY_OF_YEAR, 21);
        check(RewindYear.inSeason(date) && RewindYear.featured(date) == 2031, "Jan 15");
        date.add(Calendar.DAY_OF_YEAR, 1);
        check(!RewindYear.inSeason(date) && RewindYear.featured(date) == 2032, "Jan 16");
        for (String zone : new String[]{"UTC", "America/New_York", "Pacific/Kiritimati", "Asia/Kathmandu"}) {
            RewindYear leap = new RewindYear(2028, TimeZone.getTimeZone(zone));
            check(!leap.contains(leap.start - 1) && leap.contains(leap.start), "year start");
            check(!leap.contains(leap.end) && leap.contains(leap.end - 1), "year end");
            YearStats stats = new YearStats(leap);
            stats.message(2, 1, (int) leap.end - 1, true, "last");
            stats.message(2, 2, (int) leap.start, true, "first");
            check(stats.result.days[365] == 1 && stats.result.days[0] == 1, "local year boundaries");
            check(stats.result.hours[0] == 1 && stats.result.hours[23] == 1, "local hours");
            check(stats.result.activeDays == 2, "active days");
        }
    }

    private static void aggregate() {
        RewindYear year = new RewindYear(2028, TimeZone.getTimeZone("UTC"));
        YearStats stats = new YearStats(year);
        check(stats.result.title() == null, "no invented title");
        int date = (int) year.start;
        check(!stats.message(1, -1, date, true, null), "unsent");
        check(!stats.message(1, 1, date - 1, true, null), "old");
        check(!stats.message(1, 2, (int) year.end, true, null), "new");
        stats.message(1, 3, date, false, "ignored");
        check(stats.result.title() == YearReport.Title.OBSERVER, "observer");
        stats.endDialog(1, "ReadOnly");
        for (int i = 1; i <= 7; i++) {
            for (int j = 1; j <= i; j++) stats.message(i, j, date, true, "Привет привет hello");
            stats.endDialog(i, "Contact-" + i);
        }
        stats.message(-10, 4, date + 59 * 86400, true, "Longest 🚀 message here https://example.com/hidden user@example.org");
        stats.message(-10, 5, date + 59 * 86400, false, "");
        stats.endDialog(-10, "Group");
        stats.emoji("🌈");
        stats.emoji("🌈");
        stats.sticker(13, () -> new byte[]{13});
        stats.sticker(14, () -> new byte[]{14});
        stats.sticker(14, () -> { throw new AssertionError("serialize once"); });
        YearReport r = stats.finish();
        check(r.sent == 29 && r.received == 2 && r.scannedChats == 9, "totals");
        check(r.contacts.size() == 5 && r.contacts.get(0).id == 7 && r.contacts.get(4).id == 3, "rank");
        check(r.group.id == -10 && r.group.value == 2, "groups");
        check(r.days[59] == 1 && r.months[1] == 1 && r.activeDays == 2, "leap day");
        check(r.words.get(0).label.equals("привет") && r.words.get(0).value == 56, "words");
        check(r.words.stream().noneMatch(w -> w.label.equals("example") || w.label.equals("ignored")), "exclude urls, email and inbound text");
        check(r.emoji.get(0).value == 2 && r.stickerList.size() == 2 && r.stickerList.get(0).value == 2, "emoji vs sticker IDs");
        check(r.stickerList.get(0).stickerDocument[0] == 14 && r.stickerList.get(0).label.isEmpty(),
                "top sticker retains its own media reference");
        check(r.longestDialog == -10 && r.longestMessage == 4 && r.longestLength == "Longest 🚀 message here https://example.com/hidden user@example.org".length() - 1, "message length by code point");
        check(r.title() == YearReport.Title.NIGHT, "night title");
        r.stickers = 10;
        check(r.title() == YearReport.Title.STICKERS, "sticker title");
        r.stickers = 0;
        r.voice = 9;
        check(r.title() == YearReport.Title.VOICE, "voice title");
        r.listenedMs = 3600000;
        check(r.title() == YearReport.Title.MUSIC, "music title");
        r.voiceSeconds = 12.5;
        r.photos = 4;
        r.track = new YearReport.Rank(0, "My track", 2000);
        r.artist = new YearReport.Rank(0, "My artist", 2000);
        r.trackCount = 1;
        RewindDeck deck = new RewindDeck(0, r);
        EnumSet<RewindDeck.Kind> pages = EnumSet.noneOf(RewindDeck.Kind.class);
        for (RewindDeck.Card card : deck.cards) {
            check(pages.add(card.kind), "no duplicate card");
            if (card.privateValue) check(!card.value(true).contains(card.value), "private value");
            if (card.list != null) {
                for (int i = 0; i < card.list.size(); i++) check(card.rank(i, true).equals("#" + (i + 1)), "private ranks");
            }
        }
        check(pages.size() == 23 && pages.size() == RewindDeck.Kind.values().length, "all requested cards");
        check(deck.dayCount == 366 && deck.dayMonthStart == 0 && deck.dayMonthSize == 31, "calendar rendering");
        r.days[59] = 50;
        deck = new RewindDeck(0, r);
        check(deck.dayMonthStart == 31 && deck.dayMonthSize == 29, "calendar Feb 29");
        YearReport empty = new YearStats(year).finish();
        check(new RewindDeck(0, empty).cards.size() == 1, "missing data");
    }

    private static void playback() {
        ListeningClock clock = new ListeningClock();
        clock.sample(0, 0);
        clock.sample(1000, 1000);
        clock.sample(2000, 1000);
        clock.sample(3000, 120000);
        clock.sample(4000, 500);
        clock.sample(14000, 10500);
        check(clock.drain(false) == 0 && clock.drain(true) == 1000, "stalls, seeks, missing ticks");
        for (int t = 15000; t <= 29000; t += 1000) clock.sample(t, t - 3500);
        check(clock.drain(false) == 15000 && clock.drain(true) == 0, "flush once");
    }

    private static void history() {
        HistoryWindow a = new HistoryWindow(), b = new HistoryWindow();
        check(a.add(1) && !a.add(1) && a.contains(1) && !a.contains(2) && b.add(1), "per-dialog dedup");
        check(HistoryWindow.floodSeconds(420, "FLOOD_WAIT_123") == 123, "flood");
        check(HistoryWindow.floodSeconds(420, "FLOOD_PREMIUM_WAIT_14") == 14, "premium flood");
        HistoryWindow.DialogCursor cursor = new HistoryWindow.DialogCursor();
        check(cursor.advance(99, 1, 2) && cursor.advance(99, 2, 2), "same second, different dialog");
        check(!cursor.advance(99, 1, 2), "no repeated dialog page");
        check(cursor.advance(98, 1, 2) && !cursor.advance(99, 3, 2), "only paginates backwards");
        check(HistoryWindow.floodSeconds(400, "BAD_REQUEST") == 0, "other error");
    }

    public static void main(String[] args) {
        calendar();
        aggregate();
        playback();
        history();
        System.out.println("Rewind: calendar, aggregation, ranks, 23 cards, redaction, playback and history passed");
    }
}
