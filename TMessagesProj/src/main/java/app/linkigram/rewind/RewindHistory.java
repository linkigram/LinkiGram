package app.linkigram.rewind;

import android.os.SystemClock;

import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Read-only Telegram scan with at most one request in flight for this report. */
final class RewindHistory {
    private static final long REQUEST_SPACING = 450;
    private static final int TIMEOUT = 18000;
    record Peer(TLRPC.InputPeer input, TLObject data) {}
    private record Offset(int id, int date, long dialog, TLRPC.InputPeer peer) {}

    private final RewindStore store;
    private final RewindYear period;
    private final YearReport result;
    private final ConnectionsManager connections;
    private int request;
    private long nextRequest;
    private int sequence;
    private boolean stopped;
    private volatile boolean cancelled;

    RewindHistory(RewindStore store, RewindYear period, YearReport result) {
        this.store = store;
        this.period = period;
        this.result = result;
        this.connections = ConnectionsManager.getInstance(store.account);
        result.requestedHistory = true;
        result.floodUntil = store.prefs().getLong(RewindStore.FLOOD, 0);
    }

    boolean canLoad() {
        return !stopped && result.floodUntil <= System.currentTimeMillis();
    }

    void discover(Consumer<Map<Long, Peer>> done) {
        Map<Long, Peer> peers = new LinkedHashMap<>();
        list(0, null, new HistoryWindow.DialogCursor(), peers, done);
    }

    private void list(int folder, Offset offset, HistoryWindow.DialogCursor cursor, Map<Long, Peer> peers,
                      Consumer<Map<Long, Peer>> done) {
        TLRPC.TL_messages_getDialogs query = new TLRPC.TL_messages_getDialogs();
        query.flags = 2;
        query.folder_id = folder;
        query.exclude_pinned = offset != null;
        query.offset_peer = offset == null ? new TLRPC.TL_inputPeerEmpty() : offset.peer;
        query.offset_id = offset == null ? 0 : offset.id;
        query.offset_date = offset == null ? 0 : offset.date;
        query.limit = HistoryWindow.PAGE_SIZE;
        send(query, response -> {
            if (!(response instanceof TLRPC.messages_Dialogs page)
                    || page instanceof TLRPC.TL_messages_dialogsNotModified) {
                result.historyError = true;
                done.accept(peers);
                return;
            }
            Map<Long, Peer> pagePeers = new LinkedHashMap<>();
            for (TLRPC.User user : page.users) {
                if (user.access_hash != 0) pagePeers.put(user.id, new Peer(MessagesController.getInputPeer(user), user));
            }
            for (TLRPC.Chat chat : page.chats) {
                if (!ChatObject.isChannel(chat) || chat.access_hash != 0) {
                    pagePeers.put(-chat.id, new Peer(MessagesController.getInputPeer(chat), chat));
                }
            }

            Map<Long, TLRPC.Dialog> pageDialogs = new LinkedHashMap<>();
            for (TLRPC.Dialog dialog : page.dialogs) {
                long id = DialogObject.getPeerDialogId(dialog.peer);
                if (dialog instanceof TLRPC.TL_dialogFolder || id == 0) continue;
                pageDialogs.put(id, dialog);
            }

            Map<Long, Integer> dates = new LinkedHashMap<>();
            Offset next = null;
            for (TLRPC.Message message : page.messages) {
                long id = DialogObject.getPeerDialogId(message.peer_id);
                Peer peer = pagePeers.get(id);
                TLRPC.Dialog dialog = pageDialogs.get(id);
                if (peer == null || dialog == null || dialog.top_message != message.id || message.date <= 0) continue;
                dates.put(id, message.date);
                if (dialog.pinned) continue;
                if (next == null || message.date < next.date || message.date == next.date && message.id < next.id) {
                    next = new Offset(message.id, message.date, id, peer.input);
                }
            }

            for (long id : pageDialogs.keySet()) {
                Peer peer = pagePeers.get(id);
                if (peer != null && dates.getOrDefault(id, Integer.MAX_VALUE) >= period.start
                        && eligible(id, peer.data)) peers.putIfAbsent(id, peer);
            }

            if (page instanceof TLRPC.TL_messages_dialogs || page.dialogs.isEmpty()) {
                nextFolder(folder, peers, done);
            } else if (next != null && cursor.advance(next.date, next.dialog, next.id)) {
                if (next.date < period.start) nextFolder(folder, peers, done);
                else list(folder, next, cursor, peers, done);
            } else {
                result.historyError = true;
                nextFolder(folder, peers, done);
            }
        });
    }

    private void nextFolder(int folder, Map<Long, Peer> peers, Consumer<Map<Long, Peer>> done) {
        if (folder == 0 && canLoad()) list(1, null, new HistoryWindow.DialogCursor(), peers, done);
        else done.accept(peers);
    }

    private boolean eligible(long id, TLObject data) {
        if (id == store.owner || UserObject.isService(id)) return false;
        if (data instanceof TLRPC.User user) return !UserObject.isBot(user) && !UserObject.isDeleted(user);
        return data instanceof TLRPC.Chat chat && !ChatObject.isChannelAndNotMegaGroup(chat)
                && !ChatObject.isMonoForum(chat);
    }

    void load(TLRPC.InputPeer peer, Consumer<TLRPC.Message> accept, Consumer<Boolean> done) {
        page(peer, 0, accept, done);
    }

    private void page(TLRPC.InputPeer peer, int offset, Consumer<TLRPC.Message> accept, Consumer<Boolean> done) {
        TLRPC.TL_messages_getHistory query = new TLRPC.TL_messages_getHistory();
        query.peer = peer;
        query.offset_id = offset;
        if (offset == 0 && period.end < System.currentTimeMillis() / 1000) query.offset_date = (int) period.end;
        query.limit = HistoryWindow.PAGE_SIZE;
        send(query, response -> {
            if (!(response instanceof TLRPC.messages_Messages list)
                    || list instanceof TLRPC.TL_messages_messagesNotModified) {
                result.historyError = true;
                done.accept(false);
                return;
            }
            int next = 0;
            boolean reachedStart = list.messages.isEmpty();
            for (TLRPC.Message message : list.messages) {
                if (cancelled) return;
                if (message.id <= 0 || (offset != 0 && message.id >= offset)) continue;
                if (next == 0 || message.id < next) next = message.id;
                if (message.date > 0 && message.date < period.start) reachedStart = true;
                if (period.contains(message.date)) accept.accept(message);
            }
            if (reachedStart) {
                done.accept(true);
            } else if (next > 0) {
                page(peer, next, accept, done);
            } else {
                result.historyError = true;
                done.accept(false);
            }
        });
    }

    private void send(TLObject query, Consumer<TLObject> done) {
        RewindStore.queue().postRunnable(() -> {
            if (cancelled || !store.valid()) return;
            if (!canLoad()) {
                done.accept(null);
                return;
            }
            int ticket = ++sequence;
            Runnable timeout = () -> {
                if (ticket != sequence || cancelled) return;
                sequence++;
                stopped = true;
                cancelRequest();
                done.accept(null);
            };
            nextRequest = SystemClock.elapsedRealtime() + REQUEST_SPACING;
            request = connections.sendRequest(query, (response, error) -> RewindStore.queue().postRunnable(() -> {
                if (ticket != sequence || cancelled || !store.valid()) return;
                RewindStore.queue().cancelRunnable(timeout);
                request = 0;
                long wait = error == null ? 0 : HistoryWindow.floodSeconds(error.code, error.text);
                if (wait > 0) {
                    stopped = true;
                    result.floodUntil = System.currentTimeMillis() + Math.min(wait, Integer.MAX_VALUE) * 1000L;
                    store.prefs().edit().putLong(RewindStore.FLOOD, result.floodUntil).apply();
                }
                done.accept(error == null ? response : null);
            }), ConnectionsManager.RequestFlagFailOnServerErrors | ConnectionsManager.RequestFlagDoNotWaitFloodWait);
            RewindStore.queue().postRunnable(timeout, TIMEOUT);
        }, Math.max(0, nextRequest - SystemClock.elapsedRealtime()));
    }

    void cancel() {
        cancelled = true;
        RewindStore.queue().postRunnable(this::cancelRequest);
    }

    private void cancelRequest() {
        if (request != 0) connections.cancelRequest(request, true);
        request = 0;
    }
}
