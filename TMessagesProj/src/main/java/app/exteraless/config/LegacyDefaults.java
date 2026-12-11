package app.exteraless.config;

import android.content.SharedPreferences;
import android.content.pm.PackageInfo;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import xyz.nextalone.nagram.helper.DoubleTap;

public abstract class LegacyDefaults {

    private static final String MARKER = "OELegacyDefaultsPinned";
    private static final String GENERATION = "OELegacyDefaultsGeneration";

    private static final int CURRENT_GENERATION = 4;

    private static final String[] BOOL_KEYS = {
            "showAddToSavedMessages",
            "showViewHistory",
            "showAdminActions",
            "showChangePermissions",
            "showMessageDetails",
            "showTranslate",
            "showRepeat",
    };

    private static final int[] BOOL_GENERATIONS = {1, 1, 1, 1, 1, 1, 1};

    public static void pin(SharedPreferences preferences) {
        if (preferences == null) {
            return;
        }
        int pinned = preferences.getInt(GENERATION, preferences.getBoolean(MARKER, false) ? 1 : 0);
        if (pinned >= CURRENT_GENERATION) {
            return;
        }
        SharedPreferences.Editor editor = preferences.edit();
        editor.putBoolean(MARKER, true);
        editor.putInt(GENERATION, CURRENT_GENERATION);
        if (pinned == 2 && preferences.getBoolean("UseChatAttachEnterMenu", false)) {
            // Generation 2 forced the input menu on when the choice was absent.
            editor.remove("UseChatAttachEnterMenu");
        }
        if (pinned > 0) {
            var previousActions = preferences.getAll();
            Object previousIncoming = previousActions.get("DoubleTapAction");
            Object previousOutgoing = previousActions.get("DoubleTapActionOut");
            // Earlier generations wrote these actions for users without an explicit choice.
            if (Integer.valueOf(DoubleTap.DOUBLE_TAP_ACTION_TRANSLATE).equals(previousIncoming)) {
                editor.remove("DoubleTapAction");
            }
            if (Integer.valueOf(DoubleTap.DOUBLE_TAP_ACTION_EDIT).equals(previousOutgoing)) {
                editor.remove("DoubleTapActionOut");
            }
        }
        if (pinned > 0 || installedBeforeThisBuild()) {
            for (int a = 0; a < BOOL_KEYS.length; a++) {
                if (BOOL_GENERATIONS[a] > pinned && !preferences.contains(BOOL_KEYS[a])) {
                    editor.putBoolean(BOOL_KEYS[a], true);
                }
            }
        }
        editor.apply();
    }

    public static void keepPinned(SharedPreferences.Editor editor) {
        editor.putBoolean(MARKER, true);
        editor.putInt(GENERATION, CURRENT_GENERATION);
    }

    private static boolean installedBeforeThisBuild() {
        try {
            PackageInfo info = ApplicationLoader.applicationContext.getPackageManager()
                    .getPackageInfo(ApplicationLoader.applicationContext.getPackageName(), 0);
            return info.lastUpdateTime > info.firstInstallTime;
        } catch (Exception e) {
            FileLog.e(e);
            return true;
        }
    }
}
