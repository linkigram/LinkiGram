package com.radolyn.ayugram.utils;

import android.content.SharedPreferences;

import java.util.Map;

public final class AyuGhostMigration {
    private AyuGhostMigration() {
    }

    public static void apply(SharedPreferences target, SharedPreferences.Editor editor, Map<String, ?> legacy) {
        putIfUnset(target, editor, "sendReadMessagePackets", inverted(legacy.get("ghostReadReceipts")));
        putIfUnset(target, editor, "sendOnlinePackets", inverted(legacy.get("ghostOnline")));
        putIfUnset(target, editor, "sendUploadProgress", inverted(legacy.get("ghostTyping")));

        Object recording = legacy.get("ghostRecording");
        if (!(recording instanceof Boolean)) recording = legacy.get("ghostTyping");
        Boolean sendsRecording = inverted(recording);
        if (sendsRecording == null && target.contains("sendUploadProgress")) {
            Object typing = target.getAll().get("sendUploadProgress");
            if (typing instanceof Boolean) sendsRecording = (Boolean) typing;
        }
        putIfUnset(target, editor, "sendRecordingStatus", sendsRecording);

        Object stories = legacy.get("ghostStories");
        Object hiddenViews = legacy.get("hideStoryViews");
        if (stories instanceof Boolean || hiddenViews instanceof Boolean) {
            putIfUnset(target, editor, "sendReadStoriesPackets", !Boolean.TRUE.equals(stories) && !Boolean.TRUE.equals(hiddenViews));
        }
        if (legacy.get("ghostOfflineAfterSend") instanceof Boolean) {
            putIfUnset(target, editor, "sendOfflinePacketAfterOnline", (Boolean) legacy.get("ghostOfflineAfterSend"));
        }
        if (legacy.containsKey("ghostReadAfterSend") || legacy.containsKey("ghostReadAfterSendOptInV2")) {
            putIfUnset(target, editor, "markReadAfterSend", Boolean.TRUE.equals(legacy.get("ghostReadAfterSendOptInV2"))
                    && Boolean.TRUE.equals(legacy.get("ghostReadAfterSend")));
        }
        for (Map.Entry<String, ?> entry : legacy.entrySet()) {
            if (entry.getValue() instanceof Boolean && isLegacyException(entry.getKey())) {
                putIfUnset(target, editor, entry.getKey(), (Boolean) entry.getValue());
            }
        }
    }

    private static Boolean inverted(Object value) {
        return value instanceof Boolean ? !(Boolean) value : null;
    }

    private static void putIfUnset(SharedPreferences target, SharedPreferences.Editor editor, String key, Boolean value) {
        if (value != null && !target.contains(key)) editor.putBoolean(key, value);
    }

    private static boolean isLegacyException(String key) {
        if (key.startsWith(AyuGhostPreferences.normalChatPrefix)) {
            String[] parts = key.substring(AyuGhostPreferences.normalChatPrefix.length()).split("_", -1);
            return parts.length == 2 && validId(parts[0], false) && validId(parts[1], true);
        }
        for (String prefix : new String[]{AyuGhostPreferences.ghostReadExclusionPrefix, AyuGhostPreferences.ghostTypingExclusionPrefix}) {
            if (key.startsWith(prefix)) return validId(key.substring(prefix.length()), false);
        }
        return false;
    }

    private static boolean validId(String text, boolean signed) {
        try {
            long id = Long.parseLong(text);
            return (signed ? id != 0 : id > 0) && Long.toString(id).equals(text);
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
