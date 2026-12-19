package app.nimarkogram.messenger.appearance;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Picture;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationCenter;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;

import java.util.Random;

/** Stationary decorations recorded again only when their size or theme changes. */
public final class HolidayDecorations {
    private HolidayDecorations() {}

    public static void observe(View view, Runnable onChanged) {
        final NotificationCenter center = NotificationCenter.getGlobalInstance();
        final int event = NotificationCenter.linkiWinterAppearanceChanged;
        final NotificationCenter.NotificationCenterDelegate observer = (id, account, args) -> onChanged.run();
        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View view) {
                center.updateObserver(true, observer, event);
                onChanged.run();
            }

            @Override
            public void onViewDetachedFromWindow(View view) {
                center.updateObserver(false, observer, event);
            }
        });
        if (view.isAttachedToWindow()) {
            center.updateObserver(true, observer, event);
            onChanged.run();
        }
    }

    public static final class Garland {
        private static final int[] DARK_BULBS = {0xffffcc75, 0xffff859d, 0xff7feace, 0xff86c5ff};
        private static final int[] LIGHT_BULBS = {0xffbc7a23, 0xffd14c69, 0xff13866d, 0xff4877cc};

        private final View owner;
        private Picture picture;
        private float lastDensity;
        private boolean lastDark;

        public Garland(View owner) {
            this.owner = owner;
            observe(owner, owner::invalidate);
        }

        public void draw(Canvas canvas, boolean dark) {
            final Drawable background = owner.getBackground();
            final Rect bounds = background instanceof BlurredBackgroundDrawable
                    ? ((BlurredBackgroundDrawable) background).getPaddedBounds() : null;
            final boolean useBounds = bounds != null && !bounds.isEmpty();
            draw(canvas, dark, useBounds ? bounds.left : 0, useBounds ? bounds.top : 0,
                    useBounds ? bounds.width() : owner.getWidth(), useBounds ? bounds.height() : owner.getHeight(), 255);
        }

        public void draw(Canvas canvas, boolean dark, int left, int top, int width, int height, int alpha) {
            final float density = AndroidUtilities.density;
            if (!WinterAppearance.isHolidayStyleEnabled() || alpha <= 0 || width < 56 * density || height < 12 * density) {
                return;
            }
            if (picture == null || picture.getWidth() != width || lastDensity != density || lastDark != dark) {
                lastDensity = density;
                lastDark = dark;
                picture = recordGarland(width, density, dark);
            }

            final int save = alpha < 255
                    ? canvas.saveLayerAlpha(left, top, left + width, top + picture.getHeight(), alpha)
                    : canvas.save();
            canvas.translate(left, top);
            canvas.drawPicture(picture);
            canvas.restoreToCount(save);
        }

        private static Picture recordGarland(int width, float density, boolean dark) {
            final Picture picture = new Picture();
            final Canvas canvas = picture.beginRecording(width, (int) Math.ceil(9f * density));
            canvas.scale(density, density);
            final float left = 12f;
            final float right = width / density - 12f;
            final int bulbs = Math.max(2, Math.round((right - left) / 32f));
            final float spacing = (right - left) / bulbs;
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            final Path wire = new Path();
            wire.moveTo(left, wireHeight(0));
            for (int i = 1; i <= bulbs; i++) {
                final float x = left + i * spacing;
                final float controlY = (wireHeight(i - 1) + wireHeight(i)) / 2f + 1.8f;
                wire.quadTo(x - spacing / 2f, controlY, x, wireHeight(i));
            }
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(0.85f);
            paint.setColor(dark ? 0xa2b5c7d6 : 0x8c5a778a);
            canvas.drawPath(wire, paint);
            paint.setStyle(Paint.Style.FILL);

            final int[] palette = dark ? DARK_BULBS : LIGHT_BULBS;
            for (int i = 0; i <= bulbs; i++) {
                final float x = left + i * spacing;
                final float y = wireHeight(i) + 1.35f;
                final int color = palette[i % palette.length];
                paint.setColor(ColorUtils.setAlphaComponent(color, dark ? 40 : 33));
                canvas.drawCircle(x, y, 3.6f, paint);
                paint.setAlpha(dark ? 81 : 60);
                canvas.drawCircle(x, y, 2.5f, paint);
                paint.setColor(color);
                canvas.drawOval(x - 1.35f, y - 1.6f, x + 1.35f, y + 1.6f, paint);
                paint.setColor(dark ? Color.WHITE : 0xeefaf3e9);
                canvas.drawCircle(x - 0.3f, y - 0.4f, 0.52f, paint);
            }
            picture.endRecording();
            return picture;
        }

        private static float wireHeight(int index) {
            return index % 3 == 1 ? 3.15f : 2.25f;
        }
    }

    public static void drawSnowflake(Canvas canvas, float x, float y, float arm, Paint paint) {
        canvas.drawLine(x, y - arm, x, y + arm, paint);
        canvas.drawLine(x - arm * 0.87f, y - arm / 2f, x + arm * 0.87f, y + arm / 2f, paint);
        canvas.drawLine(x - arm * 0.87f, y + arm / 2f, x + arm * 0.87f, y - arm / 2f, paint);
    }

    public static final class ChatListSnow {
        private Picture picture;
        private float lastDensity;
        private boolean lastDark;

        public void draw(Canvas canvas, int width, int height, boolean dark) {
            if (width <= 0 || height <= 0) {
                return;
            }
            final float density = AndroidUtilities.density;
            if (picture == null || picture.getWidth() != width || picture.getHeight() != height
                    || lastDensity != density || lastDark != dark) {
                lastDensity = density;
                lastDark = dark;
                picture = recordSnow(width, height, density, dark);
            }
            canvas.drawPicture(picture);
        }

        private static Picture recordSnow(int width, int height, float density, boolean dark) {
            final Picture picture = new Picture();
            final Canvas canvas = picture.beginRecording(width, height);
            canvas.scale(density, density);
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setStrokeWidth(0.7f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            final float widthDp = width / density;
            final float heightDp = height / density;
            final Random random = new Random(12531);
            final int flakes = Math.min(180, Math.round(widthDp * heightDp / 3300));
            for (int i = 0; i < flakes; i++) {
                final float x = random.nextFloat() * widthDp;
                final float y = random.nextFloat() * heightDp;
                final float size = random.nextFloat();
                paint.setColor(dark ? 0xffbdd7ef : 0xff5f92bc);
                paint.setAlpha(23 + Math.round(size * 46));
                if (i % 7 == 0) {
                    final float arm = 2f + size;
                    drawSnowflake(canvas, x, y, arm, paint);
                } else {
                    canvas.drawCircle(x, y, 0.55f + size * 0.8f, paint);
                }
            }
            picture.endRecording();
            return picture;
        }
    }
}
