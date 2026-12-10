package app.exteraless.chats;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;
import org.telegram.ui.MainTabsLayout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import tw.nekomimi.nekogram.helpers.MainTabsHelper;

/** Uses the same keys and slot IDs as LinkiGram before the recode. */
public final class DialogsMenuConfig {
    private static final String ORDER_KEY = "dialogsMenuOrder";
    private static final String READ_ALL_IN_MENU = "readAllInMenu";

    public enum Entry {
        THEME(1, "dialogsMenuShowTheme", R.string.NM_DM_Theme),
        READ_ALL(2, "dialogsMenuShowReadAll", R.string.MarkAllAsRead),
        NEW_GROUP(3, "dialogsMenuShowNewGroup", R.string.NewGroup),
        SAVED(4, "dialogsMenuShowSaved", R.string.SavedMessages),
        SMART_CENTER(5, "dialogsMenuShowSmartCenter", R.string.LinkiSmartCenter),
        SETTINGS(6, "dialogsMenuShowSettings", R.string.Settings);

        public final int slot;
        public final int label;
        private final String key;

        Entry(int slot, String key, int label) {
            this.slot = slot;
            this.key = key;
            this.label = label;
        }

        public boolean isVisible() {
            return readBoolean(key, true);
        }

        public boolean hasOverride() {
            return preferences().contains(key);
        }

        public void setVisible(boolean visible) {
            preferences().edit().putBoolean(key, visible).apply();
        }
    }

    public static final List<Entry> DEFAULT_ORDER = Collections.unmodifiableList(
            Arrays.asList(Entry.THEME, Entry.READ_ALL, Entry.NEW_GROUP, Entry.SAVED));

    private DialogsMenuConfig() {}

    private static SharedPreferences preferences() {
        return ApplicationLoader.applicationContext.getSharedPreferences("nimarkoconfig", Context.MODE_PRIVATE);
    }

    private static boolean readBoolean(String key, boolean fallback) {
        try {
            return preferences().getBoolean(key, fallback);
        } catch (ClassCastException ignored) {
            return fallback;
        }
    }

    public static boolean mustKeepSettings(int account) {
        return MainTabsLayout.isBottomNavigationHidden()
                || MainTabsHelper.isCallsTabShown(account) && MainTabsHelper.isProfileTabHidden();
    }

    public static boolean readAllInMenu() {
        return readBoolean(READ_ALL_IN_MENU, false);
    }

    public static void setReadAllInMenu(boolean value) {
        preferences().edit().putBoolean(READ_ALL_IN_MENU, value).apply();
    }

    public static List<Entry> getOrder() {
        try {
            String encoded = preferences().getString(ORDER_KEY, null);
            if (encoded == null) return DEFAULT_ORDER;
            JSONArray array = new JSONArray(encoded);
            ArrayList<Entry> order = new ArrayList<>(DEFAULT_ORDER.size());
            for (int i = 0; i < array.length(); ++i) {
                if (!(array.opt(i) instanceof Integer slot) || slot < 1 || slot > DEFAULT_ORDER.size()) continue;
                Entry entry = DEFAULT_ORDER.get(slot - 1);
                if (!order.contains(entry)) order.add(entry);
            }
            for (Entry entry : DEFAULT_ORDER) {
                if (!order.contains(entry)) order.add(entry);
            }
            return order;
        } catch (ClassCastException | JSONException ignored) {
            return DEFAULT_ORDER;
        }
    }

    public static void setOrder(List<Entry> order) {
        if (DEFAULT_ORDER.equals(order)) {
            preferences().edit().remove(ORDER_KEY).apply();
            return;
        }
        JSONArray array = new JSONArray();
        for (Entry entry : order) array.put(entry.slot);
        preferences().edit().putString(ORDER_KEY, array.toString()).apply();
    }
}
