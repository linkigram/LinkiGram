package app.exteraless.settings;

import android.content.ClipData;
import android.content.Context;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.ColorPicker;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.SeekBarView;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.LiquidGlassEffect;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.ui.Components.chat.ViewPositionWatcher;
import org.telegram.ui.Components.glass.GlassTabView;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.MainTabsActivity;
import org.telegram.ui.MainTabsLayout;
import org.telegram.utils.glass.source.GlassSourceColor;

import java.util.Locale;

import app.exteraless.appearance.AppearanceConfig;
import app.exteraless.appearance.MainTabsUiHelper;
import app.exteraless.appearance.TabStyle;
import app.exteraless.appearance.TabStyle.Option;
import tw.nekomimi.nekogram.NekoConfig;
import tw.nekomimi.nekogram.helpers.MainTabsHelper;
import xyz.nextalone.nagram.NaConfig;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;
import static org.telegram.ui.Components.LayoutHelper.MATCH_PARENT;
import static org.telegram.ui.Components.LayoutHelper.WRAP_CONTENT;

public class TabStyleActivity extends BaseFragment {
    private LinearLayout controls;
    private FrameLayout stage;
    private MainTabsLayout preview;
    private GlassTabView[] tabs;
    private BlurredBackgroundDrawable background;
    private int selected;
    private boolean cleared;
    private final NaConfig config = NaConfig.INSTANCE;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(getString(R.string.LinkiTabEditor));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        stage = new FrameLayout(context);
        root.addView(stage, LayoutHelper.createLinear(MATCH_PARENT, WRAP_CONTENT));
        ScrollView scroll = new ScrollView(context);
        scroll.setClipToPadding(false);
        root.addView(scroll, LayoutHelper.createLinear(MATCH_PARENT, 0, 1f));
        controls = new LinearLayout(context);
        controls.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(controls, LayoutHelper.createFrame(MATCH_PARENT, WRAP_CONTENT));
        fragmentView = root;
        cleared = false;
        build();
        return root;
    }

    @Override
    public void onInsets(int left, int top, int right, int bottom) {
        if (fragmentView != null) fragmentView.setPadding(left, 0, right, bottom);
    }

    private boolean feed() {
        return Option.HIDE_FEED.get(0) == 0 && (AppearanceConfig.showFeedTab() || MainTabsHelper.isNewsTabShown(currentAccount));
    }

    private void build() {
        Context context = controls.getContext();
        controls.removeAllViews();
        stage.removeAllViews();
        preview = new MainTabsLayout(context, getResourceProvider());
        preview.setNavigation(true);
        preview.setClipChildren(false);
        boolean news = MainTabsHelper.isNewsTabShown(currentAccount);
        tabs = MainTabsActivity.createNavigationTabs(context, getResourceProvider(), currentAccount, news);
        boolean calls = MainTabsHelper.isCallsTabShown(currentAccount);
        boolean[] visible = {true, !feed() && !MainTabsHelper.isContactsTabHidden(), !calls, calls,
                !MainTabsHelper.isProfileTabHidden(), feed()};
        if (!visible[selected]) selected = 0;
        for (int id : TabStyle.indices()) {
            GlassTabView tab = tabs[id];
            preview.addView(tab);
            preview.setViewVisible(tab, visible[id], false);
            tab.setOnClickListener(v -> {
                if (selected == id) return;
                selected = id;
                preview.setTabSelected(v, true);
                if (Option.HAPTICS.get(1) != 0 && !NekoConfig.disableVibration.Bool())
                    v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            });
        }
        preview.setTabSelected(tabs[selected], false);
        GlassSourceColor color = new GlassSourceColor();
        color.setColor(getThemedColor(Theme.key_windowBackgroundWhite));
        BlurredBackgroundDrawableViewFactory factory = previewFactory(color);
        factory.setSourceRootView(new ViewPositionWatcher(stage), stage);
        factory.setLiquidGlassEffectAllowed(true);
        background = factory.create(preview, BlurredBackgroundProviderImpl.mainTabs(getResourceProvider()));
        background.setThickness(dp(16));
        background.setIntensity(1f);
        background.setLiquidGlassMaterial(LiquidGlassEffect.Material.CLEAR);
        preview.setBackground(background);
        stage.addView(preview, LayoutHelper.createFrame(MainTabsUiHelper.getTabsViewWidth(),
                MainTabsUiHelper.getTabsViewHeightDp(), Gravity.CENTER));
        refresh();

        header(R.string.LinkiTabOrder);
        int[] titles = {R.string.MainTabsChats, feed() ? (news ? R.string.NewsTitle : R.string.Feed) : R.string.MainTabsContacts,
                calls ? R.string.MainTabsCalls : R.string.Settings, R.string.MainTabsProfile};
        String order = TabStyle.order();
        for (int i = 0; i < order.length(); i++) {
            int slot = order.charAt(i) - '0';
            TextSettingsCell row = new TextSettingsCell(context);
            row.setTextAndIcon(getString(titles[slot]), R.drawable.msg_reorder, false);
            row.setAlpha(rowAlpha(slot, visible));
            row.setOnLongClickListener(v -> v.startDragAndDrop(ClipData.newPlainText("", ""),
                    new View.DragShadowBuilder(v), v, 0));
            row.setOnDragListener((v, event) -> {
                if (!(event.getLocalState() instanceof TextSettingsCell)) return false;
                View source = (View) event.getLocalState();
                if (source.getParent() != controls) return false;
                switch (event.getAction()) {
                    case DragEvent.ACTION_DRAG_ENTERED:
                        v.setAlpha(.65f);
                        break;
                    case DragEvent.ACTION_DRAG_EXITED:
                    case DragEvent.ACTION_DRAG_ENDED:
                        v.setAlpha(rowAlpha(slot, visible));
                        break;
                    case DragEvent.ACTION_DROP:
                        int from = controls.indexOfChild(source) - 1;
                        int to = controls.indexOfChild(v) - 1;
                        if (from != to) {
                            StringBuilder result = new StringBuilder(order);
                            result.deleteCharAt(from).insert(to, order.charAt(from));
                            TabStyle.reorder(result.toString());
                            v.post(this::rebuild);
                        }
                        break;
                }
                return true;
            });
            add(row);
        }
        if (news || AppearanceConfig.showFeedTab()) {
            check(news ? R.string.NewsTitle : R.string.Feed, feed(), () -> Option.HIDE_FEED.set(feed() ? 1 : 0));
        }
        if (!feed()) check(R.string.MainTabsContacts, !MainTabsHelper.isContactsTabHidden(),
                () -> config.getMainTabsHideContacts().setConfigBool(!MainTabsHelper.isContactsTabHidden()));
        if (!news) check(R.string.MainTabsCalls, calls, () -> {
            config.getMainTabsHideCallsSettings().setConfigBool(calls);
            if (!calls) getUserConfig().setShowCallsTab(true);
        });
        check(R.string.MainTabsProfile, !MainTabsHelper.isProfileTabHidden(),
                () -> config.getMainTabsHideProfile().setConfigBool(!MainTabsHelper.isProfileTabHidden()));

        boolean compact = MainTabsHelper.isMainTabsHideTitleStyle();
        boolean m3 = MainTabsUiHelper.isMaterial3NavigationBar();
        header(R.string.LinkiTabButtons);
        check(R.string.LinkiTabLabels, !compact, () -> config.getMainTabsHideTitles().setConfigBool(!compact));
        range(Option.ICON, R.string.LinkiTabIcon, 16, 34, 24);
        if (!compact) {
            range(Option.LABEL, R.string.LinkiTabLabelSize, 8, 16, 12);
            range(Option.OFFSET, R.string.LinkiTabOffset, -3, 10, 0);
        }
        range(Option.SPACE, R.string.LinkiTabSpace, 0, 20, 0);
        color(Option.ACTIVE, R.string.LinkiTabActive, Theme.key_glass_tabSelected);
        color(Option.INACTIVE, R.string.LinkiTabInactive, Theme.key_glass_tabUnselected);
        header(R.string.LinkiTabPanel);
        range(Option.HEIGHT, R.string.LinkiTabHeight, 36, 88, m3 ? 64 : MainTabsHelper.getMainTabsHeight());
        range(Option.INNER, R.string.LinkiTabInner, 0, 12, m3 ? 0 : MainTabsUiHelper.isIosNavigationBar() ? 6 : 4);
        range(Option.OUTER, R.string.LinkiTabOuter, 0, 20, m3 ? 0 : MainTabsHelper.getMainTabsMargin());
        range(Option.RADIUS, R.string.LinkiTabRadius, 0, 44, m3 ? 0 : MainTabsHelper.getMainTabsHeight() / 2);
        range(Option.TRANSPARENCY, R.string.LinkiTabTransparency, 0, 100, 0);
        header(R.string.LinkiTabCapsule);
        range(Option.PILL_WIDTH, R.string.LinkiTabWidth, 50, 100, 100);
        range(Option.PILL_HEIGHT, R.string.LinkiTabHeight, 50, 100, 100);
        range(Option.PILL_RADIUS, R.string.LinkiTabRadius, 0, 44, 44);
        check(R.string.LinkiTabMotion, Option.MOTION.get(1) != 0, () -> toggle(Option.MOTION));
        if (Option.MOTION.get(1) != 0) range(Option.DURATION, R.string.LinkiTabDuration, 100, 600, m3 ? 500 : 320);
        check(R.string.LinkiTabHaptics, Option.HAPTICS.get(1) != 0, () -> toggle(Option.HAPTICS));
        TextSettingsCell reset = new TextSettingsCell(context);
        reset.setText(getString(R.string.LinkiTabReset), false);
        reset.getTextView().setTextColor(getThemedColor(Theme.key_text_RedRegular));
        reset.setOnClickListener(v -> {
            TabStyle.reset();
            config.getMainTabsHideTitles().setConfigBool(false);
            config.getMainTabsHideContacts().setConfigBool(false);
            config.getMainTabsHideCallsSettings().setConfigBool(false);
            config.getMainTabsHideProfile().setConfigBool(false);
            rebuild();
        });
        add(reset);
        if (AppearanceConfig.dividerStyle() == AppearanceConfig.DIVIDER_SEGMENTS) {
            styleRows();
        }
    }

    private static float rowAlpha(int slot, boolean[] visible) {
        return slot == 1 && !visible[1] && !visible[5] || slot == 3 && !visible[4] ? .5f : 1f;
    }

    private void styleRows() {
        styleRows(controls, getThemedColor(Theme.key_windowBackgroundWhite));
    }

    static void styleRows(LinearLayout controls, int fill) {
        int outer = dp(AppearanceConfig.sectionRadius());
        int inner = Math.min(outer, dp(8));
        for (int i = 0; i < controls.getChildCount(); i++) {
            View row = controls.getChildAt(i);
            if (row instanceof HeaderCell) continue;
            View next = controls.getChildAt(i + 1);
            boolean first = controls.getChildAt(i - 1) instanceof HeaderCell;
            boolean last = next == null || next instanceof HeaderCell;
            boolean slider = row instanceof SeekBarView;
            int top = first ? outer : slider ? 0 : inner;
            int bottom = last ? outer : next instanceof SeekBarView ? 0 : inner;
            row.setBackground(Theme.createRoundRectDrawable(top, bottom, fill));
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) row.getLayoutParams();
            lp.setMargins(dp(12), first || slider ? 0 : dp(2), dp(12), 0);
        }
    }

    private BlurredBackgroundDrawableViewFactory previewFactory(GlassSourceColor color) {
        android.graphics.drawable.Drawable wallpaper = Theme.getCachedWallpaperNonBlocking();
        if (android.os.Build.VERSION.SDK_INT < 31 || wallpaper == null || wallpaper.getConstantState() == null) {
            return new BlurredBackgroundDrawableViewFactory(color);
        }
        // Snapshot only the preview backdrop. Never include the bar in its own refraction source.
        android.widget.ImageView image = new android.widget.ImageView(stage.getContext());
        image.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        image.setImageDrawable(wallpaper.getConstantState().newDrawable(stage.getResources()).mutate());
        stage.addView(image, LayoutHelper.createFrame(MATCH_PARENT, MATCH_PARENT));
        org.telegram.utils.glass.source.GlassSourceRenderNode scene =
                new org.telegram.utils.glass.source.GlassSourceRenderNode(color);
        scene.setUnderSource(color);
        scene.setBlur(dp(3));
        image.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (r <= l || b <= t || !v.isHardwareAccelerated()) return;
            android.graphics.Canvas input = scene.beginRecording(r - l, b - t);
            try {
                v.draw(input);
            } finally {
                scene.endRecording();
            }
            preview.invalidate();
        });
        return new BlurredBackgroundDrawableViewFactory(scene, scene, color);
    }

    private void toggle(Option option) {
        option.set(1 - option.get(1));
    }

    private void header(int title) {
        HeaderCell header = new HeaderCell(controls.getContext());
        header.setText(getString(title));
        controls.addView(header, LayoutHelper.createLinear(MATCH_PARENT, WRAP_CONTENT));
    }

    private void add(View row) {
        row.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        controls.addView(row, LayoutHelper.createLinear(MATCH_PARENT, WRAP_CONTENT));
    }

    private void check(int title, boolean checked, Runnable change) {
        TextCheckCell row = new TextCheckCell(controls.getContext());
        row.setTextAndCheck(getString(title), checked, false);
        row.setOnClickListener(v -> {
            change.run();
            rebuild();
        });
        add(row);
    }

    private void range(Option option, int title, int min, int max, int fallback) {
        int initial = option.get(fallback);
        String unit = option == Option.TRANSPARENCY || option == Option.PILL_WIDTH || option == Option.PILL_HEIGHT ? "%"
                : option == Option.DURATION ? " " + getString(R.string.LinkiTabMs) : " dp";
        TextSettingsCell label = new TextSettingsCell(controls.getContext());
        String name = getString(title);
        label.setTextAndValue(name, initial + unit, false);
        add(label);
        SeekBarView slider = new SeekBarView(controls.getContext(), getResourceProvider());
        slider.setProgress((initial - min) / (float) (max - min));
        slider.setReportChanges(true);
        slider.setDelegate(new SeekBarView.SeekBarViewDelegate() {
            @Override public void onSeekBarDrag(boolean stop, float progress) {
                int value = min + Math.round((max - min) * progress);
                if (value != option.get(fallback)) {
                    option.set(value);
                    label.setTextAndValue(name, value + unit, false);
                    refresh();
                    changed();
                }
            }

            @Override public int getStepsCount() { return max - min + 1; }
            @Override public CharSequence getContentDescription() { return name + " " + option.get(fallback) + unit; }
        });
        slider.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        controls.addView(slider, LayoutHelper.createLinear(MATCH_PARENT, 40));
    }

    private void color(Option option, int title, int key) {
        TextSettingsCell row = new TextSettingsCell(controls.getContext());
        String name = getString(title);
        int current = option.get(getThemedColor(key));
        row.setTextAndValue(name, hex(current), false);
        add(row);
        LinearLayout host = new LinearLayout(controls.getContext());
        host.setVisibility(View.GONE);
        controls.addView(host, LayoutHelper.createLinear(MATCH_PARENT, WRAP_CONTENT));
        row.setOnClickListener(v -> {
            if (host.getChildCount() == 0) addPicker(host, row, name, option, current);
            host.setVisibility(host.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        });
    }

    private void addPicker(LinearLayout host, TextSettingsCell row, String name, Option option, int current) {
        ColorPicker picker = new ColorPicker(controls.getContext(), false, (color, index, done) -> {
            option.set(color | 0xff000000);
            row.setTextAndValue(name, hex(color), false);
            refresh();
            changed();
        });
        picker.setType(0, false, 1, 1, false, 0, false);
        picker.setColor(current, 0);
        picker.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        host.addView(picker, LayoutHelper.createLinear(MATCH_PARENT, 312));
    }

    private static String hex(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF);
    }

    private void changed() {
        // Clear covered fragments once. They read the final values when shown again.
        if (!cleared && getParentLayout() != null) {
            cleared = true;
            getParentLayout().rebuildAllFragmentViews(false, false);
        }
    }

    private void rebuild() {
        cleared = false;
        changed();
        build();
    }

    private void refresh() {
        MainTabsUiHelper.applyTabsLayoutStyle(preview, dp(328 + DialogsActivity.MAIN_TABS_MARGIN * 2));
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) preview.getLayoutParams();
        int width = MainTabsUiHelper.getTabsViewWidth();
        lp.width = width < 0 ? width : dp(width);
        lp.height = MainTabsUiHelper.getTabsViewHeight(0);
        preview.setLayoutParams(lp);
        stage.getLayoutParams().height = lp.height;
        stage.requestLayout();
        background.setRadius(MainTabsUiHelper.getBackgroundRadius());
        background.setPadding(MainTabsUiHelper.getBackgroundInset());
        background.setAlpha(TabStyle.alpha());
        for (GlassTabView tab : tabs) tab.applyNavigationStyle(MainTabsHelper.isMainTabsHideTitleStyle());
        preview.invalidate();
    }
}
