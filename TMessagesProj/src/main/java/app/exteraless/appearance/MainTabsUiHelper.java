package app.exteraless.appearance;

import app.nimarkogram.messenger.appearance.MaterialYou;
import app.nimarkogram.messenger.appearance.ClientTheme;

import android.graphics.RectF;
import app.exteraless.appearance.TabStyle.Option;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import me.vkryl.android.animator.BoolAnimator;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProviderBuilder;
import org.telegram.ui.MainTabsLayout;

import tw.nekomimi.nekogram.helpers.MainTabsHelper;

/**
 * Material 3 для нижней панели вкладок.
 *
 * Размеры не-M3 варианта берутся из MainTabsHelper (в NagramX есть компактный режим
 * без подписей), поэтому «старая» ветка возвращает текущие значения форка, а не
 * зашитые 72/28/7.666 — при выключенном флаге поведение остаётся прежним.
 */
public final class MainTabsUiHelper {

    // MDC Widget.Material3Expressive.BottomNavigationView and NavigationRailView.
    public static final int RAIL_WIDTH = 96;
    public static final int RAIL_TOP_SPACE = 44;
    public static final int RAIL_ITEM_SPACE = 4;
    public static final int BAR_HEIGHT = 64;
    public static final int INDICATOR_HEIGHT = 32;
    public static final int INDICATOR_WIDTH = 56;
    public static final int LABEL_TOP = 42;

    public static ClientTheme.Palette palette(Theme.ResourcesProvider provider) {
        return ClientTheme.materialPalette(provider == null ? Theme.isCurrentThemeDark() : provider.isDark());
    }

    public static int navigationSurface(Theme.ResourcesProvider provider, boolean rail) {
        ClientTheme.Palette palette = palette(provider);
        return palette == null ? Theme.getColor(Theme.key_windowBackgroundWhite, provider)
                : palette.color(rail ? ClientTheme.BACKGROUND : ClientTheme.SURFACE_CONTAINER);
    }

    private MainTabsUiHelper() {
    }

    public static boolean isMaterial3NavigationBar() {
        return MaterialYou.enabled() || AppearanceConfig.newNavigationBarStyle() && !MainTabsLayout.isBottomNavigationFloating();
    }

    /**
     * Панель как в Telegram iOS: капсула почти во всю ширину экрана, 60dp высотой,
     * вкладки растянуты по ширине. Это та же не-M3 ветка, только шире и выше,
     * поэтому все размеры считаются через MainTabsHelper. M3 приоритетнее.
     */
    public static boolean isIosNavigationBar() {
        return AppearanceConfig.iosNavigationBarStyle() && !isMaterial3NavigationBar();
    }

    /** В iOS-стиле обёртка добавляет к системным инсетам ещё 8dp по бокам — вместе с подложкой выходит 16dp. */
    private static int getWrapperSideInset() {
        return isIosNavigationBar() ? AndroidUtilities.dp(8) : 0;
    }

    /** M3 — 64dp, иначе высота из MainTabsHelper. */
    public static int getTabsViewHeightDp() {
        if (MaterialYou.enabled()) {
            int line = (int) Math.ceil(MaterialYou.Type.LABEL_MEDIUM.linePx() / AndroidUtilities.density);
            return BAR_HEIGHT + Math.max(0, line - MaterialYou.Type.LABEL_MEDIUM.lineSp);
        }
        return isMaterial3NavigationBar() ? Option.HEIGHT.get(64) + 2 * Option.OUTER.get(0) : MainTabsHelper.getMainTabsHeightWithMargins();
    }

    /** M3 — dp(64) плюс системный отступ снизу, иначе высота из MainTabsHelper. */
    public static int getTabsViewHeight(int bottomInset) {
        return isMaterial3NavigationBar()
                ? AndroidUtilities.dp(getTabsViewHeightDp()) + bottomInset
                : AndroidUtilities.dp(MainTabsHelper.getMainTabsHeightWithMargins());
    }

    /** В iOS-стиле капсула на 4dp выше, но таб внутри остаётся 48dp — лишнее уходит в паддинг. */
    public static int getTabsInnerPaddingVertical() {
        if (MaterialYou.enabled()) return 0;
        boolean m3 = isMaterial3NavigationBar();
        int outer = m3 ? Option.OUTER.get(0) : MainTabsHelper.getMainTabsMargin();
        int inner = Option.INNER.get(m3 ? 0 : isIosNavigationBar() ? 6 : 4);
        int height = m3 ? Option.HEIGHT.get(64) : MainTabsHelper.getMainTabsHeight();
        return AndroidUtilities.dp(outer + Math.min(inner, Math.max(0, (height - 28) / 2)));
    }

    public static int getTabsInnerPaddingHorizontal() {
        if (MaterialYou.enabled()) return 0;
        return AndroidUtilities.dp(isMaterial3NavigationBar() ? Option.OUTER.get(0) + Option.INNER.get(0) : MainTabsHelper.getMainTabsMargin() + Option.INNER.get(4));
    }

    /** В M3 подложка без отступа от краёв. */
    public static int getBackgroundInset() {
        if (MaterialYou.enabled()) return 0;
        return AndroidUtilities.dp(isMaterial3NavigationBar() ? Option.OUTER.get(0) : Math.max(0f, MainTabsHelper.getMainTabsMargin() - 0.334f));
    }

    /** В M3 подложка прямоугольная, иначе скругление в половину высоты. */
    public static float getBackgroundRadius() {
        if (MaterialYou.enabled()) return 0;
        return AndroidUtilities.dp(Option.RADIUS.get(isMaterial3NavigationBar() ? 0 : MainTabsHelper.getMainTabsHeight() / 2));
    }

    /** В M3 и iOS-стиле панель растянута на всю ширину. */
    public static int getTabsViewWidth() {
        return isMaterial3NavigationBar() || isIosNavigationBar() ? LayoutHelper.MATCH_PARENT : MainTabsHelper.getTabsViewWidth();
    }

    /** Сдвиг кнопки «написать» над панелью: в M3 всегда 64. */
    public static int getTabsFabOffsetDp() {
        if (MaterialYou.enabled()) return getTabsViewHeightDp();
        return isMaterial3NavigationBar() ? Option.HEIGHT.get(64) + 2 * Option.OUTER.get(0) : MainTabsHelper.getMainTabsHeight() + MainTabsHelper.getMainTabsMargin();
    }

    /** В M3 и iOS-стиле панель во всю ширину (в M3 ещё и без внутренних отступов). */
    public static void applyTabsLayoutStyle(MainTabsLayout layout, int legacyMaxWidthPx) {
        final int paddingH = getTabsInnerPaddingHorizontal();
        final int paddingV = getTabsInnerPaddingVertical();
        layout.setPadding(paddingH, paddingV, paddingH, paddingV);
        layout.setMaxWidth(isMaterial3NavigationBar() || isIosNavigationBar() ? 0 : legacyMaxWidthPx);
    }

    /**
     * В M3 нижний системный отступ уходит внутрь панели, а обёртка его не держит.
     * Левый и правый инсеты несёт обёртка, поэтому переданы отдельно.
     */
    public static void applyTabsBottomInset(MainTabsLayout layout, View wrapper, int bottomInset, int leftInset, int rightInset) {
        applyTabsBottomInset(layout, bottomInset);
        final int side = getWrapperSideInset();
        wrapper.setPadding(leftInset + side, 0, rightInset + side, isMaterial3NavigationBar() ? 0 : bottomInset);
    }

    public static void applyTabsBottomInset(MainTabsLayout layout, int bottomInset) {
        final int height = getTabsViewHeight(bottomInset);
        final ViewGroup.LayoutParams lp = layout.getLayoutParams();
        if (lp != null && lp.height != height) {
            lp.height = height;
            layout.setLayoutParams(lp);
        }
        final int paddingBottom = getTabsInnerPaddingVertical() + (isMaterial3NavigationBar() ? bottomInset : 0);
        if (layout.getPaddingBottom() != paddingBottom) {
            layout.setPadding(layout.getPaddingLeft(), layout.getPaddingTop(), layout.getPaddingRight(), paddingBottom);
        }
    }

    /** В M3 обводки у панели нет; значения не-M3 ветки — те же, что в mainTabs. */
    public static BlurredBackgroundProviderBuilder applyBackgroundStroke(BlurredBackgroundProviderBuilder builder) {
        if (isMaterial3NavigationBar()) {
            return builder
                    .setStrokeColorTop(0, 0)
                    .setStrokeColorBottom(0, 0)
                    .setStrokeWidth(0, 0);
        }
        return builder
                .setStrokeColorTop(0x11000000, 0x06FFFFFF)
                .setStrokeColorBottom(0x20000000, 0x11FFFFFF)
                .setStrokeWidth(AndroidUtilities.dpf2(0.4f), AndroidUtilities.dpf2(0.4f));
    }

    public static void setBlurBounds(RectF rectF, View view, int bottomInset) {
        final int bottom;
        final int top;
        if (isMaterial3NavigationBar()) {
            bottom = view.getMeasuredHeight();
            top = bottom - AndroidUtilities.dp(getTabsViewHeightDp()) - bottomInset;
        } else {
            bottom = view.getMeasuredHeight() - bottomInset - AndroidUtilities.dp(MainTabsHelper.getMainTabsMargin());
            top = bottom - AndroidUtilities.dp(MainTabsHelper.getMainTabsHeight());
        }
        rectF.set(0, top, view.getMeasuredWidth(), bottom);
    }

    public static void setMainTabSelectedIndicatorBounds(RectF rectF, float width, int height) {
        final float w = Math.min(AndroidUtilities.dp(INDICATOR_WIDTH), Math.max(0, width - AndroidUtilities.dp(4) * 2));
        final float h = Math.min(AndroidUtilities.dp(INDICATOR_HEIGHT), height);
        final float x = (width - w) / 2f;
        final float y = MainTabsHelper.isMainTabsHideTitleStyle()
                ? (height - h) / 2f
                : AndroidUtilities.dp(6);
        rectF.set(x, y, w + x, h + y);
    }

    public static int getMainTabSelectedIndicatorColor(int color, float factor) {
        return Theme.multAlpha(color, MaterialYou.enabled() ? factor : factor * 0.125f);
    }

    public static float getMaterial3MainTabIconTopDp() {
        return 10.0f;
    }

    public static float getMaterial3MainTabAvatarTopDp() {
        return getMaterial3MainTabIconTopDp() + 1.0f;
    }

    public static float getMainTabCounterCenterY(boolean material3, int height) {
        if (!material3) {
            return AndroidUtilities.dpf2(10.0f);
        }
        return MainTabsHelper.isMainTabsHideTitleStyle()
                ? height / 2f - AndroidUtilities.dpf2(6.0f)
                : AndroidUtilities.dp(getMaterial3MainTabIconTopDp() + 6.0f);
    }

    public static float getSelectedBackgroundScaleX(boolean material3, float factor) {
        return AndroidUtilities.lerp(material3 ? 0.4f : 0.6f, 1.0f, factor);
    }

    public static float getSelectedBackgroundScaleY(boolean material3, float factor) {
        return material3 ? 1.0f : getSelectedBackgroundScaleX(false, factor);
    }

    public static void applyMaterial3MainTabStyle(TextView textView, BoolAnimator animator) {
        if (MaterialYou.enabled()) {
            MaterialYou.Type.LABEL_MEDIUM.apply(textView);
            textView.setIncludeFontPadding(false);
            textView.setLayoutParams(LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                    android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL, 0, LABEL_TOP, 0, 0));
            return;
        }
        animator.setDuration(500L);
        animator.setInterpolator(CubicBezierInterpolator.Emphasized);
        textView.setIncludeFontPadding(false);
        textView.setLetterSpacing(0.04166667f);
        textView.setLayoutParams(LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 16.0f, 49, 0.0f, 42.0f, 0.0f, 0.0f));
    }

    public static void setMaterial3MainTabSelected(BoolAnimator selected, BoolAnimator background, boolean value, boolean animated) {
        selected.setValue(value, animated);
        background.setDuration(value ? 100L : 200L);
        background.setInterpolator(value ? CubicBezierInterpolator.Emphasized : CubicBezierInterpolator.EmphasizedAccelerate);
        background.setValue(value, animated);
    }

    public static Drawable createMainTabsScrimBackground(Theme.ResourcesProvider resourcesProvider, boolean circle) {
        final int color = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
        final ShapeDrawable drawable = circle
                ? Theme.createCircleDrawable(AndroidUtilities.dp(40), color)
                : Theme.createRoundRectDrawable(AndroidUtilities.dp(28), color);
        if (!MaterialYou.enabled()) drawable.getPaint().setShadowLayer(AndroidUtilities.dp(6), 0, AndroidUtilities.dp(1), Theme.multAlpha(0xFF000000, 0.15f));
        if (!isMaterial3NavigationBar()) {
            return drawable;
        }
        return new InsetDrawable(drawable, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(8), 0);
    }
}
