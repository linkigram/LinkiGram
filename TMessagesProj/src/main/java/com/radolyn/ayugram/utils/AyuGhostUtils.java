package com.radolyn.ayugram.utils;

import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;
import org.telegram.tgnet.tl.TL_account;
import org.telegram.tgnet.tl.TL_stories;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import tw.nekomimi.nekogram.NekoConfig;

public class AyuGhostUtils {

    private static final int OFFLINE_DELAY_MS = 1000;

    public static volatile boolean storyGhostSession;

    private static final Set<TLObject> bypassed = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private static final Map<TLObject, Long> requestDialogs = Collections.synchronizedMap(new WeakHashMap<>());

    public static <T extends TLObject> T withDialog(T request, long dialogId) {
        requestDialogs.put(request, dialogId);
        return request;
    }

    public static <T extends TLObject> T bypass(T request) {
        bypassed.add(request);
        return request;
    }

    public static Long getDialogId(TLRPC.InputPeer peer) {
        if (peer == null) return null;
        long dialogId;
        if (peer.chat_id != 0) {
            dialogId = -peer.chat_id;
        } else if (peer.channel_id != 0) {
            dialogId = -peer.channel_id;
        } else {
            dialogId = peer.user_id;
        }

        return dialogId == 0 ? null : dialogId;
    }

    public static Long getDialogId(TLRPC.InputChannel peer) {
        return peer == null || peer.channel_id == 0 ? null : -peer.channel_id;
    }

    public static Long getDialogId(TLRPC.TL_inputEncryptedChat peer) {
        if (peer == null) {
            return null;
        }
        return DialogObject.makeEncryptedDialogId(peer.chat_id);
    }

    public static ConnectionsManager getConnectionsManager() {
        return ConnectionsManager.getInstance(UserConfig.selectedAccount);
    }

    public static MessagesController getMessagesController() {
        return MessagesController.getInstance(UserConfig.selectedAccount);
    }

    public static MessagesStorage getMessagesStorage() {
        return MessagesStorage.getInstance(UserConfig.selectedAccount);
    }

    public static void markReadOnServer(int messageId, TLRPC.InputPeer peer, boolean internal) {
        markReadOnServer(UserConfig.selectedAccount, messageId, peer, internal);
    }

    public static void markReadOnServer(int account, int messageId, TLRPC.InputPeer peer, boolean internal) {
        if (getDialogId(peer) == null || messageId <= 0) return;
        TLObject req;
        if (peer.channel_id != 0) {
            TLRPC.TL_channels_readHistory request = new TLRPC.TL_channels_readHistory();
            request.channel = MessagesController.getInputChannel(peer);
            request.max_id = messageId;
            req = request;
        } else {
            TLRPC.TL_messages_readHistory request = new TLRPC.TL_messages_readHistory();
            request.peer = peer;
            request.max_id = messageId;
            req = request;
        }

        sendExplicitRead(account, req, internal);
    }

    public static void markReadOnServer(MessageObject message, boolean internal) {
        if (message == null || message.messageOwner == null) return;
        int account = message.currentAccount;
        int messageId = message.getId();
        long dialogId = message.getDialogId();
        MessagesController controller = MessagesController.getInstance(account);
        if (DialogObject.isEncryptedDialog(dialogId)) {
            TLRPC.EncryptedChat encryptedChat = controller.getEncryptedChat(DialogObject.getEncryptedChatId(dialogId));
            if (encryptedChat == null) return;
            TLRPC.TL_messages_readEncryptedHistory request = new TLRPC.TL_messages_readEncryptedHistory();
            request.peer = new TLRPC.TL_inputEncryptedChat();
            request.peer.chat_id = encryptedChat.id;
            request.peer.access_hash = encryptedChat.access_hash;
            request.max_date = message.messageOwner.date != 0 ? message.messageOwner.date : ConnectionsManager.getInstance(account).getCurrentTime();
            sendExplicitRead(account, request, internal);
            return;
        }

        if (messageId <= 0) return;
        TLRPC.InputPeer peer = message.messageOwner.peer_id == null ? controller.getInputPeer(dialogId)
                : controller.getInputPeer(message.messageOwner.peer_id);
        if (getDialogId(peer) == null) return;
        if (!message.isVoice() && !message.isRoundVideo()) {
            markReadOnServer(account, messageId, peer, internal);
        } else if (peer.channel_id != 0) {
            TLRPC.TL_channels_readMessageContents request = new TLRPC.TL_channels_readMessageContents();
            request.channel = MessagesController.getInputChannel(peer);
            request.id.add(messageId);
            sendExplicitRead(account, request, internal);
        } else {
            TLRPC.TL_messages_readMessageContents request = new TLRPC.TL_messages_readMessageContents();
            request.id.add(messageId);
            sendExplicitRead(account, request, internal);
        }
    }

    private static void sendExplicitRead(int account, TLObject request, boolean internal) {
        long owner = UserConfig.getInstance(account).getClientUserId();
        if (owner == 0) return;
        ConnectionsManager.getInstance(account).sendRequest(bypass(request), (response, error) -> {
            if (error != null || UserConfig.getInstance(account).getClientUserId() != owner) return;
            if (response instanceof TLRPC.TL_messages_affectedMessages res) {
                MessagesController.getInstance(account).processNewDifferenceParams(-1, res.pts, -1, res.pts_count);
            }
            if (!internal && NekoConfig.sendOfflinePacketAfterOnline.Bool()) {
                scheduleOffline(account, owner);
            }
        });
    }

    public static void performStatusRequest(Boolean offline) {
        performStatusRequest(UserConfig.selectedAccount, Boolean.TRUE.equals(offline));
    }

    public static void performStatusRequest(int account, boolean offline) {
        TL_account.updateStatus request = new TL_account.updateStatus();
        request.offline = offline;
        ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> {});
    }

    public static void setOfflineForAllAccounts() {
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            if (UserConfig.isValidAccount(account)) performStatusRequest(account, true);
        }
    }

    public static InterceptResult interceptRequest(TLObject request, RequestDelegate delegate) {
        return interceptRequest(UserConfig.selectedAccount, request, delegate);
    }

    public static InterceptResult interceptRequest(int account, TLObject request, RequestDelegate delegate) {
        if (bypassed.remove(request)) return InterceptResult.Proceed(delegate);
        Long dialogId = requestDialogs.remove(request);
        if (dialogId == null) dialogId = extractDialogId(request);

        if (hideTyping(request) && (dialogId == null || !AyuGhostPreferences.isTypingExcluded(account, dialogId))) {
            return blocked(delegate, new TLRPC.TL_boolTrue());
        }
        if (!NekoConfig.sendReadMessagePackets.Bool() && isReadMessageRequest(request)
                && (dialogId == null || !AyuGhostPreferences.isReadExcluded(account, dialogId))) {
            if (request instanceof TLRPC.TL_messages_getMessagesViews views) {
                views.increment = false;
            } else {
                return blocked(delegate, suppressedReadResult(request));
            }
        }
        if (isReadStoriesRequest(request) && (storyGhostSession || !NekoConfig.sendReadStoriesPackets.Bool()
                && (dialogId == null || !AyuGhostPreferences.isReadExcluded(account, dialogId)))) {
            return blocked(delegate, request instanceof TL_stories.TL_stories_readStories
                    ? new Vector<>(Vector.Int::TLDeserialize) : new TLRPC.TL_boolTrue());
        }
        if (!NekoConfig.sendOnlinePackets.Bool() && request instanceof TL_account.updateStatus status) {
            status.offline = true;
        }

        return InterceptResult.Proceed(afterSend(account, request, delegate));
    }

    private static boolean hideTyping(TLObject request) {
        if (request instanceof TLRPC.TL_messages_setTyping typing) {
            if (typing.action instanceof TLRPC.TL_sendMessageCancelAction) return false;
            boolean recording = typing.action instanceof TLRPC.TL_sendMessageRecordAudioAction
                    || typing.action instanceof TLRPC.TL_sendMessageRecordRoundAction
                    || typing.action instanceof TLRPC.TL_sendMessageRecordVideoAction;
            return recording ? !NekoConfig.sendRecordingStatus.Bool() : !NekoConfig.sendUploadProgress.Bool();
        }
        return request instanceof TLRPC.TL_messages_setEncryptedTyping typing
                && typing.typing && !NekoConfig.sendUploadProgress.Bool();
    }

    private static TLObject suppressedReadResult(TLObject request) {
        if (request instanceof TLRPC.TL_messages_readHistory || request instanceof TLRPC.TL_messages_readMessageContents) {
            TLRPC.TL_messages_affectedMessages result = new TLRPC.TL_messages_affectedMessages();
            result.pts = -1;
            return result;
        }
        return new TLRPC.TL_boolTrue();
    }

    private static InterceptResult blocked(RequestDelegate delegate, TLObject response) {
        if (delegate != null) {
            Utilities.stageQueue.postRunnable(() -> {
                try {
                    delegate.run(response, null);
                } catch (Exception e) {
                    FileLog.e(e);
                }
            });
        }
        return InterceptResult.Blocked(delegate);
    }

    private static RequestDelegate afterSend(int account, TLObject request, RequestDelegate delegate) {
        if (!isImmediateSend(request)) return delegate;
        TLRPC.InputPeer peer = extractPeerFromSendObject(request);
        Long dialogId = getDialogId(peer);
        boolean allowReadAfterSend = dialogId != null && !NekoConfig.sendReadMessagePackets.Bool()
                && NekoConfig.markReadAfterSend.Bool();
        boolean goOffline = NekoConfig.sendOfflinePacketAfterOnline.Bool();
        if (!allowReadAfterSend && !goOffline) return delegate;
        long owner = UserConfig.getInstance(account).getClientUserId();
        return (response, error) -> {
            if (delegate != null) delegate.run(response, error);
            if (error != null || response == null || owner == 0 || UserConfig.getInstance(account).getClientUserId() != owner) return;
            if (allowReadAfterSend && mayReadAfterSend(account, owner, dialogId)) {
                MessagesStorage.getInstance(account).getDialogMaxMessageId(dialogId, maxId -> {
                    if (maxId > 0 && mayReadAfterSend(account, owner, dialogId)) {
                        markReadOnServer(account, maxId, peer, true);
                    }
                });
            }
            if (goOffline && NekoConfig.sendOfflinePacketAfterOnline.Bool()) {
                performStatusRequest(account, true);
            }
        };
    }

    private static boolean mayReadAfterSend(int account, long owner, long dialogId) {
        return UserConfig.getInstance(account).getClientUserId() == owner && !NekoConfig.sendReadMessagePackets.Bool()
                && NekoConfig.markReadAfterSend.Bool() && !AyuGhostPreferences.isReadExcluded(account, dialogId);
    }

    private static void scheduleOffline(int account, long owner) {
        Utilities.globalQueue.postRunnable(() -> {
            if (UserConfig.getInstance(account).getClientUserId() == owner
                    && (!NekoConfig.sendOnlinePackets.Bool() || NekoConfig.sendOfflinePacketAfterOnline.Bool())) {
                performStatusRequest(account, true);
            }
        }, OFFLINE_DELAY_MS);
    }

    private static Long extractDialogId(TLObject object) {
        if (object instanceof TLRPC.TL_messages_setTyping obj) {
            return getDialogId(obj.peer);
        } else if (object instanceof TLRPC.TL_messages_setEncryptedTyping obj) {
            return getDialogId(obj.peer);
        } else if (object instanceof TLRPC.TL_messages_readHistory obj) {
            return getDialogId(obj.peer);
        } else if (object instanceof TLRPC.TL_messages_readEncryptedHistory obj) {
            return getDialogId(obj.peer);
        } else if (object instanceof TLRPC.TL_messages_readDiscussion obj) {
            return getDialogId(obj.peer);
        } else if (object instanceof TLRPC.TL_messages_sendMessage obj) {
            return getDialogId(obj.peer);
        } else if (object instanceof TLRPC.TL_messages_sendMedia obj) {
            return getDialogId(obj.peer);
        } else if (object instanceof TLRPC.TL_messages_sendMultiMedia obj) {
            return getDialogId(obj.peer);
        } else if (object instanceof TL_stories.TL_stories_readStories obj) {
            return getDialogId(obj.peer);
        } else if (object instanceof TL_stories.TL_stories_incrementStoryViews obj) {
            return getDialogId(obj.peer);
        } else if (object instanceof TLRPC.TL_channels_readHistory obj) {
            return getDialogId(obj.channel);
        } else if (object instanceof TLRPC.TL_channels_readMessageContents obj) {
            return getDialogId(obj.channel);
        } else if (object instanceof TLRPC.TL_messages_getMessagesViews obj) {
            return getDialogId(obj.peer);
        }
        return null;
    }

    private static TLRPC.InputPeer extractPeerFromSendObject(TLObject object) {
        if (object instanceof TLRPC.TL_messages_sendMessage) {
            return ((TLRPC.TL_messages_sendMessage) object).peer;
        } else if (object instanceof TLRPC.TL_messages_sendMedia) {
            return ((TLRPC.TL_messages_sendMedia) object).peer;
        } else if (object instanceof TLRPC.TL_messages_sendMultiMedia) {
            return ((TLRPC.TL_messages_sendMultiMedia) object).peer;
        } else if (object instanceof TLRPC.TL_messages_forwardMessages) {
            return ((TLRPC.TL_messages_forwardMessages) object).to_peer;
        } else if (object instanceof TLRPC.TL_messages_sendInlineBotResult) {
            return ((TLRPC.TL_messages_sendInlineBotResult) object).peer;
        } else if (object instanceof TLRPC.TL_messages_sendScheduledMessages) {
            return ((TLRPC.TL_messages_sendScheduledMessages) object).peer;
        } else if (object instanceof TLRPC.TL_messages_editMessage) {
            return ((TLRPC.TL_messages_editMessage) object).peer;
        }
        return null;
    }

    private static boolean isReadMessageRequest(TLObject object) {
        return object instanceof TLRPC.TL_messages_readHistory ||
                object instanceof TLRPC.TL_messages_readEncryptedHistory ||
                object instanceof TLRPC.TL_messages_readDiscussion ||
                object instanceof TLRPC.TL_messages_readMessageContents ||
                object instanceof TLRPC.TL_channels_readMessageContents ||
                object instanceof TLRPC.TL_channels_readHistory ||
                object instanceof TLRPC.TL_messages_getMessagesViews obj && obj.increment;
    }

    private static boolean isReadStoriesRequest(TLObject object) {
        return object instanceof TL_stories.TL_stories_readStories ||
                object instanceof TL_stories.TL_stories_incrementStoryViews;
    }

    private static boolean isImmediateSend(TLObject request) {
        if (request instanceof TLRPC.TL_messages_sendMessage send) return send.schedule_date == 0 && send.quick_reply_shortcut == null;
        if (request instanceof TLRPC.TL_messages_sendMedia send) return send.schedule_date == 0 && send.quick_reply_shortcut == null;
        if (request instanceof TLRPC.TL_messages_sendMultiMedia send) return send.schedule_date == 0 && send.quick_reply_shortcut == null;
        if (request instanceof TLRPC.TL_messages_forwardMessages send) return send.schedule_date == 0 && send.quick_reply_shortcut == null;
        if (request instanceof TLRPC.TL_messages_sendInlineBotResult send) return send.schedule_date == 0 && send.quick_reply_shortcut == null;
        return request instanceof TLRPC.TL_messages_sendScheduledMessages
                || request instanceof TLRPC.TL_messages_sendEncrypted
                || request instanceof TLRPC.TL_messages_sendEncryptedFile
                || request instanceof TLRPC.TL_messages_sendEncryptedMultiMedia;
    }

    public record InterceptResult(boolean blockRequest, RequestDelegate effectiveOnComplete) {

        public static InterceptResult Blocked(RequestDelegate originalOnComplete) {
                return new InterceptResult(true, originalOnComplete);
            }

            public static InterceptResult Proceed(RequestDelegate effectiveOnComplete) {
                return new InterceptResult(false, effectiveOnComplete);
            }
        }
}
