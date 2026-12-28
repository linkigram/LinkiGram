package app.exteraless.settings;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.StateListAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.transition.Fade;
import android.transition.TransitionManager;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;
import androidx.core.view.OneShotPreDrawListener;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.SettingsSearchCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.ProxySettingsActivity;

import java.util.ArrayList;
import java.util.HashMap;

import app.exteraless.motion.LinkiMotion;
import app.exteraless.player.PlayerColors;
import app.exteraless.plugins.ui.PluginsActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;

import app.nimarkogram.messenger.appearance.ClientTheme;
import app.nimarkogram.messenger.appearance.MaterialSymbols;
import app.nimarkogram.messenger.appearance.MaterialYou;
import app.nimarkogram.messenger.appearance.LinkiGramYouTheme;
import app.nimarkogram.messenger.appearance.HolidayDecorations;
import app.nimarkogram.messenger.appearance.WinterAppearance;
import app.nimarkogram.messenger.nfc.LinkiShareActivity;
import app.nimarkogram.messenger.updater.LinkiUpdateSheet;
import tw.nekomimi.nekogram.helpers.AppRestartHelper;
import tw.nekomimi.nekogram.helpers.SettingsHelper;
import tw.nekomimi.nekogram.helpers.SettingsSearchResult;
import tw.nekomimi.nekogram.settings.BaseNekoSettingsActivity;

public class OpenExteraSettingsActivity extends BaseNekoSettingsActivity {

    private static final int MENU_CLOUD = 1;
    private static final int MAX_PREVIEW_RESULTS = 12;
    private ClientTheme.Palette renderedPalette;
    private int renderedSeed;
    private boolean expanded;
    private PlayerColors colors;
    private LinearLayout hub;

    private final HashMap<String, Shortcut> shortcuts = new HashMap<>();
    private final HashMap<Integer, View> shortcutViews = new HashMap<>();
    private ArrayList<SettingsSearchResult> searchResults;
    private AboutHeaderCell aboutHeader;
    private LinearLayout shortcutList;
    private EditText searchField;
    private String searchText = "";
    private boolean refreshSearchOnResume;
    private final Runnable renderSearch = () -> {
        renderShortcuts();
        reveal(shortcutList, 0);
    };

    private static final class Shortcut {
        final int row;
        final int title;
        final int icon;
        final Runnable open;

        Shortcut(int row, int title, int icon, Runnable open) {
            this.row = row;
            this.title = title;
            this.icon = icon;
            this.open = open;
        }
    }

    private void addShortcut(String key, int title, int icon, Runnable open) {
        shortcuts.put(key, new Shortcut(addRow(key), title, icon, open));
    }

    @Override
    protected void updateRows() {
        super.updateRows();
        shortcuts.clear();

        addRow("about");
        addShortcut("LinkiRewind", R.string.LinkiRewind,
                R.drawable.msg_stories_archive, () -> presentFragment(new app.linkigram.rewind.RewindSettings(currentAccount)));
        addShortcut("general", R.string.OpenExteraGeneral,
                R.drawable.msg_media, () -> presentFragment(new OpenExteraGeneralActivity()));
        addShortcut("appearance", R.string.OpenExteraAppearance,
                R.drawable.msg_theme, () -> presentFragment(new OpenExteraAppearanceActivity()));
        addShortcut("LinkiMotion", R.string.LMTitle,
                R.drawable.msg_media, () -> presentFragment(new MotionActivity(false)));
        addShortcut("textAnimation", R.string.NM_TA_Title,
                R.drawable.msg_edit, () -> presentFragment(new TextAnimationSettingsActivity()));
        addShortcut("chats", R.string.OpenExteraChats,
                R.drawable.msg_discussion, () -> presentFragment(new OpenExteraChatsActivity()));
        rowMap.put("LinkiHubMessages", rowMap.get("chats"));
        addShortcut("plugins", R.string.OpenExteraPlugins,
                R.drawable.msg_plugins, () -> presentFragment(new PluginsActivity()));
        addShortcut("linkiShare", R.string.NM_LS_Title,
                R.drawable.msg_share, () -> presentFragment(new LinkiShareActivity()));
        rowMap.put("NM_LS_Title", rowMap.get("linkiShare"));
        addShortcut("other", R.string.OpenExteraOther,
                R.drawable.msg_settings_old, () -> presentFragment(new OpenExteraOtherActivity()));
        addShortcut("ProxySettings", R.string.ProxySettings,
                R.drawable.proxy_on_solar, () -> presentFragment(new ProxySettingsActivity()));
        addShortcut("NM_WSB_Title", R.string.NM_WSB_Title,
                R.drawable.proxy_on_solar, () -> presentFragment(
                        new app.nimarkogram.messenger.wsbypass.preferences.WsBypassPreferencesActivity()));
        addShortcut("LinkiHubUpdates", R.string.LinkiHubUpdates,
                R.drawable.msg_info, () -> LinkiUpdateSheet.show(this));

        addShortcut("LinkiSync", R.string.LinkiSync, R.drawable.msg_fave,
                () -> presentFragment(new app.exteraless.backup.LinkiSyncActivity(currentAccount)));
        addShortcut("hubBackup", R.string.LinkiPortableBackup, R.drawable.msg_shareout, () -> {
            OpenExteraOtherActivity screen = new OpenExteraOtherActivity();
            if (presentFragment(screen)) AndroidUtilities.runOnUIThread(() -> screen.scrollToRow("exportEtgSettings", null));
        });
        addShortcut("LinkiHubRestart", R.string.LinkiHubRestart,
                R.drawable.msg_retry, this::confirmRestart);
    }

    @Override
    public View createView(Context context) {
        hub = null;
        aboutHeader = null;
        shortcutList = null;
        searchField = null;
        searchResults = null;
        final View view = super.createView(context);
        listView.setItemAnimator(null);
        listView.setSections(0, 0, false);
        listView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        getMessagesController().getContentSettings(null);

        actionBar.createMenu().addItem(MENU_CLOUD, R.drawable.cloud_sync, getResourceProvider());
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
                else if (id == MENU_CLOUD) presentFragment(new OpenExteraCloudActivity());
            }
        });
        return view;
    }

    @Override
    protected boolean needActionBarBlur() {
        return false;
    }

    @Override
    protected void setupAdaptiveBackground() {
        listView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(RecyclerView view, int dx, int dy) {
                updateBar();
            }
        });
        updateBanner();
    }

    @Override
    public void onThemeColorsChanged() {
        super.onThemeColorsChanged();
        if (actionBar != null && listView != null) {
            PlayerColors previous = colors;
            updateBanner();
            if (previous != colors) renderShortcuts();
        }
    }

    private ValueAnimator bannerTransition;
    private int bannerColor, bannerAccent, bannerText;
    private int surfaceColor;

    private void updateBanner() {
        int accent = getThemedColor(Theme.key_windowBackgroundWhiteBlueText4);
        boolean dark = Theme.isCurrentThemeDark();
        ClientTheme.Palette palette = ClientTheme.materialPalette(dark);
        if (colors == null || renderedPalette != palette || colors.dark != dark || renderedSeed != accent) {
            renderedPalette = palette;
            renderedSeed = accent;
            colors = palette == null ? PlayerColors.fromSeed(accent, dark) : PlayerColors.fromPalette(palette, dark);
        }
        surfaceColor = colors.surface;
        if (hub != null) hub.setBackgroundColor(surfaceColor);
        if (bannerTransition == null) setBannerColors(colors.primaryContainer, colors.primary, colors.onPrimaryContainer);
        if (searchField != null) {
            searchField.setTextColor(colors.onSurface);
            searchField.setHintTextColor(colors.onSurfaceVariant);
            searchField.setBackground(Theme.createRoundRectDrawable(dp(MaterialYou.enabled() ? MaterialYou.CORNER_XL : 12),
                    MaterialYou.enabled() ? colors.surfaceHigh : colors.surfaceLow));
            searchField.getCompoundDrawablesRelative()[0].mutate().setTint(colors.onSurfaceVariant);
        }
    }

    private void setBannerColors(int background, int accent, int text) {
        bannerColor = background;
        bannerAccent = accent;
        bannerText = text;
        if (aboutHeader != null) aboutHeader.updateColors(background, accent, text);
        actionBar.setItemsColor(text, false);
        actionBar.setTitleColor(text);
        updateBar();
    }

    @Override
    public boolean isLightStatusBar() {
        return bannerColor == 0 ? super.isLightStatusBar() : ColorUtils.calculateLuminance(bannerColor) > .4;
    }

    private void updateBar() {
        View hub = listView.getChildAt(0);
        int remaining = hub == null || aboutHeader == null ? Integer.MAX_VALUE
                : hub.getTop() + aboutHeader.getBottom() - listView.getPaddingTop();
        float fraction = Math.max(0f, Math.min(1f, 1f - remaining / (float) dp(48)));
        int color = ColorUtils.blendARGB(bannerColor, surfaceColor, fraction);
        if (color != actionBar.getBackgroundColor()) actionBar.setBackgroundColor(color);
        if (actionBar.getTitleTextView() != null) actionBar.getTitleTextView().setAlpha(fraction);
    }

    private View createHub(Context context) {
        hub = new LinearLayout(context) {
            private final HolidayDecorations.ChatListSnow snow = new HolidayDecorations.ChatListSnow();

            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                if (WinterAppearance.isHolidayStyleEnabled()) {
                    snow.draw(canvas, getWidth(), getHeight(), Theme.isCurrentThemeDark());
                }
            }
        };
        hub.setWillNotDraw(false);
        HolidayDecorations.observe(hub, hub::invalidate);
        hub.setOrientation(LinearLayout.VERTICAL);
        hub.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        hub.setFocusableInTouchMode(true);
        hub.setPadding(0, 0, 0, dp(16));

        aboutHeader = new AboutHeaderCell(context);
        aboutHeader.setOnPaletteToggle(() -> {
            ClientTheme.toggleSpace();
            applyPalette();
        });
        aboutHeader.setOnLogoClickListener(v -> LinkiUpdateSheet.show(this));
        hub.addView(aboutHeader, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        searchField = new EditText(context);
        searchField.setSingleLine(true);
        searchField.setInputType(InputType.TYPE_CLASS_TEXT);
        searchField.setPadding(dp(16), dp(8), dp(16), dp(8));
        searchField.setHint(R.string.Search);
        searchField.setMinHeight(dp(56));
        if (MaterialYou.enabled()) MaterialYou.Type.BODY_LARGE.apply(searchField);
        searchField.setCompoundDrawablesRelativeWithIntrinsicBounds(MaterialSymbols.resolve(R.drawable.outline_header_search), 0, 0, 0);
        searchField.setCompoundDrawablePadding(dp(12));
        updateBanner();
        searchField.setText(searchText);
        hub.addView(searchField, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 16, 16, 0));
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
        hub.addView(shortcutList, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 0));
        renderShortcuts();
        reveal(aboutHeader, 0);
        reveal(searchField, 35);
        reveal(shortcutList, 70);
        return hub;
    }

    private static void reveal(View view, int delay) {
        if (view == null || !LinkiMotion.active(LinkiMotion.Key.LIST)) return;
        if (MaterialYou.enabled()) {
            MaterialYou.reveal(view);
            return;
        }
        view.animate().cancel();
        view.setAlpha(.35f);
        view.setTranslationY(dp(LinkiMotion.light() ? 4 : 14));
        view.animate().alpha(1f).translationY(0)
                .setStartDelay(LinkiMotion.time(LinkiMotion.Key.LIST, delay))
                .setDuration(LinkiMotion.time(LinkiMotion.Key.LIST, 290))
                .setInterpolator(LinkiMotion.bounded(LinkiMotion.Key.LIST, new DecelerateInterpolator()))
                .start();
    }

    private static void animatePress(View view) {
        if (MaterialYou.enabled() || !LinkiMotion.active(LinkiMotion.Key.MICRO) || LinkiMotion.light()) return;
        StateListAnimator states = new StateListAnimator();
        states.addState(new int[]{android.R.attr.state_pressed}, scaleTo(view, .965f, 95));
        states.addState(new int[0], scaleTo(view, 1f, 250));
        view.setStateListAnimator(states);
    }

    private static ObjectAnimator scaleTo(View view, float scale, int duration) {
        ObjectAnimator animator = ObjectAnimator.ofPropertyValuesHolder(view,
                PropertyValuesHolder.ofFloat(View.SCALE_X, scale),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, scale));
        animator.setDuration(LinkiMotion.time(LinkiMotion.Key.MICRO, duration));
        animator.setInterpolator(LinkiMotion.curve(LinkiMotion.Key.MICRO, new DecelerateInterpolator()));
        return animator;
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
        addLabel(context, R.string.LinkiMaterialPalettes);
        HorizontalScrollView strip = new HorizontalScrollView(context);
        strip.setHorizontalScrollBarEnabled(false);
        boolean you = MaterialYou.enabled();
        Context controls = you ? MaterialYou.themed(context, colors.dark) : context;
        LinearLayout choices = new LinearLayout(controls);
        strip.addView(choices);
        addPreset(choices, R.string.LinkiOriginal, 0);
        if (ClientTheme.isSpaceUnlocked()) {
            addPreset(choices, R.string.LinkiSpacePalette, ClientTheme.SPACE_SEED);
        }
        addPreset(choices, R.string.LinkiFrost, 0xff1477bc);
        addPreset(choices, R.string.LinkiPine, 0xff007658);
        addPreset(choices, R.string.LinkiBerry, 0xffba174d);
        addPreset(choices, R.string.LinkiGold, 0xffa66a08);
        addPreset(choices, R.string.LinkiLilac, 0xff8151c2);
        shortcutList.addView(strip, LayoutHelper.createLinear(-1, -2));
        if (!you) {
            TextCheckCell holiday = new TextCheckCell(context, getResourceProvider());
            holiday.setTextAndCheck(getString(R.string.NM_HolidayStyle), WinterAppearance.isHolidayStyleEnabled(), false);
            holiday.setBackground(ripple(24, 24, colors.surfaceContainer));
            holiday.setOnClickListener(v -> {
                boolean enabled = !WinterAppearance.isHolidayStyleEnabled();
                WinterAppearance.setHolidayStyle(enabled);
                holiday.setChecked(enabled);
            });
            shortcutList.addView(holiday, LayoutHelper.createLinear(-1, -2, 0, 10, 0, 0));
        }
        addLabel(context, R.string.LinkiPersonal);
        addGroup(shortcutList, "LinkiRewind", "appearance", "LinkiMotion", "textAnimation");
        addLabel(context, R.string.OpenExtera);
        addGroup(shortcutList, "general", "chats", "plugins", "other");

        TextView tools;
        if (you) {
            MaterialButton button = new MaterialButton(controls, null, com.google.android.material.R.attr.materialButtonTonalStyle);
            button.setBackgroundTintList(ColorStateList.valueOf(colors.secondaryContainer));
            button.setRippleColor(MaterialYou.stateLayer(colors.onSecondaryContainer));
            MaterialYou.Type.LABEL_LARGE.apply(button);
            tools = button;
        } else {
            tools = new TextView(context);
            tools.setTextSize(15);
            tools.setBackground(ripple(24, 24, colors.secondaryContainer));
        }
        tools.setText(getString(expanded ? R.string.LinkiToolsHide : R.string.LinkiTools));
        tools.setTextColor(colors.onSecondaryContainer);
        tools.setGravity(Gravity.CENTER);
        tools.setMinHeight(dp(48));
        animatePress(tools);
        shortcutList.addView(tools, LayoutHelper.createLinear(-1, -2, 0, 16, 0, 8));
        LinearLayout extra = new LinearLayout(context);
        extra.setOrientation(LinearLayout.VERTICAL);
        extra.setVisibility(expanded ? View.VISIBLE : View.GONE);
        shortcutList.addView(extra, LayoutHelper.createLinear(-1, -2));
        addGroup(extra, "ProxySettings", "NM_WSB_Title", "linkiShare");
        addGroup(extra, "LinkiSync", "hubBackup", "LinkiHubUpdates", "LinkiHubRestart");
        tools.setOnClickListener(v -> {
            if (!you && LinkiMotion.active(LinkiMotion.Key.LIST)) {
                Fade fade = new Fade();
                fade.setDuration(LinkiMotion.time(LinkiMotion.Key.LIST, 230));
                fade.addTarget(extra);
                TransitionManager.beginDelayedTransition(shortcutList, fade);
            }
            expanded = !expanded;
            tools.setText(getString(expanded ? R.string.LinkiToolsHide : R.string.LinkiTools));
            extra.setVisibility(expanded ? View.VISIBLE : View.GONE);
            if (expanded && you) MaterialYou.reveal(extra);
            if (expanded) {
                extra.post(() -> extra.requestRectangleOnScreen(new Rect(0, 0, extra.getWidth(),
                        Math.min(extra.getHeight(), dp(190))), false));
            }
        });
    }

    private void applyPalette() {
        if (bannerTransition != null) bannerTransition.cancel();
        int fromBackground = bannerColor, fromAccent = bannerAccent, fromText = bannerText;
        boolean animate = LinkiMotion.active(LinkiMotion.Key.MICRO);
        bannerTransition = animate ? ValueAnimator.ofFloat(0, 1) : null;
        Theme.refreshThemeColors(true, false);
        updateBanner();
        if (animate) {
            bannerTransition.setDuration(LinkiMotion.time(LinkiMotion.Key.MICRO, 380));
            bannerTransition.addUpdateListener(animation -> {
                float t = (float) animation.getAnimatedValue();
                setBannerColors(ColorUtils.blendARGB(fromBackground, colors.primaryContainer, t),
                        ColorUtils.blendARGB(fromAccent, colors.primary, t),
                        ColorUtils.blendARGB(fromText, colors.onPrimaryContainer, t));
                if (t == 1f) bannerTransition = null;
            });
            bannerTransition.start();
        }
        renderShortcuts();
        reveal(shortcutList, 0);
        if (getParentLayout() != null) getParentLayout().rebuildAllFragmentViews(false, false);
    }

    private void addPreset(LinearLayout choices, int title, int seed) {
        Context context = choices.getContext();
        boolean cosmic = seed == ClientTheme.SPACE_SEED;
        boolean selected = ClientTheme.isSpace() ? cosmic : seed == ClientTheme.presetSeed();
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setSize(dp(18), dp(18));
        dot.setColor(seed == 0 ? LinkiGramYouTheme.paletteSeed() : seed);
        TextView chip;
        if (MaterialYou.enabled()) {
            Chip filter = new Chip(context);
            filter.setCheckable(true);
            filter.setChipMinHeight(dp(40));
            filter.setShapeAppearanceModel(filter.getShapeAppearanceModel().toBuilder()
                    .setAllCornerSizes(dp(selected ? MaterialYou.CORNER_M : 20)).build());
            filter.setCheckedIconVisible(true);
            filter.setCheckedIconTint(ColorStateList.valueOf(colors.onSecondaryContainer));
            filter.setChecked(selected);
            filter.setEnsureMinTouchTargetSize(true);
            filter.setChipBackgroundColor(ColorStateList.valueOf(selected ? colors.secondaryContainer : colors.surface));
            filter.setChipStrokeWidth(selected ? 0 : dp(1));
            filter.setChipStrokeColor(ColorStateList.valueOf(renderedPalette.color(ClientTheme.DIVIDER)));
            filter.setRippleColor(MaterialYou.stateLayer(colors.onSurface));
            if (!selected) {
                filter.setChipIcon(dot);
                filter.setChipIconVisible(true);
            }
            MaterialYou.Type.LABEL_LARGE.apply(filter);
            chip = filter;
        } else {
            chip = new TextView(context);
            chip.setTextSize(14);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(12), dp(6), dp(14), dp(6));
            chip.setBackground(ripple(24, 24, selected ? colors.secondaryContainer : colors.surfaceHigh));
            chip.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null);
            chip.setCompoundDrawablePadding(dp(8));
        }
        chip.setText(getString(title));
        chip.setTextColor(selected ? colors.onSecondaryContainer : colors.onSurface);
        chip.setMinHeight(dp(MaterialYou.TOUCH_TARGET));
        chip.setSelected(selected);
        if (selected) {
            chip.post(() -> {
                if (choices.getParent() instanceof HorizontalScrollView strip) {
                    strip.scrollTo(chip.getLeft() - (strip.getWidth() - chip.getWidth()) / 2, 0);
                }
            });
        }
        animatePress(chip);
        chip.setOnClickListener(v -> {
            if (selected) {
                if (v instanceof Chip filter) filter.setChecked(true);
                return;
            }
            if (cosmic) ClientTheme.toggleSpace();
            else ClientTheme.selectPreset(seed);
            applyPalette();
        });
        choices.addView(chip, LayoutHelper.createLinear(-2, -2, 0, 0, 8, 0));
    }

    private void addLabel(Context context, int title) {
        TextView label = new TextView(context);
        label.setText(getString(title));
        label.setTextColor(colors.primary);
        label.setTextSize(14);
        label.setTypeface(AndroidUtilities.bold());
        if (MaterialYou.enabled()) MaterialYou.Type.TITLE_SMALL.apply(label);
        label.setPadding(dp(16), dp(18), dp(16), dp(8));
        shortcutList.addView(label, LayoutHelper.createLinear(-1, -2));
    }

    private RippleDrawable ripple(int top, int bottom, int fill) {
        float a = dp(top), b = dp(bottom);
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadii(new float[]{a, a, a, a, b, b, b, b});
        shape.setColor(fill);
        return new RippleDrawable(MaterialYou.enabled() ? MaterialYou.stateLayer(colors.onSurface)
                : ColorStateList.valueOf(ColorUtils.setAlphaComponent(colors.primary, 32)), shape, null);
    }

    private void addGroup(LinearLayout parent, String... keys) {
        Context context = parent.getContext();
        for (int i = 0; i < keys.length; i++) {
            Shortcut item = shortcuts.get(keys[i]);
            TextView cell = new TextView(context);
            cell.setText(getString(item.title));
            if (MaterialYou.enabled()) MaterialYou.Type.BODY_LARGE.apply(cell);
            else cell.setTextSize(16);
            cell.setTextColor(colors.onSurface);
            cell.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            cell.setMinHeight(dp(MaterialYou.enabled() ? MaterialYou.LIST_SINGLE : 60));
            cell.setPadding(dp(MaterialYou.enabled() ? 16 : 18), dp(12), dp(16), dp(12));
            cell.setCompoundDrawablesRelativeWithIntrinsicBounds(MaterialSymbols.resolve(item.icon), 0, MaterialSymbols.resolve(R.drawable.msg_arrowright), 0);
            cell.setCompoundDrawablePadding(dp(16));
            Drawable[] icons = cell.getCompoundDrawablesRelative();
            icons[0].mutate().setTint(colors.primary);
            icons[2].mutate().setTint(colors.onSurfaceVariant);
            if (LocaleController.isRTL) icons[2].setAutoMirrored(true);
            int outer = MaterialYou.enabled() ? MaterialYou.CORNER_XL : 24;
            int inner = MaterialYou.enabled() ? MaterialYou.CORNER_XS : 5;
            cell.setBackground(ripple(i == 0 ? outer : inner, i == keys.length - 1 ? outer : inner, colors.surfaceContainer));
            animatePress(cell);
            cell.setOnClickListener(v -> item.open.run());
            shortcutViews.put(item.row, cell);
            parent.addView(cell, LayoutHelper.createLinear(-1, -2, 0, 0, 0, i == keys.length - 1 ? 8 : 2));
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
        }
        if (actionBar != null && listView != null) {
            updateBanner();
            renderShortcuts();
        }
    }

    @Override
    public void onPause() {
        if (bannerTransition != null) bannerTransition.end();
        if (aboutHeader != null) aboutHeader.cancelHold();
        super.onPause();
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
        View shortcut = shortcutViews.get(row);
        if (!expanded && shortcut != null && shortcut.getParent() != shortcutList) {
            expanded = true;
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

