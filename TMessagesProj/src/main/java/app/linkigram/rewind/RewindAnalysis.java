package app.linkigram.rewind;

import android.os.SystemClock;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.ContactsController;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.TimeZone;

/** One foreground analysis. The storage queue only reads bounded pages; aggregation runs separately. */
final class RewindAnalysis {
    enum Stage { CACHE, DIALOGS, HISTORY, MESSAGES, MUSIC, SAVE }

    interface Listener {
        void progress(Stage stage, int percent);
        void ready(YearReport result, boolean cached, boolean saved);
        void failed();
    }

    private final RewindStore store;
    private final RewindYear period;
    private final MessagesStorage storage;
    private final ArrayList<Long> dialogs = new ArrayList<>();
    private volatile Listener listener;
    private volatile RewindHistory history;
    private YearStats stats;
    private int index;
    private long did;
    private String label;
    private HistoryWindow remote;
    private Stage lastStage;
    private int lastPercent;

    RewindAnalysis(RewindStore store, int year, Listener listener) {
        this.store = store;
        this.listener = listener;
        period = new RewindYear(year, TimeZone.getDefault());
        storage = MessagesStorage.getInstance(store.account);
    }

    void start(boolean recalculate, boolean online) {
        RewindPlayback.flush(store.account);
        RewindStore.queue().postRunnable(() -> {
            if (!active()) return;
            progress(Stage.CACHE, 1);
            if (!recalculate && !online) {
                try {
                    YearReport cached = store.read(period.year);
                    if (cached != null) {
                        deliver(cached, true, true);
                        return;
                    }
                } catch (RuntimeException ignored) {
                    // A damaged or incompatible snapshot can be regenerated from Telegram's cache.
                }
            }
            if (!active()) return;
            if (store.collecting()) store.prefs().edit().putInt(RewindStore.PENDING, period.year).apply();
            stats = new YearStats(period);
            if (online) history = new RewindHistory(store, period, stats.result);
            progress(Stage.DIALOGS, 4);
            storage.getStorageQueue().postRunnable(this::dialogs);
        });
    }

    private boolean active() {
        return listener != null && store.valid();
    }

    void cancel() {
        listener = null;
        if (history != null) history.cancel();
        if (store.valid()) store.prefs().edit().remove(RewindStore.PENDING).apply();
    }

    private void progress(Stage stage, int percent) {
        if (lastStage == stage && lastPercent == percent) return;
        lastStage = stage;
        lastPercent = percent;
        AndroidUtilities.runOnUIThread(() -> {
            if (active()) listener.progress(stage, percent);
        });
    }

    private void dialogs() {
        if (!active()) return;
        SQLiteCursor cursor = null;
        try {
            cursor = storage.getDatabase().queryFinalized("SELECT did FROM dialogs WHERE date>=? ORDER BY date DESC, did", period.start);
            while (cursor.next() && active()) {
                long id = cursor.longValue(0);
                if (id == store.owner || DialogObject.isEncryptedDialog(id) || DialogObject.isFolderDialogId(id)) continue;
                if ((DialogObject.isUserDialog(id) && !UserObject.isService(id)) || DialogObject.isChatDialog(id)) {
                    dialogs.add(id);
                }
            }
        } catch (Exception e) {
            fail();
            return;
        } finally {
            if (cursor != null) cursor.dispose();
        }
        next();
    }

    private void next() {
        if (!active()) return;
        if (index >= dialogs.size()) {
            RewindStore.queue().postRunnable(this::finish);
        } else {
            storage.getStorageQueue().postRunnable(this::peer);
        }
    }

    private int percent() {
        return 6 + index * 86 / Math.max(1, dialogs.size());
    }

    private void peer() {
        if (!active()) return;
        did = dialogs.get(index++);
        TLRPC.InputPeer input = null;
        if (did > 0) {
            TLRPC.User user = storage.getUser(did);
            if (user == null || UserObject.isDeleted(user) || UserObject.isBot(user)) {
                next();
                return;
            }
            label = ContactsController.formatName(user.first_name, user.last_name);
            if (history != null && user.access_hash != 0) input = MessagesController.getInputPeer(user);
        } else {
            TLRPC.Chat chat = storage.getChat(-did);
            if (chat == null || ChatObject.isChannelAndNotMegaGroup(chat) || ChatObject.isMonoForum(chat)) {
                next();
                return;
            }
            label = chat.title;
            if (history != null && (!ChatObject.isChannel(chat) || chat.access_hash != 0)) input = MessagesController.getInputPeer(chat);
        }
        TLRPC.InputPeer peer = input;
        remote = null;
        if (peer != null && history.canLoad()) {
            remote = new HistoryWindow();
            progress(Stage.HISTORY, percent());
            history.load(peer, message -> {
                if (remote.add(message.id) && consume(message)) stats.result.remoteAdded++;
            }, this::local);
        } else {
            local();
        }
    }

    private void local() {
        progress(Stage.MESSAGES, percent());
        readPage(period.end, 0);
    }

    private void readPage(long before, int beforeId) {
        storage.getStorageQueue().postRunnable(() -> {
            if (!active()) return;
            ArrayList<TLRPC.Message> page = new ArrayList<>();
            SQLiteCursor cursor = null;
            int lastDate = 0, lastId = 0, rows = 0;
            boolean more = false;
            try {
                // Keyset pagination over uid_date_mid_idx_messages_v2. Equal timestamps must not drop messages.
                cursor = storage.getDatabase().queryFinalized("SELECT mid,date,data FROM messages_v2 " +
                                "WHERE uid=? AND date>=? AND date<=? AND (date<? OR mid<?) AND mid>0 AND send_state=0 " +
                                "ORDER BY date DESC, mid DESC LIMIT 96", did, period.start, before, before, beforeId);
                long started = SystemClock.uptimeMillis();
                while (active() && cursor.next()) {
                    lastId = cursor.intValue(0);
                    lastDate = cursor.intValue(1);
                    if (remote == null || !remote.contains(lastId)) {
                        NativeByteBuffer data = cursor.byteBufferValue(2);
                        if (data != null) {
                            try {
                                TLRPC.Message message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                                if (message != null) {
                                    message.id = lastId;
                                    message.date = lastDate;
                                    page.add(message);
                                } else {
                                    stats.result.localError = true;
                                }
                            } catch (RuntimeException e) {
                                stats.result.localError = true;
                            } finally {
                                data.reuse();
                            }
                        }
                    }
                    if (++rows == 96 || SystemClock.uptimeMillis() - started >= 10) {
                        more = true;
                        break;
                    }
                }
            } catch (Exception e) {
                stats.result.localError = true;
            } finally {
                if (cursor != null) cursor.dispose();
            }
            final int date = lastDate, id = lastId;
            final boolean again = more;
            RewindStore.queue().postRunnable(() -> {
                if (!active()) return;
                for (TLRPC.Message message : page) {
                    if (!active()) return;
                    consume(message);
                }
                if (again) {
                    readPage(date, id);
                } else {
                    stats.endDialog(did, label);
                    next();
                }
            });
        });
    }

    private boolean consume(TLRPC.Message message) {
        try {
            if (message instanceof TLRPC.TL_messageService || message instanceof TLRPC.TL_messageEmpty
                    || message instanceof TLRPC.TL_message_secret || message.action != null || message.post
                    || message.ttl_period > 0 || MessageObject.isSecretMedia(message)) return false;
            String text = message.out && message.fwd_from == null && !message.noforwards ? message.message : null;
            if (!stats.message(did, message.id, message.date, message.out, text)) return false;
            if (!message.out) return true;
            if (text != null && !text.isEmpty()) {
                for (Emoji.EmojiSpanRange range : Emoji.parseEmojis(text)) stats.emoji(range.code.toString());
            }
            YearReport result = stats.result;
            if (message.media instanceof TLRPC.TL_messageMediaPhoto) {
                result.photos++;
            } else if (message.media instanceof TLRPC.TL_messageMediaDocument && message.media.document != null) {
                TLRPC.Document document = message.media.document;
                if (MessageObject.isVoiceMessage(message)) {
                    result.voice++;
                    result.voiceSeconds += Math.max(0, MessageObject.getDocumentDuration(document));
                } else if (MessageObject.isRoundVideoMessage(message)) {
                    result.round++;
                } else if (MessageObject.isStickerMessage(message) || MessageObject.isAnimatedStickerMessage(message)
                        || MessageObject.isVideoSticker(document)) {
                    String alt = "";
                    for (TLRPC.DocumentAttribute attribute : document.attributes) {
                        if (attribute instanceof TLRPC.TL_documentAttributeSticker) {
                            alt = attribute.alt;
                            break;
                        }
                    }
                    stats.sticker(document.id, alt);
                } else if (MessageObject.isVideoMessage(message)) {
                    result.videos++;
                }
            }
            return true;
        } catch (RuntimeException e) {
            stats.result.localError = true;
            return false;
        }
    }

    private void finish() {
        if (!active()) return;
        progress(Stage.MUSIC, 94);
        YearReport result = stats.finish();
        stats = null;
        try {
            store.music(result);
        } catch (RuntimeException e) {
            result.musicError = true;
        }
        if (!active()) return;
        progress(Stage.SAVE, 98);
        boolean saved = false;
        if (store.collecting() && !result.localError && !result.musicError && !result.historyError) {
            try {
                store.save(result);
                saved = true;
            } catch (RuntimeException ignored) {
                // Still show the result, with an explicit unsaved notice.
            }
        }
        deliver(result, false, saved);
    }

    private void deliver(YearReport result, boolean cached, boolean saved) {
        AndroidUtilities.runOnUIThread(() -> {
            if (active()) {
                store.prefs().edit().remove(RewindStore.PENDING).apply();
                listener.ready(result, cached, saved);
            }
        });
    }

    private void fail() {
        AndroidUtilities.runOnUIThread(() -> {
            if (active()) listener.failed();
        });
    }
}
