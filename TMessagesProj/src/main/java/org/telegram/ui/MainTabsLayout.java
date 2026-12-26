package org.telegram.ui;

import app.nimarkogram.messenger.appearance.MaterialYou;

import app.exteraless.motion.LinkiMotion.Key;
import app.exteraless.motion.LinkiMotion;
import app.exteraless.appearance.TabStyle;
import app.exteraless.appearance.TabStyle.Option;
import app.nimarkogram.messenger.appearance.HolidayDecorations;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.lerp;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Build;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewConfiguration;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.dynamicanimation.animation.FloatPropertyCompat;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;


import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedLinearLayout;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.glass.GlassTabView;
import org.telegram.ui.Components.glass.TabCapsuleLens;
import org.telegram.utils.glass.GlassEngine;

import app.exteraless.appearance.MainTabsUiHelper;


import me.vkryl.android.animator.ListAnimator;

import tw.nekomimi.nekogram.NekoConfig;
import xyz.nextalone.nagram.NaConfig;

@SuppressLint("ViewConstructor")
/** The tab bar's glass pill floats over the content: a menu's item lifted out of the content passes under it. */
public class MainTabsLayout extends AnimatedLinearLayout implements ItemOptions.ScrimOccluder {

    @Override
    public void getScrimOcclusions(Utilities.Callback<Path> shapes) {
        if (getBackground() instanceof BlurredBackgroundDrawable) shapes.run(((BlurredBackgroundDrawable) getBackground()).getPath());
    }


    public static final int BOTTOM_NAVIGATION_MODE_SHOW = 0;
    public static final int BOTTOM_NAVIGATION_MODE_HIDE = 1;
    public static final int BOTTOM_NAVIGATION_MODE_FLOATING = 2;

    private static final String KEY_BOTTOM_NAVIGATION_FLOATING = "OEAppearanceBottomNavigationFloating";

    private static Boolean bottomNavigationFloating;
    private static boolean bottomNavigationFloatingLoaded;

    public static int getBottomNavigationMode() {
        if (isBottomNavigationHidden()) {
            return BOTTOM_NAVIGATION_MODE_HIDE;
        }
        return isBottomNavigationFloating() ? BOTTOM_NAVIGATION_MODE_FLOATING : BOTTOM_NAVIGATION_MODE_SHOW;
    }

    public static void setBottomNavigationMode(int mode) {
        NaConfig.INSTANCE.getHideBottomNavigationBar().setConfigBool(mode == BOTTOM_NAVIGATION_MODE_HIDE);
        final boolean floating = mode == BOTTOM_NAVIGATION_MODE_FLOATING;
        bottomNavigationFloating = floating;
        bottomNavigationFloatingLoaded = true;
        final SharedPreferences preferences = getBottomNavigationPreferences();
        if (preferences != null) {
            preferences.edit().putBoolean(KEY_BOTTOM_NAVIGATION_FLOATING, floating).apply();
        }
    }

    public static boolean isBottomNavigationHidden() {
        return NaConfig.INSTANCE.getHideBottomNavigationBar().Bool();
    }

    public static boolean isBottomNavigationVisible() {
        return !isBottomNavigationHidden();
    }

    public static boolean isBottomNavigationFloating() {
        if (isBottomNavigationHidden()) {
            return false;
        }
        if (!bottomNavigationFloatingLoaded) {
            final SharedPreferences preferences = getBottomNavigationPreferences();
            if (preferences != null) {
                if (preferences.contains(KEY_BOTTOM_NAVIGATION_FLOATING)) {
                    bottomNavigationFloating = preferences.getBoolean(KEY_BOTTOM_NAVIGATION_FLOATING, false);
                }
                bottomNavigationFloatingLoaded = true;
            }
        }
        return Boolean.TRUE.equals(bottomNavigationFloating);
    }

    private static SharedPreferences getBottomNavigationPreferences() {
        return ApplicationLoader.applicationContext == null ? null : NekoConfig.getPreferences();
    }

    private final Theme.ResourcesProvider resourcesProvider;
    private final HolidayDecorations.Garland holidayGarland;

    public MainTabsLayout(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        holidayGarland = new HolidayDecorations.Garland(this);
    }

    private static final float[] PASS_TEXT_SIZES_DP = {12f, 12f, 10f};
    private static final int[] PASS_PADDINGS_DP = {16, 8, 4};

    private int maxWidthPx;
    private int spacing, measuredTabHeight;
    private boolean navigation;

    public void setNavigation(boolean navigation) {
        this.navigation = navigation;
    }

    private float textSize(int pass) {
        if (!navigation) return PASS_TEXT_SIZES_DP[pass];
        int requested = Option.LABEL.get(12);
        float available = measuredTabHeight /
                org.telegram.messenger.AndroidUtilities.density;
        return Math.max(8, Math.min(available > 0 ? available / 2.6f : requested,
                requested + PASS_TEXT_SIZES_DP[pass] - 12));
    }

    public void setMaxWidth(int maxWidthPx) {
        if (this.maxWidthPx != maxWidthPx) {
            this.maxWidthPx = maxWidthPx;
            requestLayout();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        final int height = MeasureSpec.getSize(heightMeasureSpec);
        final int tabHeight = height - getPaddingTop() - getPaddingBottom();
        if (navigation && MaterialYou.enabled()) {
            final boolean rail = getOrientation() == VERTICAL;
            int count = 0;
            for (int i = 0; i < getChildCount(); i++) if (isViewVisible(getChildAt(i))) count++;
            int room = Math.max(0, width - getPaddingLeft() - getPaddingRight());
            int itemHeight = rail ? dp(MainTabsUiHelper.getTabsViewHeightDp() + MainTabsUiHelper.RAIL_ITEM_SPACE) : tabHeight;
            int position = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View item = getChildAt(i);
                int itemWidth = rail ? room : room / Math.max(1, count);
                if (!rail && count > 0 && position < room % count) itemWidth++;
                if (isViewVisible(item)) position++;
                item.measure(MeasureSpec.makeMeasureSpec(itemWidth, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(Math.max(0, itemHeight), MeasureSpec.EXACTLY));
            }
            setMeasuredDimension(width, height);
            calculateTotalSizesAfterMeasure();
            return;
        }

        if (maxWidthPx > 0 && width > maxWidthPx) {
            width = maxWidthPx;
        }

        final boolean fillWidth = MainTabsUiHelper.isMaterial3NavigationBar() || MainTabsUiHelper.isIosNavigationBar();
        measuredTabHeight = tabHeight;
        int count = 0;
        for (int i = 0; i < getChildCount(); i++) if (isViewVisible(getChildAt(i))) count++;
        int room = Math.max(0, width - getPaddingLeft() - getPaddingRight());
        spacing = !navigation ? 0 : Math.min(dp(Option.SPACE.get(0)), Math.max(0, (room - count * dp(44)) / Math.max(1, count - 1)));
        final int maxTotalWidthForTabs = room - spacing * Math.max(0, count - 1);
        final int minTotalWidthForTabs = fillWidth
                ? maxTotalWidthForTabs
                : Math.min(dp(320), maxTotalWidthForTabs);

        int chosenPass = PASS_TEXT_SIZES_DP.length - 1;
        float lastMeasuredTextSize = -1;
        for (int pass = 0; pass < PASS_TEXT_SIZES_DP.length; pass++) {
            if (textSize(pass) != lastMeasuredTextSize) {
                measureTabTexts(textSize(pass));
                lastMeasuredTextSize = textSize(pass);
            }
            final int padding = dp(PASS_PADDINGS_DP[pass]);
            float total = 0;
            for (int a = 0, N = getChildCount(); a < N; a++) {
                if (!isViewVisible(getChildAt(a))) continue;
                final float withMargin = tabsTextWidth[a] + padding * 2;
                total += withMargin;
            }
            final boolean fits = total <= maxTotalWidthForTabs;
            if (fits || pass == PASS_TEXT_SIZES_DP.length - 1) {
                chosenPass = pass;
                break;
            }
        }

        applyPassTextSize(chosenPass);

        final int tabPadding = dp(PASS_PADDINGS_DP[chosenPass]);
        final int maxTabTextWidthIfEq = (maxTotalWidthForTabs / Math.max(1, visibleChildCount)) - tabPadding * 2;

        float totalWidth = 0;
        int totalWeight = 0;
        for (int a = 0, N = getChildCount(); a < N; a++) {
            final View child = getChildAt(a);
            if (!isViewVisible(child)) {
                tabsTextWidth[a] = tabsTextWidthWithMargin[a] = 0;
                tabsWeight[a] = 0;
                continue;
            }

            tabsTextWidthWithMargin[a] = tabsTextWidth[a] + tabPadding * 2;
            tabsWeight[a] = tabsTextWidthWithMargin[a] > (maxTabTextWidthIfEq + tabPadding * 2) ? 0 : 1;

            totalWidth += tabsTextWidthWithMargin[a];
            totalWeight += tabsWeight[a];
        }

        if (totalWeight == 0) {
            for (int a = 0, N = getChildCount(); a < N; a++) {
                tabsWeight[a] = isViewVisible(getChildAt(a)) ? 1 : 0;
            }
            totalWeight = visibleChildCount;
        }

        if (totalWidth > maxTotalWidthForTabs) {
            final float m = maxTotalWidthForTabs / totalWidth;
            for (int a = 0, N = getChildCount(); a < N; a++) {
                tabsTextWidthWithMargin[a] *= m;
            }
        } else if (totalWidth < minTotalWidthForTabs) {
            final float growW = minTotalWidthForTabs - totalWidth;
            final float growP = growW / totalWeight;

            for (int a = 0, N = getChildCount(); a < N; a++) {
                tabsTextWidthWithMargin[a] += growP * tabsWeight[a];
            }
        }

        if (MainTabsUiHelper.isMaterial3NavigationBar() && visibleChildCount > 0) {
            final float share = (float) maxTotalWidthForTabs / visibleChildCount;
            boolean fitsEqually = true;
            for (int a = 0, N = getChildCount(); a < N; a++) {
                if (isViewVisible(getChildAt(a)) && tabsTextWidth[a] + tabPadding * 2 > share) {
                    fitsEqually = false;
                    break;
                }
            }
            if (fitsEqually) {
                for (int a = 0, N = getChildCount(); a < N; a++) {
                    if (isViewVisible(getChildAt(a))) {
                        tabsTextWidthWithMargin[a] = share;
                    }
                }
            }
        }

        int l = 0;
        for (int a = 0, N = getChildCount(); a < N; a++) {
            if (!isViewVisible(getChildAt(a))) {
                continue;
            }

            tabsWidth[a] = Math.round(tabsTextWidthWithMargin[a]);
            tabsLeftPos[a] = l;
            l += tabsWidth[a];
        }
        setMeasuredDimension(l + spacing * Math.max(0, count - 1) + getPaddingLeft() + getPaddingRight(), height);
        for (int a = 0, N = getChildCount(); a < N; a++) {
            final View child = getChildAt(a);
            child.measure(
                MeasureSpec.makeMeasureSpec(tabsWidth[a], MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(tabHeight, MeasureSpec.EXACTLY));
        }

        calculateTotalSizesAfterMeasure();
    }

    public interface Tab {
        float measureTextWidth();
        default float measureTextWidth(float textSizeDp) { return measureTextWidth(); }
        default void setTextSizeDp(float textSizeDp) {}
    }



    // fills tabsTextWidth[] and return visible child count;

    private float[] tabsTextWidth;
    private float[] tabsTextWidthWithMargin;
    private int[] tabsWeight;
    private int[] tabsWidth;

    private int[] tabsLeftPos;


    private int visibleChildCount;
    private int biggestTabTextWidth;

    private void measureTabTexts(float textSizeDp) {
        final int childCount = getChildCount();
        if (tabsTextWidth == null || tabsTextWidth.length < childCount) {
            tabsTextWidth = new float[childCount];
            tabsTextWidthWithMargin = new float[childCount];
            tabsWeight = new int[childCount];
            tabsLeftPos = new int[childCount];
            tabsWidth = new int[childCount];
        }

        float maxTabWidthF = 0;
        int index = 0;

        for (int a = 0; a < childCount; a++) {
            final View child = getChildAt(a);
            if (!isViewVisible(child)) {
                tabsTextWidth[a] = -1;
                continue;
            }

            final float tabWidth;
            if (child instanceof MainTabsLayout.Tab) {
                tabWidth = ((MainTabsLayout.Tab) child).measureTextWidth(textSizeDp);
            } else {
                tabWidth = 0;
            }

            tabsTextWidth[a] = tabWidth;
            maxTabWidthF = Math.max(maxTabWidthF, tabWidth);
            index++;
        }

        biggestTabTextWidth = (int) Math.ceil(maxTabWidthF);
        visibleChildCount = index;
    }

    private void applyPassTextSize(int pass) {
        final float textSizeDp = textSize(pass);
        for (int a = 0, N = getChildCount(); a < N; a++) {
            final View child = getChildAt(a);
            if (child instanceof MainTabsLayout.Tab) {
                ((MainTabsLayout.Tab) child).setTextSizeDp(textSizeDp);
            }
        }
    }

    @Override
    protected void setChildVisibilityFactor(View view, float factor) {
        final float s = lerp(0.7f, 1f, factor);
        view.setAlpha(factor);
        view.setScaleX(s);
        view.setScaleY(s);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        checkVisualWidth();
    }

    @Override
    protected void onItemsChanged() {
        super.onItemsChanged();
        checkVisualWidth();
    }

    private void checkVisualWidth() {
        for (int a = 0, N = getEntriesCount(); a < N; a++) {
            final ListAnimator.Entry<Holder> entry = getEntry(a);
            if (navigation && MaterialYou.enabled()) {
                if (getOrientation() == VERTICAL) entry.item.view.setTranslationX(0);
                else entry.item.view.setTranslationY(0);
            }
            if (spacing != 0) {
                entry.item.view.setTranslationX(getPaddingLeft() + entry.getRectF().left
                        + spacing * a - entry.item.view.getLeft());
            }
            final float width = entry.getRectF().width();
            ((GlassTabView) entry.item.view).setVisualWidth(width);
        }
    }








    public void setTabSelected(View tab, boolean animated) {
        for (int i = 0; i < getChildCount(); i++) {
            if (getChildAt(i) instanceof GlassTabView) {
                ((GlassTabView) getChildAt(i)).setSelected(getChildAt(i) == tab, animated);
            }
        }
        onTabSelectionChanged(animated);
    }

    private View findSelectedTab() {
        if (getOrientation() == VERTICAL) return null;
        for (int a = 0, N = getChildCount(); a < N; a++) {
            final View child = getChildAt(a);
            if (isAvailableTab(child)) {
                if (((GlassTabView) child).isTabSelected()) {
                    return child;
                }
            }
        }
        return null;
    }

    private boolean drawCustomSelector;
    private void setSkipDrawSelector(boolean skipDrawSelector) {
        drawCustomSelector = skipDrawSelector;
        if (drawCustomSelector) {
            var palette = MainTabsUiHelper.palette(resourcesProvider);
            selectorPaint.setColor(navigation && palette != null
                    ? palette.color(app.nimarkogram.messenger.appearance.ClientTheme.SURFACE_SELECTED)
                    : Theme.multAlpha(Option.ACTIVE.get(Theme.getColor(Theme.key_glass_tabSelected, resourcesProvider)), 0.09f));
        }
        for (int a = 0, N = getChildCount(); a < N; a++) {
            final View child = getChildAt(a);
            if (child instanceof GlassTabView) {
                ((GlassTabView) child).setSkipDrawSelector(skipDrawSelector);
            }
        }
        invalidate();
    }







    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        final boolean canLift = (drawCustomSelector || capsuleLens == null)
                && canvas.isHardwareAccelerated() && canLiftSelector();
        if (drawCustomSelector) {
            final float x = capsuleX;
            final float width = getInterpolatedWidthByX(x);
            final int height = getHeight() - getPaddingTop() - getPaddingBottom();
            if (MainTabsUiHelper.isMaterial3NavigationBar()) {
                MainTabsUiHelper.setMainTabSelectedIndicatorBounds(selectorRect, width, height);
                selectorRect.offset(x - width / 2f, getPaddingTop());
            } else {
                selectorRect.set(x - width / 2f, (getHeight() - height) / 2f,
                        x + width / 2f, (getHeight() + height) / 2f);
            }

            if (LinkiMotion.active(Key.GLASS) && capsuleOrigin != null) {
                float offset = Math.signum(capsuleVelocity)*selectorRect.width()*capsuleStretch*.32f;
                selectorRect.offset(offset,0f);
            }
            final float corner = navigation ? TabStyle.shape(selectorRect) : Math.min(selectorRect.width(), selectorRect.height()) / 2f;
            final float lift = Math.max(0f, Math.min(1f, capsuleLift));
            final boolean lifted = canLift && lift > 0.01f && !selectorRect.isEmpty() && capsuleLens.draw(
                    canvas, (BlurredBackgroundDrawable) getBackground(), selectorRect,
                    selectorRect.width() * (1f + capsuleStretch) + dp(8) * lift,
                    selectorRect.height() * (1f - 0.48f * capsuleStretch) + dp(8) * lift, lift,
                    (Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider) & 0x00FFFFFF) | 0x60000000);
            if (!lifted || lift < 0.25f) {
                final int alpha = selectorPaint.getAlpha();
                if (lifted) {
                    selectorPaint.setAlpha(Math.round(alpha * (1f - lift * 4f)));
                }
                final float radius = LinkiMotion.active(Key.GLASS)
                        ? corner * (1f - .35f * capsuleStretch) : corner;
                canvas.drawRoundRect(selectorRect, radius, radius, selectorPaint);
                selectorPaint.setAlpha(alpha);
            }
            if (!lifted && capsuleSceneDrawn) {
                capsuleLens.clearScene();
            }
            capsuleSceneDrawn = lifted;
        } else if (capsuleSceneDrawn) {
            capsuleLens.clearScene();
            capsuleSceneDrawn = false;
        }

        super.dispatchDraw(canvas);
        if (!MaterialYou.enabled()) holidayGarland.draw(canvas, resourcesProvider == null ? Theme.isCurrentThemeDark() : resourcesProvider.isDark());

        if (!MaterialYou.enabled() && drawTopDivider && MainTabsUiHelper.isMaterial3NavigationBar()) {
            dividerPaint.setColor(Theme.getDividerColor(resourcesProvider));
            canvas.drawLine(0, 1, getMeasuredWidth(), 1, dividerPaint);
        }
    }

    private TabCapsuleLens capsuleLens;
    private boolean capsuleSceneDrawn;
    private float capsuleX, capsuleLift, capsuleStretch;
    private float lastCapsuleX, capsuleVelocity;
    private long lastCapsuleTime;
    private final Runnable relaxCapsule = () -> {
        capsuleVelocity = 0f;
        setCapsuleStretch(0f);
    };

    private final SpringAnimation capsuleLiftAnimation = new SpringAnimation(this,
            new FloatPropertyCompat<MainTabsLayout>("capsuleLift") {
                @Override public float getValue(MainTabsLayout view) { return view.capsuleLift; }
                @Override public void setValue(MainTabsLayout view, float value) {
                    view.capsuleLift = value;
                    view.invalidate();
                }
            }).setSpring(new SpringForce(0f).setStiffness(500f).setDampingRatio(0.8f));

    private final SpringAnimation capsuleStretchAnimation = new SpringAnimation(this,
            new FloatPropertyCompat<MainTabsLayout>("capsuleStretch") {
                @Override public float getValue(MainTabsLayout view) { return view.capsuleStretch; }
                @Override public void setValue(MainTabsLayout view, float value) {
                    view.capsuleStretch = value;
                    view.invalidate();
                }
            }).setSpring(new SpringForce(0f).setStiffness(420f).setDampingRatio(0.65f));

    private boolean canLiftSelector() {
        if (Build.VERSION.SDK_INT < 33 || !GlassEngine.getCurrentGlassSettings().isLiquidGlassEnabled
                || !(getBackground() instanceof BlurredBackgroundDrawable)) {
            return false;
        }
        if (capsuleLens == null) {
            capsuleLens = new TabCapsuleLens();
        }
        return capsuleLens.isReady();
    }

    private void tuneCapsule() {
        tune(capsulePositionAnimation,440f,.82f);
        tune(capsuleLiftAnimation,500f,.8f);
        tune(capsuleStretchAnimation,420f,.65f);
    }

    private void tune(SpringAnimation animation, float stiffness, float ratio) {
        animation.getSpring().setStiffness(LinkiMotion.stiffness(Key.GLASS,stiffness))
                .setDampingRatio(LinkiMotion.ratio(Key.GLASS,ratio));
    }

    private void setCapsuleLift(float value) {
        tuneCapsule();
        if (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled()) {
            capsuleLiftAnimation.animateToFinalPosition(value);
        } else {
            capsuleLiftAnimation.cancel();
            capsuleLift = value;
            invalidate();
        }
    }

    private void setCapsuleStretch(float value) {
        if (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled()) {
            capsuleStretchAnimation.animateToFinalPosition(value);
        } else {
            capsuleStretchAnimation.cancel();
            capsuleStretch = 0f;
            invalidate();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        resetCapsuleTouch();
        swallowCapsuleTouch = false;
        removeCallbacks(relaxCapsule);
        capsulePositionAnimation.cancel();
        capsuleLiftAnimation.cancel();
        capsuleStretchAnimation.cancel();
        capsuleLift = capsuleStretch = 0f;
        capsuleSceneDrawn = false;
        if (capsuleLens != null) {
            capsuleLens.clearScene();
        }
        setSkipDrawSelector(false);
        lastSelected = null;
        super.onDetachedFromWindow();
    }

    private boolean drawTopDivider = true;

    public void setDrawTopDivider(boolean value) {
        if (drawTopDivider != value) {
            drawTopDivider = value;
            invalidate();
        }
    }

    final Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint selectorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.RectF selectorRect = new android.graphics.RectF();
    private final SpringAnimation capsulePositionAnimation = new SpringAnimation(this,
            new FloatPropertyCompat<MainTabsLayout>("capsuleX") {
                @Override public float getValue(MainTabsLayout view) { return view.capsuleX; }
                @Override public void setValue(MainTabsLayout view, float value) {
                    view.capsuleX = value;
                    view.invalidate();
                }
            }).setSpring(new SpringForce(0f).setStiffness(440f).setDampingRatio(0.82f));

    {
        capsulePositionAnimation.addEndListener((animation, canceled, value, velocity) -> finishCapsuleAnimation());
        capsuleLiftAnimation.addEndListener((animation, canceled, value, velocity) -> finishCapsuleAnimation());
        capsuleStretchAnimation.addEndListener((animation, canceled, value, velocity) -> finishCapsuleAnimation());
    }

    private View capsuleOrigin;
    private int capsulePointer = -1;
    private long capsuleDownTime;
    private float downX, downY, grabOffset;
    private boolean capsuleDragged, swallowCapsuleTouch;
    private final Runnable liftCapsule = this::beginCapsuleDrag;

    private boolean isAvailableTab(View tab) {
        return tab instanceof GlassTabView && tab.getParent() == this && tab.isEnabled() && tab.isClickable()
                && tab.getVisibility() == View.VISIBLE && isViewVisible(tab);
    }

    private void beginCapsuleDrag() {
        if (capsulePointer < 0 || !isAvailableTab(capsuleOrigin) || findSelectedTab() != capsuleOrigin) {
            return;
        }
        removeCallbacks(liftCapsule);
        swallowCapsuleTouch = true;
        final MotionEvent cancel = MotionEvent.obtain(capsuleDownTime, SystemClock.uptimeMillis(),
                MotionEvent.ACTION_CANCEL, downX, downY, 0);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();

        if (!drawCustomSelector) {
            capsuleX = getCenterX(capsuleOrigin);
        }
        capsulePositionAnimation.cancel();
        grabOffset = capsuleX - downX;
        lastCapsuleX = capsuleX;
        lastCapsuleTime = SystemClock.uptimeMillis();
        capsuleVelocity = 0f;
        capsuleDragged = false;
        setSkipDrawSelector(true);
        setCapsuleLift(1f);
    }

    private void moveCapsule(float x, long time) {
        capsuleX = clampXToChildrenCenters(x + grabOffset);
        final long elapsed = Math.max(1L, time - lastCapsuleTime);
        final float speed = (capsuleX - lastCapsuleX) * 1000f / elapsed;
        capsuleVelocity += Math.min(1f, elapsed / 40f) * (speed - capsuleVelocity);
        setCapsuleStretch(Math.min(0.15f, Math.abs(capsuleVelocity) / dp(6000))
                * (LinkiMotion.active(Key.GLASS) ? LinkiMotion.stretch() : 1f));
        lastCapsuleX = capsuleX;
        lastCapsuleTime = time;
        removeCallbacks(relaxCapsule);
        postDelayed(relaxCapsule, 75);
        invalidate();
    }

    private void releaseCapsule(boolean commit) {
        final View origin = capsuleOrigin;
        final boolean showMenu = commit && !capsuleDragged && isAvailableTab(origin);
        final View target = commit && capsuleDragged ? findNearestVisibleChildByX(capsuleX) : null;
        final float velocity = capsuleVelocity;
        resetCapsuleTouch();
        removeCallbacks(relaxCapsule);
        if (target != null && target != origin) {
            target.performClick();
        }
        // The pager may reject a click while another transition owns navigation.
        final View selected = findSelectedTab();
        if (selected != null && (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled())) {
            final float center = getCenterX(selected);
            if (!capsulePositionAnimation.isRunning()) {
                final float towardTab = Math.signum(center - capsuleX);
                capsulePositionAnimation.setStartVelocity(commit
                        ? towardTab * Math.min(dp(1200), Math.max(0f, velocity * towardTab)) : 0f);
            }
            capsulePositionAnimation.animateToFinalPosition(center);
        } else if (selected != null) {
            capsuleX = getCenterX(selected);
        }
        setCapsuleLift(0f);
        setCapsuleStretch(0f);
        finishCapsuleAnimation();
        if (showMenu) {
            origin.performLongClick();
        }
    }

    private View lastSelected;

    void onTabSelectionChanged(boolean animated) {
        View next = findSelectedTab();
        View old = lastSelected;
        lastSelected = next;
        if (animated && Option.MOTION.get(1) != 0 && LinkiMotion.active(Key.GLASS)
                && old != next && old != null && next != null && isAvailableTab(old) && isAvailableTab(next)
                && !drawCustomSelector && capsuleOrigin == null && !swallowCapsuleTouch && isLaidOut()
                && canLiftSelector() && isHardwareAccelerated()) {
            tuneCapsule();
            capsuleX = getCenterX(old);
            setSkipDrawSelector(true);
            capsuleLift = .65f;
            capsuleStretch = .12f * LinkiMotion.stretch();
            setCapsuleLift(0);
            setCapsuleStretch(0);
        }
        if (drawCustomSelector && capsuleOrigin == null && !swallowCapsuleTouch) {
            final View selected = findSelectedTab();
            if (selected != null) {
                if (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled()) {
                    capsulePositionAnimation.animateToFinalPosition(getCenterX(selected));
                } else {
                    capsulePositionAnimation.cancel();
                    capsuleX = getCenterX(selected);
                    invalidate();
                }
            }
        }
    }

    private void finishCapsuleAnimation() {
        if (drawCustomSelector && capsuleOrigin == null
                && !capsuleLiftAnimation.isRunning() && capsuleLift <= 0.01f
                && !capsuleStretchAnimation.isRunning() && !capsulePositionAnimation.isRunning()) {
            setSkipDrawSelector(false);
        }
    }

    private void resetCapsuleTouch() {
        removeCallbacks(liftCapsule);
        if (capsuleOrigin != null && getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(false);
        }
        capsuleOrigin = null;
        capsulePointer = -1;
        capsuleVelocity = 0f;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        final int action = event.getActionMasked();
        final boolean end = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL;
        final int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        if (action == MotionEvent.ACTION_DOWN) {
            resetCapsuleTouch();
            swallowCapsuleTouch = false;
            final View tab = findSelectedTab();
            final float x = event.getX();
            final float y = event.getY();
            if (isAvailableTab(tab)
                    && x >= tab.getX() && x < tab.getX() + tab.getWidth()
                    && y >= tab.getY() && y < tab.getY() + tab.getHeight()) {
                capsuleOrigin = tab;
                capsulePointer = event.getPointerId(0);
                capsuleDownTime = event.getDownTime();
                downX = x;
                downY = y;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                postDelayed(liftCapsule, ViewConfiguration.getLongPressTimeout() * 3L / 4L);
            }
        }

        if (capsulePointer >= 0) {
            final int pointer = event.findPointerIndex(capsulePointer);
            final boolean cancel = action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_DOWN
                    || action == MotionEvent.ACTION_POINTER_UP || pointer < 0 || !isAvailableTab(capsuleOrigin);
            if (cancel || end) {
                if (swallowCapsuleTouch) {
                    final boolean commit = !cancel && event.getY(pointer) >= -slop && event.getY(pointer) <= getHeight() + slop;
                    if (commit && capsuleDragged) {
                        moveCapsule(event.getX(pointer), event.getEventTime());
                    }
                    releaseCapsule(commit);
                } else {
                    resetCapsuleTouch();
                }
            } else if (action == MotionEvent.ACTION_MOVE) {
                final float x = event.getX(pointer);
                final float y = event.getY(pointer);
                final float dx = Math.abs(x - downX);
                final float dy = Math.abs(y - downY);
                if (!swallowCapsuleTouch && dx > slop && dx > dy) {
                    beginCapsuleDrag();
                }
                if (swallowCapsuleTouch) {
                    capsuleDragged |= dx > slop || dy > slop;
                    moveCapsule(x, event.getEventTime());
                } else if (dx > slop || dy > slop) {
                    resetCapsuleTouch();
                }
            }
        }

        final boolean captured = swallowCapsuleTouch;
        if (end) {
            swallowCapsuleTouch = false;
        }
        final boolean handled = captured || super.dispatchTouchEvent(event) || capsuleOrigin != null;
        if (handled && getBackground() instanceof BlurredBackgroundDrawable && getWidth() > 0) {
            final BlurredBackgroundDrawable glass = (BlurredBackgroundDrawable) getBackground();
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE || end
                    || action == MotionEvent.ACTION_POINTER_DOWN) {
                glass.setGlassLightPosition(event.getX() / getWidth(),
                        end || action == MotionEvent.ACTION_POINTER_DOWN ? 0f : 1f);
            }
        }
        return handled;
    }

    private float clampXToChildrenCenters(float x) {

        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        boolean found = false;

        for (int i = 0; i < getChildCount(); i++) {
            View view = getChildAt(i);
            if (!isAvailableTab(view)) {
                continue;
            }

            float centerX = view.getX() + view.getWidth() * 0.5f;

            if (centerX < min) min = centerX;
            if (centerX > max) max = centerX;

            found = true;
        }

        if (!found) {
            return x;
        }

        if (x < min) return min;
        if (x > max) return max;
        return x;
    }

    @Nullable
    private View findNearestVisibleChildByX(float x) {

        View nearest = null;
        float nearestDistance = Float.MAX_VALUE;

        for (int i = 0; i < getChildCount(); i++) {
            View view = getChildAt(i);
            if (!isAvailableTab(view)) {
                continue;
            }

            float centerX = view.getX() + view.getWidth() * 0.5f;
            float distance = Math.abs(centerX - x);

            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = view;
            }
        }

        return nearest;
    }

    private float getInterpolatedWidthByX(float x) {

        View left = null;
        View right = null;

        for (int i = 0; i < getChildCount(); i++) {
            View view = getChildAt(i);
            if (!isAvailableTab(view)) {
                continue;
            }

            float centerX = view.getX() + view.getWidth() * 0.5f;

            if (centerX <= x && (left == null || centerX > getCenterX(left))) {
                left = view;
            }

            if (centerX >= x && (right == null || centerX < getCenterX(right))) {
                right = view;
            }
        }

        if (left == null && right == null) {
            return 0f;
        }

        if (left == null) {
            return right.getWidth();
        }

        if (right == null) {
            return left.getWidth();
        }

        float leftX = getCenterX(left);
        float rightX = getCenterX(right);

        if (left == right || leftX == rightX) {
            return left.getWidth();
        }

        float ratio = (x - leftX) / (rightX - leftX);
        return lerp(left.getWidth(), right.getWidth(), ratio);
    }

    private static float getCenterX(View v) {
        return v.getX() + v.getWidth() * 0.5f;
    }
}
