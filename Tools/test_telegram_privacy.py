"""Run LinkiGram's presence and archive guards against synthetic data, without Android."""
from pathlib import Path
from subprocess import run
from tempfile import TemporaryDirectory

JAVA = Path(__file__).resolve().parents[1] / "TMessagesProj/src/main/java"


def test_privacy_guards():
    controller = (JAVA / "org/telegram/messenger/MessagesController.java").read_text()
    archive = (JAVA / "com/radolyn/ayugram/messages/AyuMessagesController.java").read_text()
    fields = controller[controller.index("    private long lastStatusUpdateTime;"):
                        controller.index("    private boolean offlineSent;") + len("    private boolean offlineSent;")]
    presence = controller[controller.index("    private void updatePresence("):
                          controller.index("    public void updateTimerProc()")]
    guard = archive[archive.index("    private static boolean canArchive("):
                    archive.index("    private void onMessageEditedInner(")]
    with TemporaryDirectory() as temp:
        fixture = Path(temp) / "Privacy.java"
        fixture.write_text(HARNESS + fields + presence + guard + "}")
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

    long owner = 1;
    int cancelled;
    List<BiConsumer<Object, Object>> callbacks = new ArrayList<>();
    Privacy getConnectionsManager() { return this; }
    Privacy getUserConfig() { return this; }
    long getClientUserId() { return owner; }
    int sendRequest(TL_account.updateStatus req, BiConsumer<Object, Object> cb) {
        callbacks.add(cb);
        return callbacks.size();
    }
    void cancelRequest(int id, boolean notify) { cancelled = id; }

    public static void main(String[] args) {
        Privacy a = new Privacy(), b = new Privacy();
        b.owner = 2;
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
        b.owner = 0;
        b.callbacks.get(0).accept(new TLRPC.TL_boolTrue(), null);
        b.updatePresence(true);
        assert !b.offlineSent && b.callbacks.size() == 1;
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


if __name__ == "__main__":
    test_privacy_guards()
