package app.exteraless.player;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.annotation.NonNull;
import androidx.dynamicanimation.animation.FloatValueHolder;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

public class WavySeekBar extends View {

    public interface Delegate {
        void onSeekStart();

        void onSeekMove(float progress);

        void onSeekEnd(float progress, boolean commit);
    }

    private static final float TAU = (float) (Math.PI * 2);

    private final Paint wavePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private Delegate delegate;
    private float progress;
    private float dragProgress;
    private boolean dragging;
    private boolean playing;
    private float amplitude;
    private float phase;
    private long lastFrame;
    private boolean frozen;
    private float buffered;
    private float bufferedTarget;
    private final SpringAnimation bufferSpring = new SpringAnimation(new FloatValueHolder())
            .setSpring(new SpringForce(0f).setDampingRatio(SpringForce.DAMPING_RATIO_NO_BOUNCY).setStiffness(350f));
    private final Paint bufferPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float maxAmplitude = dp(4);

    public WavySeekBar(Context context) {
        super(context);
        wavePaint.setStyle(Paint.Style.STROKE);
        wavePaint.setStrokeWidth(dp(4));
        wavePaint.setStrokeCap(Paint.Cap.ROUND);
        wavePaint.setStrokeJoin(Paint.Join.ROUND);
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(dp(4));
        trackPaint.setStrokeCap(Paint.Cap.ROUND);
        bufferPaint.setStyle(Paint.Style.STROKE);
        bufferPaint.setStrokeWidth(dp(4));
        bufferPaint.setStrokeCap(Paint.Cap.ROUND);
        bufferSpring.setMinimumVisibleChange(0.001f);
        bufferSpring.addUpdateListener((animation, value, velocity) -> {
            buffered = value;
            invalidate();
        });
        setFocusable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    public void setDelegate(Delegate delegate) {
        this.delegate = delegate;
    }

    public void setColors(int active, int inactive) {
        wavePaint.setColor(active);
        fillPaint.setColor(active);
        trackPaint.setColor(inactive);
        bufferPaint.setColor(androidx.core.graphics.ColorUtils.blendARGB(inactive, active, 0.48f));
        invalidate();
    }

    public void setFrozen(boolean value) {
        if (frozen == value) return;
        frozen = value;
        lastFrame = 0;
        if (!value) invalidate();
    }

    public void setMaxAmplitude(float px) {
        maxAmplitude = px;
        invalidate();
    }

    public void setProgress(float value) {
        if (!dragging && progress != value) {
            progress = value;
            invalidate();
        }
    }

    public void setBufferedProgress(float value) {
        float next = Float.isFinite(value) ? Math.max(0f, Math.min(1f, value)) : 0f;
        if (bufferedTarget == next) {
            return;
        }
        bufferedTarget = next;
        if (next < buffered || !isAttachedToWindow()
                || (android.os.Build.VERSION.SDK_INT >= 26 && !android.animation.ValueAnimator.areAnimatorsEnabled())) {
            bufferSpring.cancel();
            buffered = next;
            invalidate();
        } else {
            if (!bufferSpring.isRunning()) {
                bufferSpring.setStartValue(buffered);
            }
            bufferSpring.animateToFinalPosition(next);
        }
    }

    public void resetBufferedProgress() {
        bufferSpring.cancel();
        buffered = bufferedTarget = 0f;
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        bufferSpring.cancel();
        buffered = bufferedTarget;
    }

    private void drawBuffer(Canvas canvas, float from, float center, float start, float end) {
        float to = start + buffered * (end - start);
        if (from < to) canvas.drawLine(from, center, to, center, bufferPaint);
    }

    public float getProgress() {
        return dragging ? dragProgress : progress;
    }

    public void setPlaying(boolean value) {
        if (playing != value) {
            playing = value;
            lastFrame = 0;
            invalidate();
        }
    }

    public boolean isDragging() {
        return dragging;
    }

    private float left() {
        return dp(3);
    }

    private float right() {
        return getWidth() - dp(3);
    }

    private float progressAt(float x) {
        float w = right() - left();
        if (w <= 0) {
            return 0;
        }
        return Math.max(0f, Math.min(1f, (x - left()) / w));
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = true;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                dragProgress = progressAt(event.getX());
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                if (delegate != null) {
                    delegate.onSeekStart();
                    delegate.onSeekMove(dragProgress);
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    dragProgress = progressAt(event.getX());
                    if (delegate != null) {
                        delegate.onSeekMove(dragProgress);
                    }
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (dragging) {
                    dragging = false;
                    progress = dragProgress;
                    if (delegate != null) {
                        delegate.onSeekEnd(progress, true);
                    }
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    dragging = false;
                    if (delegate != null) {
                        delegate.onSeekEnd(progress, false);
                    }
                    invalidate();
                }
                return true;
        }
        return super.onTouchEvent(event);
    }

    public static void buildMd3Wave(Path path, float start, float end, float center,
                                    float amplitude, float phase) {
        final float wavelength = dp(24);
        final float fade = dp(8);
        path.rewind();
        path.moveTo(start, center);
        for (float x = start + dp(2); x < end; x += dp(2)) {
            final float envelope = Math.min(1f, (x - start) / fade) * Math.min(1f, (end - x) / fade);
            path.lineTo(x, center + amplitude * envelope * (float) Math.sin(TAU * x / wavelength - phase));
        }
        path.lineTo(end, center);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        boolean motion = android.os.Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled();
        if (!motion) amplitude = 0;
        if (app.nimarkogram.messenger.appearance.LinkiGramYouTheme.isEnabled()) {
            long now = SystemClock.elapsedRealtime();
            float dt = frozen ? 0f : lastFrame == 0 ? 0.016f : Math.min(0.05f, (now - lastFrame) / 1000f);
            lastFrame = frozen ? 0 : now;
            float targetAmplitude = motion && (playing || dragging) ? Math.min(maxAmplitude, dp(3)) : 0f;
            amplitude += (targetAmplitude - amplitude) * (1f - (float) Math.pow(0.78, dt / 0.04f));
            if (!frozen) phase = (phase + 4.5f * dt) % TAU;

            float cy = getHeight() / 2f;
            float start = left(), end = right();
            float value = Math.max(0, Math.min(1, dragging ? dragProgress : progress));
            float x = start + value * (end - start);
            float gap = dp(6);
            int primary = app.nimarkogram.messenger.appearance.ClientTheme.color(app.nimarkogram.messenger.appearance.ClientTheme.PRIMARY);
            int track = app.nimarkogram.messenger.appearance.ClientTheme.color(app.nimarkogram.messenger.appearance.ClientTheme.TRACK);
            int waveColor = wavePaint.getColor();
            int trackColor = trackPaint.getColor();
            int fillColor = fillPaint.getColor();
            wavePaint.setColor(primary);
            trackPaint.setColor(track);
            fillPaint.setColor(primary);

            float waveEnd = Math.max(start, x - gap - dp(2));
            if (waveEnd > start) {
                buildMd3Wave(path, start, waveEnd, cy, amplitude, phase);
                canvas.drawPath(path, wavePaint);
            }
            float restStart = Math.min(end, x + gap + dp(2));
            if (restStart < end) {
                canvas.drawLine(restStart, cy, end, cy, trackPaint);
                drawBuffer(canvas, restStart, cy, start, end - dp(2));
            }
            canvas.drawCircle(end - dp(2), cy, dp(2), fillPaint);
            rect.set(x - dp(1.5f), cy - dp(12), x + dp(1.5f), cy + dp(12));
            canvas.drawRoundRect(rect, dp(2), dp(2), fillPaint);
            wavePaint.setColor(waveColor);
            trackPaint.setColor(trackColor);
            fillPaint.setColor(fillColor);
            if (!frozen && (amplitude > dpf2(0.05f) || targetAmplitude != amplitude)) postInvalidateOnAnimation();
            else lastFrame = 0;
            return;
        }
        if (app.nimarkogram.messenger.appearance.ColorOs17Theme.isEnabled()) {
            float cy = getHeight() / 2f;
            float start = left(), end = right();
            float value = Math.max(0, Math.min(1, dragging ? dragProgress : progress));
            float x = start + value * (end - start);
            int oldColor = fillPaint.getColor();
            fillPaint.setColor(app.nimarkogram.messenger.appearance.ColorOs17Theme.controlTrackColor());
            rect.set(start, cy - dp(6), end, cy + dp(6));
            canvas.drawRoundRect(rect, dp(6), dp(6), fillPaint);
            fillPaint.setColor(app.nimarkogram.messenger.appearance.ColorOs17Theme.accentColor());
            rect.right = x;
            canvas.drawRoundRect(rect, dp(6), dp(6), fillPaint);
            fillPaint.setColor(0xFFFFFFFF);
            canvas.drawCircle(x, cy, dp(dragging ? 11 : 10), fillPaint);
            fillPaint.setColor(oldColor);
            lastFrame = 0;
            return;
        }
        long now = SystemClock.elapsedRealtime();
        float dt = frozen ? 0f : lastFrame == 0 ? 0.016f : Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = frozen ? 0 : now;
        float targetAmp = motion && playing ? maxAmplitude : 0f;
        amplitude += (targetAmp - amplitude) * (1f - (float) Math.pow(0.85, dt / 0.04f));
        if (Math.abs(amplitude - targetAmp) < dpf2(0.05f)) {
            amplitude = targetAmp;
        }
        if (amplitude > 0f) {
            phase = (phase + 6f * dt) % TAU;
        }

        float cy = getHeight() / 2f;
        float left = left();
        float right = right();
        float p = dragging ? dragProgress : progress;
        float thumbW = dragging ? dp(3) : dp(5);
        float x = left + p * (right - left);
        float gap = dp(6);
        float waveEnd = x - gap - thumbW / 2f;
        float lambda = dp(34);
        float step = dp(2);
        if (waveEnd > left) {
            path.rewind();
            boolean first = true;
            for (float px = left; ; px += step) {
                boolean last = px >= waveEnd;
                float cx = last ? waveEnd : px;
                float y = cy + amplitude * (float) Math.sin(TAU * cx / lambda - phase);
                if (first) {
                    path.moveTo(cx, y);
                    first = false;
                } else {
                    path.lineTo(cx, y);
                }
                if (last) {
                    break;
                }
            }
            canvas.drawPath(path, wavePaint);
        }
        float stopX = right - dp(1);
        float restX = Math.min(stopX, x + thumbW / 2f + gap);
        if (restX < stopX) {
            canvas.drawLine(restX, cy, stopX, cy, trackPaint);
            drawBuffer(canvas, restX, cy, left, stopX);
        }
        canvas.drawCircle(stopX, cy, dp(2), fillPaint);
        rect.set(x - thumbW / 2f, cy - dp(14), x + thumbW / 2f, cy + dp(14));
        canvas.drawRoundRect(rect, dpf2(1.5f), dpf2(1.5f), fillPaint);

        if (!frozen && (amplitude > 0f || targetAmp != amplitude)) {
            postInvalidateOnAnimation();
        } else {
            lastFrame = 0;
        }
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.SeekBar");
        info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_PERCENT, 0, 100, getProgress() * 100f));
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);
    }

    @Override
    public boolean performAccessibilityAction(int action, Bundle arguments) {
        float target;
        if (action == AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId() &&
                arguments != null && arguments.containsKey(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE)) {
            target = arguments.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE) / 100f;
        } else if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD || action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            target = progress + (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? 0.05f : -0.05f);
        } else {
            return super.performAccessibilityAction(action, arguments);
        }
        if (delegate == null || !Float.isFinite(target)) return false;
        progress = Math.max(0f, Math.min(1f, target));
        delegate.onSeekEnd(progress, true);
        invalidate();
        return true;
    }
}
