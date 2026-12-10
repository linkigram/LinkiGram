package com.radolyn.ayugram.utils;

import android.content.SharedPreferences;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;

import tw.nekomimi.nekogram.NekoConfig;
import tw.nekomimi.nekogram.config.ConfigItem;

public enum AyuPrivacyPreset {
    NORMAL(R.string.NM_PresetNormal, true, false),
    INVISIBLE(R.string.NM_PresetGhost, false, false),
    PARANOIA(R.string.NM_PresetParanoia, false, true);

    public final int title;
    private final boolean sendPresence;
    private final boolean offlineAfterSend;

    AyuPrivacyPreset(int title, boolean sendPresence, boolean offlineAfterSend) {
        this.title = title;
        this.sendPresence = sendPresence;
        this.offlineAfterSend = offlineAfterSend;
    }

    public static AyuPrivacyPreset current() {
        for (AyuPrivacyPreset preset : values()) {
            if (preset.matches()) return preset;
        }
        return null;
    }

    public static String currentLabel() {
        AyuPrivacyPreset preset = current();
        return LocaleController.getString(preset == null ? R.string.NM_PresetCustom : preset.title);
    }

    private boolean matches() {
        return !NekoConfig.markReadAfterSend.Bool()
                && NekoConfig.sendReadMessagePackets.Bool() == sendPresence
                && NekoConfig.sendReadStoriesPackets.Bool() == sendPresence
                && NekoConfig.sendOnlinePackets.Bool() == sendPresence
                && NekoConfig.sendUploadProgress.Bool() == sendPresence
                && NekoConfig.sendRecordingStatus.Bool() == sendPresence
                && NekoConfig.sendOfflinePacketAfterOnline.Bool() == offlineAfterSend;
    }

    public void apply() {
        synchronized (NekoConfig.sync) {
            SharedPreferences.Editor settings = NekoConfig.getPreferences().edit();
            set(settings, NekoConfig.markReadAfterSend, false);
            set(settings, NekoConfig.sendReadMessagePackets, sendPresence);
            set(settings, NekoConfig.sendReadStoriesPackets, sendPresence);
            set(settings, NekoConfig.sendOnlinePackets, sendPresence);
            set(settings, NekoConfig.sendUploadProgress, sendPresence);
            set(settings, NekoConfig.sendRecordingStatus, sendPresence);
            set(settings, NekoConfig.sendOfflinePacketAfterOnline, offlineAfterSend);
            settings.apply();
        }
        if (!sendPresence) AyuGhostUtils.setOfflineForAllAccounts();
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            if (UserConfig.isValidAccount(account)) {
                NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.mainUserInfoChanged);
            }
        }
    }

    private static void set(SharedPreferences.Editor editor, ConfigItem item, boolean value) {
        item.changed(value);
        editor.putBoolean(item.getKey(), value);
    }
}
