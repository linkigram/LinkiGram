package app.nimarkogram.messenger.appearance;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.Theme;

import java.util.Locale;
import java.util.regex.Pattern;

/** The LinkiGram settings badge palette, shared by the hub and Settings. */
public final class SettingsIconColors {
    public static final int NEUTRAL = 0;
    public static final int ACCENT = 1;
    public static final int ORIGINAL = 2;
    public static final int CUSTOM = 3;

    private static final String MODE_KEY = "settingsIconColorMode";
    private static final String COLOR_KEY = "settingsIconCustomColor";
    private static final int DEFAULT_CUSTOM = 0xFF7E72DE;
    private static final Pattern RGB_HEX = Pattern.compile("#?[0-9a-fA-F]{6}");

    private SettingsIconColors() {}

    private static SharedPreferences preferences() {
        return ApplicationLoader.applicationContext.getSharedPreferences("nimarkoconfig", Context.MODE_PRIVATE);
    }

    private static int readInt(String key, int fallback) {
        try {
            return preferences().getInt(key, fallback);
        } catch (ClassCastException ignored) {
            return fallback;
        }
    }

    public static int mode() {
        final int value = readInt(MODE_KEY, NEUTRAL);
        return value >= NEUTRAL && value <= CUSTOM ? value : NEUTRAL;
    }

    public static int customColor() {
        return readInt(COLOR_KEY, DEFAULT_CUSTOM) | 0xFF000000;
    }

    public static void setMode(int mode) {
        if (mode == NEUTRAL || mode == ACCENT || mode == ORIGINAL) {
            preferences().edit().putInt(MODE_KEY, mode).apply();
        }
    }

    public static boolean setCustomColor(CharSequence input) {
        final String value = input == null ? "" : input.toString().trim();
        if (!RGB_HEX.matcher(value).matches()) return false;
        final int color = Integer.parseInt(value.startsWith("#") ? value.substring(1) : value, 16);
        preferences().edit().putInt(COLOR_KEY, color | 0xFF000000).putInt(MODE_KEY, CUSTOM).apply();
        return true;
    }

    public static String customColorLabel() {
        return String.format(Locale.ROOT, "#%06X", customColor() & 0xFFFFFF);
    }

    public static long styleToken() {
        return ((long) mode() << 32) | (customColor() & 0xFFFFFFFFL);
    }

    public static Palette resolve(int originalTop, int originalBottom, Theme.ResourcesProvider resources) {
        final int mode = mode();
        if (mode == ORIGINAL) return new Palette(originalTop, originalBottom, 0xFFFFFFFF);

        final boolean dark = resources != null ? resources.isDark() : Theme.isCurrentThemeDark();
        if (mode == NEUTRAL) {
            final int plate = dark ? 0xFF2E2E33 : 0xFFE6E6EB;
            return new Palette(plate, plate, dark ? 0xFFF2F2F7 : 0xFF17171A);
        }

        final int glyph = mode == CUSTOM ? customColor() : Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, resources);
        final int plate = ColorUtils.blendARGB(Theme.getColor(Theme.key_windowBackgroundWhite, resources),
                glyph, dark ? 0.22f : 0.12f);
        return new Palette(plate, plate, glyph);
    }

    public static final class Palette {
        public final int top;
        public final int bottom;
        public final int glyph;

        private Palette(int top, int bottom, int glyph) {
            this.top = top;
            this.bottom = bottom;
            this.glyph = glyph;
        }
    }
}
