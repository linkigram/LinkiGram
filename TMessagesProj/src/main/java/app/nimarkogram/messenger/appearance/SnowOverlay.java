package app.nimarkogram.messenger.appearance;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LiteMode;
import androidx.core.view.OneShotPreDrawListener;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;

import java.lang.ref.WeakReference;
import java.util.ArrayList;

import app.nimarkogram.messenger.NimarkoConfig;

/**
 * Снег поверх всего приложения: тонкий слой частиц поверх содержимого
 * каждой активности. Включается настройкой «Снег везде» в оформлении.
 */
public final class SnowOverlay implements Application.ActivityLifecycleCallbacks {

    private static SnowOverlay instance;

    private final ArrayList<Activity> activities = new ArrayList<>();
    private WeakReference<Activity> resumed = new WeakReference<>(null);
    private boolean registered;

    private SnowOverlay() {
    }

    public static SnowOverlay get() {
        if (instance == null) {
            instance = new SnowOverlay();
        }
        return instance;
    }

    /** Перечитывает настройку и сразу включает/выключает снег. */
    public static void apply() {
        get().applyInternal();
    }

    /** Ставится один раз при старте: подписка на активности. */
    public static void install() {
        final SnowOverlay overlay = get();
        overlay.ensureRegistered();
        overlay.applyInternal();
    }

    private void applyInternal() {
        if (!NimarkoConfig.drawSnowEverywhere) {
            detachAll();
            return;
        }
        ensureRegistered();
        final Activity activity = resumed.get();
        if (activity != null) {
            final ViewGroup content = activity.findViewById(android.R.id.content);
            if (content != null && content.getChildCount() == 0) {
                OneShotPreDrawListener.add(content, () -> {
                    if (resumed.get() == activity && NimarkoConfig.drawSnowEverywhere) {
                        attach(activity);
                    }
                });
            } else {
                attach(activity);
            }
        }
    }

    private void ensureRegistered() {
        if (registered) {
            return;
        }
        final Context context = ApplicationLoader.applicationContext;
        if (context instanceof Application) {
            ((Application) context).registerActivityLifecycleCallbacks(this);
            registered = true;
        }
    }

    private void attach(Activity activity) {
        final ViewGroup content = activity.findViewById(android.R.id.content);
        if (content == null) {
            return;
        }
        for (int a = 0, n = content.getChildCount(); a < n; a++) {
            if (content.getChildAt(a) instanceof SnowView) {
                if (!activities.contains(activity)) {
                    activities.add(activity);
                }
                return;
            }
        }
        final SnowView view = new SnowView(activity);
        content.addView(view, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (!activities.contains(activity)) {
            activities.add(activity);
        }
    }

    private void detach(Activity activity) {
        final ViewGroup content = activity.findViewById(android.R.id.content);
        if (content == null) {
            return;
        }
        for (int a = content.getChildCount() - 1; a >= 0; a--) {
            final View child = content.getChildAt(a);
            if (child instanceof SnowView) {
                content.removeViewAt(a);
            }
        }
        activities.remove(activity);
    }

    private void detachAll() {
        for (int a = activities.size() - 1; a >= 0; a--) {
            detach(activities.get(a));
        }
        activities.clear();
    }

    @Override
    public void onActivityResumed(Activity activity) {
        resumed = new WeakReference<>(activity);
        if (!NimarkoConfig.drawSnowEverywhere) {
            return;
        }
        applyInternal();
    }

    @Override
    public void onActivityPaused(Activity activity) {
        if (resumed.get() == activity) {
            resumed = new WeakReference<>(null);
        }
        detach(activity);
    }

    @Override
    public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
    }

    @Override
    public void onActivityStarted(Activity activity) {
    }

    @Override
    public void onActivityStopped(Activity activity) {
    }

    @Override
    public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
    }

    @Override
    public void onActivityDestroyed(Activity activity) {
        detach(activity);
    }

    private static final class SnowView extends View {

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

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final ArrayList<Flake> flakes = new ArrayList<>();
        private final ArrayList<Flake> spareFlakes = new ArrayList<>();
        private long lastFrame;
        private float spawnFrames;

        SnowView(Context context) {
            super(context);
            setClickable(false);
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStyle(Paint.Style.STROKE);
        }

        private void spawnFlake() {
            final float top = Math.min(AndroidUtilities.statusBarHeight, getHeight());
            final float bottom = Math.max(top, getHeight() - AndroidUtilities.dp(20));
            final Flake flake = spareFlakes.isEmpty()
                    ? new Flake() : spareFlakes.remove(spareFlakes.size() - 1);
            flake.x = Utilities.random.nextFloat() * getWidth();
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

        @Override
        protected void onDraw(Canvas canvas) {
            if (!isShown() || getWidth() <= 0 || getHeight() <= 0) {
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
            final int color = Theme.getColor(Theme.key_actionBarDefaultTitle) & 0xffe6e6e6;
            paint.setColor(color);
            for (int i = flakes.size() - 1; i >= 0; i--) {
                final Flake flake = flakes.get(i);
                flake.age += delta;
                if (flake.age >= flake.lifetime) {
                    flakes.remove(i);
                    spareFlakes.add(flake);
                    continue;
                }
                flake.x += flake.vx * delta;
                flake.y += flake.vy * delta;
                final float alpha = flake.age < 200f
                        ? AndroidUtilities.accelerateInterpolator.getInterpolation(flake.age / 200f)
                        : AndroidUtilities.decelerateInterpolator.getInterpolation(Math.min(1f, (flake.lifetime - flake.age) / 2000f));
                paint.setStrokeWidth(AndroidUtilities.dp(flake.thin ? 1f : 2.5f));
                paint.setAlpha(Math.round(255 * alpha));
                canvas.drawPoint(flake.x, flake.y, paint);
            }

            spawnFrames += delta / FRAME_DURATION;
            while (spawnFrames >= 1f) {
                spawnFrames -= 1f;
                for (int i = 0; i < 10 && flakes.size() < MAX_FLAKES; i++) {
                    if (Utilities.random.nextFloat() > 0.7f) {
                        spawnFlake();
                    }
                }
            }
            postInvalidateDelayed(FRAME_DELAY);
        }
    }
}
