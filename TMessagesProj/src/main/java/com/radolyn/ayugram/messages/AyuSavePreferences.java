/*
 * This is the source code of AyuGram for Android.
 *
 * We do not and cannot prevent the use of our code,
 * but be respectful and credit the original author.
 *
 * Copyright @Radolyn, 2023
 */

package com.radolyn.ayugram.messages;


import com.radolyn.ayugram.utils.AyuLegacySettings;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;

import tw.nekomimi.nekogram.NekoConfig;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import xyz.nextalone.nagram.NaConfig;

public class AyuSavePreferences {
    public static final String saveExclusionPrefix = "saveDeletedExclusion_";
    public static final String saveEditedExclusionPrefix = "saveEditedExclusion_";
    public static ConcurrentHashMap<Long, Boolean> saveDeletedExclusions = new ConcurrentHashMap<>();
    public static ConcurrentHashMap<Long, Boolean> saveEditedExclusions = new ConcurrentHashMap<>();
    public static volatile boolean isSaveExclusionsLoaded = false;
    private final TLRPC.Message message;
    private final int accountId;
    private final long userId;
    private long dialogId = -1;
    private long topicId = -1;
    private int messageId = -1;
    private int requestCatchTime = -1;

    public AyuSavePreferences(TLRPC.Message msg, int accountId, long dialogId, long topicId, int messageId, int requestCatchTime) {
        this.message = msg;
        this.accountId = accountId;
        this.userId = UserConfig.getInstance(accountId).getClientUserId();

        if (msg == null) {
            return;
        }

        this.dialogId = dialogId;
        this.topicId = topicId;
        this.messageId = messageId;
        this.requestCatchTime = requestCatchTime;
    }

    public AyuSavePreferences(TLRPC.Message msg, int accountId) {
        this.message = msg;
        this.accountId = accountId;
        this.userId = UserConfig.getInstance(accountId).getClientUserId();

        if (msg == null) {
            return;
        }

        this.dialogId = msg.dialog_id;
        this.topicId = MessageObject.getTopicId(accountId, msg, false);
        this.messageId = msg.id;
        this.requestCatchTime = (int) (System.currentTimeMillis() / 1000);
    }

    public static boolean saveInDialogFolder(int accountId, long dialogId) {
        if (NaConfig.INSTANCE.getSaveInArchivedChats().Bool()) {
            return true;
        }
        try {
            TLRPC.Dialog dialog = MessagesController.getInstance(accountId).dialogs_dict.get(dialogId);
            return dialog == null || dialog.folder_id != 1;
        } catch (Exception e) {
            return true;
        }
    }

    public static void setSaveDeletedExclusion(long chatId, boolean value) {
        saveDeletedExclusions.put(Math.abs(chatId), value);
        NekoConfig.getPreferences().edit().putBoolean(saveExclusionPrefix + Math.abs(chatId), value).apply();
    }

    public static boolean getSaveDeletedExclusion(long chatId) {
        if (isSaveExclusionsLoaded) {
            return Boolean.TRUE.equals(saveDeletedExclusions.getOrDefault(Math.abs(chatId), false));
        } else {
            AyuLegacySettings.migrate(ApplicationLoader.applicationContext, NekoConfig.getPreferences());
            return NekoConfig.getPreferences().getBoolean(saveExclusionPrefix + Math.abs(chatId), false);
        }
    }

    public static boolean isSaveDeletedSkipped(long dialogId, long userId) {
        boolean marked = getSaveDeletedExclusion(dialogId) || userId != 0 && getSaveDeletedExclusion(userId);
        return NaConfig.INSTANCE.getSaveDeletedExceptionsMode().Int() == 1 ? !marked : marked;
    }

    public static void setSaveEditedExclusion(long chatId, boolean value) {
        saveEditedExclusions.put(Math.abs(chatId), value);
        NekoConfig.getPreferences().edit().putBoolean(saveEditedExclusionPrefix + Math.abs(chatId), value).apply();
    }

    public static boolean getSaveEditedExclusion(long chatId) {
        if (isSaveExclusionsLoaded) {
            return Boolean.TRUE.equals(saveEditedExclusions.getOrDefault(Math.abs(chatId), false));
        } else {
            return saveEditedExclusions.computeIfAbsent(Math.abs(chatId), k -> NekoConfig.getPreferences().getBoolean(saveEditedExclusionPrefix + Math.abs(chatId), false));
        }
    }

    public static boolean saveEditedMessageFor(long dialogId, long userId) {
        boolean marked = getSaveEditedExclusion(dialogId) || userId != 0 && getSaveEditedExclusion(userId);
        return NaConfig.INSTANCE.getSaveEditedExceptionsMode().Int() == 1 ? marked : !marked;
    }

    public static void loadAllExclusions() {
        AyuLegacySettings.migrate(ApplicationLoader.applicationContext, NekoConfig.getPreferences());
        Utilities.stageQueue.postRunnable(() -> {
            Map<String, ?> allEntries = NekoConfig.getPreferences().getAll();
            for (Map.Entry<String, ?> entry : allEntries.entrySet()) {
                if (entry.getKey().startsWith(saveExclusionPrefix)) {
                    try {
                        long chatId = Long.parseLong(entry.getKey().substring(saveExclusionPrefix.length()));
                        if (entry.getValue() instanceof Boolean) {
                            saveDeletedExclusions.putIfAbsent(chatId, (Boolean) entry.getValue());
                        }
                    } catch (Exception ignored) {
                    }
                } else if (entry.getKey().startsWith(saveEditedExclusionPrefix)) {
                    try {
                        long chatId = Long.parseLong(entry.getKey().substring(saveEditedExclusionPrefix.length()));
                        if (entry.getValue() instanceof Boolean) {
                            saveEditedExclusions.putIfAbsent(chatId, (Boolean) entry.getValue());
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
            isSaveExclusionsLoaded = true;
        });
    }

    public TLRPC.Message getMessage() {
        return message;
    }

    public int getAccountId() {
        return accountId;
    }

    public long getUserId() {
        return userId;
    }

    public long getDialogId() {
        return dialogId;
    }

    public void setDialogId(long dialogId) {
        if (dialogId == 0) {
            return;
        }
        this.dialogId = dialogId;
    }

    public long getTopicId() {
        return topicId;
    }

    public int getMessageId() {
        return messageId;
    }

    public int getRequestCatchTime() {
        return requestCatchTime;
    }

    public long getFromUserId() {
        if (message == null || message.from_id == null) {
            return 0;
        }
        return message.from_id.user_id;
    }

}
