package app.linkigram.rewind;

import android.os.SystemClock;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.util.function.Consumer;

/** Optional read-only getHistory pass. Serial requests, one deadline per page and no silent retries. */
final class RewindHistory {
    private final RewindStore store;
    private final RewindYear period;
    private final YearReport result;
    private final ConnectionsManager connections;
    private int dialogs;
    private int request;
    private long nextRequest;
    private int sequence;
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
        return !result.historyError && dialogs < HistoryWindow.CHATS && result.floodUntil <= System.currentTimeMillis();
    }

    void load(TLRPC.InputPeer peer, Consumer<TLRPC.Message> accept, Runnable done) {
        dialogs++;
        page(peer, 0, 0, accept, done);
    }

    private void page(TLRPC.InputPeer peer, int offset, int pages, Consumer<TLRPC.Message> accept, Runnable done) {
        RewindStore.queue().postRunnable(() -> {
            if (cancelled || !store.valid()) return;
            TLRPC.TL_messages_getHistory history = new TLRPC.TL_messages_getHistory();
            history.peer = peer;
            history.offset_id = offset;
            if (offset == 0 && period.end < System.currentTimeMillis() / 1000) {
                history.offset_date = (int) period.end;
            }
            history.limit = HistoryWindow.PAGE_SIZE;
            int ticket = ++sequence;
            Runnable timeout = () -> {
                if (ticket != sequence || cancelled) return;
                sequence++;
                cancelRequest();
                result.historyError = true;
                done.run();
            };
            nextRequest = SystemClock.elapsedRealtime() + 1200;
            request = connections.sendRequest(history, (response, error) -> RewindStore.queue().postRunnable(() -> {
                if (ticket != sequence || cancelled || !store.valid()) return;
                RewindStore.queue().cancelRunnable(timeout);
                request = 0;
                if (error != null || !(response instanceof TLRPC.messages_Messages list)
                        || list instanceof TLRPC.TL_messages_messagesNotModified) {
                    long wait = error == null ? 0 : HistoryWindow.floodSeconds(error.code, error.text);
                    if (wait > 0) {
                        result.floodUntil = System.currentTimeMillis() + wait * 1000L;
                        store.prefs().edit().putLong(RewindStore.FLOOD, result.floodUntil).apply();
                    }
                    result.historyError = true;
                    done.run();
                    return;
                }
                int next = 0;
                boolean reachedStart = list.messages.isEmpty();
                for (TLRPC.Message message : list.messages) {
                    if (cancelled || message.id <= 0 || (offset != 0 && message.id >= offset)) continue;
                    if (next == 0 || message.id < next) next = message.id;
                    if (message.date > 0 && message.date < period.start) reachedStart = true;
                    if (period.contains(message.date)) accept.accept(message);
                }
                if (!reachedStart && next > 0 && pages + 1 < HistoryWindow.PAGES) {
                    page(peer, next, pages + 1, accept, done);
                } else {
                    done.run();
                }
            }), ConnectionsManager.RequestFlagFailOnServerErrors | ConnectionsManager.RequestFlagDoNotWaitFloodWait);
            RewindStore.queue().postRunnable(timeout, 18000);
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
