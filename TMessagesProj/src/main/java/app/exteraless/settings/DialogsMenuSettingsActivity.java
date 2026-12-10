package app.exteraless.settings;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.view.View;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

import java.util.ArrayList;

import app.exteraless.chats.DialogsMenuConfig;
import app.exteraless.chats.DialogsMenuConfig.Entry;

public final class DialogsMenuSettingsActivity extends BaseFragment {
    private static final int MOVE_READ_ALL = -1;
    private static final int RESET_ORDER = -2;
    private static final int ORDER_ROW_OFFSET = 100;
    private UniversalRecyclerView listView;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(getString(R.string.NM_DM_Title));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });
        listView = new UniversalRecyclerView(this, this::fillItems, this::onItemClick, null);
        listView.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        listView.allowReorder(true);
        listView.setReorderClampToSection(true);
        listView.listenReorder((section, items) -> {
            ArrayList<Entry> order = new ArrayList<>(items.size());
            for (UItem item : items) order.add((Entry) item.object);
            DialogsMenuConfig.setOrder(order);
        });
        actionBar.setAdaptiveBackground(listView);
        return fragmentView = listView;
    }

    public void highlightReadAll() {
        if (listView == null) return;
        int position = listView.findPositionByItemId(MOVE_READ_ALL);
        if (position < 0) return;
        listView.highlightRow(() -> {
            listView.layoutManager.scrollToPositionWithOffset(position, dp(60));
            return position;
        });
    }

    private void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        boolean readAllInMenu = DialogsMenuConfig.readAllInMenu();
        items.add(UItem.asCheck(MOVE_READ_ALL, getString(R.string.NM_CP_ReadAllInMenu)).setChecked(readAllInMenu));
        items.add(UItem.asShadow(getString(R.string.NM_CP_ReadAllInMenu_Desc)));
        for (Entry entry : Entry.values()) {
            if (entry == Entry.READ_ALL && !readAllInMenu) continue;
            if (entry == Entry.SETTINGS && DialogsMenuConfig.mustKeepSettings(currentAccount)) continue;
            UItem item = UItem.asCheck(entry.slot, getString(entry.label)).setChecked(entry.isVisible());
            item.object = entry;
            items.add(item);
        }
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.NM_DM_Reorder)));
        adapter.reorderSectionStart();
        for (Entry entry : DialogsMenuConfig.getOrder()) {
            UItem item = UItem.asButton(ORDER_ROW_OFFSET + entry.slot, getString(entry.label));
            item.object = entry;
            items.add(item);
        }
        adapter.reorderSectionEnd();
        items.add(UItem.asButton(RESET_ORDER, R.drawable.msg_reset, getString(R.string.Reset)).accent());
    }

    private void onItemClick(UItem item, View view, int position, float x, float y) {
        if (item.id == MOVE_READ_ALL) {
            DialogsMenuConfig.setReadAllInMenu(!DialogsMenuConfig.readAllInMenu());
        } else if (item.id == RESET_ORDER) {
            DialogsMenuConfig.setOrder(DialogsMenuConfig.DEFAULT_ORDER);
        } else if (item.id < ORDER_ROW_OFFSET && item.object instanceof Entry entry) {
            entry.setVisible(!entry.isVisible());
        } else {
            return;
        }
        listView.adapter.update(true);
    }
}
