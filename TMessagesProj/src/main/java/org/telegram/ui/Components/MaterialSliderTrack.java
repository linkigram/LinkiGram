package org.telegram.ui.Components;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import static org.telegram.messenger.AndroidUtilities.dpf2;

/** Shared Material 3 XS track for both continuous values and labelled steps. */
final class MaterialSliderTrack {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final float[] radii = new float[8];

    void draw(Canvas canvas, float left, float right, float cy, float thumb, float availableHeight,
              float press, int active, int inactive, int onActive, int tickCount) {
        if (right <= left) return;
        float halfHeight = Math.min(dpf2(22), availableHeight / 2f);
        float radius = Math.min(dpf2(8), halfHeight);
        float halfWidth = dpf2(2 - press);
        float gap = dpf2(6) + halfWidth;
        float inside = dpf2(2);
        float stop = dpf2(2);
        thumb = Math.max(left, Math.min(thumb, right));
        paint.setColor(active);
        segment(canvas, left - radius, thumb - gap, cy, radius, inside);
        paint.setColor(inactive);
        segment(canvas, thumb + gap, right + radius, cy, inside, radius);
        if (tickCount > 1) {
            for (int i = 0; i < tickCount; i++) {
                float x = left + (right - left) * i / (tickCount - 1f);
                if (Math.abs(x - thumb) < gap + stop) continue;
                paint.setColor(x < thumb ? onActive : active);
                canvas.drawCircle(x, cy, stop, paint);
            }
        } else if (right - thumb >= gap + stop) {
            paint.setColor(active);
            canvas.drawCircle(right, cy, stop, paint);
        }
        paint.setColor(active);
        canvas.drawRoundRect(thumb - halfWidth, cy - halfHeight, thumb + halfWidth, cy + halfHeight,
                halfWidth, halfWidth, paint);
    }

    private void segment(Canvas canvas, float start, float end, float cy, float left, float right) {
        if (end <= start) return;
        float halfHeight = Math.max(left, right);
        rect.set(start, cy - halfHeight, end, cy + halfHeight);
        radii[0] = radii[1] = radii[6] = radii[7] = left;
        radii[2] = radii[3] = radii[4] = radii[5] = right;
        path.rewind();
        path.addRoundRect(rect, radii, Path.Direction.CW);
        canvas.drawPath(path, paint);
    }
}
