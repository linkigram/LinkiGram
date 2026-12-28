package app.linkigram.rewind;

import java.util.HashSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Remote IDs are short-lived and scoped to one dialog (message IDs are not globally unique). */
final class HistoryWindow {
    static final int PAGE_SIZE = 100;
    private static final Pattern WAIT = Pattern.compile("FLOOD_(?:PREMIUM_)?WAIT_([0-9]+)");
    private final HashSet<Integer> ids = new HashSet<>();

    static final class DialogCursor {
        private record Position(int date, long peer, int message) {}
        private final HashSet<Position> visited = new HashSet<>();
        private int date = Integer.MAX_VALUE;

        boolean advance(int date, long peer, int message) {
            if (date > this.date) return false;
            if (date < this.date) {
                this.date = date;
                visited.clear();
            }
            return visited.add(new Position(date, peer, message));
        }
    }

    boolean add(int id) {
        return id > 0 && ids.add(id);
    }

    boolean contains(int id) {
        return ids.contains(id);
    }

    static long floodSeconds(int code, String message) {
        if (message != null) {
            Matcher m = WAIT.matcher(message);
            if (m.find()) {
                try {
                    return Math.max(1L, Long.parseLong(m.group(1)));
                } catch (NumberFormatException ignored) {
                    return 86400;
                }
            }
        }
        return code == 420 ? 60 : 0;
    }
}
