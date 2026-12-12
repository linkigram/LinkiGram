package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.widget.Toast;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;

import app.nimarkogram.messenger.appearance.FunOverlay;

final class FunSettingsActivity extends UniversalFragment {
    private static final int PICK_PICTURE = 21851, PICK_SOUND = 21852;
    private final SharedPreferences prefs = FunOverlay.preferences();

    @Override
    protected CharSequence getTitle() {
        return getString(R.string.LinkiFun);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asHeader(getString(R.string.LinkiScare)));
        items.add(UItem.asCheck(R.string.LinkiRandomScare, getString(R.string.LinkiRandomScare))
                .setChecked(prefs.getBoolean("scare", false)));
        custom(items, false);
        custom(items, true);
        if (!prefs.getBoolean("customAudio", false)) {
            option(items, R.string.LinkiSound, "sound", 0, getString(R.string.LinkiRandom), "bark", "ahh", "rraaah");
        }
        option(items, R.string.LinkiVolume, "volume", 1, "0%", "25%", "50%", "75%", "100%");
        option(items, R.string.LinkiPictureSize, "picture", 2, "40%", "60%", "80%", "100%");
        option(items, R.string.LinkiFrequency, "frequency", 1, getString(R.string.LinkiOften),
                getString(R.string.LinkiNormal), getString(R.string.LinkiRare));
        items.add(UItem.asButton(R.string.LinkiPreview, getString(R.string.LinkiPreview)));
        items.add(UItem.asShadow(getString(R.string.LinkiScareInfo)));
        items.add(UItem.asHeader(getString(R.string.LinkiPet)));
        items.add(UItem.asCheck(R.string.LinkiShowPet, getString(R.string.LinkiShowPet))
                .setChecked(prefs.getBoolean("pet", false)));
        option(items, R.string.LinkiPetCount, "count", 0, "1", "2", "3", "4", "5", "6");
        toggle(items, R.string.LinkiPetJump, "jump");
        toggle(items, R.string.LinkiPetDrag, "drag");
        if (prefs.getBoolean("drag", true)) toggle(items, R.string.LinkiPetPurr, "purr");
        option(items, R.string.LinkiPetSize, "size", 1, "32 dp", "48 dp", "64 dp", "80 dp", "96 dp");
        option(items, R.string.LinkiTransparency, "transparency", 0, "0%", "20%", "40%", "60%");
        option(items, R.string.LinkiMove, "move", 2, getString(R.string.LinkiStill), getString(R.string.LinkiFast),
                getString(R.string.LinkiMedium), getString(R.string.LinkiSlow));
        if (prefs.getBoolean("pet", false)) {
            items.add(UItem.asButton(R.string.LinkiRelocate, getString(R.string.LinkiRelocate)));
        }
        items.add(UItem.asShadow(getString(R.string.LinkiPetInfo)));
    }

    private void toggle(ArrayList<UItem> items, int title, String key) {
        items.add(UItem.asCheck(title, getString(title)).setChecked(prefs.getBoolean(key, true))
                .setClickCallback(v -> {
                    prefs.edit().putBoolean(key, !prefs.getBoolean(key, true)).apply();
                    refresh();
                }));
    }

    private void custom(ArrayList<UItem> items, boolean audio) {
        String key = audio ? "customAudio" : "customPicture";
        int title = audio ? R.string.LinkiCustomSound : R.string.LinkiCustomPic;
        boolean selected = prefs.getBoolean(key, false);
        String pick = getString(selected ? R.string.LinkiReplaceFun : R.string.LinkiPickFun);
        items.add(UItem.asButton(title, getString(title), pick).setClickCallback(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(audio ? "audio/*" : "image/*");
            if (!selected) {
                startActivityForResult(intent, audio ? PICK_SOUND : PICK_PICTURE);
                return;
            }
            showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(getString(title))
                    .setItems(new String[]{pick, getString(R.string.LinkiResetFun)}, (dialog, which) -> {
                        if (which == 0) {
                            startActivityForResult(intent, audio ? PICK_SOUND : PICK_PICTURE);
                        } else {
                            prefs.edit().remove(key).apply();
                            FunOverlay.customFile(audio).delete();
                            refresh();
                        }
                    }).create());
        }));
    }

    @Override
    public void onActivityResultFragment(int request, int result, Intent data) {
        if (request != PICK_PICTURE && request != PICK_SOUND) {
            super.onActivityResultFragment(request, result, data);
            return;
        }
        if (result != Activity.RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (!"content".equals(uri.getScheme())) return;
        boolean audio = request == PICK_SOUND;
        Utilities.globalQueue.postRunnable(() -> {
            File dest = FunOverlay.customFile(audio);
            File tmp = new File(dest.getPath() + ".tmp");
            try {
                try (InputStream input = ApplicationLoader.applicationContext.getContentResolver().openInputStream(uri);
                     FileOutputStream output = new FileOutputStream(tmp)) {
                    byte[] bytes = new byte[16384];
                    int total = 0, count;
                    while ((count = input.read(bytes)) != -1) {
                        total += count;
                        if (total > 10 * 1024 * 1024) throw new IOException();
                        output.write(bytes, 0, count);
                    }
                }
                if (audio) {
                    MediaMetadataRetriever meta = new MediaMetadataRetriever();
                    try {
                        meta.setDataSource(tmp.getPath());
                        int ms = Integer.parseInt(meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
                        if (ms <= 0 || ms > 30000 || meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == null) {
                            throw new IOException();
                        }
                    } finally {
                        meta.release();
                    }
                } else {
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inJustDecodeBounds = true;
                    BitmapFactory.decodeFile(tmp.getPath(), opts);
                    opts.inJustDecodeBounds = false;
                    opts.inSampleSize = 1;
                    while (Math.max(opts.outWidth, opts.outHeight) / opts.inSampleSize > 1440) opts.inSampleSize *= 2;
                    Bitmap bitmap = BitmapFactory.decodeFile(tmp.getPath(), opts);
                    if (bitmap == null) throw new IOException();
                    try (FileOutputStream stream = new FileOutputStream(tmp)) {
                        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) throw new IOException();
                    }
                }
                if (!tmp.renameTo(dest)) throw new IOException();
                prefs.edit().putBoolean(audio ? "customAudio" : "customPicture", true).apply();
                AndroidUtilities.runOnUIThread(this::refresh);
            } catch (IOException | RuntimeException e) {
                tmp.delete();
                AndroidUtilities.runOnUIThread(() -> Toast.makeText(ApplicationLoader.applicationContext,
                        getString(R.string.LinkiBadFunFile), Toast.LENGTH_LONG).show());
            }
        });
    }

    private void option(ArrayList<UItem> items, int title, String key, int initial, String... values) {
        int selected = Math.max(0, Math.min(values.length - 1, prefs.getInt(key, initial)));
        UItem row = UItem.asButton(title, getString(title), values[selected]);
        row.clickCallback = v -> showDialog(new AlertDialog.Builder(getParentActivity())
                .setTitle(getString(title))
                .setItems(values, (dialog, which) -> {
                    prefs.edit().putInt(key, which).apply();
                    refresh();
                }).create());
        items.add(row);
    }

    private void refresh() {
        FunOverlay.refresh();
        if (listView != null) listView.adapter.update(true);
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (getParentActivity() == null) return;
        if (item.id == R.string.LinkiRandomScare || item.id == R.string.LinkiShowPet) {
            String key = item.id == R.string.LinkiShowPet ? "pet" : "scare";
            prefs.edit().putBoolean(key, !prefs.getBoolean(key, false)).apply();
            refresh();
        } else if (item.id == R.string.LinkiPreview) {
            FunOverlay.preview();
        } else if (item.id == R.string.LinkiRelocate) {
            FunOverlay.relocate();
        } else if (item.clickCallback != null) {
            item.clickCallback.onClick(view);
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
