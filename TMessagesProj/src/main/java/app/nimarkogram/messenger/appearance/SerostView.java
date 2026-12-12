package app.nimarkogram.messenger.appearance;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.media.SoundPool;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.Cells.ChatMessageCell;
import org.telegram.ui.Components.ChatActivityEnterView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

final class SerostView extends View implements ViewTreeObserver.OnPreDrawListener, NotificationCenter.NotificationCenterDelegate {
    private static final class Cat {
        View anchor;
        float x, bottom, velocity, side;
        long blink, nap, happy;
        boolean falling;
    }

    private final Bitmap image;
    private final int size, height, slop;
    private final Cat[] cats;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint detail = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect visible = new Rect(), surface = new Rect(), target = new Rect();
    private final int[] location = new int[2];
    private final ArrayList<View> spots = new ArrayList<>();
    private final SharedPreferences prefs = FunOverlay.preferences();
    private final Runnable wake = this::invalidate;
    private SoundPool purr;
    private int sample, account;
    private long lastFrame, nextMove, lastPurr;
    private Cat held;
    private float downX, downY, offsetX, offsetY;
    private boolean dragged;

    SerostView(Context context, Bitmap bitmap, int size) {
        super(context);
        image = bitmap;
        this.size = size;
        height = Math.round(size * (float) bitmap.getHeight() / bitmap.getWidth());
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        paint.setAlpha(255 - 51 * Math.min(3, Math.max(0, prefs.getInt("transparency", 0))));
        cats = new Cat[Math.max(1, Math.min(6, prefs.getInt("count", 0) + 1))];
        for (int i = 0; i < cats.length; i++) cats[i] = new Cat();
        detail.setTextSize(dp(14));
        detail.setFakeBoldText(true);
        detail.setShadowLayer(dp(2), 0, 0, Color.DKGRAY);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnPreDrawListener(this);
        account = UserConfig.selectedAccount;
        NotificationCenter.getInstance(account).addObserver(this, NotificationCenter.didReceiveNewMessages);
        if (prefs.getBoolean("purr", true) && prefs.getBoolean("drag", true)) {
            purr = new SoundPool.Builder().setMaxStreams(1).build();
            sample = purr.load(getContext(), R.raw.linki_purr, 1);
        }
        nextMove = 0;
    }

    @Override
    protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnPreDrawListener(this);
        NotificationCenter.getInstance(account).removeObserver(this, NotificationCenter.didReceiveNewMessages);
        if (purr != null) purr.release();
        purr = null;
        held = null;
        removeCallbacks(wake);
        spots.clear();
        for (Cat cat : cats) cat.anchor = null;
        super.onDetachedFromWindow();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (!prefs.getBoolean("jump", true) || args.length < 3 || Boolean.TRUE.equals(args[2])
                || !(args[1] instanceof List<?> messages)) return;
        for (Object item : messages) {
            if (item instanceof MessageObject message && !message.isOut()) {
                for (Cat cat : cats) {
                    if (cat == held || cat.falling) continue;
                    cat.velocity = -dp(380);
                    cat.falling = true;
                    cat.nap = SystemClock.uptimeMillis() + 30000;
                }
                invalidate();
                break;
            }
        }
    }

    private boolean bounds(View view) {
        if (!view.getLocalVisibleRect(surface)) return false;
        if (view instanceof ChatMessageCell cell && !surface.intersect(cell.getBackgroundDrawableLeft(),
                cell.getBackgroundDrawableTop(), cell.getBackgroundDrawableRight(), cell.getBackgroundDrawableBottom())) return false;
        view.getLocationInWindow(location);
        surface.offset(location[0], location[1]);
        surface.left = Math.max(visible.left, surface.left);
        surface.right = Math.min(visible.right, surface.right);
        return surface.top >= visible.top + height && surface.top <= visible.bottom && surface.width() >= size;
    }

    private void collect(View view) {
        if (view == this || !view.isShown() || view.getAlpha() < .5f || view.getWidth() == 0) return;
        if (view instanceof ChatMessageCell || view instanceof ChatActivityEnterView) {
            if (bounds(view)) spots.add(view);
            return;
        }
        if (view.getParent() instanceof RecyclerView && view.getWidth() >= dp(120) && bounds(view)) spots.add(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i));
        }
    }

    void relocate() {
        nextMove = 0;
        invalidate();
    }

    private void chooseSpots(long now) {
        spots.clear();
        collect(getRootView());
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int move = prefs.getInt("move", 2);
        int seconds = move == 1 ? 5 : move == 2 ? 15 : 60;
        nextMove = move == 0 ? Long.MAX_VALUE : now + seconds * random.nextLong(1000, 2001);
        for (int i = 0; i < cats.length; i++) {
            Cat cat = cats[i];
            if (cat == held) continue;
            cat.anchor = spots.isEmpty() ? null : spots.remove(random.nextInt(spots.size()));
            cat.side = cat.anchor == null ? (i + .5f) / cats.length : random.nextFloat();
            cat.blink = now + random.nextInt(2200, 6000);
            cat.nap = now + random.nextInt(9000, 23000);
            cat.falling = false;
        }
        spots.clear();
    }

    private int floor(Cat cat) {
        if (cat.anchor != null && cat.anchor.getRootView() == getRootView() && cat.anchor.isShown() && bounds(cat.anchor)) {
            cat.x = surface.left + (surface.width() - size) * cat.side;
            return surface.top;
        }
        if (cat.anchor != null) {
            cat.anchor = null;
            nextMove = Math.min(nextMove, SystemClock.uptimeMillis() + 500);
        }
        cat.x = visible.left + (visible.width() - size) * cat.side;
        return Math.max(visible.top + height, visible.bottom - dp(60));
    }

    @Override
    public boolean onPreDraw() {
        getWindowVisibleDisplayFrame(visible);
        getLocationOnScreen(location);
        visible.offset(-location[0], -location[1]);
        if (!visible.intersect(0, 0, getWidth(), getHeight()) || visible.width() < size || visible.height() < height) {
            visible.setEmpty();
            return true;
        }
        long now = SystemClock.uptimeMillis();
        if (account != UserConfig.selectedAccount) {
            NotificationCenter.getInstance(account).removeObserver(this, NotificationCenter.didReceiveNewMessages);
            account = UserConfig.selectedAccount;
            NotificationCenter.getInstance(account).addObserver(this, NotificationCenter.didReceiveNewMessages);
            nextMove = 0;
        }
        if (now >= nextMove) {
            chooseSpots(now);
            invalidate();
        }
        for (Cat cat : cats) {
            if (cat == held || cat.falling) continue;
            float x = cat.x, bottom = cat.bottom;
            cat.bottom = floor(cat);
            if (x != cat.x || bottom != cat.bottom) invalidate();
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (visible.isEmpty()) return;
        long now = SystemClock.uptimeMillis();
        float dt = Math.min(32, now - lastFrame) / 1000f;
        lastFrame = now;
        long next = nextMove;
        for (Cat cat : cats) {
            if (cat.falling) {
                int landing = floor(cat);
                cat.velocity += dp(1750) * dt;
                cat.bottom = Math.max(visible.top + height, cat.bottom + cat.velocity * dt);
                if (cat.velocity >= 0 && cat.bottom >= landing) {
                    cat.bottom = landing;
                    cat.falling = false;
                }
                postInvalidateOnAnimation();
            }
            if (now >= cat.nap + 6000) cat.nap = now + ThreadLocalRandom.current().nextInt(15000, 30000);
            if (now >= cat.blink + 140) cat.blink = now + ThreadLocalRandom.current().nextInt(2400, 6200);
            boolean asleep = now >= cat.nap && cat != held;
            boolean happy = now < cat.happy;
            int x = Math.round(cat.x), y = Math.round(cat.bottom) - height;
            target.set(x, y, x + size, y + height);
            canvas.drawBitmap(image, null, target, paint);
            if (asleep || now >= cat.blink || happy) {
                detail.setColor(0xff65646a);
                detail.setAlpha(paint.getAlpha());
                canvas.drawOval(x + .25f * size, y + .35f * height, x + .38f * size, y + .49f * height, detail);
                canvas.drawOval(x + .55f * size, y + .32f * height, x + .70f * size, y + .46f * height, detail);
                detail.setColor(0xff26232a);
                detail.setAlpha(paint.getAlpha());
                detail.setStrokeWidth(Math.max(1, size * .022f));
                canvas.drawLine(x + .26f * size, y + .42f * height, x + .37f * size, y + .43f * height, detail);
                canvas.drawLine(x + .57f * size, y + .40f * height, x + .68f * size, y + .38f * height, detail);
            }
            if (asleep || happy) {
                detail.setColor(happy ? 0xffff7196 : Color.WHITE);
                detail.setAlpha(paint.getAlpha());
                canvas.drawText(happy ? "♥" : "zZ", x + size * .62f, y + dp(5), detail);
            }
            if (cat != held) next = Math.min(next, asleep ? cat.nap + 6000 : cat.nap);
            next = Math.min(next, now >= cat.blink ? cat.blink + 140 : cat.blink);
            if (happy) next = Math.min(next, cat.happy);
        }
        removeCallbacks(wake);
        if (next != Long.MAX_VALUE) postDelayed(wake, Math.max(16, next - now));
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX(), y = event.getY();
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            if (visible.isEmpty() || !prefs.getBoolean("drag", true)) return false;
            for (int i = cats.length - 1; i >= 0; i--) {
                Cat cat = cats[i];
                if (x < cat.x || x > cat.x + size || y < cat.bottom - height || y > cat.bottom) continue;
                held = cat;
                offsetX = x - cat.x;
                offsetY = y - cat.bottom;
                downX = x;
                downY = y;
                dragged = false;
                cat.falling = false;
                cat.nap = SystemClock.uptimeMillis() + 20000;
                invalidate();
                return true;
            }
            return false;
        }
        if (held == null) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                dragged |= Math.hypot(x - downX, y - downY) > slop;
                if (dragged) {
                    held.x = Math.max(visible.left, Math.min(x - offsetX, visible.right - size));
                    held.bottom = Math.max(visible.top + height, Math.min(y - offsetY, visible.bottom));
                }
                if (!dragged || Math.abs(x - downX) < size && Math.abs(y - downY) < size / 2f) stroke();
                break;
            case MotionEvent.ACTION_UP:
                if (dragged) drop();
                else stroke();
                held = null;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                held = null;
                break;
        }
        invalidate();
        return true;
    }

    private void stroke() {
        long now = SystemClock.uptimeMillis();
        held.happy = now + 1100;
        if (purr != null && now - lastPurr > 1500 && FunOverlay.canPlay()) {
            purr.play(sample, .35f, .35f, 1, 0, 1);
            lastPurr = now;
        }
    }

    private void drop() {
        spots.clear();
        collect(getRootView());
        held.anchor = null;
        int closest = visible.bottom + 1;
        held.side = (held.x - visible.left) / Math.max(1, visible.width() - size);
        for (View spot : spots) {
            if (bounds(spot) && surface.top >= held.bottom && surface.top < closest
                    && held.x >= surface.left && held.x + size <= surface.right) {
                held.anchor = spot;
                closest = surface.top;
                held.side = (held.x - surface.left) / Math.max(1, surface.width() - size);
            }
        }
        spots.clear();
        held.velocity = 0;
        held.falling = true;
    }
}
