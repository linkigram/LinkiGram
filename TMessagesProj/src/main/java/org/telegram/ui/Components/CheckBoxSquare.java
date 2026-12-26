/*
 * This is the source code of Telegram for Android v. 5.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.ui.Components;

import app.nimarkogram.messenger.appearance.MaterialYou;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import androidx.core.graphics.ColorUtils;
import android.graphics.RectF;
import android.view.View;

import androidx.annotation.Keep;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;

public class CheckBoxSquare extends View {

    private RectF rectF;

    private Bitmap drawBitmap;
    private Canvas drawCanvas;

    private float progress;
    private ObjectAnimator checkAnimator;
    private MaterialCheckAnimation materialAnimation;

    private boolean attachedToWindow;
    private boolean isChecked;
    private boolean isDisabled;
    private final boolean isAlert;
    private final Paint indicator = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path mark = new Path();

    private final static float progressBounceDiff = 0.2f;

    private int key1;
    private int key2;
    private int key3;
    private final Theme.ResourcesProvider resourcesProvider;

    public CheckBoxSquare(Context context, boolean alert) {
        this(context, alert, null);
    }

    public CheckBoxSquare(Context context, boolean alert, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        if (Theme.checkboxSquare_backgroundPaint == null) {
            Theme.createCommonResources(context);
        }

        isAlert = alert;
        key1 = isAlert ? Theme.key_dialogCheckboxSquareUnchecked : Theme.key_checkboxSquareUnchecked;
        key2 = isAlert ? Theme.key_dialogCheckboxSquareBackground : Theme.key_checkboxSquareBackground;
        key3 = isAlert ? Theme.key_dialogCheckboxSquareCheck : Theme.key_checkboxSquareCheck;

        rectF = new RectF();
        if (!MaterialYou.enabled()) prepareBitmap();
    }

    public void setColors(int unchecked, int checked, int check) {
        key1 = unchecked;
        key2 = checked;
        key3 = check;
        invalidate();
    }

    @Keep
    public void setProgress(float value) {
        if (progress == value) {
            return;
        }
        progress = value;
        invalidate();
    }

    @Keep
    public float getProgress() {
        return progress;
    }

    private void cancelCheckAnimator() {
        if (materialAnimation != null) materialAnimation.cancel();
        if (checkAnimator != null) {
            checkAnimator.cancel();
        }
    }

    private void animateToCheckedState(boolean newCheckedState) {
        checkAnimator = ObjectAnimator.ofFloat(this, "progress", newCheckedState ? 1 : 0);
        checkAnimator.setDuration(300);
        checkAnimator.start();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attachedToWindow = true;
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        attachedToWindow = false;
        cancelCheckAnimator();
        setProgress(isChecked ? 1f : 0f);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
    }

    public void setChecked(boolean checked, boolean animated) {
        if (checked == isChecked) {
            return;
        }
        isChecked = checked;
        if (attachedToWindow && animated && MaterialYou.motionEnabled()) {
            if (materialAnimation == null) materialAnimation = new MaterialCheckAnimation(this::setProgress);
            materialAnimation.start(progress, checked ? 1f : 0f);
        } else if (attachedToWindow && animated && !MaterialYou.enabled()) {
            cancelCheckAnimator();
            animateToCheckedState(checked);
        } else {
            cancelCheckAnimator();
            setProgress(checked ? 1.0f : 0.0f);
        }
    }

    public void setDisabled(boolean disabled) {
        isDisabled = disabled;
        invalidate();
    }

    public boolean isChecked() {
        return isChecked;
    }

    private void prepareBitmap() {
        int side = AndroidUtilities.dp(18);
        drawBitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        drawCanvas = new Canvas(drawBitmap);
    }

    private void drawMaterialCheck(Canvas canvas) {
        float scale = Math.min(AndroidUtilities.density, Math.min(getWidth(), getHeight()) / 18f);
        canvas.save();
        canvas.translate(getWidth() / 2f - 9 * scale, getHeight() / 2f - 9 * scale);
        canvas.scale(scale, scale);
        int color = ColorUtils.blendARGB(getThemedColor(key1), getThemedColor(key2), progress);
        if (isDisabled || !isEnabled()) color = Theme.multAlpha(getThemedColor(Theme.key_windowBackgroundWhiteBlackText), .38f);
        indicator.setColor(color);
        indicator.setStyle(Paint.Style.STROKE);
        indicator.setStrokeWidth(2f);
        canvas.drawRoundRect(1, 1, 17, 17, 1, 1, indicator);
        if (progress > 0) {
            indicator.setStyle(Paint.Style.FILL);
            indicator.setColor(Theme.multAlpha(color, progress));
            canvas.drawRect(2, 2, 16, 16, indicator);
            indicator.setColor(getThemedColor(key3));
            indicator.setStyle(Paint.Style.STROKE);
            mark.rewind();
            mark.moveTo(3.5f, 9);
            float first = Math.min(progress * 3f, 1f);
            mark.lineTo(3.5f + 3.5f * first, 9 + 3.5f * first);
            if (first == 1f) {
                float second = (progress * 3f - 1f) / 2f;
                mark.lineTo(7 + 7.5f * second, 12.5f - 7.5f * second);
            }
            canvas.drawPath(mark, indicator);
        }
        canvas.restore();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (getVisibility() != VISIBLE) {
            return;
        }

        if (MaterialYou.enabled()) {
            drawMaterialCheck(canvas);
            return;
        }
        if (drawBitmap == null) prepareBitmap();
        float checkProgress;
        float bounceProgress;
        int uncheckedColor = getThemedColor(key1);
        int color = getThemedColor(key2);
        if (progress <= 0.5f) {
            bounceProgress = checkProgress = progress / 0.5f;
            int rD = (int) ((Color.red(color) - Color.red(uncheckedColor)) * checkProgress);
            int gD = (int) ((Color.green(color) - Color.green(uncheckedColor)) * checkProgress);
            int bD = (int) ((Color.blue(color) - Color.blue(uncheckedColor)) * checkProgress);
            int c = Color.rgb(Color.red(uncheckedColor) + rD, Color.green(uncheckedColor) + gD, Color.blue(uncheckedColor) + bD);
            Theme.checkboxSquare_backgroundPaint.setColor(c);
        } else {
            bounceProgress = 2.0f - progress / 0.5f;
            checkProgress = 1.0f;
            Theme.checkboxSquare_backgroundPaint.setColor(color);
        }
        if (isDisabled) {
            Theme.checkboxSquare_backgroundPaint.setColor(getThemedColor(isAlert ? Theme.key_dialogCheckboxSquareDisabled : Theme.key_checkboxSquareDisabled));
        }
        float bounce = AndroidUtilities.dp(1) * bounceProgress;
        rectF.set(bounce, bounce, AndroidUtilities.dp(18) - bounce, AndroidUtilities.dp(18) - bounce);

        drawBitmap.eraseColor(0);
        drawCanvas.drawRoundRect(rectF, AndroidUtilities.dp(4), AndroidUtilities.dp(4), Theme.checkboxSquare_backgroundPaint);

        if (checkProgress != 1) {
            float rad = Math.min(AndroidUtilities.dp(7), AndroidUtilities.dp(7) * checkProgress + bounce);
            rectF.set(AndroidUtilities.dp(1.33f) + rad, AndroidUtilities.dp(1.33f) + rad, AndroidUtilities.dp(16.66f) - rad, AndroidUtilities.dp(16.66f) - rad);
            drawCanvas.drawRoundRect(rectF, AndroidUtilities.dp(3), AndroidUtilities.dp(3), Theme.checkboxSquare_eraserPaint);
        }

        if (progress > 0.5f) {
            Theme.checkboxSquare_checkPaint.setColor(getThemedColor(key3));

            int endX = (int) (AndroidUtilities.dp(7) - AndroidUtilities.dp(3) * (1.0f - bounceProgress));
            int endY = (int) (AndroidUtilities.dpf2(13) - AndroidUtilities.dp(3) * (1.0f - bounceProgress));
            drawCanvas.drawLine(AndroidUtilities.dp(7), (int) AndroidUtilities.dpf2(13), endX, endY, Theme.checkboxSquare_checkPaint);

            endX = (int) (AndroidUtilities.dpf2(7) + AndroidUtilities.dp(7) * (1.0f - bounceProgress));
            endY = (int) (AndroidUtilities.dpf2(13) - AndroidUtilities.dp(7) * (1.0f - bounceProgress));
            drawCanvas.drawLine((int) AndroidUtilities.dpf2(7), (int) AndroidUtilities.dpf2(13), endX, endY, Theme.checkboxSquare_checkPaint);
        }
        canvas.drawBitmap(drawBitmap, 0, 0, null);
    }

    protected int getThemedColor(int key) {
        return Theme.getColor(key, resourcesProvider);
    }
}
