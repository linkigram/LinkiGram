package org.telegram.ui.Components.blur3;

import android.graphics.Color;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;

import app.exteraless.appearance.AppearanceConfig;

@RequiresApi(33)
public final class LiquidGlassEffect {

    public enum Material { REGULAR, CLEAR }

    public static final int CAPTURE_OUTSET_DP = 16;

    private static String source;
    private static boolean unsupported;
    private static final String[] UNIFORMS = {
        "geometry", "radius", "optics", "scene", "material", "tint", "arrow", "arrow_axis", "dock", "merge"
    };

    private final RenderNode node;
    private final RuntimeShader shader;
    private final float[] uniforms = new float[UNIFORMS.length * 4];
    private boolean dirty = true;
    private boolean applied;

    private LiquidGlassEffect(RenderNode node, RuntimeShader shader) {
        this.node = node;
        this.shader = shader;
    }

    @Nullable
    public static LiquidGlassEffect create(RenderNode node) {
        if (unsupported) {
            return null;
        }
        try {
            if (source == null) {
                source = AndroidUtilities.readRes(R.raw.liquid_glass_shader);
            }
            return new LiquidGlassEffect(node, new RuntimeShader(source));
        } catch (IllegalArgumentException e) {
            unsupported = true;
            FileLog.e(e);
            return null;
        }
    }

    public void setArrow(float axisX, float axisY, float dirX, float dirY, float height, float tipRadius,
                         float filletRadius, float stripe, int downsample) {
        final float scale = 1f / downsample;
        set(6, height * scale, tipRadius * scale, filletRadius * scale, stripe * scale);
        set(7, axisX * scale, axisY * scale, dirX, dirY);
    }

    public void setDock(float y, float halfWidth, float halfHeight, float smoothing) {
        set(8, 0f, y, halfWidth, halfHeight);
        set(9, smoothing, 0f, 0f, 0f);
    }

    public void update(float centerX, float centerY, float width, float height,
                       float topLeft, float topRight, float bottomRight, float bottomLeft,
                       float bezel, float intensity, float index, int downsample, int color,
                       Material material, float light, float press, float opacity) {
        final float scale = 1f / downsample;
        set(0, centerX * scale, centerY * scale, width * scale / 2f, height * scale / 2f);
        set(1, topLeft * scale, topRight * scale, bottomRight * scale, bottomLeft * scale);
        set(2, bezel * scale, Math.max(0f, intensity), Math.max(1f, index), AndroidUtilities.density * scale);
        set(3, 0.5f, 0.5f, Math.max(0.5f, node.getWidth() - 0.5f), Math.max(0.5f, node.getHeight() - 0.5f));
        final float tintOpacity = 1f - AppearanceConfig.glassTransparency() / 100f;
        set(5, Color.red(color) / 255f, Color.green(color) / 255f, Color.blue(color) / 255f, tintOpacity);
        setLighting(material, light, press, opacity);
    }

    public void setLighting(Material material, float light, float press, float opacity) {
        set(4, material == Material.CLEAR ? 1f : 0f, clamp(light), clamp(press), clamp(opacity));
        if (dirty || !applied) {
            node.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "img"));
            dirty = false;
            applied = true;
        }
    }

    public void detach() {
        node.setRenderEffect(null);
        applied = false;
    }

    private void set(int slot, float x, float y, float z, float w) {
        final int i = slot * 4;
        if (applied && uniforms[i] == x && uniforms[i + 1] == y && uniforms[i + 2] == z && uniforms[i + 3] == w) {
            return;
        }
        shader.setFloatUniform(UNIFORMS[slot], x, y, z, w);
        uniforms[i] = x;
        uniforms[i + 1] = y;
        uniforms[i + 2] = z;
        uniforms[i + 3] = w;
        dirty = true;
    }

    private static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
