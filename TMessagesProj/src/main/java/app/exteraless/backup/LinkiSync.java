package app.exteraless.backup;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import com.google.gson.JsonObject;
import org.telegram.messenger.*;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

import static org.telegram.messenger.AndroidUtilities.runOnUIThread;

public final class LinkiSync implements NotificationCenter.NotificationCenterDelegate {
    static final String TAG = "#LinkiSync";
    private static final Map<Integer, LinkiSync> instances = new HashMap<>();
    private static final ExecutorService worker = new ThreadPoolExecutor(0, 1, 30, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>());
    private static volatile boolean importing;

    public static void start(int account) {
        runOnUIThread(() -> {
            if (UserConfig.getInstance(account).isClientActivated()) {
                LinkiSync sync = get(account);
                if (sync.enabled("auto")) sync.refresh(true);
            }
        });
    }

    static LinkiSync get(int account) {
        LinkiSync old = instances.get(account);
        if (old != null && !old.active()) old.close();
        return instances.computeIfAbsent(account, LinkiSync::new);
    }

    record Item(TLRPC.Message message, TLRPC.Document document, String name) {
        boolean encrypted() { return name.endsWith("_sealed.zip"); }
        String identity() { return message.id + "/" + document.id; }
    }

    final List<Item> history = new ArrayList<>();
    final SharedPreferences prefs;
    private final Context context = ApplicationLoader.applicationContext;
    private final int account;
    private final long owner;
    private final String store, device;
    private final NotificationCenter events;
    private final Map<String, SharedPreferences.OnSharedPreferenceChangeListener> listeners = new HashMap<>();
    private final Runnable debounce = () -> refresh(true);
    private final Runnable timeout = () -> finish(R.string.SyncNetwork);
    private final int[] notifications = {NotificationCenter.fileLoaded, NotificationCenter.fileLoadFailed,
            NotificationCenter.messageReceivedByServer, NotificationCenter.appDidLogout};
    private volatile int generation;
    private boolean dirty;
    private char[] password;
    private String outgoing, pendingHash;
    private Item downloading;
    private Consumer<File> downloaded;
    Runnable observer;
    boolean busy;
    int status = R.string.SyncReady;

    private LinkiSync(int account) {
        this.account = account;
        owner = UserConfig.getInstance(account).getClientUserId();
        store = account == 0 ? "userconfing" : "userconfig" + account;
        prefs = context.getSharedPreferences("linkisync_" + owner, 0);
        device = prefs.getString("device", UUID.randomUUID().toString());
        prefs.edit().putString("device", device).apply();
        events = NotificationCenter.getInstance(account);
        for (int id : notifications) events.addObserver(this, id);
        watch();
    }

    private boolean active() {
        return owner != 0 && UserConfig.getInstance(account).getClientUserId() == owner;
    }

    private void close() {
        instances.remove(account);
        for (int id : notifications) events.removeObserver(this, id);
        unwatch();
        AndroidUtilities.cancelRunOnUIThread(timeout);
        generation++;
        observer = null;
        downloaded = null;
        if (password != null) Arrays.fill(password, '\0');
    }

    boolean enabled(String key) {
        return prefs.getBoolean(key, SyncArchive.GROUPS.contains(key));
    }

    private Set<String> selected() {
        Set<String> groups = new HashSet<>();
        for (String group : SyncArchive.GROUPS) if (enabled(group)) groups.add(group);
        return groups;
    }

    void toggle(String key) {
        if (busy) return;
        if (enabled(key) && selected().size() == 1 && SyncArchive.GROUPS.contains(key)) {
            update(R.string.SyncSelect);
            return;
        }
        prefs.edit().putBoolean(key, !enabled(key)).apply();
        watch();
        if (enabled("auto")) schedule();
        update(R.string.SyncReady);
    }

    boolean locked() { return enabled("encrypt") && password == null; }

    void encryption(char[] value) {
        if (password != null) Arrays.fill(password, '\0');
        password = value;
        prefs.edit().putBoolean("encrypt", value != null).remove("hash").apply();
        if (enabled("auto")) schedule();
        update(R.string.SyncReady);
    }

    private void unwatch() {
        AndroidUtilities.cancelRunOnUIThread(debounce);
        listeners.forEach((name, listener) -> context.getSharedPreferences(name, 0)
                .unregisterOnSharedPreferenceChangeListener(listener));
        listeners.clear();
    }

    private void watch() {
        unwatch();
        if (!enabled("auto")) return;
        for (String name : Arrays.asList(store, "nkmrcfg", "nimarkoconfig", "nimarko_update", "linkimotion")) {
            SharedPreferences.OnSharedPreferenceChangeListener listener = (ignored, key) -> {
                if (!importing && active() && account == UserConfig.selectedAccount
                        && SyncSettings.allowed(name.equals(store) ? "account" : name, key)) schedule();
            };
            listeners.put(name, listener);
            context.getSharedPreferences(name, 0).registerOnSharedPreferenceChangeListener(listener);
        }
    }

    private void schedule() {
        AndroidUtilities.cancelRunOnUIThread(debounce);
        runOnUIThread(debounce, 15000);
    }

    private void update(int text) {
        status = text;
        if (observer != null) observer.run();
    }

    private boolean begin(int text) {
        if (busy || !active()) return false;
        generation++;
        busy = true;
        runOnUIThread(timeout, 120000);
        update(text);
        return true;
    }

    private void finish(int text) {
        AndroidUtilities.cancelRunOnUIThread(timeout);
        generation++;
        busy = false;
        downloading = null;
        downloaded = null;
        outgoing = null;
        update(text);
        if (dirty && enabled("auto")) schedule();
        dirty = false;
    }

    private void complete(int op, Runnable action) {
        runOnUIThread(() -> {
            if (active() && generation == op && busy) action.run();
        });
    }

    void refresh(boolean automatic) {
        if (automatic && (!enabled("auto") || account != UserConfig.selectedAccount)) return;
        if (!begin(R.string.SyncChecking)) {
            dirty |= automatic;
            return;
        }
        search(generation, automatic, 0, new ArrayList<>());
    }

    private void search(int op, boolean automatic, int offset, List<Item> found) {
        var request = new TLRPC.TL_messages_search();
        request.peer = new TLRPC.TL_inputPeerSelf();
        request.q = TAG;
        request.filter = new TLRPC.TL_inputMessagesFilterDocument();
        request.limit = 100;
        request.offset_id = offset;
        ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> complete(op, () -> {
            if (!(response instanceof TLRPC.messages_Messages page)) {
                finish(R.string.SyncNetwork);
                return;
            }
            int next = 0;
            for (var message : page.messages) {
                next = message.id;
                Item item = candidate(message);
                if (item != null) found.add(item);
            }
            if (!automatic && page.messages.size() == request.limit && next > 0 && (offset == 0 || next < offset)) {
                search(op, false, next, found);
                return;
            }
            if (found.isEmpty()) {
                readSavedHistory(op, automatic, 0, found);
                return;
            }
            finishHistory(automatic, found);
        }));
    }

    private void readSavedHistory(int op, boolean automatic, int offset, List<Item> found) {
        var request = new TLRPC.TL_messages_getHistory();
        request.peer = new TLRPC.TL_inputPeerSelf();
        request.limit = 100;
        request.offset_id = offset;
        ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> complete(op, () -> {
            if (!(response instanceof TLRPC.messages_Messages page)) {
                finish(R.string.SyncNetwork);
                return;
            }
            int next = 0;
            for (var message : page.messages) {
                if (message.id > 0) next = next == 0 ? message.id : Math.min(next, message.id);
                Item item = candidate(message);
                if (item != null) found.add(item);
            }
            // Automatic sync needs the newest backup only. Manual refresh collects the full history.
            if ((!automatic || found.isEmpty()) && !page.messages.isEmpty()
                    && next > 0 && (offset == 0 || next < offset)) {
                readSavedHistory(op, automatic, next, found);
                return;
            }
            finishHistory(automatic, found);
        }));
    }

    private void finishHistory(boolean automatic, List<Item> found) {
        found.sort((a, b) -> Integer.compare(b.message.id, a.message.id));
        history.clear();
        history.addAll(found);
        boolean conflict = !history.isEmpty() && SyncArchive.conflict(history.get(0).message.id,
                prefs.getInt("accepted", 0), device, prefs.getString(history.get(0).identity(), ""));
        if (conflict) finish(R.string.SyncConflict);
        else if (automatic && enabled("auto")) prepare(true);
        else finish(R.string.SyncReady);
    }

    private Item candidate(TLRPC.Message message) {
        if (message.id <= 0 || message.fwd_from != null || !TAG.equals(message.message)
                || DialogObject.getPeerDialogId(message.peer_id) != owner) return null;
        var doc = MessageObject.getDocument(message);
        if (doc == null || doc.size <= 0 || doc.size > SyncArchive.LIMIT) return null;
        String name = FileLoader.getDocumentFileName(doc);
        return name != null && name.matches("linkisync_[0-9]{13}(_sealed)?[.]zip") ? new Item(message, doc, name) : null;
    }

    void backup() {
        if (begin(R.string.SyncUploading)) prepare(false);
    }

    private String binding() throws Exception {
        return SyncArchive.hash(SyncArchive.encode("LinkiSync/" + owner));
    }

    private void prepare(boolean automatic) {
        if (locked()) { finish(R.string.SyncLocked); return; }
        int op = generation;
        char[] secret = password == null ? null : password.clone();
        Set<String> groups = selected();
        worker.execute(() -> {
            int stage = R.string.LSReadError;
            try {
                var data = SyncSettings.snapshot(context, store, groups);
                String digest = SyncArchive.hash(SyncArchive.encode(data));
                if (automatic && digest.equals(prefs.getString("hash", ""))) {
                    complete(op, () -> finish(R.string.SyncReady));
                    return;
                }
                long now = System.currentTimeMillis();
                stage = R.string.LSZipError;
                byte[] zip = SyncArchive.create(data, BuildVars.DISPLAY_VERSION, device, binding(), now, secret);
                SyncArchive.open(zip, binding(), secret);
                stage = R.string.LSWriteError;
                File directory = new File(context.getCacheDir(), "sync_" + owner);
                if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException();
                File file = new File(directory, "linkisync_" + now + (secret == null ? ".zip" : "_sealed.zip"));
                try (FileOutputStream stream = new FileOutputStream(file)) { stream.write(zip); }
                complete(op, () -> {
                    if (automatic && (!enabled("auto") || account != UserConfig.selectedAccount)) {
                        finish(R.string.SyncReady);
                        return;
                    }
                    pendingHash = digest;
                    send(file);
                });
            } catch (Exception e) {
                int error = e instanceof java.security.GeneralSecurityException ? R.string.LSCryptoError : stage;
                complete(op, () -> finish(error));
            } finally { if (secret != null) Arrays.fill(secret, '\0'); }
        });
    }

    private void send(File file) {
        outgoing = file.getName();
        update(R.string.SyncUploading);
        var doc = new TLRPC.TL_document();
        doc.file_reference = new byte[0];
        doc.date = ConnectionsManager.getInstance(account).getCurrentTime();
        doc.mime_type = "application/zip";
        doc.size = file.length();
        var filename = new TLRPC.TL_documentAttributeFilename();
        filename.file_name = outgoing;
        doc.attributes.add(filename);
        var tag = new TLRPC.TL_messageEntityHashtag();
        tag.length = TAG.length();
        var entities = new ArrayList<TLRPC.MessageEntity>();
        entities.add(tag);
        SendMessagesHelper.getInstance(account).sendMessage(SendMessagesHelper.SendMessageParams.of(doc,
                null, file.getAbsolutePath(), owner, null, null, TAG, entities, null, new HashMap<>(),
                false, 0, 0, 0, null, null, false));
    }

    @Override public void didReceivedNotification(int id, int source, Object... args) {
        if (source != account) return;
        if (id == NotificationCenter.appDidLogout || !active()) { close(); return; }
        if (id == NotificationCenter.messageReceivedByServer && outgoing != null
                && args[2] instanceof TLRPC.Message message) {
            Item item = candidate(message);
            if (item == null || !outgoing.equals(item.name)) return;
            prefs.edit().putString("hash", pendingHash).putInt("accepted", message.id)
                    .putString(item.identity(), device).apply();
            history.removeIf(row -> row.message.id == message.id);
            history.add(0, item);
            if (enabled("prune")) {
                int count = 0;
                for (Item row : new ArrayList<>(history)) {
                    // Only exact server message/document pairs acknowledged for this installation.
                    if (device.equals(prefs.getString(row.identity(), "")) && ++count > 5) remove(row);
                }
            }
            finish(R.string.SyncDone);
        } else if (downloading != null && FileLoader.getAttachFileName(downloading.document).equals(args[0])) {
            if (id == NotificationCenter.fileLoadFailed) finish(R.string.SyncNetwork);
            else if (id == NotificationCenter.fileLoaded) {
                downloading = null;
                downloaded.accept((File) args[1]);
                downloaded = null;
            }
        }
    }

    private void remove(Item row) {
        if (!active() || !history.remove(row)) return;
        MessagesController.getInstance(account).deleteMessages(new ArrayList<>(Collections.singletonList(row.message.id)),
                null, null, owner, 0, true, 0);
        prefs.edit().remove(row.identity()).apply();
    }

    record Verified(Item item, SyncArchive.Backup backup) {}

    void inspect(Item row, char[] key, Consumer<Verified> result) {
        if (!history.contains(row) || !begin(R.string.SyncChecking)) return;
        int op = generation;
        Consumer<File> read = file -> worker.execute(() -> {
            try (FileInputStream in = new FileInputStream(file)) {
                SyncArchive.check(file.length() == row.document.size);
                byte[] bytes = new byte[(int) row.document.size];
                new DataInputStream(in).readFully(bytes);
                var backup = SyncArchive.open(bytes, binding(), key);
                String expected = "linkisync_" + backup.manifest().get("created").getAsLong()
                        + (row.encrypted() ? "_sealed.zip" : ".zip");
                SyncArchive.check(expected.equals(row.name));
                SyncSettings.plan(backup.data(), store, selected());
                complete(op, () -> {
                    finish(R.string.SyncReady);
                    result.accept(new Verified(row, backup));
                });
            } catch (Exception e) {
                complete(op, () -> finish(e instanceof javax.crypto.AEADBadTagException
                        ? R.string.LSWrongKey : R.string.SyncInvalid));
            } finally { if (key != null) Arrays.fill(key, '\0'); }
        });
        FileLoader loader = FileLoader.getInstance(account);
        worker.execute(() -> {
            File cached = loader.getPathToAttach(row.document, true);
            boolean ready = cached.isFile() && cached.length() == row.document.size;
            complete(op, () -> {
                if (ready) read.accept(cached);
                else {
                    downloaded = read;
                    downloading = row;
                    loader.loadFile(row.document, new MessageObject(account, row.message, false, false),
                            FileLoader.PRIORITY_NORMAL, 1);
                }
            });
        });
    }

    void delete(Verified verified) {
        if (busy) return;
        remove(verified.item);
        update(R.string.SyncReady);
    }

    void restore(Verified verified) {
        if (!history.contains(verified.item) || !begin(R.string.SyncRestoring)) return;
        int op = generation;
        Set<String> groups = selected();
        worker.execute(() -> {
            try {
                var plan = SyncSettings.plan(verified.backup.data(), store, groups);
                if (plan.size() == 0) {
                    complete(op, () -> finish(R.string.LSNoMatch));
                    return;
                }
                var before = SyncSettings.snapshot(context, store, groups);
                byte[] bytes = SyncArchive.create(before, BuildVars.DISPLAY_VERSION, device, binding(),
                        System.currentTimeMillis(), null);
                AtomicFile local = new AtomicFile(new File(context.getNoBackupFilesDir(), "linkisync_" + owner + ".zip"));
                FileOutputStream stream = local.startWrite();
                try {
                    stream.write(bytes);
                    local.finishWrite(stream);
                } catch (Exception e) {
                    local.failWrite(stream);
                    throw e;
                }
                SyncArchive.check(active() && generation == op);
                importing = true;
                try {
                    LinkiSettingsBackup.apply(context, plan);
                    String hash = SyncArchive.hash(SyncArchive.encode(SyncSettings.snapshot(context, store, groups)));
                    prefs.edit().putString("hash", hash).putInt("accepted", verified.item.message.id).apply();
                    complete(op, () -> {
                        UserConfig config = UserConfig.getInstance(account);
                        SharedPreferences p = config.getPreferences();
                        config.setHiddenReceipts(p.getBoolean("linkiHideReads", false), p.getBoolean("linkiHideStories", false));
                        config.setGhostPreferences(p.getInt("linkiPresenceMode", 0), p.getBoolean("linkiHideTyping", false));
                        finish(R.string.SyncRestart);
                    });
                } finally { runOnUIThread(() -> importing = false); }
            } catch (Exception e) {
                complete(op, () -> finish(R.string.LSRestoreError));
            }
        });
    }
}
