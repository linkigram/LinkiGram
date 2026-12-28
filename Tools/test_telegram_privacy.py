"""Run LinkiGram's presence and archive guards against synthetic data, without Android."""
from pathlib import Path
from subprocess import run
from tempfile import TemporaryDirectory

JAVA = Path(__file__).resolve().parents[1] / "TMessagesProj/src/main/java"


def test_privacy_guards():
    controller = (JAVA / "org/telegram/messenger/MessagesController.java").read_text()
    local_read = controller[controller.index("    public void markDialogAsRead("):controller.index("    public void fetchCommunityPendingJoinRequests(")]
    gate = local_read.index("if (createReadTask && (manual || !getUserConfig().hidesReads()))")
    assert "hidesReads()" not in local_read[:gate]
    assert local_read.index("getMessagesStorage().processPendingRead(") < gate
    assert local_read.index("processDialogsUpdateRead(") < gate < local_read.index("completeReadTask(")
    archive = (JAVA / "com/radolyn/ayugram/messages/AyuMessagesController.java").read_text()
    fields = controller[controller.index("    private long lastStatusUpdateTime;"):
                        controller.index("    private boolean offlineSent;") + len("    private boolean offlineSent;")]
    presence = controller[controller.index("    private void updateSessionPresence("):
                          controller.index("    public void updateTimerProc()")]
    user = (JAVA / "org/telegram/messenger/UserConfig.java").read_text()
    settings = user[user.index("    public static final int PRESENCE_AUTO"):
                    user.index("    public SharedPreferences getPreferences()")]
    restore = user[user.index("            presenceMode = preferences.getInt"):
                   user.index("            registeredForPush = preferences.getBoolean")]
    clear_start = user.index("    public void clearConfig()")
    reset = user[clear_start:user.index("        sharingMyLocationUntil = 0;", clear_start)]
    reset = reset.replace("app.linkigram.rewind.RewindPlayback.logout(currentAccount);", "")
    typing = controller[controller.index("        boolean stickerAsTyping ="):
                        controller.index("        final long selfId =", controller.index("        boolean stickerAsTyping ="))]
    guard = archive[archive.index("    private static boolean canArchive("):
                    archive.index("    private void onMessageEditedInner(")]
    with TemporaryDirectory() as temp:
        fixture = Path(temp) / "Privacy.java"
        fixture.write_text(HARNESS + fields + presence + guard
                           + "boolean sendTyping(int action) {" + typing + "return true;}"
                           + "static class UserConfig extends Preferences {" + settings
                           + "void load(Preferences preferences) {" + restore + "}"
                           + reset + "}}}")
        run(["java", "-ea", str(fixture)], check=True, timeout=30)


HARNESS = """
import java.util.*;
import java.util.function.BiConsumer;
class Privacy {
    static class TL_account { static class updateStatus { boolean offline; } }
    static class TLRPC {
        static class TL_boolTrue {}
        static class Media { int ttl_seconds; }
        static class Message {
            int ttl, ttl_period, destroyTime;
            boolean noforwards, ephemeral, secret;
            Media media = new Media();
        }
    }
    static class MessageObject {
        static boolean isEphemeral(TLRPC.Message m) { return m.ephemeral; }
        static boolean isSecretMedia(TLRPC.Message m) { return m.secret; }
    }
    static class SystemClock {
        static long now = 100;
        static long elapsedRealtime() { return now; }
    }

    static class ApplicationLoader {
        static boolean isScreenOn = true, mainInterfacePausedStageQueue;
        static long mainInterfacePausedStageQueueTime = 500;
    }
    static class NekoConfig {
        static NekoConfig disableChoosingSticker = new NekoConfig();
        boolean enabled;
        boolean Bool() { return enabled; }
    }
    static class Preferences {
        Map<String, Object> values = new HashMap<>();
        Preferences clear() { values.clear(); return this; }
        boolean isClientActivated() { return true; }
        Preferences getPreferences() { return this; }
        Preferences edit() { return this; }
        Preferences putInt(String k, int v) { values.put(k, v); return this; }
        Preferences putBoolean(String k, boolean v) { values.put(k, v); return this; }
        int getInt(String k, int d) { return (int) values.getOrDefault(k, d); }
        boolean getBoolean(String k, boolean d) { return (boolean) values.getOrDefault(k, d); }
        void apply() {}
        long getClientUserId() { return owner; }
        long owner = 1;
    }
    UserConfig config = new UserConfig();
    boolean ignoreSetOnline;
    long pauseTime;
    long getPauseTime() { return pauseTime; }
    int cancelled;
    List<BiConsumer<Object, Object>> callbacks = new ArrayList<>();
    Privacy getConnectionsManager() { return this; }
    UserConfig getUserConfig() { return config; }
    int sendRequest(TL_account.updateStatus req, BiConsumer<Object, Object> cb) {
        callbacks.add(cb);
        return callbacks.size();
    }
    void cancelRequest(int id, boolean notify) { cancelled = id; }

    public static void main(String[] args) {
        Privacy ghost = new Privacy(), normal = new Privacy();
        ghost.config.setGhostPreferences(UserConfig.PRESENCE_OFFLINE, true);
        ghost.config.setHiddenReceipts(true, false);
        assert ghost.config.hidesReads() && !ghost.config.hidesStories();
        assert !normal.config.hidesReads() && !normal.config.hidesStories();
        UserConfig restarted = new UserConfig();
        restarted.load(ghost.config);
        assert restarted.hidesReads() && !restarted.hidesStories();
        restarted.setHiddenReceipts(false, true);
        assert !restarted.hidesReads() && restarted.hidesStories() && restarted.isTypingHidden();
        assert restarted.getPresenceMode() == UserConfig.PRESENCE_OFFLINE && restarted.isTypingHidden();
        assert normal.sendTyping(0) && !ghost.sendTyping(0);
        for (int action = 1; action <= 11; action++) assert !ghost.sendTyping(action) && normal.sendTyping(action);
        NekoConfig.disableChoosingSticker.enabled = true;
        assert !ghost.sendTyping(10) && normal.sendTyping(10);
        ghost.updateSessionPresence(3000);
        normal.updateSessionPresence(3000);
        assert ghost.pendingStatus.offline && !normal.pendingStatus.offline;
        ghost.pauseTime = 3000;
        ghost.config.setGhostPreferences(UserConfig.PRESENCE_ONLINE, true);
        ghost.updateSessionPresence(6000);
        assert ghost.cancelled == 1 && !ghost.pendingStatus.offline && !ghost.sendTyping(0);
        ghost.callbacks.get(0).accept(new TLRPC.TL_boolTrue(), null);
        assert !ghost.pendingStatus.offline;
        ghost.callbacks.get(1).accept(new TLRPC.TL_boolTrue(), null);
        ghost.updateSessionPresence(7000);
        assert ghost.callbacks.size() == 2;
        ghost.config.setGhostPreferences(UserConfig.PRESENCE_AUTO, false);
        ghost.updateSessionPresence(8000);
        assert ghost.pendingStatus.offline && ghost.sendTyping(0);
        ghost.config.setGhostPreferences(UserConfig.PRESENCE_ONLINE, true);
        ghost.config.clearConfig();
        assert ghost.config.values.isEmpty() && ghost.config.getPresenceMode() == UserConfig.PRESENCE_AUTO;
        assert ghost.sendTyping(0);
        Privacy a = new Privacy(), b = new Privacy();
        b.config.owner = 2;
        for (int i = 0; i < 10; i++) a.updatePresence(false);
        assert a.callbacks.size() == 1 && !a.pendingStatus.offline;
        b.updatePresence(true);
        assert b.pendingStatus.offline;
        a.updatePresence(true);
        assert a.cancelled == 1 && a.pendingStatus.offline;
        a.callbacks.get(0).accept(new TLRPC.TL_boolTrue(), null);
        assert a.statusRequest == 2 && !a.offlineSent;
        a.callbacks.get(1).accept(new TLRPC.TL_boolTrue(), null);
        a.updatePresence(true);
        assert a.callbacks.size() == 2 && a.offlineSent;
        a.updatePresence(false);
        a.callbacks.get(2).accept(null, "timeout");
        SystemClock.now += 4999;
        a.updatePresence(false);
        assert a.callbacks.size() == 3;
        SystemClock.now++;
        a.updatePresence(false);
        a.callbacks.get(3).accept(new TLRPC.TL_boolTrue(), null);
        SystemClock.now += 54999;
        a.updatePresence(false);
        assert a.callbacks.size() == 4;
        SystemClock.now++;
        a.updatePresence(false);
        assert a.callbacks.size() == 5;
        b.config.owner = 0;
        b.callbacks.get(0).accept(new TLRPC.TL_boolTrue(), null);
        b.updatePresence(true);
        assert !b.offlineSent && b.callbacks.size() == 1;
        Privacy paused = new Privacy();
        for (int i = 0; i < 10; i++) {
            paused.updatePresence(true);
            if (paused.pendingStatus != null) paused.callbacks.get(i).accept(null, "timeout");
            SystemClock.now += 100000;
        }
        assert paused.callbacks.size() == 4;
        paused.updatePresence(false);
        assert paused.callbacks.size() == 5 && !paused.pendingStatus.offline;
        assert !canArchive(null);
        for (int mask = 0; mask < 128; mask++) {
            var m = new TLRPC.Message();
            m.ttl = mask & 1;
            m.ttl_period = mask & 2;
            m.destroyTime = mask & 4;
            m.media.ttl_seconds = mask & 8;
            m.noforwards = (mask & 16) != 0;
            m.ephemeral = (mask & 32) != 0;
            m.secret = (mask & 64) != 0;
            assert canArchive(m) == (mask == 0);
        }
    }
"""


def test_archive_ownership():
    import re
    import sqlite3

    dao = JAVA / "com/radolyn/ayugram/database/dao"
    with sqlite3.connect(":memory:") as db:
        db.execute("CREATE TABLE editedmessage(userId, fakeId, mediaPath)")
        db.execute("INSERT INTO editedmessage VALUES (7, 42, 'private')")
        for name in ("EditedMessageDao", "DeletedMessageDao"):
            queries = re.findall(r'@Query\("([^"]+)"\)', (dao / (name + ".java")).read_text())
            for sql in queries:
                if sql.startswith("DELETE FROM"):
                    assert "userId = :userId" in sql, sql
            if name == "EditedMessageDao":
                lookup, = [q for q in queries if q.startswith("SELECT mediaPath")]
                delete, = [q for q in queries if q.startswith("DELETE FROM")]
        other = {"userId": 8, "fakeId": 42}
        owner = {"userId": 7, "fakeId": 42}
        assert db.execute(lookup, other).fetchone() is None
        assert db.execute(delete, other).rowcount == 0
        assert db.execute(lookup, owner).fetchone() == ("private",)
        assert db.execute(delete, owner).rowcount == 1
        assert db.execute(delete, owner).rowcount == 0


if __name__ == "__main__":
    test_privacy_guards()
    test_archive_ownership()


def test_ghost_request_filter(tmp_path):
    """Run the production filter against synthetic request types and two accounts."""
    import re
    source = (JAVA / "org/telegram/tgnet/GhostRequests.java").read_text(encoding="utf-8")
    source = source[source.index("import java.util."):]
    types = sorted(set(re.findall(r"TLRPC\.(TL_\w+)", source)))
    declarations = "".join("static class " + name + " extends TLObject {boolean increment;}" for name in types)
    fixture = tmp_path / "GhostRequests.java"
    fixture.write_text(source + """
class TLObject {}
class TLRPC { """ + declarations + """ }
class TL_account { static class updateStatus extends TLObject {boolean offline;} }
class TL_stories {
    static class TL_stories_readStories extends TLObject {}
    static class TL_stories_incrementStoryViews extends TLObject {}
}
class UserConfig {
    static final int PRESENCE_OFFLINE = 1;
    static final UserConfig[] users = {new UserConfig(), new UserConfig()};
    static UserConfig getInstance(int id) { return users[id]; }
    boolean typing, stories, reads;
    int presence;
    int getPresenceMode() { return presence; }
    boolean isTypingHidden() { return typing; }
    boolean hidesStories() { return stories; }
    boolean hidesReads() { return reads; }
}
class Verify {
    public static void main(String[] args) {
        UserConfig user = UserConfig.users[1];
        user.reads = true;
        for (TLObject req : List.of(new TLRPC.TL_messages_readHistory(),
                new TLRPC.TL_channels_readHistory(), new TLRPC.TL_messages_readDiscussion(),
                new TLRPC.TL_messages_readEncryptedHistory(), new TLRPC.TL_messages_readSavedHistory(),
                new TLRPC.TL_messages_readMessageContents(), new TLRPC.TL_channels_readMessageContents(),
                new TLRPC.TL_messages_readReactions(), new TLRPC.TL_messages_readMentions())) {
            assert GhostRequests.block(1, req) && !GhostRequests.block(0, req);
            assert !GhostRequests.block(1, GhostRequests.read(req, true));
            assert GhostRequests.block(1, req);
        }
        var views = new TLRPC.TL_messages_getMessagesViews();
        views.increment = true;
        assert !GhostRequests.block(1, views) && !views.increment;
        var status = new TL_account.updateStatus();
        assert !GhostRequests.block(1, status);
        user.presence = 1;
        assert GhostRequests.block(1, status);
        status.offline = true;
        assert !GhostRequests.block(1, status);
        assert !GhostRequests.block(1, new TL_stories.TL_stories_readStories());
        user.stories = true;
        assert GhostRequests.block(1, new TL_stories.TL_stories_incrementStoryViews());
        assert !GhostRequests.block(1, new TLRPC.TL_messages_setTyping());
        user.typing = true;
        assert GhostRequests.block(1, new TLRPC.TL_messages_setEncryptedTyping());
        assert !GhostRequests.block(1, new TLObject());
    }
}
""".replace("List.of(", "java.util.List.of("), encoding="utf-8")
    run(["javac", str(fixture)], check=True, timeout=30)
    run(["java", "-ea", "-cp", str(tmp_path), "Verify"], check=True, timeout=30)
