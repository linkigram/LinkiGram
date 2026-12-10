package app.nimarkogram.messenger.appearance;

import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

public final class Md3ProgressTrack {
    private static final double TAU = 2 * Math.PI;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    public Md3ProgressTrack() {
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    public void drawLine(Canvas canvas, float start, float end, float center, float position,
                         float buffered, float amplitude, float phase, int active, int track, int buffer) {
        if (end <= start) {
            return;
        }
        final float gap = dpf2(8);
        final float stop = end - dpf2(2);
        final float rest = position + gap;
        final float bufferedEnd = Math.min(stop, start + buffered * (end - start));
        setStroke();
        if (rest < end) {
            paint.setColor(track);
            canvas.drawLine(rest, center, end, center, paint);
        }
        if (rest < bufferedEnd) {
            paint.setColor(buffer);
            canvas.drawLine(rest, center, bufferedEnd, center, paint);
        }

        paint.setColor(active);
        final float played = position - gap;
        if (played > start) {
            if (amplitude == 0f) {
                canvas.drawLine(start, center, played, center, paint);
            } else {
                final float length = played - start;
                final float step = dpf2(2);
                final double waveFrequency = TAU / dpf2(24);
                path.rewind();
                path.moveTo(start, center);
                for (float x = step; x < length; x += step) {
                    path.lineTo(start + x, center + offset(x, length, amplitude, phase, gap, waveFrequency));
                }
                path.lineTo(played, center);
                canvas.drawPath(path, paint);
            }
        }
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(stop, center, dpf2(2), paint);
        canvas.drawRoundRect(position - dpf2(1.5f), center - dpf2(12),
                position + dpf2(1.5f), center + dpf2(12), dpf2(1.5f), dpf2(1.5f), paint);
    }

    public void drawRing(Canvas canvas, RectF bounds, float progress, float amplitude, float phase,
                         int active, int track, float handleScale, boolean showTrack) {
        final float radius = Math.min(bounds.width(), bounds.height()) / 2f;
        if (radius <= dpf2(8)) {
            return;
        }
        final float circumference = (float) (TAU * radius);
        final float position = Math.max(0f, Math.min(1f, progress)) * circumference;
        final float gap = dpf2(8);
        final float end = circumference - dpf2(4);
        setStroke();
        if (showTrack && position + gap < end) {
            paint.setColor(track);
            canvas.drawArc(bounds, -90 + 360 * (position + gap) / circumference,
                    360 * (end - position - gap) / circumference, false, paint);
        }

        paint.setColor(active);
        final float played = Math.min(end, position - gap);
        final float start = dpf2(2);
        if (played > start) {
            if (amplitude == 0f && bounds.width() == bounds.height()) {
                canvas.drawArc(bounds, -90 + 360 * start / circumference,
                        360 * (played - start) / circumference, false, paint);
            } else {
                drawRingPath(canvas, bounds, radius, start, played, amplitude, phase, gap);
            }
        }
        if (showTrack) {
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(bounds.centerX(), bounds.centerY() - radius, dpf2(2), paint);
            canvas.save();
            canvas.rotate(360 * progress, bounds.centerX(), bounds.centerY());
            final float y = bounds.centerY() - radius;
            final float halfHeight = dpf2(5) + dpf2(5) * handleScale;
            canvas.drawRoundRect(bounds.centerX() - dpf2(1.5f), y - halfHeight,
                    bounds.centerX() + dpf2(1.5f), y + halfHeight, dpf2(1.5f), dpf2(1.5f), paint);
            canvas.restore();
        }
    }

    private void setStroke() {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dpf2(4));
    }

    private static float offset(float x, float length, float amplitude, float phase, float fade, double waveFrequency) {
        final float envelope = Math.min(1f, x / fade) * Math.min(1f, (length - x) / fade);
        return amplitude * envelope * (float) Math.sin(waveFrequency * x - phase);
    }

    private void drawRingPath(Canvas canvas, RectF bounds, float radius, float step, float played,
                              float amplitude, float phase, float fade) {
        final float centerX = bounds.centerX();
        final float centerY = bounds.centerY();
        final float length = played - step;
        final double waveFrequency = TAU / dpf2(24);
        final double angleStep = (double) step / radius;
        final double sinStep = Math.sin(angleStep);
        final double cosStep = Math.cos(angleStep);
        double sin = sinStep;
        double cos = cosStep;
        path.rewind();
        path.moveTo(centerX + radius * (float) sin, centerY - radius * (float) cos);
        for (float x = step + step; x < played; x += step) {
            // Rotate the unit vector by one sample step.
            final double nextSin = sin * cosStep + cos * sinStep;
            cos = cos * cosStep - sin * sinStep;
            sin = nextSin;
            final float distance = radius + offset(x - step, length, amplitude, phase, fade, waveFrequency);
            path.lineTo(centerX + distance * (float) sin, centerY - distance * (float) cos);
        }
        final double finalAngle = (double) played / radius;
        path.lineTo(centerX + radius * (float) Math.sin(finalAngle), centerY - radius * (float) Math.cos(finalAngle));
        canvas.drawPath(path, paint);
    }
}
