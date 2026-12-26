package app.exteraless.appearance;

import android.graphics.RectF;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;

public final class Material3SwitchHelper {

    private static final float[] ICON_CROSS = {6f, 6f, 18f, 18f, 6f, 18f, 18f, 6f};
    private static final float[] ICON_CHECK = {4.5f, 13.1f, 9f, 17.6f, 9f, 17.6f, 19.8f, 6.8f};
    private Material3SwitchHelper() {
    }

    private static float scaled(float value) {
        return AndroidUtilities.dpf2(value);
    }

    public static int stateLayerRadius() {
        return (int) scaled(20f);
    }

    public static void setTrackBounds(RectF rect, int width, int height) {
        float halfWidth = scaled(26f);
        float halfHeight = scaled(16f);
        float cx = width / 2f;
        float cy = height / 2f;
        rect.set(cx - halfWidth, cy - halfHeight, cx + halfWidth, cy + halfHeight);
    }

    public static float trackOutlineWidth() {
        return scaled(2f);
    }

    public static float thumbCenterX(int width, float progress) {
        return width / 2f + (progress * 2f - 1f) * scaled(10f);
    }

    public static void setThumbBounds(RectF rect, float cx, float cy, float progress, float iconFactor, float pressed) {
        float unselected = AndroidUtilities.lerp(8f, 12f, iconFactor);
        float radius = AndroidUtilities.lerp(unselected, 12f, Utilities.clamp01(progress));
        float r = scaled(AndroidUtilities.lerp(radius, 14f, pressed));
        rect.set(cx - r, cy - r, cx + r, cy + r);
    }

    public static float thumbIconScale(int width, int height) {
        return scaled(16f) / Math.max(width, height);
    }

    private static float iconGrid(float value) {
        return scaled(value * 16f / 24f);
    }

    public static float iconStrokeWidth() {
        return iconGrid(2f);
    }

    public static void setCheckIconLines(float[] lines, float cx, float cy, float progress) {
        float t = Utilities.clamp01(progress);
        for (int i = 0; i < lines.length; i++) {
            lines[i] = iconGrid(AndroidUtilities.lerp(ICON_CROSS[i], ICON_CHECK[i], t) - 12f) + (i % 2 == 0 ? cx : cy);
        }
    }

    public static float clockHandLength(boolean longHand) {
        return iconGrid(longHand ? 8.5f : 6.8f);
    }
}
