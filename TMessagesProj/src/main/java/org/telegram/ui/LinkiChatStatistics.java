package org.telegram.ui;

import android.content.Context;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;

/** Counts only the history the current account can actually retrieve. */
public final class LinkiChatStatistics {
    private static final int PAGE_SIZE = 100;
    private static final int MAX_MESSAGES = 3000;
    private static final int MAX_PAGES = 60;

    private LinkiChatStatistics() {}

    public static void show(ChatActivity fragment, long dialogId, long topicId) {
        Context context = fragment.getParentActivity();
        if (context == null) return;
        String[] periods = {text(R.string.LinkiChatStatsWeek), text(R.string.LinkiChatStatsMonth), text(R.string.LinkiChatStatsThreeMonths)};
        int[] days = {7, 30, 90};
        fragment.showDialog(new AlertDialog.Builder(context, fragment.getResourceProvider())
                .setTitle(text(R.string.LinkiChatStatsTitle))
                .setItems(periods, (dialog, which) -> new Loader(fragment, dialogId, topicId, days[which], periods[which]).start())
                .setNegativeButton(text(R.string.Cancel), null)
                .create());
    }

    private static String text(int resource) {
        return LocaleController.getString(resource);
    }

    private static final class Loader {
        private final ChatActivity fragment;
        private final long dialogId;
        private final long topicId;
        private final boolean monoForum;
        private final String period;
        private final int since;
        private final MessagesController controller;
        private final ConnectionsManager connections;
        private final HashSet<Integer> seen = new HashSet<>();
        private final HashMap<Long, Integer> authors = new HashMap<>();
        private AlertDialog progress;
        private int requestId;
        private int pages;
        private int count;
        private int media;
        private boolean stopped;

        Loader(ChatActivity fragment, long dialogId, long topicId, int days, String period) {
            this.fragment = fragment;
            this.dialogId = dialogId;
            this.topicId = topicId;
            this.period = period;
            this.controller = fragment.getMessagesController();
            this.monoForum = controller.isMonoForum(dialogId);
            this.connections = fragment.getConnectionsManager();
            this.since = connections.getCurrentTime() - days * 86400;
        }

        void start() {
            Context context = fragment.getParentActivity();
            if (context == null) return;
            progress = new AlertDialog(context, AlertDialog.ALERT_TYPE_SPINNER, fragment.getResourceProvider());
            if (fragment.showDialog(progress, dialog -> stop()) == null) return;
            load(0);
        }

        private void stop() {
            stopped = true;
            if (requestId != 0) {
                connections.cancelRequest(requestId, true);
                requestId = 0;
            }
        }

        private void load(int offset) {
            if (stopped) return;
            pages++;
            int limit = Math.min(PAGE_SIZE, MAX_MESSAGES - seen.size());
            TLObject request;
            if (topicId != 0 && monoForum) {
                TLRPC.TL_messages_getSavedHistory history = new TLRPC.TL_messages_getSavedHistory();
                history.parent_peer = controller.getInputPeer(dialogId);
                history.peer = controller.getInputPeer(topicId);
                history.offset_id = offset;
                history.limit = limit;
                request = history;
            } else if (topicId != 0) {
                TLRPC.TL_messages_getReplies replies = new TLRPC.TL_messages_getReplies();
                replies.peer = controller.getInputPeer(dialogId);
                replies.msg_id = (int) topicId;
                replies.offset_id = offset;
                replies.limit = limit;
                request = replies;
            } else {
                TLRPC.TL_messages_getHistory history = new TLRPC.TL_messages_getHistory();
                history.peer = controller.getInputPeer(dialogId);
                history.offset_id = offset;
                history.limit = limit;
                request = history;
            }
            requestId = connections.sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                requestId = 0;
                if (stopped || progress.isDismissed() || fragment.getParentActivity() == null) return;
                if (!(response instanceof TLRPC.messages_Messages result)
                        || result instanceof TLRPC.TL_messages_messagesNotModified) {
                    finish(R.string.LinkiChatStatsError);
                    return;
                }
                controller.putUsers(result.users, false);
                controller.putChats(result.chats, false);
                int next = offset;
                boolean reachedStart = result.messages.isEmpty();
                for (TLRPC.Message message : result.messages) {
                    if (message.id <= 0) continue;
                    if (offset > 0 && message.id >= offset) continue;
                    if (next == 0 || message.id < next) next = message.id;
                    if (message.date > 0 && message.date < since) {
                        reachedStart = true;
                        continue;
                    }
                    if (seen.size() >= MAX_MESSAGES) break;
                    if (!seen.add(message.id) || message instanceof TLRPC.TL_messageService
                            || message instanceof TLRPC.TL_messageEmpty) continue;
                    count++;
                    if (message.media != null && !(message.media instanceof TLRPC.TL_messageMediaEmpty)
                            && !(message.media instanceof TLRPC.TL_messageMediaWebPage)) media++;
                    long author = MessageObject.getFromChatId(message);
                    if (author != 0) authors.merge(author, 1, Integer::sum);
                }
                if (reachedStart) {
                    finish(0);
                } else if (next == offset) {
                    finish(R.string.LinkiChatStatsError);
                } else if (seen.size() >= MAX_MESSAGES || pages >= MAX_PAGES) {
                    finish(R.string.LinkiChatStatsLimit);
                } else {
                    load(next);
                }
            }));
            connections.bindRequestToGuid(requestId, fragment.getClassGuid());
        }

        private void finish(int notice) {
            if (stopped) return;
            stopped = true;
            progress.dismiss();
            if (fragment.getParentActivity() == null) return;
            StringBuilder body = new StringBuilder();
            body.append(period).append('\n');
            body.append(String.format(Locale.getDefault(), text(R.string.LinkiChatStatsMessages), count)).append('\n');
            body.append(String.format(Locale.getDefault(), text(R.string.LinkiChatStatsMedia), media)).append('\n');
            body.append(String.format(Locale.getDefault(), text(R.string.LinkiChatStatsAuthors), authors.size()));
            ArrayList<Map.Entry<Long, Integer>> top = new ArrayList<>(authors.entrySet());
            top.sort(Comparator.<Map.Entry<Long, Integer>>comparingInt(Map.Entry::getValue)
                    .reversed().thenComparingLong(Map.Entry::getKey));
            if (!top.isEmpty()) body.append("\n\n").append(text(R.string.LinkiChatStatsTop));
            for (int i = 0; i < Math.min(10, top.size()); i++) {
                Map.Entry<Long, Integer> entry = top.get(i);
                long id = entry.getKey();
                TLRPC.User user = id > 0 ? controller.getUser(id) : null;
                TLRPC.Chat chat = id < 0 ? controller.getChat(-id) : null;
                String name = user != null ? UserObject.getUserName(user) : chat != null ? chat.title : text(R.string.LinkiChatStatsUnknown);
                body.append('\n').append(i + 1).append(". ").append(name).append(" — ").append(entry.getValue());
            }
            if (notice != 0) body.append("\n\n").append(text(notice));
            body.append("\n\n").append(text(topicId != 0 ? R.string.LinkiTopicStatsScope : R.string.LinkiChatStatsScope));
            fragment.showDialog(new AlertDialog.Builder(fragment.getParentActivity(), fragment.getResourceProvider())
                    .setTitle(text(R.string.LinkiChatStatsTitle))
                    .setMessage(body.toString())
                    .setPositiveButton(text(R.string.OK), null)
                    .create());
        }
    }
}
