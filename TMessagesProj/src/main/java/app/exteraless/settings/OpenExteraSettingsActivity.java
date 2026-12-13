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
import org.telegram.ui.Components.IconBackgroundColors;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.ProxySettingsActivity;

import java.util.ArrayList;
import java.util.HashMap;

import app.exteraless.ai.ui.AiSettingsActivity;
import app.exteraless.pillstack.PillStackSettingsActivity;
import app.exteraless.plugins.ui.PluginsActivity;
import app.nimarkogram.messenger.appearance.SettingsIconColors;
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
    private LinearLayout cards;
    private EditText searchField;
    private String searchText = "";
    private boolean refreshSearchOnResume;
    private long iconStyleToken = -1;
    private final Runnable renderSearch = this::renderShortcuts;

    private static final class Shortcut {
        final int row;
        final int section;
        final int title;
        final int description;
        final int icon;
        final IconBackgroundColors colors;
        final Runnable open;

        Shortcut(int row, int section, int title, int description, int icon, IconBackgroundColors colors, Runnable open) {
            this.row = row;
            this.section = section;
            this.title = title;
            this.description = description;
            this.icon = icon;
            this.colors = colors;
            this.open = open;
        }
    }

    private void addShortcut(int section, String key, int title, int description, int icon, IconBackgroundColors colors, Runnable open) {
        shortcuts.add(new Shortcut(addRow(key), section, title, description, icon, colors, open));
    }

    @Override
    protected void updateRows() {
        super.updateRows();
        shortcuts.clear();

        addRow("about");
        final int categories = R.string.OpenExteraCategories;
        addShortcut(categories, "general", R.string.OpenExteraGeneral, R.string.LinkiHubGeneral,
                R.drawable.msg_media, IconBackgroundColors.BLUE, () -> presentFragment(new OpenExteraGeneralActivity()));
        addShortcut(categories, "appearance", R.string.OpenExteraAppearance, R.string.LinkiHubAppearance,
                R.drawable.msg_theme, IconBackgroundColors.PURPLE, () -> presentFragment(new OpenExteraAppearanceActivity()));
        addShortcut(categories, "textAnimation", R.string.NM_TA_Title, R.string.NM_TA_Master_Desc,
                R.drawable.msg_edit, IconBackgroundColors.PURPLE, () -> presentFragment(new TextAnimationSettingsActivity()));
        addShortcut(categories, "OEAppearanceFolders", R.string.OEAppearanceFolders, R.string.LinkiHubFolders,
                R.drawable.msg_customize, IconBackgroundColors.BLUE, () -> {
                    OpenExteraAppearanceActivity screen = new OpenExteraAppearanceActivity();
                    if (presentFragment(screen)) AndroidUtilities.runOnUIThread(() -> screen.scrollToRow("foldersPreview", null));
                });
        addShortcut(categories, "OEAppearanceNavigation", R.string.OEAppearanceNavigation, R.string.LinkiHubNavigation,
                R.drawable.msg_newphone, IconBackgroundColors.BLUE_DEEP, () -> presentFragment(new OpenExteraAppNavigationActivity()));
        addShortcut(categories, "chats", R.string.OpenExteraChats, R.string.LinkiHubChats,
                R.drawable.msg_discussion, IconBackgroundColors.BLUE_DEEP, () -> presentFragment(new OpenExteraChatsActivity()));
        addShortcut(categories, "LinkiHubMessages", R.string.LinkiHubMessages, R.string.LinkiHubMessagesDescription,
                R.drawable.msg_message, IconBackgroundColors.BLUE, () -> {
                    OpenExteraChatsActivity screen = new OpenExteraChatsActivity();
                    if (presentFragment(screen)) AndroidUtilities.runOnUIThread(() -> screen.scrollToRow("articleEditorDrafts", null));
                });
        addShortcut(categories, "OEChatsMedia", R.string.OEChatsMedia, R.string.LinkiHubMedia,
                R.drawable.msg_addphoto, IconBackgroundColors.CYAN, () -> presentFragment(new OpenExteraChatsActivity(OpenExteraChatsActivity.SCREEN_MEDIA)));
        addShortcut(categories, "NM_QuickPrivacyModes", R.string.NM_QuickPrivacyModes, R.string.LinkiHubPrivacy,
                R.drawable.msg_secret_solar, IconBackgroundColors.GREEN, () -> presentFragment(new QuickPrivacyModesActivity()));
        addShortcut(categories, "OEGeneralAyuMoments", R.string.OEGeneralAyuMoments, R.string.LinkiHubAyu,
                R.drawable.msg_delete, IconBackgroundColors.RED, () -> presentFragment(new OpenExteraAyuMomentsActivity()));
        addShortcut(categories, "plugins", R.string.OpenExteraPlugins, R.string.LinkiHubPlugins,
                R.drawable.msg_plugins, IconBackgroundColors.PURPLE, () -> presentFragment(new PluginsActivity()));
        addShortcut(categories, "OEAiTitle", R.string.OEAiTitle, R.string.LinkiHubAi,
                R.drawable.msg_settings, IconBackgroundColors.PURPLE, () -> presentFragment(new AiSettingsActivity()));
        addShortcut(categories, "linkiShare", R.string.NM_LS_Title, R.string.LinkiHubShare,
                R.drawable.msg_share, IconBackgroundColors.GREEN, () -> presentFragment(new LinkiShareActivity()));
        rowMap.put("NM_LS_Title", rowMap.get("linkiShare"));
        addShortcut(categories, "PillStackTitle", R.string.PillStackTitle, R.string.LinkiHubPills,
                R.drawable.msg_fave, IconBackgroundColors.CYAN, () -> presentFragment(new PillStackSettingsActivity()));
        addShortcut(categories, "OECloudTitle", R.string.OECloudTitle, R.string.LinkiHubCloud,
                R.drawable.cloud_sync, IconBackgroundColors.BLUE, () -> presentFragment(new OpenExteraCloudActivity()));
        addShortcut(categories, "other", R.string.OpenExteraOther, R.string.LinkiHubOther,
                R.drawable.msg_settings_old, IconBackgroundColors.GRAY, () -> presentFragment(new OpenExteraOtherActivity()));
        addShortcut(categories, "ProxySettings", R.string.ProxySettings, R.string.LinkiHubProxy,
                R.drawable.proxy_on_solar, IconBackgroundColors.GREEN, () -> presentFragment(new ProxySettingsActivity()));
        addShortcut(categories, "NM_WSB_Title", R.string.NM_WSB_Title, R.string.LinkiHubBypass,
                R.drawable.proxy_on_solar, IconBackgroundColors.GREEN, () -> presentFragment(
                        new app.nimarkogram.messenger.wsbypass.preferences.WsBypassPreferencesActivity()));
        addShortcut(categories, "LinkiHubUpdates", R.string.LinkiHubUpdates, R.string.LinkiHubUpdatesDescription,
                R.drawable.msg_info, IconBackgroundColors.BLUE, () -> LinkiUpdateSheet.show(this));

        final int links = R.string.OpenExteraLinks;
        addShortcut(links, "channel", R.string.ProfileChannel, 0,
                R.drawable.msg_channel, IconBackgroundColors.BLUE, () -> openChannel("serostgram"));
        addShortcut(links, "source", R.string.OpenExteraSource, 0,
                R.drawable.msg_language, IconBackgroundColors.GRAY, () -> {
                    if (getParentActivity() != null) Browser.openUrl(getParentActivity(), "https://github.com/linkigram/LinkiGram");
                });
        addShortcut(links, "LinkiHubRestart", R.string.LinkiHubRestart, 0,
                R.drawable.msg_retry, IconBackgroundColors.ORANGE, this::confirmRestart);

        final int design = R.string.OpenExteraDesignSection;
        addShortcut(design, "designer", R.string.OpenExteraDesigner, 0,
                R.drawable.msg_theme, IconBackgroundColors.PURPLE, () -> openChannel("the8055u"));
        addShortcut(design, "designStudio", R.string.OpenExteraDesignStudio, 0,
                R.drawable.msg_groups, IconBackgroundColors.CYAN, () -> openChannel("BlueprintDsgn"));
    }

    @Override
    public View createView(Context context) {
        cards = null;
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

        cards = new LinearLayout(context);
        cards.setOrientation(LinearLayout.VERTICAL);
        hub.addView(cards, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        renderShortcuts();
        return hub;
    }

    private void renderShortcuts() {
        if (cards == null) return;
        cards.removeAllViews();
        shortcutViews.clear();
        iconStyleToken = SettingsIconColors.styleToken();
        final SettingsSearchResult.Query query = new SettingsSearchResult.Query(searchText);
        if (!query.isEmpty()) {
            renderSearchResults(query);
            return;
        }

        final Context context = cards.getContext();
        final boolean singleColumn = context.getResources().getConfiguration().fontScale >= 1.4f
                || context.getResources().getConfiguration().screenWidthDp < 350;
        int section = 0;
        LinearLayout row = null;
        for (Shortcut shortcut : shortcuts) {
            if (section != shortcut.section) {
                section = shortcut.section;
                row = null;
                HeaderCell header = new HeaderCell(context, getResourceProvider());
                header.setText(getString(section));
                cards.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            }
            final View tile = createShortcut(context, shortcut);
            shortcutViews.put(shortcut.row, tile);
            if (shortcut.description == 0 || singleColumn) {
                cards.addView(tile, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
                row = null;
            } else if (row == null) {
                row = new LinearLayout(context);
                cards.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));
                row.addView(tile, new LinearLayout.LayoutParams(0, LayoutHelper.MATCH_PARENT, 1));
            } else {
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, LayoutHelper.MATCH_PARENT, 1);
                params.setMarginStart(dp(8));
                row.addView(tile, params);
                row = null;
            }
        }
    }

    private View createShortcut(Context context, Shortcut shortcut) {
        final View tile;
        if (shortcut.description == 0) {
            TextView label = new TextView(context);
            label.setText(getString(shortcut.title));
            label.setTextSize(15);
            label.setGravity(Gravity.CENTER_VERTICAL);
            label.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            label.setPadding(dp(16), dp(10), dp(16), dp(10));
            label.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(14),
                    getThemedColor(Theme.key_windowBackgroundWhite), getThemedColor(Theme.key_listSelector)));
            tile = label;
        } else {
            LinkiHubCard card = new LinkiHubCard(context, getResourceProvider(), shortcut.colors);
            card.setContent(shortcut.icon, getString(shortcut.title), getString(shortcut.description));
            tile = card;
        }
        tile.setFocusable(true);
        tile.setOnClickListener(v -> shortcut.open.run());
        return tile;
    }

    private void renderSearchResults(SettingsSearchResult.Query query) {
        if (searchResults == null) searchResults = SettingsHelper.onCreateSearchArray(this::presentFragment);
        final Context context = cards.getContext();
        int count = 0;
        for (SettingsSearchResult result : searchResults) {
            if (!query.matches(result)) continue;
            if (count == MAX_PREVIEW_RESULTS) {
                TextView more = new TextView(context);
                more.setText(R.string.LinkiHubAllResults);
                more.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueText4));
                more.setPadding(dp(16), dp(14), dp(16), dp(14));
                more.setOnClickListener(v -> showSettingsSearchDialog(searchText));
                cards.addView(more);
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
            cards.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            count++;
        }
        if (count == 0) {
            TextView empty = new TextView(context);
            empty.setText(R.string.NoResult);
            empty.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(24), 0, dp(24));
            cards.addView(empty);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (refreshSearchOnResume) {
            refreshSearchOnResume = false;
            searchResults = null;
            renderShortcuts();
        } else if (iconStyleToken != SettingsIconColors.styleToken()) {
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
        // The individual cards handle clicks.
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
