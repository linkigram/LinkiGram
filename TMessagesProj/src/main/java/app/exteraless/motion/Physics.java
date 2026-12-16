package app.exteraless.motion;

/** Damped unit mass. Retargeting changes only the endpoint, preserving momentum. */
public final class Physics {
    public float x, velocity, target;

    public void snap(float value) {
        x = target = value;
        velocity = 0;
    }

    public boolean step(float seconds, float stiffness, float ratio, float epsilon) {
        float damping = 2 * ratio * (float) Math.sqrt(stiffness);
        for (float dt = Math.min(seconds, .08f); dt > 0;) {
            float h = Math.min(.003f, dt);
            velocity += (stiffness * (target - x) - damping * velocity) * h;
            x += velocity * h;
            dt -= h;
        }
        if (Math.abs(x - target) < epsilon && Math.abs(velocity) < epsilon * 10) {
            snap(target);
            return false;
        }
        return true;
    }

    public static int clamp(int value, int min, int max) {
        return Math.max(min,Math.min(max,value));
    }

    public static boolean returnToStart(float x, float width, float vx, float vy, float threshold) {
        if (Math.abs(vx) > Math.abs(vy) && Math.abs(vx) >= threshold) return vx < 0;
        return x + vx*.075f < width*.28f;
    }

    public static float response(float t, float ratio, float initial) {
        if (t <= 0 || t >= 1) return t;
        double w = 8.0 / ratio;
        double b = w * Math.sqrt(1 - ratio * ratio);
        double rest = Math.exp(-8 * t) * (Math.cos(b * t) + (8 - initial) * Math.sin(b * t) / b);
        return (float)(1 - rest);
    }
}
