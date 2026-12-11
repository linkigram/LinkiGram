package org.telegram.ui.Components.glass;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.RectF;
import android.graphics.RenderNode;

import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.Components.blur3.LiquidGlassEffect;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;

@RequiresApi(33)
public final class TabCapsuleLens {
    private final RenderNode scene = new RenderNode("TabCapsule");
    private final LiquidGlassEffect lens = LiquidGlassEffect.create(scene);

    public boolean isReady() {
        return lens != null;
    }

    public boolean draw(Canvas canvas, BlurredBackgroundDrawable panel, RectF dock,
                        float width, float height, float lift, int tint) {
        if (lens == null || width <= 0f || height <= 0f) {
            return false;
        }
        final float x = dock.centerX();
        final float y = dock.centerY() - AndroidUtilities.dpf2(3f) * lift;
        final float merge = AndroidUtilities.dpf2(3f) * 4f * lift * (1f - lift);
        final int padding = AndroidUtilities.dp(LiquidGlassEffect.CAPTURE_OUTSET_DP);
        final int left = (int) Math.floor(Math.min(dock.left, x - width / 2f)) - padding;
        final int top = (int) Math.floor(Math.min(dock.top, y - height / 2f)) - padding;
        final int right = (int) Math.ceil(Math.max(dock.right, x + width / 2f)) + padding;
        final int bottom = (int) Math.ceil(Math.max(dock.bottom, y + height / 2f)) + padding;
        scene.setPosition(left, top, right, bottom);
        final Canvas input = scene.beginRecording();
        final boolean captured;
        try {
            input.translate(-left, -top);
            captured = panel.drawBackdrop(input, left, top, right, bottom);
        } finally {
            scene.endRecording();
        }
        if (!captured) {
            scene.discardDisplayList();
            return false;
        }

        final float radius = Math.min(width, height) / 2f;
        lens.setDock(dock.centerY() - y, dock.width() / 2f, dock.height() / 2f, merge);
        final float light = x / Math.max(1f, panel.getBounds().width());
        final int glassTint = (tint & 0x00FFFFFF) | (Math.min(Color.alpha(tint), 115) << 24);
        lens.update(x - left, y - top, width, height, radius, radius, radius, radius,
                Math.min(radius * 0.6f, AndroidUtilities.dpf2(10)), 1.24f, 1.5f, 1,
                glassTint, panel.getLiquidGlassMaterial(), light, lift, Math.min(1f, lift * 4f));
        canvas.drawRenderNode(scene);
        return true;
    }

    public void clearScene() {
        scene.discardDisplayList();
        if (lens != null) {
            lens.detach();
        }
    }
}
