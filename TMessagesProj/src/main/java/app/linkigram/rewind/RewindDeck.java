package app.linkigram.rewind;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;

import java.text.DateFormat;
import java.text.DateFormatSymbols;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import app.linkigram.rewind.YearReport.Rank;

import static org.telegram.messenger.LocaleController.getString;

/** Presentation model shared by the viewer, accessibility descriptions and export. */
final class RewindDeck {
    enum Kind { HELLO, SENT, RECEIVED, FRIEND, CONTACTS, GROUP, MONTH, DAY, PERIOD, CAMERA, NOTES, VOICE,
        EMOJI, STICKERS, WORDS, LETTER, DAYS, PLAYER, TRACK, ARTIST, TIME, TITLE, SUMMARY }

    static final class Card {
        final Kind kind;
        final String heading;
        String value = "", detail = "";
        long counter = -1;
        boolean privateValue;
        List<Rank> list;

        Card(Kind kind, int heading) {
            this.kind = kind;
            this.heading = getString(heading);
        }

        Card text(String value, String detail, boolean personal) {
            this.value = clean(value);
            this.detail = detail;
            this.privateValue = personal;
            return this;
        }

        Card list(List<Rank> list) {
            this.list = list;
            return this;
        }

        String value(boolean hide) {
            return hide && privateValue ? "•••" : value;
        }

        String rank(int i, boolean hide) {
            if (hide) return "#" + (i + 1);
            String name = clean(list.get(i).label);
            return name.isEmpty() ? "#" + (i + 1) : name;
        }

        static String clean(String value) {
            if (value == null) return "";
            return value.replace('\n', ' ').replace('\r', ' ').trim();
        }
    }

    final ArrayList<Card> cards = new ArrayList<>();
    final YearReport report;
    final NumberFormat numbers;
    final String source;
    final String snapshot;
    final String yearLabel;
    final String[] months;
    final int month, day, dayMonthStart, dayMonthSize, dayWeekOffset, dayCount;
    final int period;
    final TLRPC.User user;

    RewindDeck(int account, YearReport r) {
        report = r;
        user = UserConfig.getInstance(account).getCurrentUser();
        Locale locale = LocaleController.getInstance().getCurrentLocale();
        if (locale == null) locale = Locale.getDefault();
        numbers = NumberFormat.getIntegerInstance(locale);
        yearLabel = Integer.toString(r.year);
        source = getString(r.remoteAdded > 0 ? R.string.RewindExtended : R.string.RewindLocal);
        snapshot = DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(r.generatedAt);
        months = DateFormatSymbols.getInstance(locale).getMonths();
        month = YearReport.peak(r.months);
        day = YearReport.peak(r.days);
        period = YearReport.peak(r.periods());
        Calendar when = new GregorianCalendar(TimeZone.getTimeZone(r.zone), locale);
        when.clear();
        when.set(Calendar.YEAR, r.year);
        when.set(Calendar.DAY_OF_YEAR, day + 1);
        dayCount = when.getActualMaximum(Calendar.DAY_OF_YEAR);
        DateFormat date = DateFormat.getDateInstance(DateFormat.MEDIUM, locale);
        date.setTimeZone(when.getTimeZone());
        String bestDate = date.format(when.getTime());
        dayMonthStart = day + 1 - when.get(Calendar.DAY_OF_MONTH);
        dayMonthSize = when.getActualMaximum(Calendar.DAY_OF_MONTH);
        when.set(Calendar.DAY_OF_MONTH, 1);
        dayWeekOffset = (when.get(Calendar.DAY_OF_WEEK) - when.getFirstDayOfWeek() + 7) % 7;

        String name = user == null ? "" : user.first_name;
        if (name == null || name.trim().isEmpty()) name = yearLabel;
        add(Kind.HELLO, R.string.RewindHello).text(name, getString(R.string.RewindStory), true);
        if (r.sent > 0) count(Kind.SENT, R.string.RewindSent, r.sent);
        if (r.received > 0) count(Kind.RECEIVED, R.string.RewindReceived, r.received);
        if (!r.contacts.isEmpty()) {
            Rank first = r.contacts.get(0);
            add(Kind.FRIEND, R.string.RewindFriend).text(first.label, messages(first.value), true);
            if (r.contacts.size() > 1) add(Kind.CONTACTS, R.string.RewindContacts).list(r.contacts);
        }
        if (r.group != null) add(Kind.GROUP, R.string.RewindGroup).text(r.group.label, messages(r.group.value), true);
        if (r.sent > 0) {
            add(Kind.MONTH, R.string.RewindMonth).text(months[month], sent(r.months[month]), false);
            add(Kind.DAY, R.string.RewindDay).text(bestDate, sent(r.days[day]), false);
            add(Kind.PERIOD, R.string.RewindPeriod)
                    .text(String.format(locale, "%02d–%02d", period * 6, period * 6 + 6), sent(r.periods()[period]), false);
        }
        if (r.photos + r.videos > 0) add(Kind.CAMERA, R.string.RewindCamera);
        if (r.voice + r.round > 0) add(Kind.NOTES, R.string.RewindNotes);
        if (r.voiceSeconds > 0) add(Kind.VOICE, R.string.RewindVoice).text(duration(Math.round(r.voiceSeconds * 1000)), "", false);
        if (!r.emoji.isEmpty()) add(Kind.EMOJI, R.string.RewindEmoji).list(r.emoji);
        if (!r.stickerList.isEmpty()) add(Kind.STICKERS, R.string.RewindStickers).list(r.stickerList);
        if (!r.words.isEmpty()) add(Kind.WORDS, R.string.RewindWords).list(r.words);
        if (r.longestLength > 0) count(Kind.LETTER, R.string.RewindLetter, r.longestLength).detail = getString(R.string.RewindChars);
        if (r.activeDays > 0) count(Kind.DAYS, R.string.RewindDays, r.activeDays);
        if (r.listenedMs > 0) {
            if (r.trackCount > 0) count(Kind.PLAYER, R.string.RewindPlayer, r.trackCount);
            if (r.track != null) add(Kind.TRACK, R.string.RewindTrack).text(r.track.label, duration(r.track.value), true);
            if (r.artist != null) add(Kind.ARTIST, R.string.RewindArtist).text(r.artist.label, duration(r.artist.value), true);
            add(Kind.TIME, R.string.RewindTime).text(duration(r.listenedMs), "", false);
        }
        if (r.title() != null) {
            add(Kind.TITLE, R.string.RewindTitle).text(getString(title(r.title())), "", false);
            count(Kind.SUMMARY, R.string.RewindSummary, (long) r.sent + r.received).detail = getString(R.string.SearchMessages);
        }
    }

    String messages(long n) {
        return getString(R.string.SearchMessages) + " · " + numbers.format(n);
    }

    String sent(long n) {
        return getString(R.string.CountSent) + " · " + numbers.format(n);
    }

    static String duration(long ms) {
        return LocaleController.formatShortDuration((int) Math.max(1, Math.round(ms / 1000d)));
    }

    private Card add(Kind kind, int title) {
        Card card = new Card(kind, title);
        cards.add(card);
        return card;
    }

    private Card count(Kind kind, int title, long count) {
        Card card = add(kind, title);
        card.counter = count;
        card.value = numbers.format(count);
        return card;
    }

    private static int title(YearReport.Title title) {
        switch (title) {
            case NIGHT: return R.string.RewindNight;
            case STICKERS: return R.string.RewindStickerFan;
            case VOICE: return R.string.RewindVoiceFan;
            case MUSIC: return R.string.RewindMusicFan;
            case SOCIAL: return R.string.RewindSocial;
            case OBSERVER: return R.string.RewindObserver;
            case WRITER: return R.string.RewindWriter;
            default: return R.string.RewindRegular;
        }
    }
}
