package app.nimarkogram.messenger.nfc;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;

final class LinkiShareSettings {
    private static final String EVERYWHERE = "linkiShareEverywhere";
    private static final SharedPreferences preferences = ApplicationLoader.applicationContext
            .getSharedPreferences("nimarkoconfig", Context.MODE_PRIVATE);
    private static volatile boolean everywhere = preferences.getBoolean(EVERYWHERE, false);

    private LinkiShareSettings() {
    }

    static boolean isEnabledEverywhere() {
        return everywhere;
    }

    static void setEnabledEverywhere(boolean enabled) {
        everywhere = enabled;
        preferences.edit().putBoolean(EVERYWHERE, enabled).apply();
    }
}
