package app.exteraless.settings;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import app.exteraless.icons.IconPacksConfig;
import app.exteraless.icons.IconShapeHelper;

import org.telegram.messenger.BuildVars;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.Components.LayoutHelper;

/** App icon and version shown above the settings shortcuts. */
public class AboutHeaderCell extends LinearLayout {

    /** Цвет подложки иконки приложения, как R.color.ic_background в exteraGram. */
    public static final int LOGO_BACKGROUND = 0xFF3F3F3F;

    /** Путь формы логотипа. Считается один раз, сбрасывается при смене режима. */
    private static final int LOGO_SIZE = 48;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path backgroundPath = new Path();
    private final Path ornaments = new Path();
    private final TextView title;
    private final TextView version;
    private int fill, decoration;

    private Path shapePath;
    private final ImageView logo;

    private Path shapePath() {
        if (shapePath == null) {
            shapePath = IconShapeHelper.getFinalIconShapePath(LOGO_SIZE, LOGO_SIZE, 14);
        }
        return shapePath;
    }

    public AboutHeaderCell(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        setPadding(dp(16), dp(12), dp(16), dp(32));
        setWillNotDraw(false);

        logo = new ImageView(context) {
            @Override
            public void draw(Canvas canvas) {
                canvas.save();
                canvas.clipPath(shapePath());
                super.draw(canvas);
                canvas.restore();
            }
        };
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setBackgroundColor(LOGO_BACKGROUND);
        logo.setImageResource(R.drawable.linkigram_about_icon);
        logo.setOnLongClickListener(v -> {
            IconPacksConfig.toggleSystemIconShape();
            IconShapeHelper.invalidate();
            shapePath = null;
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS,
                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            v.invalidate();
            return true;
        });
        addView(logo, LayoutHelper.createLinear(LOGO_SIZE, LOGO_SIZE));

        logo.setContentDescription(LocaleController.getString(R.string.OpenExtera));
        title = new TextView(context);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 36);
        title.setText(LocaleController.getString(R.string.OpenExtera));
        addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));

        version = new TextView(context);
        version.setGravity(Gravity.CENTER);
        version.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        version.setText("v" + BuildVars.DISPLAY_VERSION);
        addView(version, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));
    }

    void updateColors(int background, int accent, int foreground) {
        int ornament = ColorUtils.setAlphaComponent(accent, 44);
        if (fill == background && decoration == ornament && title.getCurrentTextColor() == foreground) return;
        fill = background;
        decoration = ornament;
        title.setTextColor(foreground);
        version.setTextColor(ColorUtils.blendARGB(background, foreground, .85f));
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldWidth, int oldHeight) {
        super.onSizeChanged(w, h, oldWidth, oldHeight);
        float r = Math.min(dp(38), Math.min(w / 2f, h / 2f));
        backgroundPath.rewind();
        backgroundPath.addRoundRect(0, 0, w, h, new float[]{0, 0, 0, 0, r, r, r, r}, Path.Direction.CW);
        ornaments.rewind();
        float size = Math.min(w * .24f, h * .55f);
        addFlower(w * .04f, h * .7f, size, 8);
        addFlower(w * .94f, h * .35f, size * .82f, 7);
        addFlower(w * .28f, h * .05f, size * .42f, 6);
        ornaments.op(backgroundPath, Path.Op.INTERSECT);
    }

    private void addFlower(float cx, float cy, float radius, int lobes) {
        double step = Math.PI / lobes;
        ornaments.moveTo(cx + radius, cy);
        for (int i = 1; i <= 2 * lobes; i++) {
            double mid = (i - .5) * step;
            float control = radius * (i % 2 == 0 ? .85f : 1.16f);
            ornaments.quadTo(cx + control * (float) Math.cos(mid), cy + control * (float) Math.sin(mid),
                    cx + radius * (float) Math.cos(i * step), cy + radius * (float) Math.sin(i * step));
        }
        ornaments.close();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        paint.setColor(fill);
        canvas.drawPath(backgroundPath, paint);
        paint.setColor(decoration);
        canvas.drawPath(ornaments, paint);
    }

    public void setOnLogoClickListener(OnClickListener listener) {
        logo.setOnClickListener(listener);
    }

}
