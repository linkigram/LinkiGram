package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.content.SharedPreferences;
import android.view.View;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

import app.nimarkogram.messenger.appearance.FunOverlay;

final class FunSettingsActivity extends UniversalFragment {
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
        option(items, R.string.LinkiSound, "sound", 0, getString(R.string.LinkiRandom), "bark", "ahh", "rraaah");
        option(items, R.string.LinkiVolume, "volume", 1, "0%", "25%", "50%", "75%", "100%");
        option(items, R.string.LinkiPictureSize, "picture", 2, "40%", "60%", "80%", "100%");
        option(items, R.string.LinkiFrequency, "frequency", 1, getString(R.string.LinkiOften),
                getString(R.string.LinkiNormal), getString(R.string.LinkiRare));
        items.add(UItem.asButton(R.string.LinkiPreview, getString(R.string.LinkiPreview)));
        items.add(UItem.asShadow(getString(R.string.LinkiScareInfo)));
        items.add(UItem.asHeader(getString(R.string.LinkiPet)));
        items.add(UItem.asCheck(R.string.LinkiShowPet, getString(R.string.LinkiShowPet))
                .setChecked(prefs.getBoolean("pet", false)));
        option(items, R.string.LinkiPetSize, "size", 1, "32 dp", "48 dp", "64 dp", "80 dp", "96 dp");
        option(items, R.string.LinkiTransparency, "transparency", 0, "0%", "20%", "40%", "60%");
        option(items, R.string.LinkiMove, "move", 2, getString(R.string.LinkiStill), getString(R.string.LinkiFast),
                getString(R.string.LinkiMedium), getString(R.string.LinkiSlow));
        if (prefs.getBoolean("pet", false)) {
            items.add(UItem.asButton(R.string.LinkiRelocate, getString(R.string.LinkiRelocate)));
        }
        items.add(UItem.asShadow(getString(R.string.LinkiPetInfo)));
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
