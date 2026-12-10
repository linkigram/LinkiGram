package app.exteraless.player;

import android.text.TextUtils;

import org.telegram.messenger.DownloadController;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.util.HashMap;
import java.util.function.Consumer;

final class PlayerOfflineDownloads {

    enum Status {
        AVAILABLE, STARTED, COMPLETED, FAILED
    }

    private final HashMap<String, DownloadObserver> observers = new HashMap<>();
    private final Consumer<Status> status;

    PlayerOfflineDownloads(Consumer<Status> status) {
        this.status = status;
    }

    static boolean isAvailable(MessageObject message) {
        if (message == null || !message.isMusic() || message.messageOwner == null || message.isEphemeral()) {
            return false;
        }
        TLRPC.Document document = message.getDocument();
        TLRPC.MessageMedia media = MessageObject.getMedia(message.messageOwner);
        return document != null && !(document instanceof TLRPC.TL_documentEmpty)
                && (media == null || media.ttl_seconds == 0)
                && (!message.isSecret() || message.messageOwner.ttl == 0);
    }

    void download(MessageObject message) {
        if (!isAvailable(message)) {
            return;
        }
        TLRPC.Document document = message.getDocument();
        FileLoader loader = FileLoader.getInstance(message.currentAccount);
        String path = message.messageOwner.attachPath;
        if ((!TextUtils.isEmpty(path) && new File(path).isFile()) || loader.getPathToMessage(message.messageOwner).isFile()) {
            status.accept(Status.AVAILABLE);
            return;
        }
        String fileName = FileLoader.getAttachFileName(document);
        if (TextUtils.isEmpty(fileName) || fileName.startsWith("0_0") || fileName.contains(Integer.toString(Integer.MIN_VALUE))) {
            status.accept(Status.FAILED);
            return;
        }
        String key = message.currentAccount + ":" + fileName;
        if (!observers.containsKey(key)) {
            DownloadObserver observer = new DownloadObserver(DownloadController.getInstance(message.currentAccount), key);
            observers.put(key, observer);
            observer.controller.addLoadingFileObserver(fileName, observer);
            // Register ordinary manual downloads in the account's Downloads list.
            // Secret chat media stays in Telegram's encrypted-media storage flow.
            if (!message.isSecret()) {
                message.putInDownloadsStore = true;
            }
            loader.loadFile(document, message, FileLoader.PRIORITY_HIGH, message.shouldEncryptPhotoOrVideo() ? 2 : 0);
        }
        status.accept(Status.STARTED);
    }

    void detach() {
        for (DownloadObserver observer : observers.values()) {
            observer.controller.removeLoadingFileObserver(observer);
        }
        observers.clear();
    }

    private final class DownloadObserver implements DownloadController.FileDownloadProgressListener {
        private final DownloadController controller;
        private final String key;
        private final int tag;

        private DownloadObserver(DownloadController controller, String key) {
            this.controller = controller;
            this.key = key;
            tag = controller.generateObserverTag();
        }

        private void finish(Status result) {
            if (observers.remove(key, this)) {
                controller.removeLoadingFileObserver(this);
                status.accept(result);
            }
        }

        @Override
        public void onFailedDownload(String fileName, boolean canceled) {
            finish(Status.FAILED);
        }

        @Override
        public void onSuccessDownload(String fileName) {
            finish(Status.COMPLETED);
        }

        @Override
        public void onProgressDownload(String fileName, long downloadSize, long totalSize) {
        }

        @Override
        public void onProgressUpload(String fileName, long downloadSize, long totalSize, boolean isEncrypted) {
        }

        @Override
        public int getObserverTag() {
            return tag;
        }
    }
}
