package app.linkigram.rewind;

import android.os.SystemClock;

import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.TLRPC;

/** Owned by MediaController. No timer or MessageObject survives a track change. */
public final class RewindPlayback {
    private static Session active;

    private RewindPlayback() {}

    public static synchronized void start(MessageObject message) {
        stop();
        if (message == null || !message.isMusic() || DialogObject.isEncryptedDialog(message.getDialogId())
                || message.isSecretMedia() || message.messageOwner.ttl_period > 0) return;
        RewindStore store = new RewindStore(message.currentAccount);
        if (!store.collecting()) return;
        String title = "", artist = "";
        TLRPC.Document document = message.getDocument();
        if (document != null) {
            for (TLRPC.DocumentAttribute attribute : document.attributes) {
                if (attribute instanceof TLRPC.TL_documentAttributeAudio && !attribute.voice) {
                    title = clean(attribute.title);
                    artist = clean(attribute.performer);
                    break;
                }
            }
        }
        active = new Session(store, message, title, artist);
    }

    private static String clean(String value) {
        if (value == null) return "";
        return value.substring(0, Math.min(160, value.length())).trim();
    }

    public static synchronized void sample(MessageObject message, long position) {
        if (active == null || active.message != message) return;
        active.clock.sample(SystemClock.elapsedRealtime(), position);
        active.flush(false);
    }

    public static synchronized void stop() {
        if (active != null) active.flush(true);
        active = null;
    }

    static synchronized void stop(int account) {
        if (active != null && active.store.account == account) stop();
    }

    static synchronized void flush(int account) {
        if (active != null && active.store.account == account) active.flush(true);
    }

    public static void logout(int account) {
        stop(account);
        new RewindStore(account).erase(null, null);
    }

    private static final class Session {
        final RewindStore store;
        final MessageObject message;
        final String title, artist;
        final ListeningClock clock = new ListeningClock();

        Session(RewindStore store, MessageObject message, String title, String artist) {
            this.store = store;
            this.message = message;
            this.title = title;
            this.artist = artist;
        }

        void flush(boolean force) {
            long ms = clock.drain(force);
            if (ms > 0) store.listen(title, artist, ms, System.currentTimeMillis());
        }
    }
}
