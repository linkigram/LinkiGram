package com.radolyn.ayugram.utils;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Map;

/** Imports LinkiGram's explicit settings and its archive defaults on upgrade. */
public final class AyuLegacySettings {
    private static final String MIGRATED = "LinkiGramAyuArchiveSettingsImported";
    private static final String DELETED_EXCLUSION = "saveDeletedExclusion_";

    private AyuLegacySettings() {
    }

    public static synchronized void migrate(Context context, SharedPreferences target) {
        if (target.getBoolean(MIGRATED, false)) {
            return;
        }
        Map<String, ?> legacy = context.getSharedPreferences("nimarkoconfig", Context.MODE_PRIVATE).getAll();
        SharedPreferences.Editor editor = target.edit();
        if (!legacy.isEmpty()) {
            migrateBoolean(legacy, target, editor, "saveDeletedMessages", "EnableSaveDeletedMessages", true);
            migrateBoolean(legacy, target, editor, "enableSaveEditsHistory", "EnableSaveEditsHistory", false);
            migrateBoolean(legacy, target, editor, "saveInArchivedChats", "SaveInArchivedChats", false);
            migrateBoolean(legacy, target, editor, "saveMediaFiles", "MessageSavingSaveMedia", false);
            migrateBoolean(legacy, target, editor, "saveLocalLastSeen", "SaveLocalLastSeen", false);
            migrateBoolean(legacy, target, editor, "saveReadDate", "OEAyuSaveReadDate", false);
            migrateBoolean(legacy, target, editor, "saveDeletedInPrivateChats", "SaveDeletedInPrivateChats", true);
            migrateBoolean(legacy, target, editor, "saveDeletedInGroups", "SaveDeletedInGroups", true);
            migrateBoolean(legacy, target, editor, "saveDeletedInChannels", "SaveDeletedInChannels", true);
            migrateBoolean(legacy, target, editor, "saveDeletedMessageForBotUser", "SaveDeletedMessageForBotUser", false);
            migrateBoolean(legacy, target, editor, "saveDeletedMessageForBot", "SaveDeletedMessageForBot", false);
            migrateBoolean(legacy, target, editor, "saveMediaInPrivateChats", "SaveMediaInPrivateChats", true);
            migrateBoolean(legacy, target, editor, "saveMediaInPublicChannels", "SaveMediaInPublicChannels", true);
            migrateBoolean(legacy, target, editor, "saveMediaInPrivateChannels", "SaveMediaInPrivateChannels", true);
            migrateBoolean(legacy, target, editor, "saveMediaInPublicGroups", "SaveMediaInPublicGroups", true);
            migrateBoolean(legacy, target, editor, "saveMediaInPrivateGroups", "SaveMediaInPrivateGroups", true);
            migrateBoolean(legacy, target, editor, "translucentDeletedMessages", "TranslucentDeletedMessages", true);
            for (Map.Entry<String, ?> entry : legacy.entrySet()) {
                String key = entry.getKey();
                if (key.startsWith(DELETED_EXCLUSION) && !target.contains(key)
                        && entry.getValue() instanceof Boolean && positiveId(key.substring(DELETED_EXCLUSION.length()))) {
                    editor.putBoolean(key, (Boolean) entry.getValue());
                }
            }
        }
        editor.putBoolean(MIGRATED, true).apply();
    }

    private static void migrateBoolean(Map<String, ?> legacy, SharedPreferences target,
                                       SharedPreferences.Editor editor, String oldKey, String newKey, boolean oldDefault) {
        if (target.contains(newKey)) {
            return;
        }
        Object value = legacy.get(oldKey);
        if (value instanceof Boolean) {
            editor.putBoolean(newKey, (Boolean) value);
        } else if (value == null) {
            editor.putBoolean(newKey, oldDefault);
        }
    }

    private static boolean positiveId(String value) {
        try {
            long id = Long.parseLong(value);
            return id > 0 && Long.toString(id).equals(value);
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
