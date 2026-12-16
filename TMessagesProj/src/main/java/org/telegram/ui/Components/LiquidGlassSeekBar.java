package org.telegram.ui.Components;

import app.exteraless.motion.LinkiMotion.Key;
import app.exteraless.motion.LinkiMotion;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;

import androidx.annotation.RequiresApi;

import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.blur3.LiquidGlassEffect;
import app.exteraless.appearance.AppearanceConfig;

import static org.telegram.messenger.AndroidUtilities.dpf2;

/** Thumb renderer shared by View and canvas-based sliders. The caller owns input and progress. */
public final class LiquidGlassSeekBar {
    private Lens lens;

    /** Keep Android progress, accessibility, tint, RTL layout and change listeners intact. */
    public static final class Platform extends android.widget.SeekBar {
        private final LiquidGlassSeekBar glass = new LiquidGlassSeekBar();

        public Platform(android.content.Context context) {
            super(context);
        }

        @Override
        protected synchronized void onDraw(Canvas canvas) {
            android.graphics.drawable.Drawable progress = getProgressDrawable();
            if (progress == null || getThumb() == null) {
                super.onDraw(canvas);
                return;
            }
            Canvas track = glass.begin(canvas, getWidth(), getHeight());
            if (track == canvas) {
                super.onDraw(canvas);
                return;
            }
            track.save();
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            track.translate(rtl ? getWidth() - getPaddingRight() : getPaddingLeft(), getPaddingTop());
            if (rtl) track.scale(-1, 1);
            progress.draw(track);
            track.restore();
            android.graphics.Rect bounds = getThumb().getBounds();
            glass.finish(canvas, this, bounds.exactCenterX() + getPaddingLeft() - getThumbOffset(),
                    bounds.exactCenterY() + getPaddingTop(), isPressed());
        }
    }

    public Canvas begin(Canvas target, int width, int height) {
        if (Build.VERSION.SDK_INT < 33 || !target.isHardwareAccelerated() || width <= 0 ||
                height <= 0 || !AppearanceConfig.liquidSlidersEnabled()) return target;
        if (lens == null) lens = new Lens();
        if (lens.effect == null) return target;
        lens.track.setPosition(0, 0, width, height);
        return lens.track.beginRecording();
    }

    public void finish(Canvas target, View owner, float x, float y, boolean pressed) {
        if (Build.VERSION.SDK_INT >= 33) lens.draw(target, owner, x, y, pressed);
    }

    @RequiresApi(33)
    private static final class Lens {
        final RenderNode track = new RenderNode("Slider track");
        final RenderNode crop = new RenderNode("Slider backdrop");
        final RenderNode glass = new RenderNode("Slider thumb");
        final LiquidGlassEffect effect = LiquidGlassEffect.create(glass);
        float lift, velocity;
        long last;

        Lens() {
            float blur = Math.max(1f, dpf2(1.2f));
            crop.setRenderEffect(RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP));
        }

        void draw(Canvas out, View owner, float x, float y, boolean pressed) {
            track.endRecording();
            out.drawRenderNode(track);
            long now = System.nanoTime();
            float dt = Math.min(0.032f, (now - last) * 1e-9f);
            last = now;
            float goal = pressed ? 1f : 0f;
            boolean motion = LinkiMotion.active(Key.GLASS);
            float k = LinkiMotion.stiffness(Key.GLASS,560);
            float damping = motion ? 2f * (float)Math.sqrt(k)*LinkiMotion.damping() : 34;
            // Small substeps keep the same spring stable on slow or skipped frames.
            while (dt > 0) {
                float step = Math.min(0.004f, dt);
                velocity += ((goal - lift) * k - velocity * damping) * step;
                lift += velocity * step;
                dt -= step;
            }
            if (!ValueAnimator.areAnimatorsEnabled() ||
                    (Math.abs(goal - lift) < .001f && Math.abs(velocity) < .015f)) {
                lift = goal;
                velocity = 0;
            } else if (owner != null) {
                owner.postInvalidateOnAnimation();
            }

            float expansion = motion ? lift * LinkiMotion.stretch() : lift;
            float w = Math.min(track.getWidth(), dpf2(26 + 10 * expansion));
            float h = Math.min(track.getHeight(), dpf2(17 + 7 * expansion));
            float r = Math.min(w, h) / 2f;
            int dx = (int) Math.ceil(dpf2(26)), dy = (int) Math.ceil(dpf2(20));
            int left = Math.round(x) - dx, top = Math.round(y) - dy;
            crop.setPosition(0, 0, dx * 2, dy * 2);
            Canvas input = crop.beginRecording();
            int base = Theme.getColor(Theme.key_windowBackgroundWhite);
            input.drawColor(base);
            input.translate(-left, -top);
            input.drawRenderNode(track);
            crop.endRecording();
            glass.setPosition(left, top, left + dx * 2, top + dy * 2);
            glass.beginRecording().drawRenderNode(crop);
            glass.endRecording();
            effect.update(x - left, y - top, w, h, r, r, r, r, r * .65f, 1.24f, 1.5f, 1,
                    base, LiquidGlassEffect.Material.CLEAR, x / track.getWidth(), lift, 1f);
            out.drawRenderNode(glass);
        }
    }
}
