package app.nimarkogram.messenger.appearance;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.NotificationCenter;

public final class WinterAppearance {
    private static final String SNOW_KEY = "drawSnowEverywhere";
    private static final String HOLIDAY_KEY = "holidayStyleEnabled";

    private static final SharedPreferences preferences = ApplicationLoader.applicationContext
            .getSharedPreferences("nimarkoconfig", Context.MODE_PRIVATE);
    private static boolean wallpaperSnow = preferences.getBoolean(SNOW_KEY, true);
    private static boolean holidayStyle = preferences.getBoolean(HOLIDAY_KEY, false);

    private WinterAppearance() {
    }

    public static boolean hasWallpaperSnow() {
        return wallpaperSnow && !MaterialYou.enabled();
    }

    public static boolean isHolidayStyleEnabled() {
        return holidayStyle && !MaterialYou.enabled();
    }

    public static void setWallpaperSnow(boolean enabled) {
        if (wallpaperSnow != enabled) {
            wallpaperSnow = enabled;
            update(SNOW_KEY, enabled);
        }
    }

    public static void setHolidayStyle(boolean enabled) {
        if (holidayStyle != enabled) {
            holidayStyle = enabled;
            update(HOLIDAY_KEY, enabled);
        }
    }

    private static void update(String key, boolean enabled) {
        preferences.edit().putBoolean(key, enabled).apply();
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.linkiWinterAppearanceChanged);
    }
}
