"""Check which request settings the Android file downloader selects."""

import shutil
import subprocess
from pathlib import Path

import pytest


@pytest.mark.skipif(not shutil.which("javac") or not shutil.which("java"), reason="JDK required")
def test_download_profile_respects_normal_and_special_paths(tmp_path):
    source = Path("TMessagesProj/src/main/java/org/telegram/messenger/FileLoadOperation.java").read_text()
    params = source[source.index("    private void updateParams()"):source.index("    public FileLoadOperation(")]
    budget = source[source.index("    private void updateDownloadByteBudget("):source.index("    // Same branch of start()")]
    config = tmp_path / "GeneralConfig.java"
    config.write_text("""
        package app.exteraless.general;
        public class GeneralConfig {
            public static final GeneralConfig INSTANCE = new GeneralConfig();
            public int mode;
            public int downloadSpeedBoost() { return mode; }
        }
        """)
    fixture = tmp_path / "DownloadFixture.java"
    fixture.write_text("""
        import app.exteraless.general.GeneralConfig;
        class DownloadFixture {
            static class FileLoader { static final long DEFAULT_MAX_FILE_SIZE = 4L << 30; }
            static class FileLoadOperationStream {}
            static class MessagesController {
                static final MessagesController INSTANCE = new MessagesController();
                static MessagesController getInstance(int a) { return INSTANCE; }
                boolean getfileExperimentalParams, downloadImprovementKillswitch;
            }
            static class UserConfig {
                static final UserConfig INSTANCE = new UserConfig();
                static UserConfig getInstance(int a) { return INSTANCE; }
                boolean isPremium() { return false; }
            }
            static class ConnectionsManager { static final int DownloadConnectionsCount = 8; }

            int currentAccount, preloadPrefixSize, downloadChunkSizeBig, maxDownloadRequests,
                    maxDownloadRequestsBig, maxCdnParts, currentDownloadChunkSize, currentMaxDownloadRequests;
            int downloadConnectionsCount = 2;
            boolean forceSmallChunk, isStory, useDownloadByteBudget, encryptFile, isAudioDocument,
                    isPreloadVideoOperation, supportsPreloading;
            byte[] key;
            long totalBytesCount = 50L << 20;

            PARAMS
            BUDGET

            static void check(boolean condition, String scenario) {
                if (!condition) throw new AssertionError(scenario);
            }

            void profile(int mode, int chunkSize, int requests, int budgetedRequests, int connections) {
                GeneralConfig.INSTANCE.mode = mode;
                updateParams();
                check(downloadChunkSizeBig == chunkSize && maxDownloadRequestsBig == requests, "chunk and concurrency");
                currentDownloadChunkSize = downloadChunkSizeBig;
                updateDownloadByteBudget(null);
                check(useDownloadByteBudget && currentMaxDownloadRequests == budgetedRequests
                      && downloadConnectionsCount == connections, "request budget");
            }

            public static void main(String[] args) {
                var loader = new DownloadFixture();
                loader.profile(0, 128 << 10, 4, 16, 2);
                loader.profile(1, 512 << 10, 8, 8, 8);
                loader.profile(2, 1024 << 10, 12, 12, 8);
                loader.updateDownloadByteBudget(new FileLoadOperationStream());
                check(!loader.useDownloadByteBudget, "attached stream has its own scheduler");
                loader.isAudioDocument = true;
                loader.updateDownloadByteBudget(null);
                check(!loader.useDownloadByteBudget, "audio has its own scheduler");
                loader.isAudioDocument = false;
                loader.supportsPreloading = true;
                loader.updateDownloadByteBudget(null);
                check(!loader.useDownloadByteBudget, "preload-capable video has its own scheduler");
                loader.supportsPreloading = false;
                MessagesController.INSTANCE.downloadImprovementKillswitch = true;
                loader.updateDownloadByteBudget(null);
                check(!loader.useDownloadByteBudget, "server kill switch remains effective");
                loader.isStory = true;
                loader.updateParams();
                check(loader.downloadChunkSizeBig == (128 << 10) && loader.maxDownloadRequestsBig == 8,
                      "stories keep small chunks even with the highest boost");
                loader.isStory = false;
                loader.forceSmallChunk = true;
                loader.updateParams();
                check(loader.downloadChunkSizeBig == (128 << 10) && loader.maxDownloadRequestsBig == 4,
                      "small-chunk fallback ignores boost");
            }
        }
        """.replace("PARAMS", params).replace("BUDGET", budget))
    subprocess.run(["javac", "-d", str(tmp_path), str(config), str(fixture)], check=True)
    subprocess.run(["java", "-cp", str(tmp_path), "DownloadFixture"], check=True)
