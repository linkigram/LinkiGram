package app.linkigram.rewind;

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.TimeZone;

/** All message timestamps use one local calendar, including on a DST boundary. */
final class RewindYear {
    final int year;
    final long start;
    final long end;
    final Calendar calendar;

    RewindYear(int year, TimeZone zone) {
        this.year = year;
        calendar = new GregorianCalendar(zone);
        calendar.clear();
        calendar.set(year, Calendar.JANUARY, 1);
        start = calendar.getTimeInMillis() / 1000;
        calendar.add(Calendar.YEAR, 1);
        end = calendar.getTimeInMillis() / 1000;
    }

    boolean contains(long seconds) {
        return seconds >= start && seconds < end;
    }

    static boolean inSeason(Calendar now) {
        int month = now.get(Calendar.MONTH);
        int day = now.get(Calendar.DAY_OF_MONTH);
        return (month == Calendar.DECEMBER && day >= 25) || (month == Calendar.JANUARY && day <= 15);
    }

    static int featured(Calendar now) {
        return now.get(Calendar.YEAR) - (now.get(Calendar.MONTH) == Calendar.JANUARY && inSeason(now) ? 1 : 0);
    }
}
