package com.radolyn.ayugram.proprietary;

import android.text.TextUtils;
import android.util.Pair;
import android.util.SparseArray;

import androidx.collection.LongSparseArray;

import com.radolyn.ayugram.database.entities.DeletedMessageFull;
import com.radolyn.ayugram.database.entities.DeletedMessageReaction;
import com.radolyn.ayugram.messages.AyuDeletedDialogs;
import com.radolyn.ayugram.messages.AyuMessagesController;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.TLRPC.MessageReplyHeader;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import xyz.nextalone.nagram.NaConfig;

public abstract class AyuHistoryHook {

    public static void doHookAsync(int currentAccount, long startId, long endId, long dialogId, int limit, long topicId, int loadType, boolean isChannelComment, long threadMessageId, boolean isTopic) {
        final long clientUserId = UserConfig.getInstance(currentAccount).getClientUserId();
        if (clientUserId == 0 || AyuDeletedDialogs.isSuppressed(currentAccount, dialogId)) {
            return;
        }
        MessagesStorage.getInstance(currentAccount).getStorageQueue().postRunnable(() -> {
            if (!canRead(currentAccount, clientUserId, dialogId)) return;
            ArrayList<MessageObject> rows;
            try {
                rows = loadArchive(currentAccount, clientUserId, startId, endId, dialogId, limit, topicId,
                        loadType, isChannelComment, threadMessageId, isTopic, false);
            } catch (Exception e) {
                FileLog.e(e);
                return;
            }
            if (rows.isEmpty()) return;
            AndroidUtilities.runOnUIThread(() -> {
                if (!canRead(currentAccount, clientUserId, dialogId)) return;
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.didReceiveNewMessages, dialogId, rows, false, 0);
                NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.replyMessagesDidLoad, dialogId, rows, null);
            });
        });
    }

    private static boolean canRead(int account, long owner, long dialogId) {
        return owner != 0 && UserConfig.getInstance(account).getClientUserId() == owner
                && NaConfig.INSTANCE.getEnableSaveDeletedMessages().Bool() && !AyuDeletedDialogs.isSuppressed(account, dialogId);
    }

    public static void loadPageAsync(int account, long dialogId, long topicId, long threadId, int loadType,
                                     int anchor, int limit, boolean lastPage, ArrayList<MessageObject> page,
                                     Consumer<ArrayList<MessageObject>> callback) {
        long owner = UserConfig.getInstance(account).getClientUserId();
        if (!canRead(account, owner, dialogId)) {
            callback.accept(new ArrayList<>());
            return;
        }
        int min = Integer.MAX_VALUE;
        int max = 0;
        for (MessageObject message : page) {
            int id = message.getId();
            if (!message.isSending() && !message.isAyuDeleted() && id > 0) {
                min = Math.min(min, id);
                max = Math.max(max, id);
            }
        }
        AyuHistoryPage range = AyuHistoryPage.resolve(loadType, anchor, min, max, lastPage);
        if (range == null) {
            callback.accept(new ArrayList<>());
            return;
        }

        MessagesStorage.getInstance(account).getStorageQueue().postRunnable(() -> {
            ArrayList<MessageObject> archive = new ArrayList<>();
            try {
                if (canRead(account, owner, dialogId)) {
                    archive = loadArchive(account, owner, range.start, range.end, dialogId, limit, topicId,
                            loadType, threadId != 0, threadId, topicId != 0, true);
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
            ArrayList<MessageObject> rows = archive;
            AndroidUtilities.runOnUIThread(() -> {
                if (UserConfig.getInstance(account).getClientUserId() == owner) {
                    callback.accept(canRead(account, owner, dialogId) ? rows : new ArrayList<>());
                }
            });
        });
    }

    private static ArrayList<MessageObject> loadArchive(int currentAccount, long clientUserId, long startId, long endId,
                                                        long dialogId, int limit, long topicId, int loadType,
                                                        boolean isChannelComment, long threadMessageId, boolean isTopic, boolean pageLoad) {
        AyuMessagesController ayuController = AyuMessagesController.getInstance();
        MessagesStorage storage = MessagesStorage.getInstance(currentAccount);
        MessagesController messagesController = MessagesController.getInstance(currentAccount);
        LongSparseArray<TLRPC.TL_message> messagesById = new LongSparseArray<>();
        LongSparseArray<TLRPC.TL_message> replyMessagesById = new LongSparseArray<>();
        Set<Long> groupIds = new HashSet<>();
        Set<Integer> replyIds = new HashSet<>();
        List<DeletedMessageFull> deletedMessages;

        if (pageLoad) {
            deletedMessages = ayuController.getHistoryPage(clientUserId, dialogId, topicId, threadMessageId, startId, endId, limit,
                    loadType == MessagesController.LOAD_FORWARD);
        } else if (isChannelComment) {
            deletedMessages = ayuController.getThreadMessages(clientUserId, dialogId, threadMessageId, startId, endId, limit);
        } else if (isTopic && topicId != 0) {
            deletedMessages = ayuController.getTopicMessages(clientUserId, dialogId, topicId, startId, endId, limit);
        } else {
            deletedMessages = ayuController.getMessages(clientUserId, dialogId, startId, endId, limit);
        }

        if (deletedMessages.isEmpty()) {
            return new ArrayList<>();
        }

        ArrayList<Long> usersToLoad = new ArrayList<>();
        ArrayList<Long> chatsToLoad = new ArrayList<>();
        for (DeletedMessageFull deletedMessageFull : deletedMessages) {
            if (hasContent(deletedMessageFull)) {
                TLRPC.TL_message mappedMessage = map(deletedMessageFull, currentAccount);
                long groupId = mappedMessage.grouped_id;
                if (groupId != 0) {
                    groupIds.add(groupId);
                }
                int replyId = replyInDialog(mappedMessage, dialogId);
                if (replyId != 0) replyIds.add(replyId);

                messagesById.put(mappedMessage.id, mappedMessage);
                MessagesStorage.addUsersAndChatsFromMessage(mappedMessage, usersToLoad, chatsToLoad, null);
            }
        }

        ArrayList<Long> uniqueGroupIds = new ArrayList<>(groupIds);
        for (DeletedMessageFull groupedMessageFull : ayuController.getMessagesGroupedIn(clientUserId, dialogId, uniqueGroupIds)) {
            if (hasContent(groupedMessageFull)) {
                int messageId = groupedMessageFull.message.messageId;
                if (messageId >= startId && messageId <= endId && !messagesById.containsKey(messageId)
                        && (!isTopic || groupedMessageFull.message.topicId == topicId)
                        && (!isChannelComment || groupedMessageFull.message.replyMessageId == threadMessageId)) {
                    TLRPC.TL_message mappedMessage = map(groupedMessageFull, currentAccount);
                    int replyId = replyInDialog(mappedMessage, dialogId);
                    if (replyId != 0) replyIds.add(replyId);
                    messagesById.put(mappedMessage.id, mappedMessage);
                    MessagesStorage.addUsersAndChatsFromMessage(mappedMessage, usersToLoad, chatsToLoad, null);
                }
            }
        }

        ArrayList<Integer> uniqueReplyIds = new ArrayList<>(replyIds);
        for (DeletedMessageFull replyMessageFull : ayuController.getMessagesByIds(clientUserId, dialogId, uniqueReplyIds)) {
            if (hasContent(replyMessageFull)) {
                if (!messagesById.containsKey(replyMessageFull.message.messageId)) {
                    TLRPC.TL_message mappedMessage = map(replyMessageFull, currentAccount);
                    replyMessagesById.put(mappedMessage.id, mappedMessage);
                    MessagesStorage.addUsersAndChatsFromMessage(mappedMessage, usersToLoad, chatsToLoad, null);
                }
            }
        }

        ArrayList<TLRPC.User> fetchedUsers = new ArrayList<>();
        ArrayList<TLRPC.Chat> fetchedChats = new ArrayList<>();
        try {
            if (!usersToLoad.isEmpty()) {
                ArrayList<Long> missingUserIds = new ArrayList<>();
                for (Long userId : usersToLoad) {
                    TLRPC.User user = messagesController.getUser(userId);
                    if (user != null) {
                        fetchedUsers.add(user);
                    } else {
                        missingUserIds.add(userId);
                    }
                }
                if (!missingUserIds.isEmpty()) {
                    storage.getUsersInternal(missingUserIds, fetchedUsers);
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        try {
            if (!chatsToLoad.isEmpty()) {
                ArrayList<Long> missingChatIds = new ArrayList<>();
                for (Long chatId : chatsToLoad) {
                    TLRPC.Chat chat = messagesController.getChat(chatId);
                    if (chat != null) {
                        fetchedChats.add(chat);
                    } else {
                        missingChatIds.add(chatId);
                    }
                }
                if (!missingChatIds.isEmpty()) {
                    storage.getChatsInternal(TextUtils.join(",", missingChatIds), fetchedChats);
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }

        LongSparseArray<TLRPC.User> usersById = new LongSparseArray<>();
        LongSparseArray<TLRPC.Chat> chatsById = new LongSparseArray<>();
        for (TLRPC.User user : fetchedUsers) {
            usersById.put(user.id, user);
        }
        for (TLRPC.Chat chat : fetchedChats) {
            chatsById.put(chat.id, chat);
        }

        Comparator<MessageObject> messageComparator = AyuHistoryHook::doHook_compareMessages;
        if (loadType == MessagesController.LOAD_FORWARD) {
            messageComparator = messageComparator.reversed();
        }

        final ArrayList<MessageObject> messageObjects = new ArrayList<>();
        for (int i = 0; i < messagesById.size(); i++) {
            messageObjects.add(createMessageObject(currentAccount, messagesById.get(messagesById.keyAt(i)), usersById, chatsById, messagesController));
        }

        SparseArray<MessageObject> indexById = new SparseArray<>(messageObjects.size());
        for (MessageObject messageObj : messageObjects) {
            indexById.put(messageObj.getId(), messageObj);
        }
        for (int i = 0; i < replyMessagesById.size(); i++) {
            int replyId = (int) replyMessagesById.keyAt(i);
            indexById.put(replyId, createMessageObject(currentAccount, replyMessagesById.valueAt(i),
                    usersById, chatsById, messagesController));
        }
        for (MessageObject messageObj : messageObjects) {
            int replyId = replyInDialog(messageObj.messageOwner, dialogId);
            MessageObject candidate = replyId == 0 ? null : indexById.get(replyId);
            if (candidate != null) {
                messageObj.messageOwner.replyMessage = candidate.messageOwner;
                messageObj.replyMessageObject = candidate;
            }
        }

        messageObjects.sort(messageComparator);
        return messageObjects;
    }

    public static ArrayList<MessageObject> mergePage(ArrayList<MessageObject> base, ArrayList<MessageObject> archive, boolean forward) {
        if (archive.isEmpty()) return base;
        Set<Integer> displayed = new HashSet<>();
        SparseArray<MessageObject> serverById = new SparseArray<>(base.size());
        for (MessageObject row : base) {
            if (!(row.messageOwner instanceof TLRPC.TL_messageEmpty)) {
                displayed.add(row.getId());
                if (!row.isAyuDeleted()) serverById.put(row.getId(), row);
            }
        }
        for (MessageObject saved : archive) {
            int replyId = replyInDialog(saved.messageOwner, saved.getDialogId());
            MessageObject reply = replyId == 0 ? null : serverById.get(replyId);
            if (reply != null) {
                saved.replyMessageObject = reply;
                saved.messageOwner.replyMessage = reply.messageOwner;
            }
        }

        ArrayList<MessageObject> merged = new ArrayList<>(base.size() + archive.size());
        int index = 0;
        for (MessageObject row : base) {
            while (index < archive.size() && (forward ? doHook_compareMessages(row, archive.get(index)) < 0
                    : doHook_compareMessages(row, archive.get(index)) > 0)) {
                MessageObject saved = archive.get(index++);
                if (displayed.add(saved.getId())) merged.add(saved);
            }
            merged.add(row);
        }
        while (index < archive.size()) {
            MessageObject saved = archive.get(index++);
            if (displayed.add(saved.getId())) merged.add(saved);
        }
        return merged;
    }

    private static int replyInDialog(TLRPC.Message message, long dialogId) {
        MessageReplyHeader reply = message.reply_to;
        if (reply == null || reply.reply_to_peer_id != null && MessageObject.getPeerId(reply.reply_to_peer_id) != dialogId) {
            return 0;
        }
        return reply.reply_to_msg_id;
    }

    public static Pair<Integer, Integer> getMinAndMaxIds(ArrayList<MessageObject> messages) {
        int minId = ConnectionsManager.DEFAULT_DATACENTER_ID;
        int maxId = Integer.MIN_VALUE;
        for (MessageObject messageObj : messages) {
            if (!messageObj.isSending()) {
                int messageId = messageObj.getId();
                if (messageId < minId) {
                    minId = messageId;
                }
                if (messageId > maxId) {
                    maxId = messageId;
                }
            }
        }
        return new Pair<>(minId, maxId);
    }

    private static int doHook_compareMessages(MessageObject a, MessageObject b) {
        int aId = a.getId();
        int bId = b.getId();
        int aDate = a.messageOwner.date;
        int bDate = b.messageOwner.date;
        if (aId > 0 && bId > 0) {
            return Integer.compare(bId, aId);
        } else if (aId >= 0 || bId >= 0) {
            return Integer.compare(bDate, aDate);
        } else {
            if (aDate != bDate) {
                return Integer.compare(bDate, aDate);
            } else {
                return Integer.compare(aId, bId);
            }
        }
    }

    public static TLRPC.TL_message map(DeletedMessageFull deletedMessageFull, int accountId) {
        TLRPC.Reaction reaction;
        TLRPC.TL_message tlMessage = new TLRPC.TL_message();
        AyuMessageUtils.map(deletedMessageFull.message, tlMessage, accountId);
        long owner = UserConfig.getInstance(accountId).getClientUserId();
        if (owner != 0 && deletedMessageFull.message.dialogId == owner && deletedMessageFull.message.topicId != 0
                && deletedMessageFull.message.topicId != owner && (tlMessage.flags & (1 << 30)) == 0) {
            tlMessage.saved_peer_id = MessagesController.getInstance(accountId).getPeer(deletedMessageFull.message.topicId);
            tlMessage.flags |= 1 << 28;
        }
        List<DeletedMessageReaction> reactionsList = deletedMessageFull.reactions;
        if (reactionsList != null && !reactionsList.isEmpty()) {
            tlMessage.reactions = new TLRPC.TL_messageReactions();
            int orderIndex = 0;
            for (DeletedMessageReaction deletedMessageReaction : deletedMessageFull.reactions) {
                if (!deletedMessageReaction.isCustom && TextUtils.isEmpty(deletedMessageReaction.emoticon)) {
                    continue;
                }
                TLRPC.TL_reactionCount reactionCount = new TLRPC.TL_reactionCount();
                reactionCount.count = deletedMessageReaction.count;
                reactionCount.chosen = deletedMessageReaction.selfSelected;
                orderIndex++;
                reactionCount.chosen_order = orderIndex;
                if (deletedMessageReaction.isCustom) {
                    var customEmoji = new TLRPC.TL_reactionCustomEmoji();
                    customEmoji.document_id = deletedMessageReaction.documentId;
                    reaction = customEmoji;
                } else {
                    var emoji = new TLRPC.TL_reactionEmoji();
                    emoji.emoticon = deletedMessageReaction.emoticon;
                    reaction = emoji;
                }
                reactionCount.reaction = reaction;
                tlMessage.reactions.results.add(reactionCount);
            }
        }
        tlMessage.ayuDeleted = true;
        AyuMessageUtils.mapMedia(deletedMessageFull.message, tlMessage, accountId);
        return tlMessage;
    }

    private static MessageObject createMessageObject(int currentAccount, TLRPC.TL_message message, LongSparseArray<TLRPC.User> usersById, LongSparseArray<TLRPC.Chat> chatsById, MessagesController messagesController) {
        if (message.from_id == null && message.peer_id instanceof TLRPC.TL_peerUser) {
            long sender = message.out ? UserConfig.getInstance(currentAccount).getClientUserId() : message.peer_id.user_id;
            if (sender != 0) {
                TLRPC.TL_peerUser peer = new TLRPC.TL_peerUser();
                peer.user_id = sender;
                message.from_id = peer;
            }
        }
        MessageObject messageObj = new MessageObject(currentAccount, message, usersById, chatsById, false, true);
        messageObj.setIsRead();
        messageObj.setContentIsRead();
        return messageObj;
    }

    public static boolean hasContent(DeletedMessageFull messageFull) {
        return messageFull != null && messageFull.message != null && (!TextUtils.isEmpty(messageFull.message.text) || !TextUtils.isEmpty(messageFull.message.mediaPath) || messageFull.message.documentSerialized != null);
    }
}
