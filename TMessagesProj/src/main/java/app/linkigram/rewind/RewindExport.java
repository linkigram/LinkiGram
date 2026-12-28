package app.linkigram.rewind;

import android.app.Activity;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import androidx.core.content.FileProvider;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.Premium.LimitReachedBottomSheet;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.Stories.StoriesController;
import org.telegram.ui.Stories.recorder.StoryEntry;
import org.telegram.ui.Stories.recorder.StoryRecorder;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

/** Exports a fresh composition, never a screen capture. Personal details are opt-in per export. */
final class RewindExport {
    private static final int CREATE_IMAGE = 4826;
    private enum Target { GALLERY, CHAT, STORY, SYSTEM }
    private final RewindActivity activity;
    private final RewindStore store;
    private boolean busy;
    private File pending;

    RewindExport(RewindActivity activity, RewindStore store) {
        this.activity = activity;
        this.store = store;
    }

    void show(RewindViewer viewer) {
        if (busy || pending != null) return;
        Context context = activity.getParentActivity();
        RewindDeck.Card card = viewer.card();
        TextCheckCell hide = new TextCheckCell(context);
        hide.setTextAndCheck(getString(R.string.RewindMask), false, true);
        View preview = new View(context) {
            @Override protected void onDraw(Canvas canvas) {
                viewer.art.draw(canvas, getWidth(), getHeight(), 0, 0, card, 1, 0, hide.isChecked());
            }
        };
        hide.setOnClickListener(v -> {
            hide.setChecked(!hide.isChecked());
            preview.invalidate();
        });
        ScrollView scroll = new ScrollView(context);
        LinearLayout rows = new LinearLayout(context);
        rows.setGravity(Gravity.CENTER_HORIZONTAL);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows, new ScrollView.LayoutParams(-1, -2));
        int height = Math.min(dp(304), AndroidUtilities.displaySize.y * 2 / 5);
        rows.addView(preview, new LinearLayout.LayoutParams(height * 9 / 16, height));
        rows.addView(hide, LayoutHelper.createLinear(-1, -2, 0, 10, 0, 0));
        BottomSheet sheet = new BottomSheet.Builder(context).setCustomView(scroll).create();
        for (Target target : Target.values()) {
            int label, icon;
            switch (target) {
                case CHAT: label = R.string.RewindTelegram; icon = R.drawable.msg_share; break;
                case STORY: label = R.string.RewindPublish; icon = R.drawable.msg_stories_add; break;
                case GALLERY:
                    label = Build.VERSION.SDK_INT >= 29 ? R.string.SaveToGallery : R.string.Save;
                    icon = R.drawable.msg_photos;
                    break;
                default: label = R.string.RewindSystem; icon = R.drawable.msg_shareout; break;
            }
            TextCell row = new TextCell(context);
            row.setTextAndIcon(getString(label), icon, false);
            row.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector), 2));
            row.setOnClickListener(v -> {
                if (busy || !store.valid()) return;
                sheet.dismiss();
                render(viewer, card, hide.isChecked(), target);
            });
            rows.addView(row, LayoutHelper.createLinear(-1, -2));
        }
        viewer.art.setPreview(preview);
        if (activity.showDialog(sheet, dialog -> viewer.art.setPreview(null)) == null) {
            viewer.art.setPreview(null);
        }
    }

    private void render(RewindViewer viewer, RewindDeck.Card card, boolean hide, Target target) {
        busy = true;
        int w = Runtime.getRuntime().maxMemory() < 192L * 1024 * 1024 ? 720 : 1080;
        Bitmap image;
        try {
            // ImageReceivers belong to the UI thread. Encoding and all disk I/O run on the worker.
            image = Bitmap.createBitmap(w, w * 16 / 9, Bitmap.Config.ARGB_8888);
            viewer.art.draw(new Canvas(image), w, image.getHeight(), 0, 0, card, 1, 0, hide);
        } catch (RuntimeException | OutOfMemoryError e) {
            error();
            return;
        }
        RewindStore.queue().postRunnable(() -> {
            try {
                if (!store.valid()) return;
                String name = "LinkiRewind-" + viewer.deck.yearLabel + "-" + System.currentTimeMillis() + ".jpg";
                File file = null;
                if (target == Target.GALLERY && Build.VERSION.SDK_INT >= 29) {
                    save(image, name);
                } else {
                    File directory = store.exports();
                    if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException();
                    file = File.createTempFile("LinkiRewind-", ".jpg", directory);
                    try (OutputStream out = new FileOutputStream(file)) {
                        write(image, out);
                    }
                }
                File ready = file;
                AndroidUtilities.runOnUIThread(() -> send(target, ready, name));
            } catch (Exception | OutOfMemoryError e) {
                AndroidUtilities.runOnUIThread(this::error);
            } finally {
                image.recycle();
            }
        });
    }

    private static void write(Bitmap image, OutputStream out) throws IOException {
        if (out == null || !image.compress(Bitmap.CompressFormat.JPEG, 96, out)) throw new IOException();
    }

    @androidx.annotation.RequiresApi(29)
    private static void save(Bitmap image, String name) throws IOException {
        ContentResolver resolver = ApplicationLoader.applicationContext.getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/LinkiGram");
        values.put(MediaStore.Images.Media.IS_PENDING, 1);
        Uri uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new IOException();
        boolean published = false;
        try {
            try (OutputStream out = resolver.openOutputStream(uri)) {
                write(image, out);
            }
            values.clear();
            values.put(MediaStore.Images.Media.IS_PENDING, 0);
            if (resolver.update(uri, values, null, null) == 0) throw new IOException();
            published = true;
        } finally {
            if (!published) resolver.delete(uri, null, null);
        }
    }

    private void send(Target target, File file, String name) {
        busy = false;
        Activity context = activity.getParentActivity();
        if (!store.valid() || context == null || !activity.isLastFragment()) return;
        try {
            switch (target) {
                case GALLERY:
                    if (file == null) {
                        activity.toast(getString(R.string.PhotoSavedHint));
                    } else {
                        pending = file;
                        activity.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                                .addCategory(Intent.CATEGORY_OPENABLE).setType("image/jpeg")
                                .putExtra(Intent.EXTRA_TITLE, name), CREATE_IMAGE);
                    }
                    break;
                case SYSTEM:
                    Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", file);
                    Intent intent = new Intent(Intent.ACTION_SEND).setType("image/jpeg")
                            .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    intent.setClipData(ClipData.newRawUri("LinkiRewind", uri));
                    context.startActivity(Intent.createChooser(intent, getString(R.string.ShareFile)));
                    break;
                case STORY:
                    StoriesController.StoryLimit limit = MessagesController.getInstance(store.account)
                            .getStoriesController().checkStoryLimit();
                    if (limit != null && limit.active(store.account, 1)) {
                        activity.showDialog(new LimitReachedBottomSheet(activity, context,
                                limit.getLimitReachedType(), store.account, activity.getResourceProvider()));
                        return;
                    }
                    StoryEntry entry = StoryEntry.fromPhotoShoot(file, 0);
                    entry.isShare = true;
                    entry.fileDeletable = false;
                    StoryRecorder.getInstance(context, store.account).openEdit(null, entry, 0, true);
                    break;
                case CHAT:
                    chooseChat(file);
                    break;
            }
        } catch (RuntimeException e) {
            error();
        }
    }

    private void chooseChat(File file) {
        Bundle args = new Bundle();
        args.putBoolean("onlySelect", true);
        args.putBoolean("allowSwitchAccount", false);
        args.putBoolean("checkCanWrite", true);
        DialogsActivity picker = new DialogsActivity(args);
        picker.setCurrentAccount(store.account);
        picker.setDelegate((fragment, dids, message, param, notify, scheduleDate, repeat, topics) -> {
            if (dids.size() != 1 || !store.valid()) return false;
            long id = dids.get(0).dialogId;
            Bundle chatArgs = new Bundle();
            if (DialogObject.isEncryptedDialog(id)) chatArgs.putInt("enc_id", DialogObject.getEncryptedChatId(id));
            else if (id > 0) chatArgs.putLong("user_id", id);
            else chatArgs.putLong("chat_id", -id);
            if (!MessagesController.getInstance(store.account).checkCanOpenChat(chatArgs, fragment)) return false;
            ChatActivity chat = new ChatActivity(chatArgs);
            chat.setCurrentAccount(store.account);
            if (!fragment.presentFragment(chat, true, true)) return false;
            SendMessagesHelper.SendingMediaInfo media = new SendMessagesHelper.SendingMediaInfo();
            media.path = file.getAbsolutePath();
            ArrayList<SendMessagesHelper.SendingMediaInfo> photos = new ArrayList<>();
            photos.add(media);
            return chat.openPhotosEditor(photos, null);
        });
        activity.presentFragment(picker);
    }

    void onResult(int code, int result, Intent data) {
        if (code != CREATE_IMAGE || pending == null) return;
        File file = pending;
        pending = null;
        Uri uri = data == null ? null : data.getData();
        if (result != Activity.RESULT_OK || uri == null || !"content".equals(uri.getScheme())) return;
        RewindStore.queue().postRunnable(() -> {
            if (!store.valid()) return;
            try (FileInputStream in = new FileInputStream(file);
                 OutputStream out = ApplicationLoader.applicationContext.getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IOException();
                byte[] buffer = new byte[16384];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                AndroidUtilities.runOnUIThread(() -> activity.toast(getString(R.string.Done)));
            } catch (Exception e) {
                AndroidUtilities.runOnUIThread(this::error);
            } finally {
                file.delete();
            }
        });
    }

    private void error() {
        busy = false;
        pending = null;
        activity.toast(getString(R.string.ErrorOccurred));
    }
}
