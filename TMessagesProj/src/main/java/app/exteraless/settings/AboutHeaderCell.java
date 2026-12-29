package app.exteraless.settings;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.ShapeDrawable;
import android.os.SystemClock;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import com.google.android.material.shape.MaterialShapes;

import org.telegram.messenger.BuildVars;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import app.exteraless.icons.IconShapeHelper;
import app.exteraless.motion.LinkiMotion;
import app.nimarkogram.messenger.appearance.ClientTheme;
import app.nimarkogram.messenger.appearance.MaterialYou;
import app.nimarkogram.messenger.appearance.HolidayDecorations;
import app.nimarkogram.messenger.appearance.WinterAppearance;

/** App icon and version shown above the settings shortcuts. */
public class AboutHeaderCell extends LinearLayout {

    public static final int LOGO_BACKGROUND = 0xFF3F3F3F;

    private static final int LOGO_SIZE = 48;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path backgroundPath = new Path();
    private final Path ornaments = new Path();
    private final TextView title;
    private final TextView version;
    private int fill, decoration;
    private static final int HOLD_MS = 2000;
    private static final int FALL_MS = 2800;
    private final HolidayDecorations.Garland garland = new HolidayDecorations.Garland(this);
    private final int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
    private final ShapeDrawable[] shapes = {
            MaterialShapes.createShapeDrawable(MaterialShapes.COOKIE_7),
            MaterialShapes.createShapeDrawable(MaterialShapes.PILL),
            MaterialShapes.createShapeDrawable(MaterialShapes.CLOVER_4),
            MaterialShapes.createShapeDrawable(MaterialShapes.FAN),
            MaterialShapes.createShapeDrawable(MaterialShapes.SLANTED_SQUARE),
            MaterialShapes.createShapeDrawable(MaterialShapes.FLOWER),
            MaterialShapes.createShapeDrawable(MaterialShapes.TRIANGLE)
    };
    private final Path star = new Path();
    private final Path snow = new Path();
    private Runnable toggle;
    private float downX, downY;
    private long started;
    private long releasedAt;
    private int settleDuration;
    private boolean tracking, consumed;
    private final Runnable finishFall = this::finishFallIfActive;
    private final Runnable beginFall = () -> {
        consumed = true;
        releasedAt = 0;
        started = SystemClock.uptimeMillis();
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        invalidate();
        postDelayed(finishFall, FALL_MS);
    };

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
        for (ShapeDrawable shape : shapes) shape.setBounds(-50, -50, 50, 50);
        star.moveTo(0, -1);
        star.quadTo(.12f, -.12f, 1, 0);
        star.quadTo(.12f, .12f, 0, 1);
        star.quadTo(-.12f, .12f, -1, 0);
        star.quadTo(-.12f, -.12f, 0, -1);
        for (int i = 0; i < 6; i++) {
            double angle = i * Math.PI / 3;
            float x = (float) Math.cos(angle), y = (float) Math.sin(angle);
            snow.moveTo(0, 0);
            snow.lineTo(x, y);
            snow.moveTo(.85f * x - .24f * y, .85f * y + .24f * x);
            snow.lineTo(.6f * x, .6f * y);
            snow.lineTo(.85f * x + .24f * y, .85f * y - .24f * x);
        }
        addView(logo, LayoutHelper.createLinear(LOGO_SIZE, LOGO_SIZE));

        logo.setContentDescription(LocaleController.getString(R.string.OpenExtera));
        title = new TextView(context);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 36);
        if (MaterialYou.enabled()) MaterialYou.Type.DISPLAY_SMALL.apply(title);
        addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));

        version = new TextView(context);
        version.setGravity(Gravity.CENTER);
        version.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        if (MaterialYou.enabled()) MaterialYou.Type.BODY_MEDIUM.apply(version);
        version.setText("v" + BuildVars.DISPLAY_VERSION);
        addView(version, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));
    }

    void updateColors(int background, int accent, int foreground) {
        int ornament = ColorUtils.setAlphaComponent(accent, 44);
        if (fill == background && decoration == ornament && title.getCurrentTextColor() == foreground) return;
        boolean updateTitle = title.getText().length() == 0 || (ColorUtils.calculateLuminance(fill) > 0.4) != (ColorUtils.calculateLuminance(background) > 0.4);
        fill = background;
        decoration = ornament;
        title.setTextColor(foreground);
        if (updateTitle) {
            SpannableString name = new SpannableString("re" + LocaleController.getString(R.string.OpenExtera));
            int gray = ColorUtils.calculateLuminance(background) > 0.4 ? 0xFF606060 : 0xFFBDBDBD;
            name.setSpan(new RelativeSizeSpan(0.55f), 0, 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            name.setSpan(new ForegroundColorSpan(gray), 0, 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            title.setText(name);
        }
        version.setTextColor(ColorUtils.blendARGB(background, foreground, .85f));
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldWidth, int oldHeight) {
        super.onSizeChanged(w, h, oldWidth, oldHeight);
        float r = Math.min(dp(MaterialYou.enabled() ? MaterialYou.CORNER_XL : 38), Math.min(w / 2f, h / 2f));
        backgroundPath.rewind();
        backgroundPath.addRoundRect(0, 0, w, h, new float[]{0, 0, 0, 0, r, r, r, r}, Path.Direction.CW);
        ornaments.rewind();
        float size = Math.min(w * .24f, h * .55f);
        addFlower(ornaments, w * .04f, h * .7f, size, 8);
        addFlower(ornaments, w * .94f, h * .35f, size * .82f, 7);
        addFlower(ornaments, w * .28f, h * .05f, size * .42f, 6);
        ornaments.op(backgroundPath, Path.Op.INTERSECT);
    }

    private static void addFlower(Path path, float cx, float cy, float radius, int lobes) {
        double step = Math.PI / lobes;
        path.moveTo(cx + radius, cy);
        for (int i = 1; i <= 2 * lobes; i++) {
            double mid = (i - .5) * step;
            float control = radius * (i % 2 == 0 ? .85f : 1.16f);
            path.quadTo(cx + control * (float) Math.cos(mid), cy + control * (float) Math.sin(mid),
                    cx + radius * (float) Math.cos(i * step), cy + radius * (float) Math.sin(i * step));
        }
        path.close();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        paint.setColor(fill);
        canvas.drawPath(backgroundPath, paint);
        paint.setColor(decoration);
        canvas.save();
        canvas.clipPath(backgroundPath);
        long now = SystemClock.uptimeMillis();
        float release = releasedAt == 0 ? 0f : Math.min(1f, (now - releasedAt) / (float) settleDuration);
        if (release >= 1f) {
            started = 0;
            releasedAt = 0;
        }
        float rest = started == 0 ? 1f : release * release * (3f - 2f * release);
        float elapsed = started == 0 ? 0f : ((releasedAt == 0 ? now : releasedAt) - started) / (float) FALL_MS;
        float progress = Math.min(1f, elapsed);
        canvas.save();
        canvas.translate(0, getHeight() * progress * progress * 2 * (1f - rest));
        paint.setAlpha(Math.round(44 * (1f - progress * (1f - rest))));
        if (!MaterialYou.enabled()) canvas.drawPath(ornaments, paint);
        canvas.restore();
        boolean space = ClientTheme.isSpace();
        boolean holiday = WinterAppearance.isHolidayStyleEnabled();
        boolean night = Theme.isCurrentThemeDark();
        if (space && rest > 0) {
            canvas.save();
            canvas.translate(getWidth() * .83f, getHeight() * .32f);
            canvas.rotate(-24 - (1f - rest) * 32);
            canvas.scale(rest, rest);
            float radius = Math.min(dp(24), getWidth() * .065f);
            paint.setColor(night ? 0xff9187ef : 0xff8270d2);
            canvas.drawCircle(0, 0, radius, paint);
            paint.setColor(night ? 0xff8be2ff : 0xff514496);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            canvas.drawOval(-1.6f * radius, -.31f * radius, 1.6f * radius, .31f * radius, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.restore();
        }
        if (rest > 0 && (!MaterialYou.enabled() || space)) drawMotifs(canvas, 0, 0, rest, space, holiday);
        if (started != 0) {
            // Integrate the final velocity with a linear deceleration, keeping positions continuous on release.
            float velocity = .22f + 11.4f * progress * progress;
            float travel = progress * .22f + progress * progress * progress * 3.8f;
            travel += Math.max(0f, elapsed - 1f) * velocity;
            travel += velocity * settleDuration / FALL_MS * release * (1f - .5f * release);
            drawMotifs(canvas, progress, travel, 1f - rest, false, false);
            postInvalidateOnAnimation();
        }
        garland.draw(canvas, night);
        canvas.restore();
    }

    private void drawMotifs(Canvas canvas, float progress, float travel, float opacity, boolean space, boolean holiday) {
        int count = 10 + (int) (66 * progress * progress);
        for (int i = 0; i < count; i++) {
            float x = ((i * 43 + 7) % 97) / 97f;
            float y = (((i * 31 + 19) % 89) / 89f + travel * (.65f + i % 7 * .09f)) % 1;
            float size = dp(4 + i % 5 * 2) * (1 + progress * .55f);
            canvas.save();
            canvas.translate(x * getWidth(), y * (getHeight() + 2 * size) - size);
            canvas.rotate(i * 37 + travel * 110);
            boolean subdued = x > .24f && x < .76f;
            int ink = title.getCurrentTextColor();
            if (space || holiday) {
                canvas.scale(size, size);
                paint.setColor(ink);
                paint.setAlpha(Math.round(opacity * (subdued ? 32 : 115)));
                if (space) {
                    canvas.drawPath(star, paint);
                } else {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(.14f);
                    paint.setStrokeCap(Paint.Cap.ROUND);
                    canvas.drawPath(snow, paint);
                    paint.setStyle(Paint.Style.FILL);
                }
            } else {
                ShapeDrawable shape = shapes[i % shapes.length];
                int accent = i % 2 == 0 ? decoration : ink;
                shape.getPaint().setColor(ColorUtils.setAlphaComponent(accent, Math.round(opacity * (subdued ? 36 : 150))));
                float scale = size / 40f;
                canvas.scale(scale, scale);
                shape.draw(canvas);
            }
            canvas.restore();
        }
    }

    void setOnPaletteToggle(Runnable action) {
        toggle = action;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        // Keep the hold active on empty parts of the banner. Only the logo handles taps.
        return true;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (tracking) cancelHold();
                tracking = true;
                consumed = false;
                downX = event.getX();
                downY = event.getY();
                postDelayed(beginFall, HOLD_MS);
                break;
            case MotionEvent.ACTION_MOVE:
                if (Math.hypot(event.getX() - downX, event.getY() - downY) > slop) releaseHold();
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_UP:
                releaseHold();
                break;
        }
        if (consumed && event.getActionMasked() == MotionEvent.ACTION_UP) {
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(cancel);
            cancel.recycle();
            return true;
        }
        return super.dispatchTouchEvent(event);
    }

    private void finishFallIfActive() {
        if (!tracking || !isShown() || toggle == null) {
            cancelHold();
            return;
        }
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        toggle.run();
        announceForAccessibility(LocaleController.getString(ClientTheme.isSpace() ? R.string.LinkiSpaceOn : R.string.LinkiSpaceOff));
    }

    private void releaseHold() {
        if (!tracking) return;
        removeCallbacks(beginFall);
        removeCallbacks(finishFall);
        tracking = false;
        if (started == 0 || releasedAt != 0) return;
        if (!LinkiMotion.active(LinkiMotion.Key.MICRO)) {
            cancelHold();
            return;
        }
        releasedAt = SystemClock.uptimeMillis();
        settleDuration = LinkiMotion.time(LinkiMotion.Key.MICRO, 520);
        invalidate();
    }

    void cancelHold() {
        removeCallbacks(beginFall);
        removeCallbacks(finishFall);
        tracking = false;
        started = 0;
        releasedAt = 0;
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelHold();
        super.onDetachedFromWindow();
    }

    public void setOnLogoClickListener(OnClickListener listener) {
        logo.setOnClickListener(listener);
    }

}
