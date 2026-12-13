package app.nimarkogram.messenger.appearance;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.Utilities;

import java.util.ArrayList;

/** Particles drawn over the wallpaper, before the chat renders its children. */
public final class ChatWallpaperSnow {
    // AyuGram4A's full-screen snowfall uses round points with two stroke widths.
    // https://github.com/AyuGram/AyuGram4A/blob/rewrite/TMessagesProj/src/main/java/org/telegram/ui/Components/SnowflakesEffect.java
    private static final int MAX_FLAKES = 300;
    private static final float FRAME_DURATION = 1000f / 60f;
    private static final int FRAME_DELAY = 16;

    private static final class Flake {
        float x;
        float y;
        float vx;
        float vy;
        float age;
        float lifetime;
        boolean thin;
    }

    private final Paint thinPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ArrayList<Flake> flakes = new ArrayList<>();
    private final ArrayList<Flake> spareFlakes = new ArrayList<>();
    private final float[] opaquePoints = new float[MAX_FLAKES * 2];
    private int flakeColor = 0xffe6e6e6;
    private float paintDensity;
    private long lastFrame;
    private float spawnFrames;
    private View nextFrameView;
    private final Runnable invalidateNextFrame = () -> {
        final View view = nextFrameView;
        nextFrameView = null;
        if (view != null && view.isAttachedToWindow() && view.getWindowVisibility() == View.VISIBLE && view.isShown()) {
            view.invalidate();
        }
    };

    public ChatWallpaperSnow() {
        thinPaint.setColor(flakeColor);
        thinPaint.setStrokeCap(Paint.Cap.ROUND);
        thinPaint.setStyle(Paint.Style.STROKE);
        thickPaint.set(thinPaint);
    }

    private void spawnFlake(View view) {
        final float top = Math.min(AndroidUtilities.statusBarHeight, view.getHeight());
        final float bottom = Math.max(top, view.getHeight() - AndroidUtilities.dp(20));
        final Flake flake = spareFlakes.isEmpty()
                ? new Flake() : spareFlakes.remove(spareFlakes.size() - 1);
        flake.x = Utilities.random.nextFloat() * view.getWidth();
        flake.y = top + Utilities.random.nextFloat() * (bottom - top);
        final double angle = Math.toRadians(70 + Utilities.random.nextInt(40));
        final float speed = (20 + Utilities.random.nextFloat() * 4) / 500f;
        flake.vx = (float) Math.cos(angle) * speed;
        flake.vy = (float) Math.sin(angle) * speed;
        flake.age = 0;
        flake.lifetime = 3000 + Utilities.random.nextInt(2000);
        flake.thin = Utilities.random.nextBoolean();
        flakes.add(flake);
    }

    public void draw(View view, Canvas canvas) {
        if (!WinterAppearance.hasWallpaperSnow() || !view.isShown() || view.getWindowVisibility() != View.VISIBLE
                || view.getWidth() <= 0 || view.getHeight() <= 0) {
            lastFrame = 0;
            return;
        }
        if (!LiteMode.isEnabled(LiteMode.FLAG_CHAT_BACKGROUND)) {
            lastFrame = 0;
            return;
        }
        final long now = SystemClock.uptimeMillis();
        final float delta = lastFrame == 0 ? FRAME_DURATION : Math.min(32, now - lastFrame);
        lastFrame = now;
        final int color = WinterAppearance.isHolidayStyleEnabled() ? 0xffd9efff : 0xffe6e6e6;
        if (flakeColor != color) {
            flakeColor = color;
            thinPaint.setColor(color);
            thickPaint.setColor(color);
        }
        if (paintDensity != AndroidUtilities.density) {
            paintDensity = AndroidUtilities.density;
            thinPaint.setStrokeWidth(AndroidUtilities.dp(1f));
            thickPaint.setStrokeWidth(AndroidUtilities.dp(2.5f));
        }
        int thinEnd = 0;
        int thickStart = opaquePoints.length;
        for (int i = flakes.size() - 1; i >= 0; i--) {
            final Flake flake = flakes.get(i);
            flake.age += delta;
            if (flake.age >= flake.lifetime) {
                final int last = flakes.size() - 1;
                if (i != last) {
                    flakes.set(i, flakes.get(last));
                }
                flakes.remove(last);
                spareFlakes.add(flake);
                continue;
            }
            flake.x += flake.vx * delta;
            flake.y += flake.vy * delta;
            // Fully visible flakes share one buffer, filled from opposite ends.
            if (flake.age >= 200f && flake.lifetime - flake.age >= 2000f) {
                if (flake.thin) {
                    opaquePoints[thinEnd++] = flake.x;
                    opaquePoints[thinEnd++] = flake.y;
                } else {
                    opaquePoints[--thickStart] = flake.y;
                    opaquePoints[--thickStart] = flake.x;
                }
                continue;
            }
            final float alpha = flake.age < 200f
                    ? AndroidUtilities.accelerateInterpolator.getInterpolation(flake.age / 200f)
                    : AndroidUtilities.decelerateInterpolator.getInterpolation(Math.min(1f, (flake.lifetime - flake.age) / 2000f));
            final Paint paint = flake.thin ? thinPaint : thickPaint;
            paint.setAlpha(Math.round(255 * alpha));
            canvas.drawPoint(flake.x, flake.y, paint);
        }

        if (thinEnd > 0) {
            thinPaint.setAlpha(255);
            canvas.drawPoints(opaquePoints, 0, thinEnd, thinPaint);
        }
        if (thickStart < opaquePoints.length) {
            thickPaint.setAlpha(255);
            canvas.drawPoints(opaquePoints, thickStart, opaquePoints.length - thickStart, thickPaint);
        }

        spawnFrames += delta / FRAME_DURATION;
        while (spawnFrames >= 1f) {
            spawnFrames -= 1f;
            for (int i = 0; i < 10 && flakes.size() < MAX_FLAKES; i++) {
                if (Utilities.random.nextFloat() > 0.7f) {
                    spawnFlake(view);
                }
            }
        }
        if (nextFrameView == null && view.isAttachedToWindow()) {
            nextFrameView = view;
            if (!view.postDelayed(invalidateNextFrame, FRAME_DELAY)) {
                nextFrameView = null;
            }
        }
    }
}
