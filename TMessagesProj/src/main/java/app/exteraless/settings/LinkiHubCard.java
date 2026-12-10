/**
 * This file is part of LinkiGram for Android.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * LinkiGram modifications:
 * Copyright Ettacent, 2026.
 */

package app.exteraless.settings;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.IconBackgroundColors;
import org.telegram.ui.Components.LayoutHelper;

import app.nimarkogram.messenger.appearance.SettingsIconColors;

/** A settings shortcut with a themed icon, title and description. */
final class LinkiHubCard extends LinearLayout {

    private final Theme.ResourcesProvider resources;
    private final FrameLayout iconLayout;
    private final ImageView iconView;
    private final TextView titleView;
    private final TextView subtitleView;
    private final int iconTop;
    private final int iconBottom;

    LinkiHubCard(Context context, Theme.ResourcesProvider resources, IconBackgroundColors colors) {
        super(context);
        this.resources = resources;
        this.iconTop = colors.top;
        this.iconBottom = colors.bottom;

        setOrientation(VERTICAL);
        setMinimumHeight(AndroidUtilities.dp(130));
        setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(15), AndroidUtilities.dp(16), AndroidUtilities.dp(15));
        setBackground(cardBackground(resources));

        iconLayout = new FrameLayout(context);
        iconView = new ImageView(context);
        iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iconLayout.addView(iconView, LayoutHelper.createFrame(24, 24, Gravity.CENTER));
        addView(iconLayout, LayoutHelper.createLinear(40, 40));

        titleView = new TextView(context);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        titleView.setTypeface(AndroidUtilities.getTypeface("fonts/rmedium.ttf"));
        titleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resources));
        titleView.setMaxLines(2);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 10, 0, 0));

        subtitleView = new TextView(context);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resources));
        subtitleView.setMaxLines(3);
        subtitleView.setEllipsize(TextUtils.TruncateAt.END);
        subtitleView.setMinLines(2);
        addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));
    }

    public void setContent(int icon, CharSequence title, CharSequence subtitle) {
        applyIconStyle(icon);
        titleView.setText(title);
        subtitleView.setText(subtitle);
    }

    private void applyIconStyle(int icon) {
        SettingsIconColors.Palette palette = SettingsIconColors.resolve(iconTop, iconBottom, resources);
        GradientDrawable plate = new GradientDrawable();
        plate.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
        plate.setColors(new int[]{palette.top, palette.bottom});
        plate.setCornerRadius(AndroidUtilities.dp(13));
        iconLayout.setBackground(plate);
        iconView.setImageResource(icon);
        iconView.setColorFilter(new PorterDuffColorFilter(palette.glyph, PorterDuff.Mode.SRC_IN));
    }

    private RippleDrawable cardBackground(Theme.ResourcesProvider resources) {
        final float radius = AndroidUtilities.dp(22);
        GradientDrawable fill = new GradientDrawable();
        fill.setCornerRadius(radius);
        fill.setColor(Theme.getColor(Theme.key_windowBackgroundWhite, resources));
        fill.setStroke(AndroidUtilities.dp(1), Theme.isCurrentThemeDark() ? 0x20FFFFFF : 0x14000000);
        GradientDrawable mask = new GradientDrawable();
        mask.setCornerRadius(radius);
        mask.setColor(Color.WHITE);
        final int ripple = Theme.isCurrentThemeDark() ? 0x22FFFFFF : 0x18000000;
        return new RippleDrawable(ColorStateList.valueOf(ripple), fill, mask);
    }
}
