package app.linkigram.rewind;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

import androidx.core.content.ContextCompat;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

import java.util.Calendar;
import java.util.GregorianCalendar;

import app.exteraless.motion.LinkiMotion;
import app.nimarkogram.messenger.appearance.LinkiGramYouTheme;
import app.nimarkogram.messenger.appearance.MaterialYou;

import static org.telegram.messenger.AndroidUtilities.dpf2;

/** Local entry in the stories strip. Never creates a peer, uploads a story or marks one read. */
public final class RewindStory {
    private static long midnight;
    private static long dayStart;
    private static boolean season;

    private RewindStory() {}

    public static int year() {
        return RewindYear.featured(new GregorianCalendar());
    }

    public static long untilTomorrow() {
        long now = System.currentTimeMillis();
        if (now >= midnight || now < dayStart) {
            Calendar date = new GregorianCalendar();
            season = RewindYear.inSeason(date);
            date.set(Calendar.HOUR_OF_DAY, 0);
            date.set(Calendar.MINUTE, 0);
            date.set(Calendar.SECOND, 0);
            date.set(Calendar.MILLISECOND, 0);
            dayStart = date.getTimeInMillis();
            date.add(Calendar.DAY_OF_YEAR, 1);
            midnight = date.getTimeInMillis();
        }
        return Math.max(1000, midnight - now + 100);
    }

    public static boolean visible(int account) {
        untilTomorrow();
        UserConfig config = UserConfig.getInstance(account);
        return season && config.isClientActivated() && config.getPreferences().getBoolean(RewindStore.SHOW, true);
    }

    static void setVisible(int account, boolean visible) {
        UserConfig.getInstance(account).getPreferences().edit().putBoolean(RewindStore.SHOW, visible).apply();
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.storiesUpdated);
    }

    public static void hide(BaseFragment fragment) {
        if (fragment.getParentActivity() == null) return;
        fragment.showDialog(new AlertDialog.Builder(fragment.getParentActivity())
                .setTitle(LocaleController.getString(R.string.RewindStory))
                .setMessage(LocaleController.getString(R.string.RewindHideInfo))
                .setPositiveButton(LocaleController.getString(R.string.Hide),
                        (d, which) -> setVisible(fragment.getCurrentAccount(), false))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null).create());
    }

    public static void open(BaseFragment fragment) {
        if (fragment.getParentActivity() != null) {
            fragment.presentFragment(new RewindActivity(fragment.getCurrentAccount(), year(), false, false));
        }
    }

    /** Reused shaders in normalized coordinates. No animator or callback outlives the story cell. */
    public static final class Badge {
        private final View parent;
        private final Drawable logo;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);

        public Badge(View parent) {
            this.parent = parent;
            logo = ContextCompat.getDrawable(parent.getContext(), R.drawable.linkigram_brand_mark).mutate();
            logo.setBounds(-60, -60, 60, 60);
            int seed = MaterialYou.enabled() ? LinkiGramYouTheme.paletteSeed() : 0xff653beb;
            fill.setShader(new LinearGradient(-75, -80, 80, 90, new int[]{
                    0xffda427b, androidx.core.graphics.ColorUtils.blendARGB(seed, 0xff6326bd, .55f), 0xff322269
            }, null, Shader.TileMode.CLAMP));
            ring.setShader(new SweepGradient(0, 0, new int[]{
                    0xffffb550, 0xffff487f, 0xff9951ff, 0xff46c4ee, 0xffffb550
            }, null));
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeCap(Paint.Cap.ROUND);
            ring.setStrokeWidth(9);
        }

        public void draw(Canvas canvas, float x, float y, float radius, float alpha, boolean expanded) {
            if (radius <= 0 || alpha <= 0) return;
            boolean animate = expanded && LinkiMotion.active(LinkiMotion.Key.MICRO) && !LinkiMotion.light();
            int opacity = Math.round(255 * alpha);
            fill.setAlpha(opacity);
            ring.setAlpha(opacity);
            logo.setAlpha(opacity);
            int state = canvas.save();
            canvas.translate(x, y);
            float scale = radius / 100f;
            canvas.scale(scale, scale);
            canvas.drawCircle(0, 0, 97, fill);
            logo.draw(canvas);
            if (animate) {
                canvas.rotate((SystemClock.uptimeMillis() % 6000L) * .06f);
                parent.postInvalidateDelayed(33);
            }
            float outer = expanded ? 100 + dpf2(3) / scale : 107;
            canvas.drawArc(-outer, -outer, outer, outer, -82, 211, false, ring);
            canvas.drawArc(-outer, -outer, outer, outer, 144, 119, false, ring);
            canvas.restoreToCount(state);
        }
    }
}
