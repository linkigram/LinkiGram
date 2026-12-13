package app.exteraless.settings;

import static org.telegram.messenger.LocaleController.getString;

import android.view.View;

import org.telegram.messenger.R;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

import app.nimarkogram.messenger.appearance.TextAnimation.Option;

final class TextAnimationSettingsActivity extends UniversalFragment {
    @Override
    protected CharSequence getTitle() {
        return getString(R.string.NM_TA_Title);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        add(items, Option.MASTER, R.string.NM_TA_Master, R.string.NM_TA_Master_Desc);
        if (Option.MASTER.enabled()) {
            items.add(UItem.asShadow(null));
            items.add(UItem.asHeader(getString(R.string.NM_TA_HeaderEffects)));
            add(items, Option.APPEAR, R.string.NM_TA_Appear, R.string.NM_TA_Appear_Desc);
            add(items, Option.CURSOR, R.string.NM_TA_Cursor, R.string.NM_TA_Cursor_Desc);
            add(items, Option.DELETE, R.string.NM_TA_Delete, R.string.NM_TA_Delete_Desc);
            add(items, Option.SPOILER, R.string.NM_TA_Spoiler, R.string.NM_TA_Spoiler_Desc);
        }
    }

    private void add(ArrayList<UItem> items, Option option, int title, int description) {
        UItem item = UItem.asButtonCheck(title, getString(title), getString(description));
        item.object = option;
        items.add(item.setChecked(option.enabled()));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item != null && item.object instanceof Option) {
            ((Option) item.object).toggle();
            listView.adapter.update(true);
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
