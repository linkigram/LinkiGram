package app.linkigram.rewind;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import app.exteraless.motion.LinkiMotion;
import app.nimarkogram.messenger.appearance.ClientTheme;
import app.nimarkogram.messenger.appearance.MaterialYou;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

final class RewindLoading extends LinearLayout {
    private final TextView stage;
    private final Dial dial;
    private final int ink, surface, accent;

    RewindLoading(Context context, Runnable cancel) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        setPadding(dp(24), dp(12), dp(24), dp(12));
        boolean dark = Theme.isCurrentThemeDark();
        ClientTheme.Palette palette = ClientTheme.materialPalette(dark);
        ink = palette != null ? palette.color(ClientTheme.ON_SURFACE) : dark ? 0xfffcf4ff : 0xff1d1723;
        surface = palette != null ? palette.color(ClientTheme.BACKGROUND) : dark ? 0xff141223 : 0xfffff8ef;
        accent = palette != null ? palette.color(ClientTheme.PRIMARY) : dark ? 0xffc7abff : 0xff622bc5;
        setBackgroundColor(surface);
        dial = new Dial(context);
        addView(dial, new LayoutParams(dp(176), dp(176)));
        addView(RewindUi.label(context, getString(R.string.LinkiRewind), ink, MaterialYou.Type.HEADLINE_LARGE),
                LayoutHelper.createLinear(-1, -2, 0, 12, 0, 6));
        stage = RewindUi.label(context, getString(R.string.RewindPreparing), ink, MaterialYou.Type.BODY_LARGE);
        stage.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(stage, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 24));
        addView(RewindUi.button(context, R.string.Cancel, accent, RewindArt.legible(surface, accent), v -> cancel.run()),
                new LayoutParams(-2, dp(48)));
    }

    void update(RewindAnalysis.Stage step, int percent) {
        int text;
        switch (step) {
            case HISTORY: text = R.string.RewindOnline; break;
            case MESSAGES: text = R.string.SearchMessages; break;
            case MUSIC: text = R.string.Music; break;
            case SAVE: text = R.string.RewindSummary; break;
            case DIALOGS: text = R.string.Chats; break;
            default: text = R.string.RewindPreparing; break;
        }
        stage.setText(getString(text) + "  ·  " + percent + "%");
        dial.fraction = percent / 100f;
        dial.invalidate();
    }

    private final class Dial extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RewindStory.Badge badge = new RewindStory.Badge(this);
        float fraction;
        float progress;

        Dial(Context context) {
            super(context);
            paint.setStrokeWidth(dp(6));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(accent);
        }

        @Override protected void onDraw(Canvas canvas) {
            float x = getWidth() / 2f, y = getHeight() / 2f;
            boolean motion = LinkiMotion.active(LinkiMotion.Key.MICRO) && !LinkiMotion.light();
            progress += (fraction - progress) * (motion ? .13f : 1);
            float pulse = motion ? (float) Math.sin(SystemClock.uptimeMillis() * .004) : 0;
            badge.draw(canvas, x, y, dp(43) + dp(3) * pulse, 1, motion);
            paint.setAlpha(38);
            canvas.drawCircle(x, y, dp(74), paint);
            paint.setAlpha(255);
            float radius = dp(74);
            canvas.drawArc(x - radius, y - radius, x + radius, y + radius,
                    -90, 360 * progress, false, paint);
        }
    }
}
