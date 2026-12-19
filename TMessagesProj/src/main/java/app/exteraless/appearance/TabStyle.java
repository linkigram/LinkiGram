package app.exteraless.appearance;

import android.content.SharedPreferences;
import android.graphics.RectF;

import org.telegram.messenger.ApplicationLoader;
import app.nimarkogram.messenger.appearance.ClientTheme;

import static org.telegram.messenger.AndroidUtilities.dp;

/** Shared by the real tab bar and editor. Unset geometry follows the current navigation mode. */
public final class TabStyle {
    private TabStyle() {}

    public enum Option {
        ICON, LABEL, OFFSET, SPACE, INNER, OUTER, HEIGHT, RADIUS, PILL_RADIUS,
        PILL_WIDTH, PILL_HEIGHT, TRANSPARENCY, ACTIVE, INACTIVE, MOTION, DURATION, HAPTICS, HIDE_FEED;

        private int value;
        private boolean loaded;

        public int get(int fallback) {
            if ((this == ACTIVE || this == INACTIVE) && ClientTheme.hasPreset()) return fallback;
            if (!loaded && ApplicationLoader.applicationContext != null) {
                value = prefs().getInt(name(), Integer.MIN_VALUE);
                loaded = true;
            }
            return !loaded || value == Integer.MIN_VALUE ? fallback : value;
        }

        public void set(int v) {
            value = v;
            loaded = true;
            prefs().edit().putInt(name(), v).apply();
        }
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("linki_tabs", 0);
    }

    public static void reset() {
        prefs().edit().clear().apply();
        for (Option option : Option.values()) option.loaded = false;
    }

    // Keep pager IDs stable. Feed/contacts and settings/calls are interchangeable slots.
    public static String order() {
        String order = prefs().getString("order", "0123");
        return order.length() == 4 && order.contains("0") && order.contains("1")
                && order.contains("2") && order.contains("3") ? order : "0123";
    }

    public static void reorder(String order) {
        prefs().edit().putString("order", order).apply();
    }

    public static int[] indices() {
        String order = order();
        int[] result = new int[6];
        int i = 0;
        for (int j = 0; j < 4; j++) {
            switch (order.charAt(j)) {
                case '0': result[i++] = 0; break;
                case '1': result[i++] = 5; result[i++] = 1; break;
                case '2': result[i++] = 2; result[i++] = 3; break;
                case '3': result[i++] = 4; break;
            }
        }
        return result;
    }

    public static int alpha() {
        return Math.round(255f * (100 - Option.TRANSPARENCY.get(0)) / 100f);
    }

    public static float shape(RectF rect) {
        rect.inset(rect.width() * (100 - Option.PILL_WIDTH.get(100)) / 200f,
                rect.height() * (100 - Option.PILL_HEIGHT.get(100)) / 200f);
        return Math.min(dp(Option.PILL_RADIUS.get(64)), Math.min(rect.width(), rect.height()) / 2f);
    }
}
