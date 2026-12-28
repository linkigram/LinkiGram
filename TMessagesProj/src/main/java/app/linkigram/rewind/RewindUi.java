package app.linkigram.rewind;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import com.google.android.material.button.MaterialButton;

import org.telegram.ui.ActionBar.Theme;

import app.nimarkogram.messenger.appearance.MaterialYou;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

final class RewindUi {
    private RewindUi() {}

    static TextView label(Context context, String value, int color, MaterialYou.Type type) {
        TextView view = new TextView(context);
        if (MaterialYou.enabled()) type.apply(view);
        else view.setTextSize(TypedValue.COMPLEX_UNIT_SP, type.sizeSp);
        view.setTextColor(color);
        view.setText(value);
        view.setGravity(Gravity.CENTER);
        return view;
    }

    static TextView button(Context context, int label, int fill, int text, View.OnClickListener action) {
        TextView view;
        if (MaterialYou.enabled()) {
            MaterialButton button = new MaterialButton(MaterialYou.themed(context, Theme.isCurrentThemeDark()));
            button.setCornerRadius(dp(26));
            button.setInsetTop(0);
            button.setInsetBottom(0);
            button.setBackgroundTintList(ColorStateList.valueOf(fill));
            button.setRippleColor(MaterialYou.stateLayer(text));
            MaterialYou.Type.LABEL_LARGE.apply(button);
            button.setAllCaps(false);
            button.setTextColor(text);
            button.setText(getString(label));
            view = button;
        } else {
            view = label(context, getString(label), text, MaterialYou.Type.BODY_LARGE);
            view.setTypeface(Typeface.DEFAULT_BOLD);
            view.setBackground(ripple(fill, text, 15));
        }
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(20), 0, dp(20), 0);
        view.setMinimumHeight(dp(48));
        view.setOnClickListener(action);
        return view;
    }

    static ImageView icon(Context context, int icon, int title, int tint, View.OnClickListener action) {
        ImageView view = new ImageView(context);
        view.setScaleType(ImageView.ScaleType.CENTER);
        view.setImageResource(icon);
        view.setColorFilter(tint);
        view.setContentDescription(getString(title));
        view.setBackground(ripple(Color.TRANSPARENT, tint, 24));
        view.setOnClickListener(action);
        return view;
    }

    private static RippleDrawable ripple(int fill, int tint, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(dp(radius));
        background.setColor(fill);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(radius));
        return new RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(tint, 40)), background, mask);
    }
}
