package org.telegram.ui.Components;

import androidx.dynamicanimation.animation.FloatValueHolder;
import androidx.dynamicanimation.animation.SpringAnimation;

import app.nimarkogram.messenger.appearance.MaterialYou;

/** Reversible critically damped progress for check marks and radio dots. */
final class MaterialCheckAnimation {
    interface Target {
        void setProgress(float value);
    }

    private final SpringAnimation animation = new SpringAnimation(new FloatValueHolder(0f));

    MaterialCheckAnimation(Target target) {
        animation.setMinimumVisibleChange(0.001f);
        animation.addUpdateListener((anim, value, velocity) -> target.setProgress(value));
    }

    void start(float progress, float to) {
        if (animation.isRunning()) {
            animation.animateToFinalPosition(to);
        } else {
            animation.setSpring(MaterialYou.Spring.FAST_EFFECTS.force(to));
            animation.setStartValue(progress);
            animation.start();
        }
    }

    void cancel() {
        animation.cancel();
    }
}
