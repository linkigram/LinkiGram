package app.exteraless.settings;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.OneShotPreDrawListener;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.SettingsSearchCell;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.ProxySettingsActivity;

import java.util.ArrayList;
import java.util.HashMap;

import app.exteraless.plugins.ui.PluginsActivity;
import app.nimarkogram.messenger.nfc.LinkiShareActivity;
import app.nimarkogram.messenger.updater.LinkiUpdateSheet;
import tw.nekomimi.nekogram.helpers.AppRestartHelper;
import tw.nekomimi.nekogram.helpers.SettingsHelper;
import tw.nekomimi.nekogram.helpers.SettingsSearchResult;
import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;

public class OpenExteraSettingsActivity extends BaseNekoSettingsActivity {

    private static final int MENU_CLOUD = 1;
    private static final int MENU_SEARCH = 2;
    private static final int MAX_PREVIEW_RESULTS = 12;

    private final ArrayList<Shortcut> shortcuts = new ArrayList<>();
    private final HashMap<Integer, View> shortcutViews = new HashMap<>();
    private ArrayList<SettingsSearchResult> searchResults;
    private AboutHeaderCell aboutHeader;
    private LinearLayout shortcutList;
    private EditText searchField;
    private String searchText = "";
    private boolean refreshSearchOnResume;
    private final Runnable renderSearch = this::renderShortcuts;

    private static final class Shortcut {
        final int row;
        final int section;
        final int title;
        final int icon;
        final Runnable open;

        Shortcut(int row, int section, int title, int icon, Runnable open) {
            this.row = row;
            this.section = section;
            this.title = title;
            this.icon = icon;
            this.open = open;
        }
    }

    private void addShortcut(int section, String key, int title, int icon, Runnable open) {
        shortcuts.add(new Shortcut(addRow(key), section, title, icon, open));
    }

    @Override
    protected void updateRows() {
        super.updateRows();
        shortcuts.clear();

        addRow("about");
        final int categories = R.string.OpenExteraCategories;
        addShortcut(categories, "general", R.string.OpenExteraGeneral,
                R.drawable.msg_media, () -> presentFragment(new OpenExteraGeneralActivity()));
        addShortcut(categories, "appearance", R.string.OpenExteraAppearance,
                R.drawable.msg_theme, () -> presentFragment(new OpenExteraAppearanceActivity()));
        addShortcut(categories, "textAnimation", R.string.NM_TA_Title,
                R.drawable.msg_edit, () -> presentFragment(new TextAnimationSettingsActivity()));
        addShortcut(categories, "chats", R.string.OpenExteraChats,
                R.drawable.msg_discussion, () -> presentFragment(new OpenExteraChatsActivity()));
        addShortcut(categories, "LinkiHubMessages", R.string.LinkiHubMessages,
                R.drawable.msg_message, () -> {
                    OpenExteraChatsActivity screen = new OpenExteraChatsActivity();
                    if (presentFragment(screen)) AndroidUtilities.runOnUIThread(() -> screen.scrollToRow("articleEditorDrafts", null));
                });
        addShortcut(categories, "plugins", R.string.OpenExteraPlugins,
                R.drawable.msg_plugins, () -> presentFragment(new PluginsActivity()));
        addShortcut(categories, "linkiShare", R.string.NM_LS_Title,
                R.drawable.msg_share, () -> presentFragment(new LinkiShareActivity()));
        rowMap.put("NM_LS_Title", rowMap.get("linkiShare"));
        addShortcut(categories, "other", R.string.OpenExteraOther,
                R.drawable.msg_settings_old, () -> presentFragment(new OpenExteraOtherActivity()));
        addShortcut(categories, "ProxySettings", R.string.ProxySettings,
                R.drawable.proxy_on_solar, () -> presentFragment(new ProxySettingsActivity()));
        addShortcut(categories, "NM_WSB_Title", R.string.NM_WSB_Title,
                R.drawable.proxy_on_solar, () -> presentFragment(
                        new app.nimarkogram.messenger.wsbypass.preferences.WsBypassPreferencesActivity()));
        addShortcut(categories, "LinkiHubUpdates", R.string.LinkiHubUpdates,
                R.drawable.msg_info, () -> LinkiUpdateSheet.show(this));

        final int links = R.string.OpenExteraLinks;
        addShortcut(links, "channel", R.string.ProfileChannel,
                R.drawable.msg_channel, () -> openChannel("serostgram"));
        addShortcut(links, "source", R.string.OpenExteraSource,
                R.drawable.msg_language, () -> {
                    if (getParentActivity() != null) Browser.openUrl(getParentActivity(), "https://github.com/linkigram/LinkiGram");
                });
        addShortcut(links, "LinkiHubRestart", R.string.LinkiHubRestart,
                R.drawable.msg_retry, this::confirmRestart);

        addShortcut(links, "designer", R.string.OpenExteraDesigner,
                R.drawable.msg_theme, () -> openChannel("the8055u"));
        addShortcut(links, "designStudio", R.string.OpenExteraDesignStudio,
                R.drawable.msg_groups, () -> openChannel("BlueprintDsgn"));
    }

    @Override
    public View createView(Context context) {
        shortcutList = null;
        searchField = null;
        searchResults = null;
        final View view = super.createView(context);
        listView.setItemAnimator(null);
        listView.setSections(0, 0, false);
        listView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        getMessagesController().getContentSettings(null);

        actionBar.createMenu().addItem(MENU_SEARCH, R.drawable.outline_header_search, getResourceProvider());
        actionBar.createMenu().addItem(MENU_CLOUD, R.drawable.cloud_sync, getResourceProvider());
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
                else if (id == MENU_CLOUD) presentFragment(new OpenExteraCloudActivity());
                else if (id == MENU_SEARCH) showSettingsSearchDialog(searchText);
            }
        });
        return view;
    }

    private View createHub(Context context) {
        LinearLayout hub = new LinearLayout(context);
        hub.setOrientation(LinearLayout.VERTICAL);
        hub.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        hub.setFocusableInTouchMode(true);
        hub.setPadding(dp(12), dp(8), dp(12), dp(16));

        aboutHeader = new AboutHeaderCell(context);
        aboutHeader.setOnLogoClickListener(v -> LinkiUpdateSheet.show(this));
        hub.addView(aboutHeader, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        searchField = new EditText(context);
        searchField.setSingleLine(true);
        searchField.setInputType(InputType.TYPE_CLASS_TEXT);
        searchField.setPadding(dp(16), dp(8), dp(16), dp(8));
        searchField.setHint(R.string.Search);
        searchField.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        searchField.setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteHintText));
        searchField.setBackground(Theme.createRoundRectDrawable(dp(16), getThemedColor(Theme.key_windowBackgroundWhite)));
        searchField.setText(searchText);
        hub.addView(searchField, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 8));
        searchField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                searchText = s.toString();
                AndroidUtilities.cancelRunOnUIThread(renderSearch);
                AndroidUtilities.runOnUIThread(renderSearch, 100);
            }
        });

        shortcutList = new LinearLayout(context);
        shortcutList.setOrientation(LinearLayout.VERTICAL);
        hub.addView(shortcutList, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        renderShortcuts();
        return hub;
    }

    private void renderShortcuts() {
        if (shortcutList == null) return;
        shortcutList.removeAllViews();
        shortcutViews.clear();
        final SettingsSearchResult.Query query = new SettingsSearchResult.Query(searchText);
        if (!query.isEmpty()) {
            renderSearchResults(query);
            return;
        }

        final Context context = shortcutList.getContext();
        final boolean segmented = app.exteraless.appearance.AppearanceConfig.dividerStyle()
                == app.exteraless.appearance.AppearanceConfig.DIVIDER_SEGMENTS;
        final int outer = dp(app.exteraless.appearance.AppearanceConfig.sectionRadius());
        final int inner = Math.min(outer, dp(8));
        final int fill = getThemedColor(Theme.key_windowBackgroundWhite);
        LinearLayout group = null;
        int section = 0;
        for (int i = 0; i < shortcuts.size(); i++) {
            Shortcut shortcut = shortcuts.get(i);
            if (section != shortcut.section) {
                section = shortcut.section;
                HeaderCell header = new HeaderCell(context, getResourceProvider());
                header.setText(getString(section));
                shortcutList.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

                group = new LinearLayout(context);
                group.setOrientation(LinearLayout.VERTICAL);
                if (!segmented) group.setBackground(Theme.createRoundRectDrawable(dp(16), fill));
                group.setClipToOutline(true);
                shortcutList.addView(group, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            }
            boolean divider = i + 1 < shortcuts.size() && shortcuts.get(i + 1).section == section;
            TextCell cell = new TextCell(context, getResourceProvider());
            cell.setTextAndIcon(getString(shortcut.title), shortcut.icon, divider && !segmented);
            cell.setFocusable(true);
            cell.setOnClickListener(v -> shortcut.open.run());
            shortcutViews.put(shortcut.row, cell);
            if (segmented) {
                boolean first = group.getChildCount() == 0;
                android.graphics.drawable.Drawable surface = Theme.createRoundRectDrawable(
                        first ? outer : inner, divider ? inner : outer, fill);
                cell.setBackground(new android.graphics.drawable.RippleDrawable(
                        android.content.res.ColorStateList.valueOf(getThemedColor(Theme.key_listSelector)), surface, null));
                group.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                        0, first ? 0 : 2, 0, 0));
            } else {
                cell.setBackground(Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector), Theme.RIPPLE_MASK_ALL));
                group.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            }
        }
    }

    private void renderSearchResults(SettingsSearchResult.Query query) {
        if (searchResults == null) searchResults = SettingsHelper.onCreateSearchArray(this::presentFragment);
        final Context context = shortcutList.getContext();
        int count = 0;
        for (SettingsSearchResult result : searchResults) {
            if (!query.matches(result)) continue;
            if (count == MAX_PREVIEW_RESULTS) {
                TextView more = new TextView(context);
                more.setText(R.string.LinkiHubAllResults);
                more.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueText4));
                more.setPadding(dp(16), dp(14), dp(16), dp(14));
                more.setOnClickListener(v -> showSettingsSearchDialog(searchText));
                shortcutList.addView(more);
                break;
            }
            final SettingsSearchCell cell = new SettingsSearchCell(context);
            final String[] path = result.path2 == null ? new String[]{result.path1} : new String[]{result.path1, result.path2};
            cell.setTextAndValueAndIcon(query.highlight(result, getThemedColor(Theme.key_windowBackgroundWhiteBlueText4)),
                    path, result.iconResId, false);
            cell.setOnClickListener(v -> {
                AndroidUtilities.hideKeyboard(searchField);
                refreshSearchOnResume = true;
                if (result.openRunnable != null) result.openRunnable.run();
            });
            shortcutList.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            count++;
        }
        if (count == 0) {
            TextView empty = new TextView(context);
            empty.setText(R.string.NoResult);
            empty.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(24), 0, dp(24));
            shortcutList.addView(empty);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (refreshSearchOnResume) {
            refreshSearchOnResume = false;
            searchResults = null;
            renderShortcuts();
        }
    }

    @Override
    public void onFragmentDestroy() {
        AndroidUtilities.cancelRunOnUIThread(renderSearch);
        super.onFragmentDestroy();
    }

    @Override
    public void scrollToRow(String key, Runnable unknown) {
        final Integer row = rowMap.get(key);
        if (row == null || listView == null) {
            if (unknown != null) unknown.run();
            return;
        }
        if (searchField != null && searchField.length() > 0) {
            searchField.setText("");
            AndroidUtilities.cancelRunOnUIThread(renderSearch);
            renderShortcuts();
        }
        OneShotPreDrawListener.add(listView, () -> {
            View target = "about".equals(key) ? aboutHeader : shortcutViews.get(row);
            if (target != null) {
                Rect rect = new Rect();
                target.getDrawingRect(rect);
                target.requestRectangleOnScreen(rect, true);
                target.setPressed(true);
                target.postDelayed(() -> target.setPressed(false), 350);
            }
        });
        listView.invalidate();
    }

    private void openChannel(String name) {
        getMessagesController().openByUserName(name, this, 1);
    }

    private void confirmRestart() {
        final android.app.Activity activity = getParentActivity();
        if (activity == null) return;
        new AlertDialog.Builder(activity, getResourceProvider())
                .setTitle(getString(R.string.LinkiHubRestart))
                .setMessage(getString(R.string.LinkiHubRestartConfirm))
                .setPositiveButton(getString(R.string.OK), (dialog, which) ->
                        AppRestartHelper.triggerRebirth(activity, new Intent(activity, LaunchActivity.class)))
                .setNegativeButton(getString(R.string.Cancel), null)
                .show();
    }

    @Override
    protected String getActionBarTitle() {
        return getString(R.string.OpenExtera);
    }

    @Override
    public int getSearchGuid() {
        return 24000;
    }

    @Override
    public int getSearchIcon() {
        return R.drawable.msg_settings_old;
    }

    @Override
    public String getSearchPrefix() {
        return "OpenExtera";
    }

    @Override
    protected String getKey() {
        return "exteraless";
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        // The individual shortcutList handle clicks.
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new BaseListAdapter(context) {
            @Override
            public int getItemCount() {
                return 1;
            }

            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
                final View view = createHub(context);
                view.setTag(RecyclerListView.TAG_NOT_SECTION);
                view.setLayoutParams(new RecyclerView.LayoutParams(
                        RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
                return new RecyclerListView.Holder(view);
            }

            @Override
            public boolean isEnabled(RecyclerView.ViewHolder holder) {
                return false;
            }
        };
    }
}
