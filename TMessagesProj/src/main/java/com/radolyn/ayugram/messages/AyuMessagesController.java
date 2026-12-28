/*
 * This is the source code of AyuGram for Android.
 *
 * We do not and cannot prevent the use of our code,
 * but be respectful and credit the original author.
 *
 * Copyright @Radolyn, 2023
 */

package com.radolyn.ayugram.messages;

import android.os.Environment;
import android.text.TextUtils;

import com.radolyn.ayugram.AyuConstants;
import com.radolyn.ayugram.AyuUtils;
import com.radolyn.ayugram.database.AyuData;
import com.radolyn.ayugram.database.dao.DeletedMessageDao;
import com.radolyn.ayugram.database.dao.EditedMessageDao;
import com.radolyn.ayugram.database.entities.DeletedMessage;
import com.radolyn.ayugram.database.entities.DeletedMessageFull;
import com.radolyn.ayugram.database.entities.DeletedMessageReaction;
import com.radolyn.ayugram.database.entities.EditedMessage;
import com.radolyn.ayugram.proprietary.AyuMessageUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import xyz.nextalone.nagram.NaConfig;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import tw.nekomimi.nekogram.utils.FileUtil;

public class AyuMessagesController {
    public static final String attachmentsSubfolder = "Saved Attachments";
    public static final File attachmentsPath = new File(new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), AyuConstants.APP_NAME), attachmentsSubfolder);
    private static volatile AyuMessagesController instance;
    private EditedMessageDao editedMessageDao;
    private DeletedMessageDao deletedMessageDao;

    private AyuMessagesController() {
        initializeAttachmentsFolder();
        AyuSavePreferences.loadAllExclusions();

        refreshDaos();
    }

    public void refreshDaos() {
        editedMessageDao = AyuData.getEditedMessageDao();
        deletedMessageDao = AyuData.getDeletedMessageDao();
    }

    private <T> T withDaoRetry(String tag, Callable<T> callable) {
        try {
            return callable.call();
        } catch (Exception e) {
            FileLog.e(tag, e);
        }

        try {
            refreshDaos();
            return callable.call();
        } catch (Exception e) {
            FileLog.e(tag, e);
        }

        return null;
    }

    private static void initializeAttachmentsFolder() {
        try {
            File nomediaFile = new File(attachmentsPath, ".nomedia");
            if (attachmentsPath.exists() || attachmentsPath.mkdirs()) {
                AndroidUtilities.createEmptyFile(nomediaFile);
            }
            if (!nomediaFile.exists()) {
                File randomFile = new File(attachmentsPath, AyuUtils.generateRandomString(4));
                AndroidUtilities.createEmptyFile(randomFile);
                if (!randomFile.renameTo(nomediaFile)) {
                    if (!randomFile.delete()) {
                        randomFile.deleteOnExit();
                    }
                    FileLog.e("Failed to rename random .nomedia file to the correct name");
                } else {
                    FileLog.d("Created .nomedia file in attachments folder by renaming a random file");
                }
            } else {
                FileLog.d(".nomedia file already exists in attachments folder");
            }
        } catch (Exception e) {
            FileLog.e("initializeAttachmentsFolder", e);
        }
    }

    public static synchronized AyuMessagesController getInstance() {
        if (instance == null) {
            instance = new AyuMessagesController();
        }
        return instance;
    }

    public void onMessageEdited(AyuSavePreferences prefs, TLRPC.Message newMessage) {
        Utilities.globalQueue.postRunnable(() -> {
            try {
                onMessageEditedInner(prefs, newMessage, false);
            } catch (Exception e) {
                FileLog.e("onMessageEdited", e);
            }
        });
    }

    public void onMessageEditedForce(AyuSavePreferences prefs) {
        Utilities.globalQueue.postRunnable(() -> {
            try {
                onMessageEditedInner(prefs, prefs.getMessage(), true);
            } catch (Exception e) {
                FileLog.e("onMessageEditedForce", e);
            }
        });
    }

    private static boolean canArchive(TLRPC.Message message) {
        return message != null && message.ttl == 0 && message.ttl_period == 0 && message.destroyTime == 0
                && (message.media == null || message.media.ttl_seconds == 0)
                && !message.noforwards && !MessageObject.isEphemeral(message)
                && !MessageObject.isSecretMedia(message);
    }

    private void onMessageEditedInner(AyuSavePreferences prefs, TLRPC.Message newMessage, boolean force) {
        int account = prefs.getAccountId();
        if (!NaConfig.INSTANCE.getEnableSaveEditsHistory().Bool() || prefs.getUserId() == 0
                || prefs.getUserId() != UserConfig.getInstance(account).getClientUserId()
                || DialogObject.isEncryptedDialog(prefs.getDialogId())
                || MessagesController.getInstance(account).isPeerNoForwards(prefs.getDialogId())
                || !canArchive(prefs.getMessage()) || !canArchive(newMessage)) {
            return;
        }
        if (!AyuSavePreferences.saveEditedMessageFor(prefs.getDialogId(), prefs.getFromUserId())) {
            return;
        }
        if (!AyuSavePreferences.saveInDialogFolder(prefs.getAccountId(), prefs.getDialogId())) {
            return;
        }
        var oldMessage = prefs.getMessage();

        boolean sameMedia = isSameMedia(newMessage, force, oldMessage);

        if (sameMedia && TextUtils.equals(oldMessage.message, newMessage.message)) {
            return;
        }

        var revision = new EditedMessage();
        AyuMessageUtils.map(prefs, revision);
        AyuMessageUtils.mapMedia(prefs, revision, !sameMedia);

        if (!sameMedia && !TextUtils.isEmpty(revision.mediaPath)) {
            var lastRevision = withDaoRetry(
                    "onMessageEditedInner#getLastRevision",
                    () -> editedMessageDao.getLastRevision(prefs.getUserId(), prefs.getDialogId(), prefs.getMessageId())
            );

            if (lastRevision != null && !TextUtils.equals(revision.mediaPath, lastRevision.mediaPath) && lastRevision.mediaPath != null && !lastRevision.mediaPath.contains(attachmentsSubfolder)) {
                // update previous revisions to reflect media change
                // like, there's no previous file, so replace it with one we copied before...
                withDaoRetry(
                        "onMessageEditedInner#updateAttachmentForRevisionsBetweenDates",
                        () -> {
                            editedMessageDao.updateAttachmentForRevisionsBetweenDates(prefs.getUserId(), prefs.getDialogId(), prefs.getMessageId(), lastRevision.mediaPath, revision.mediaPath);
                            return null;
                        }
                );
            }
        }

        withDaoRetry(
                "onMessageEditedInner#insert",
                () -> {
                    editedMessageDao.insert(revision);
                    return null;
                }
        );

        AndroidUtilities.runOnUIThread(() -> NotificationCenter.getInstance(prefs.getAccountId()).postNotificationName(AyuConstants.MESSAGE_EDITED_NOTIFICATION, prefs.getDialogId(), prefs.getMessageId()));
    }

    private static boolean isSameMedia(TLRPC.Message newMessage, boolean force, TLRPC.Message oldMessage) {
        boolean sameMedia = oldMessage.media == newMessage.media ||
                (oldMessage.media != null && newMessage.media != null && oldMessage.media.getClass() == newMessage.media.getClass());
        if (oldMessage.media instanceof TLRPC.TL_messageMediaPhoto && newMessage.media instanceof TLRPC.TL_messageMediaPhoto && oldMessage.media.photo != null && newMessage.media.photo != null) {
            sameMedia = oldMessage.media.photo.id == newMessage.media.photo.id;
        } else if (oldMessage.media instanceof TLRPC.TL_messageMediaDocument && newMessage.media instanceof TLRPC.TL_messageMediaDocument && oldMessage.media.document != null && newMessage.media.document != null) {
            sameMedia = oldMessage.media.document.id == newMessage.media.document.id;
        }

        if (force) {
            sameMedia = false;
        }
        return sameMedia;
    }

    // Called only for server deletion updates, on the account storage queue before DELETE.
    public void archiveRemoved(int account, long owner, long peer, ArrayList<Integer> ids,
                               java.util.Map<Long, java.util.Set<Integer>> retained) {
        if (owner == 0 || UserConfig.getInstance(account).getClientUserId() != owner
                || !NaConfig.INSTANCE.getEnableSaveDeletedMessages().Bool() || ids.isEmpty()) return;
        var storage = org.telegram.messenger.MessagesStorage.getInstance(account);
        var controller = MessagesController.getInstance(account);
        var dialogs = storage.getDialogIdsToUpdate(peer, ids);
        if (dialogs == null) return;
        for (long dialog : dialogs) {
            if (controller.isPeerNoForwards(dialog)) continue;
            if (DialogObject.isUserDialog(dialog)) {
                if (!AyuDeletedDialogs.isEnabledFor(account, dialog)) continue;
            } else {
                if (!DialogObject.isChatDialog(dialog)) continue;
                var chat = controller.getChat(-dialog);
                if (chat == null || chat.noforwards || !AyuSavePreferences.saveInDialogFolder(account, dialog)) continue;
                boolean broadcast = org.telegram.messenger.ChatObject.isChannel(chat) && !chat.megagroup;
                if (!(broadcast ? NaConfig.INSTANCE.getSaveDeletedInChannels()
                        : NaConfig.INSTANCE.getSaveDeletedInGroups()).Bool()) continue;
            }
            var rows = tw.nekomimi.nekogram.helpers.MessageHelper.getInstance(account)
                    .getMessagesStorageMessages(dialog, ids);
            if (rows == null) continue;
            ArrayList<Integer> saved = new ArrayList<>();
            for (var message : rows) {
                if (message.out || message.id <= 0 || !canArchive(message)
                        || !(message instanceof TLRPC.TL_message)) continue;
                message.dialog_id = dialog;
                var prefs = new AyuSavePreferences(message, account, dialog,
                        MessageObject.getTopicId(account, message, controller.isForum(dialog)),
                        message.id, (int) (System.currentTimeMillis() / 1000));
                if (prefs.getUserId() != owner || prefs.getFromUserId() == owner
                        || AyuSavePreferences.isSaveDeletedSkipped(dialog, prefs.getFromUserId())) continue;
                var sender = controller.getUser(prefs.getFromUserId());
                if (sender != null && sender.bot && dialog < 0 && !NaConfig.INSTANCE.getSaveDeletedMessageForBot().Bool()) continue;
                if (deletedMessageDao.exists(owner, dialog, prefs.getTopicId(), message.id)) {
                    retained.computeIfAbsent(dialog, ignored -> new java.util.HashSet<>()).add(message.id);
                    continue;
                }
                long key = deletedMessageDao.insert(buildDeletedMessage(prefs, new ArrayList<>()));
                if (key < 0) continue;
                retained.computeIfAbsent(dialog, ignored -> new java.util.HashSet<>()).add(message.id);
                saved.add(message.id);
                if (message.reactions != null) processDeletedReactions(key, message.reactions, deletedMessageDao);
            }
            if (!saved.isEmpty()) AndroidUtilities.runOnUIThread(() -> {
                if (UserConfig.getInstance(account).getClientUserId() != owner) return;
                NotificationCenter.getInstance(account).postNotificationName(
                        AyuConstants.MESSAGES_DELETED_NOTIFICATION, dialog, saved);

            });
        }
    }

    public void saveSnapshotMessage(AyuSavePreferences prefs, DeletedMessageDao dao, List<File> snapshotFiles) {
        if (!AyuDeletedDialogs.canKeepLocalCopy(prefs.getAccountId(), prefs.getDialogId())
                || !canArchive(prefs.getMessage())) {
            throw new IllegalStateException("Local archive unavailable");
        }
        if (dao.exists(prefs.getUserId(), prefs.getDialogId(), prefs.getTopicId(), prefs.getMessageId())) {
            return;
        }
        long id = dao.insert(buildDeletedMessage(prefs, snapshotFiles));
        if (prefs.getMessage().reactions != null) {
            processDeletedReactions(id, prefs.getMessage().reactions, dao);
        }
    }

    private DeletedMessage buildDeletedMessage(AyuSavePreferences prefs, List<File> snapshotFiles) {
        DeletedMessage deletedMessage = new DeletedMessage();
        deletedMessage.userId = prefs.getUserId();
        deletedMessage.dialogId = prefs.getDialogId();
        deletedMessage.messageId = prefs.getMessageId();
        deletedMessage.entityCreateDate = prefs.getRequestCatchTime();
        AyuMessageUtils.map(prefs, deletedMessage);
        AyuMessageUtils.mapMedia(prefs, deletedMessage, true, snapshotFiles);
        return deletedMessage;
    }

    private void processDeletedReactions(long fakeMessageId, TLRPC.TL_messageReactions reactions,
                                         DeletedMessageDao snapshotDao) {
        for (var reaction : reactions.results) {
            if (reaction.reaction instanceof TLRPC.TL_reactionEmpty) {
                continue;
            }

            var deletedReaction = new DeletedMessageReaction();
            deletedReaction.deletedMessageId = fakeMessageId;
            deletedReaction.count = reaction.count;
            deletedReaction.selfSelected = reaction.chosen;

            if (reaction.reaction instanceof TLRPC.TL_reactionEmoji) {
                deletedReaction.emoticon = ((TLRPC.TL_reactionEmoji) reaction.reaction).emoticon;
            } else if (reaction.reaction instanceof TLRPC.TL_reactionCustomEmoji) {
                deletedReaction.documentId = ((TLRPC.TL_reactionCustomEmoji) reaction.reaction).document_id;
                deletedReaction.isCustom = true;
            } else {
                continue;
            }

            if (snapshotDao != null) {
                snapshotDao.insertReaction(deletedReaction);
            } else {
                withDaoRetry("processDeletedReactions#insertReaction", () -> {
                    deletedMessageDao.insertReaction(deletedReaction);
                    return null;
                });
            }
        }
    }

    public boolean hasAnyRevisions(long userId, long dialogId, int messageId) {
        return editedMessageDao.hasAnyRevisions(userId, dialogId, messageId);
    }

    public List<EditedMessage> getRevisions(long userId, long dialogId, int messageId) {
        return editedMessageDao.getAllRevisions(userId, dialogId, messageId);
    }

    public DeletedMessageFull getMessage(long userId, long dialogId, int messageId) {
        return deletedMessageDao.getMessage(userId, dialogId, messageId);
    }

    public String getMediaPath(long userId, long dialogId, int messageId) {
        return deletedMessageDao.getMediaPath(userId, dialogId, messageId);
    }

    public List<DeletedMessageFull> getMessages(long userId, long dialogId, long startId, long endId, int limit) {
        return deletedMessageDao.getMessages(userId, dialogId, startId, endId, limit);
    }

    public List<DeletedMessageFull> getTopicMessages(long userId, long dialogId, long topicId, long startId, long endId, int limit) {
        return deletedMessageDao.getTopicMessages(userId, dialogId, topicId, startId, endId, limit);
    }

    public List<DeletedMessageFull> getThreadMessages(long userId, long dialogId, long threadMessageId, long startId, long endId, int limit) {
        return deletedMessageDao.getThreadMessages(userId, dialogId, threadMessageId, startId, endId, limit);
    }

    public List<DeletedMessageFull> getHistoryPage(long userId, long dialogId, long topicId, long threadId,
                                                   long startId, long endId, int limit, boolean forward) {
        if (threadId != 0) {
            return forward ? deletedMessageDao.getThreadMessages(userId, dialogId, threadId, startId, endId, limit)
                    : deletedMessageDao.getThreadHistoryPage(userId, dialogId, threadId, startId, endId, limit);
        }
        if (topicId != 0) {
            return forward ? deletedMessageDao.getTopicMessages(userId, dialogId, topicId, startId, endId, limit)
                    : deletedMessageDao.getTopicHistoryPage(userId, dialogId, topicId, startId, endId, limit);
        }
        return forward ? deletedMessageDao.getMessages(userId, dialogId, startId, endId, limit)
                : deletedMessageDao.getHistoryPage(userId, dialogId, startId, endId, limit);
    }

    public List<DeletedMessageFull> getMessagesGroupedIn(long userId, long dialogId, List<Long> groupedIds) {
        if (groupedIds == null || groupedIds.isEmpty()) {
            return new ArrayList<>();
        }
        return deletedMessageDao.getMessagesGroupedIn(userId, dialogId, groupedIds);
    }

    public List<DeletedMessageFull> getMessagesByIds(long userId, long dialogId, List<Integer> messageIds) {
        if (messageIds == null || messageIds.isEmpty()) {
            return new ArrayList<>();
        }
        return deletedMessageDao.getMessagesByIds(userId, dialogId, messageIds);
    }

    public void delete(long userId, long dialogId, int messageId) {
        var msg = getMessage(userId, dialogId, messageId);
        if (msg == null) {
            return;
        }

        deletedMessageDao.delete(userId, dialogId, messageId);

        removeArchiveFile(msg.message.mediaPath);
    }

    public void deleteRevision(long userId, long fakeId) {
        if (userId == 0) return;
        String path = editedMessageDao.getMediaPathByFakeId(userId, fakeId);
        if (editedMessageDao.deleteByFakeId(userId, fakeId) != 0) removeArchiveFile(path);
    }

    // An imported database may contain absolute paths outside the archive.
    private void removeArchiveFile(String path) {
        if (TextUtils.isEmpty(path)) return;
        try {
            File file = new File(path);
            if (attachmentsPath.getCanonicalFile().equals(file.getCanonicalFile().getParentFile())
                    && file.isFile() && !file.delete()) {
                FileLog.e("Could not remove archived attachment");
            }
        } catch (java.io.IOException | SecurityException e) {
            FileLog.e(e);
        }
    }

    public int getDeletedCount(long userId, long dialogId) {
        return deletedMessageDao.countByDialog(userId, dialogId);
    }

    public List<DeletedMessageFull> getLatestMessages(long userId, long dialogId, int limit) {
        return deletedMessageDao.getLatestMessages(userId, dialogId, limit);
    }

    public List<DeletedMessageFull> getOlderMessagesBefore(long userId, long dialogId, int before, int limit) {
        return deletedMessageDao.getOlderMessagesBefore(userId, dialogId, before, limit);
    }

    public void updateMediaPath(long userId, long dialogId, int messageId, String newPath) {
        deletedMessageDao.updateMediaPathIfEmpty(userId, dialogId, messageId, newPath);
    }

    public void clean() {
        AyuData.clean();
        AyuData.create();

        refreshDaos();

        cleanAttachmentsFolder();

        // force to recreate a database to avoid crash
        instance = null;
    }

    private void cleanAttachmentsFolder() {
        FileUtil.deleteDirectory(attachmentsPath);
        initializeAttachmentsFolder();
    }
}
