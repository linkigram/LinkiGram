package app.nimarkogram.messenger.appearance;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.widget.TextView;

import androidx.core.widget.TextViewCompat;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.SimpleTextView;
import org.telegram.ui.Components.AnimatedTextView;

import app.exteraless.motion.LinkiMotion;

/** Shared Material Components 1.14 tokens for Telegram's Canvas and View renderers. */
public final class MaterialYou {
    private MaterialYou() {}

    public static boolean enabled() {
        return ClientTheme.mode() == ClientTheme.Mode.YOU;
    }

    public static boolean motionEnabled() {
        return enabled() && LinkiMotion.active(LinkiMotion.Key.MICRO);
    }

    public static Context themed(Context context, boolean dark) {
        return new ContextThemeWrapper(context, dark
                ? com.google.android.material.R.style.Theme_Material3Expressive_Dark_NoActionBar
                : com.google.android.material.R.style.Theme_Material3Expressive_Light_NoActionBar);
    }

    public static final int TOUCH_TARGET = 48;
    public static final int LIST_SINGLE = 56;
    public static final int LIST_DOUBLE = 72;
    public static final int CORNER_XS = 4;
    public static final int CORNER_S = 8;
    public static final int CORNER_M = 12;
    public static final int CORNER_L = 16;
    public static final int CORNER_XL = 28;
    public static final int ELEVATION_1 = 1;
    public static final int ELEVATION_2 = 3;
    public static final int ELEVATION_3 = 6;
    public static final int ELEVATION_4 = 8;
    public static final int ELEVATION_5 = 12;

    public static ColorStateList stateLayer(int content) {
        return new ColorStateList(new int[][]{
                {-android.R.attr.state_enabled}, {android.R.attr.state_pressed},
                {android.R.attr.state_focused}, {android.R.attr.state_hovered}, {}
        }, new int[]{0, layer(content, .10f), layer(content, .10f), layer(content, .08f), 0});
    }

    private static int layer(int color, float opacity) {
        return (color & 0x00ffffff) | (Math.round(opacity * 255) << 24);
    }

    // TextAppearance.M3.Sys.Typescale in Material Components. Tracking is in em.
    public enum Type {
        BODY_LARGE(16, 24, 0.03125f, false),
        BODY_MEDIUM(14, 20, 0.01785714f, false),
        BODY_SMALL(12, 16, 0.03333333f, false),
        DISPLAY_LARGE(57, 64, -0.00438596f, false),
        DISPLAY_MEDIUM(45, 52, 0f, false),
        DISPLAY_SMALL(36, 44, 0f, false),
        HEADLINE_LARGE(32, 40, 0f, false),
        HEADLINE_MEDIUM(28, 36, 0f, false),
        HEADLINE_SMALL(24, 32, 0f, false),
        LABEL_LARGE(14, 20, 0.00714286f, true),
        LABEL_MEDIUM(12, 16, 0.04166667f, true),
        LABEL_SMALL(11, 16, 0.04545455f, true),
        TITLE_LARGE(22, 28, 0f, false),
        TITLE_MEDIUM(16, 24, 0.009375f, true),
        TITLE_SMALL(14, 20, 0.00714286f, true);

        public final int sizeSp, lineSp;
        public final float tracking;
        private final Typeface typeface;

        Type(int sizeSp, int lineSp, float tracking, boolean medium) {
            this.sizeSp = sizeSp;
            this.lineSp = lineSp;
            this.tracking = tracking;
            typeface = Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL);
        }

        public float sizePx() {
            return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp,
                    ApplicationLoader.applicationContext.getResources().getDisplayMetrics());
        }

        public int linePx() {
            return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, lineSp,
                    ApplicationLoader.applicationContext.getResources().getDisplayMetrics()));
        }

        public void apply(TextView view) {
            view.setTypeface(typeface);
            view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
            view.setLetterSpacing(tracking);
            TextViewCompat.setLineHeight(view, linePx());
        }

        public void apply(AnimatedTextView view) {
            view.setTypeface(typeface);
            view.setTextSize(sizePx());
        }

        public void apply(SimpleTextView view) {
            view.setTypeface(typeface);
            view.getTextPaint().setLetterSpacing(tracking);
            view.setTextSizePx(Math.round(sizePx()));
        }
    }

    // Motion.Material3.Spring.Expressive. Effects are critically damped for opacity and color.
    public enum Spring {
        FAST_SPATIAL(800, .6f), DEFAULT_SPATIAL(380, .8f), SLOW_SPATIAL(200, .8f),
        FAST_EFFECTS(3800, 1f), DEFAULT_EFFECTS(1600, 1f), SLOW_EFFECTS(800, 1f);

        public final float stiffness, damping;

        Spring(float stiffness, float damping) {
            this.stiffness = stiffness;
            this.damping = damping;
        }

        public SpringForce force(float target) {
            return new SpringForce(target).setStiffness(stiffness).setDampingRatio(damping);
        }
    }

    public static void reveal(View view) {
        if (!motionEnabled() || !LinkiMotion.active(LinkiMotion.Key.LIST)) return;
        view.setTranslationY(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 16,
                view.getResources().getDisplayMetrics()));
        view.setAlpha(0f);
        SpringAnimation move = new SpringAnimation(view, SpringAnimation.TRANSLATION_Y);
        move.setSpring(Spring.DEFAULT_SPATIAL.force(0f));
        SpringAnimation fade = new SpringAnimation(view, SpringAnimation.ALPHA);
        fade.setSpring(Spring.DEFAULT_EFFECTS.force(1f));
        fade.setMaxValue(1f);
        move.start();
        fade.start();
    }
}
