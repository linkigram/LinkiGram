package app.exteraless.player;

import app.nimarkogram.messenger.appearance.MaterialYou;
import app.exteraless.motion.LinkiMotion;
import app.exteraless.motion.LinkiMotion.Key;

public final class Spring {

    private final float stiffness;
    private final float damping;
    private final float epsilon;
    public float value;
    public float target;
    private float velocity;

    public Spring(float value, float stiffness, float dampingRatio, float epsilon) {
        this.value = value;
        this.target = value;
        if (MaterialYou.enabled()) {
            MaterialYou.Spring token = dampingRatio >= 1f
                    ? MaterialYou.Spring.DEFAULT_EFFECTS : MaterialYou.Spring.DEFAULT_SPATIAL;
            stiffness = token.stiffness;
            dampingRatio = token.damping;
        }
        this.stiffness = stiffness;
        this.damping = 2f * dampingRatio * (float) Math.sqrt(stiffness);
        this.epsilon = epsilon;
    }

    public void snap(float v) {
        value = v;
        target = v;
        velocity = 0;
    }

    public boolean settled() {
        return Math.abs(value - target) < epsilon && Math.abs(velocity) < epsilon * 10f;
    }

    public boolean step(float dt) {
        if (settled()) {
            value = target;
            velocity = 0;
            return false;
        }
        boolean motion = LinkiMotion.active(Key.PLAYER);
        if (MaterialYou.enabled()) {
            if (!motion || !MaterialYou.motionEnabled()) {
                snap(target);
                return false;
            }
            // The expressive forces already specify the damping and stiffness.
            motion = false;
        }
        float k = motion ? stiffness * LinkiMotion.force()/500f : stiffness;
        float drag = motion ? 2f * (float)Math.sqrt(k)*LinkiMotion.damping() : damping;
        float remaining = Math.min(dt * (motion ? LinkiMotion.speed() : 1f), 0.064f);
        while (remaining > 0f) {
            float h = Math.min(remaining, 0.008f);
            float a = -k * (value - target) - drag * velocity;
            velocity += a * h;
            value += velocity * h;
            remaining -= h;
        }
        if (settled()) {
            value = target;
            velocity = 0;
            return false;
        }
        return true;
    }
}
