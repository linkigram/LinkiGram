"""Run the production queue methods on the JVM with synthetic tracks."""

import shutil
import subprocess
from pathlib import Path

import pytest


@pytest.mark.skipif(not shutil.which("javac") or not shutil.which("java"), reason="JDK required")
def test_queue_preserves_identity_and_order(tmp_path):
    source = Path("TMessagesProj/src/main/java/org/telegram/messenger/MediaController.java").read_text()
    queue_methods = source[source.index("    private record QueueTrack"):source.index("    public void loadMoreMusic()")]
    reorder_method = source[source.index("    public boolean movePlaylistItem"):source.index("    public boolean playSavedMusic")]
    fixture = """
        import java.util.*;

        class QueueFixture {
            record MessageObject(int currentAccount, long dialog, int id, boolean scheduled, long eventId) {
                long getDialogId() { return dialog; }
                int getId() { return id; }
                boolean isVoiceOnce() { return false; }
            }

            static class SharedConfig { static boolean shuffleMusic; }
            static class Utilities { static final Random random = new Random(12); }

            ArrayList<MessageObject> playlist = new ArrayList<>();
            ArrayList<MessageObject> shuffledPlaylist = new ArrayList<>();
            HashSet<QueueTrack> playlistTracks = new HashSet<>();
            MessageObject playingMessageObject;
            boolean playlistReordered, forward;
            int currentPlaylistNum;

            boolean isPlaylistOrderReversed() { return forward; }

            QUEUE_METHODS
            REORDER_METHOD

            static void check(boolean condition, String scenario) {
                if (!condition) throw new AssertionError(scenario);
            }

            static MessageObject track(int account, long dialog, int id) {
                return new MessageObject(account, dialog, id, false, 0);
            }

            public static void main(String[] args) {
                var fixture = new QueueFixture();
                var current = track(0, 100, 8);
                var duplicate = track(0, 100, 8);
                var peerWithSameId = track(0, 101, 8);
                var anotherAccount = track(1, 100, 8);
                var scheduled = new MessageObject(0, 100, 8, true, 0);
                var event = new MessageObject(0, 100, 8, false, 21);
                check(fixture.addPlaylistPage(List.of(current, duplicate, peerWithSameId, anotherAccount, scheduled, event), 0, false) == 5,
                      "only an identical track is a duplicate");

                fixture.playingMessageObject = duplicate;
                fixture.syncPlaybackPosition(duplicate, false);
                check(fixture.currentPlaylistNum == 0, "new instance resolves to the currently playing track");
                check(fixture.movePlaylistItem(current, scheduled), "manual reorder succeeds");
                check(fixture.playlistReordered && fixture.currentPlaylistNum == 3, "manual reorder keeps playback on current track");

                var newTrack = track(0, 100, 6);
                fixture.addPlaylistPage(List.of(newTrack), 0, true);
                fixture.syncPlaybackPosition(duplicate, true);
                check(fixture.playlist.get(4) == current, "loading older tracks preserves manual order");

                for (boolean direction : new boolean[]{true, false}) {
                    fixture.forward = direction;
                    SharedConfig.shuffleMusic = true;
                    fixture.syncPlaybackPosition(duplicate, false);
                    check(fixture.currentPlaylistNum == (direction ? 0 : fixture.playlist.size() - 1), "shuffle starts at the playback anchor");
                    var previousShuffle = new ArrayList<>(fixture.shuffledPlaylist);
                    var next = track(0, 100, direction ? 5 : 4);
                    fixture.addPlaylistPage(List.of(next, newTrack), 0, true);
                    fixture.syncPlaybackPosition(duplicate, true);
                    check(fixture.shuffledPlaylist.remove(next) && fixture.shuffledPlaylist.equals(previousShuffle),
                          "paginated shuffle preserves the existing order and deduplicates");
                    check(!fixture.movePlaylistItem(current, scheduled), "dragging is disabled in shuffle mode");
                }
                SharedConfig.shuffleMusic = false;
                fixture.syncPlaybackPosition(duplicate, false);
                check(fixture.playlist.get(fixture.currentPlaylistNum) == current, "disabling shuffle restores manual order and current track");

                var latest = track(0, 100, 3);
                var savedOrder = new ArrayList<>(List.of(current, scheduled, newTrack));
                keepQueueOrder(savedOrder, List.of(duplicate, newTrack, latest));
                check(savedOrder.equals(List.of(duplicate, newTrack, latest)), "saved music keeps manual order for remaining tracks");
            }
        }
        """
    java_file = tmp_path / "QueueFixture.java"
    java_file.write_text(fixture.replace("QUEUE_METHODS", queue_methods).replace("REORDER_METHOD", reorder_method))
    subprocess.run(["javac", "-d", str(tmp_path), str(java_file)], check=True)
    subprocess.run(["java", "-cp", str(tmp_path), "QueueFixture"], check=True)
