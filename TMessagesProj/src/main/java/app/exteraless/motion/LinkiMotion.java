package app.exteraless.motion;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.animation.Interpolator;
import org.telegram.messenger.SharedConfig;

public final class LinkiMotion {
    public enum Key {
        ENABLE(1), PROFILE(1,0,3), SPEED(100,50,180), FORCE(500,180,950), DAMP(82,60,98),
        STRETCH(100,0,160), NAV(1), SHARED(1), PLAYER(1), GLASS(1), MICRO(1), ADAPT(1), SYSTEM(1),
        MASK(0), SHAPE(0,0,Contours.COUNT-1), MODE(0,0,4), PERIOD(8,3,30), REVERSE(0), PHOTO(0),
        LIST(1), CHAT(1), PERSONAL(1);
        public final int def, min, max;
        public volatile int value;
        Key(int d) { this(d,0,1); }
        Key(int d, int l, int h) { value = def = d; min = l; max = h; }
        public boolean on() { return value != 0; }
        public void set(int v) {
            if (this == SHAPE) AvatarMask.beforeChange();
            value = Physics.clamp(v,min,max);
            prefs.edit().putInt(name(), value).apply();
        }
    }

    private static SharedPreferences prefs;
    private static PowerManager power;
    private static long check, simplifyUntil;
    private static boolean saving;

    public static void init(Context context) {
        power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        prefs = context.getSharedPreferences("linkimotion", Context.MODE_PRIVATE);
        if (!prefs.contains("migration")) {
            SharedPreferences old = context.getSharedPreferences("nimarkoconfig", Context.MODE_PRIVATE);
            prefs.edit().putInt("MASK", old.getBoolean("margy_avatars", false) ? 1 : 0)
                    .putInt("SHAPE", old.getInt("margy_avatar_shape", 0))
                    .putInt("MODE", old.getBoolean("margy_avatar_rotation", false) ? 1 : 0)
                    .putBoolean("migration", true).apply();
        }
        for (Key k : Key.values()) k.value = Physics.clamp(prefs.getInt(k.name(), k.def),k.min,k.max);
    }

    public static boolean saving() {
        long now = SystemClock.uptimeMillis();
        if (now >= check) {
            saving = power != null && power.isPowerSaveMode();
            check = now + 1000;
        }
        return saving;
    }

    public static boolean active(Key feature) {
        return Key.ENABLE.on() && feature.on() && (!Key.SYSTEM.on() ||
                (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled()) && SharedConfig.animationsEnabled());
    }

    public static boolean light() {
        return Key.ADAPT.on() && (saving() || SystemClock.uptimeMillis() < simplifyUntil);
    }

    public static void frame(long delta, float hz) {
        if (delta > 1800f / Math.max(60, hz) && delta < 120) simplifyUntil = SystemClock.uptimeMillis() + 480;
    }

    public static float speed() { return Key.SPEED.value / 100f; }
    public static float force() {
        switch (Key.PROFILE.value) {
            case 1: return 380;
            case 2: return 640;
            case 3: return Key.FORCE.value;
            default: return 500;
        }
    }
    public static float damping() {
        if (light()) return .97f;
        switch (Key.PROFILE.value) {
            case 1: return .94f;
            case 2: return .71f;
            case 3: return Key.DAMP.value / 100f;
            default: return .85f;
        }
    }
    public static float stretch() { return light() ? 0 : Key.STRETCH.value / 100f; }

    public static float stiffness(Key feature, float fallback) {
        return active(feature) ? force()*speed()*speed() : fallback;
    }

    public static float ratio(Key feature, float fallback) {
        return active(feature) ? damping() : fallback;
    }

    public static int time(Key feature, int ms) {
        return active(feature) ? Math.max(1, Math.round(ms * (float)Math.sqrt(500f / force()) / speed())) : ms;
    }
    public static Interpolator bounded(Key key, Interpolator original) {
        if (!active(key)) return original;
        float ratio = Math.max(.85f,damping());
        return t -> Math.max(0,Math.min(1,Physics.response(t,ratio,0)));
    }

    public static Interpolator curve(Key feature, Interpolator original) {
        return active(feature) ? release(0) : original;
    }
    public static Interpolator release(float velocity) {
        float ratio = damping();
        return t -> Physics.response(t, ratio, velocity);
    }
}
