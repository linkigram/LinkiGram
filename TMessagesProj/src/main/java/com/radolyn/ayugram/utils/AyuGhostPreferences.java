package com.radolyn.ayugram.utils;

import android.content.SharedPreferences;

import org.telegram.messenger.UserConfig;

import tw.nekomimi.nekogram.NekoConfig;

public class AyuGhostPreferences {
    public static final String ghostReadExclusionPrefix = "ghostModeReadExclusion_";
    public static final String ghostTypingExclusionPrefix = "ghostModeTypingExclusion_";
    static final String normalChatPrefix = "ghostNormalChat_";

    public static boolean isReadExcluded(int account, long dialogId) {
        return excluded(account, dialogId, ghostReadExclusionPrefix);
    }

    public static boolean isTypingExcluded(int account, long dialogId) {
        return excluded(account, dialogId, ghostTypingExclusionPrefix);
    }

    public static void setGhostModeReadExclusion(int account, long dialogId, boolean value) {
        setExcluded(account, dialogId, ghostReadExclusionPrefix, value);
    }

    public static void setGhostModeTypingExclusion(int account, long dialogId, boolean value) {
        setExcluded(account, dialogId, ghostTypingExclusionPrefix, value);
    }

    public static boolean getGhostModeReadExclusion(long dialogId) {
        return isReadExcluded(UserConfig.selectedAccount, dialogId);
    }

    public static boolean getGhostModeTypingExclusion(long dialogId) {
        return isTypingExcluded(UserConfig.selectedAccount, dialogId);
    }

    public static void setGhostModeReadExclusion(long dialogId, boolean value) {
        setGhostModeReadExclusion(UserConfig.selectedAccount, dialogId, value);
    }

    public static void setGhostModeTypingExclusion(long dialogId, boolean value) {
        setGhostModeTypingExclusion(UserConfig.selectedAccount, dialogId, value);
    }

    public static void resetChatExclusions(int account, long dialogId) {
        long owner = UserConfig.getInstance(account).getClientUserId();
        if (owner == 0 || dialogId == 0) return;
        String scope = owner + "_" + dialogId;
        NekoConfig.getPreferences().edit()
                .putBoolean(ghostReadExclusionPrefix + scope, false)
                .putBoolean(ghostTypingExclusionPrefix + scope, false)
                .apply();
    }

    private static boolean excluded(int account, long dialogId, String prefix) {
        long owner = UserConfig.getInstance(account).getClientUserId();
        if (owner == 0 || dialogId == 0) return false;
        String scope = owner + "_" + dialogId;
        SharedPreferences preferences = NekoConfig.getPreferences();
        String key = prefix + scope;
        if (preferences.contains(key)) return read(preferences, key);
        key = normalChatPrefix + scope;
        if (preferences.contains(key)) return read(preferences, key);
        return read(preferences, prefix + Math.abs(dialogId));
    }

    private static void setExcluded(int account, long dialogId, String prefix, boolean value) {
        long owner = UserConfig.getInstance(account).getClientUserId();
        if (owner != 0 && dialogId != 0) {
            NekoConfig.getPreferences().edit().putBoolean(prefix + owner + "_" + dialogId, value).apply();
        }
    }

    private static boolean read(SharedPreferences preferences, String key) {
        try {
            return preferences.getBoolean(key, false);
        } catch (ClassCastException ignored) {
            return false;
        }
    }
}
