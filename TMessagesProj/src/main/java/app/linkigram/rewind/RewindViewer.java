package app.linkigram.rewind;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.Components.LayoutHelper;

import app.exteraless.motion.LinkiMotion;
import app.linkigram.rewind.RewindDeck.Card;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

final class RewindViewer extends FrameLayout {
    private static final long PAGE_MS = 7800;
    private static final long TRANSITION_MS = 320;
    final RewindDeck deck;
    final RewindArt art;
    private final RewindActivity activity;
    private final Paint progress = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ImageView play;
    private final int slop;
    private int index, previous = -1;
    private long position, lastFrame;
    private float downX, downY;
    private boolean held, paused, foreground, motion;
    private final int top;
    private final int direction = LocaleController.isRTL ? -1 : 1;

    RewindViewer(Context context, RewindActivity activity, RewindDeck deck, int start) {
        super(context);
        this.activity = activity;
        this.deck = deck;
        index = Math.max(0, Math.min(start, deck.cards.size() - 1));
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        art = new RewindArt(this, activity.getCurrentAccount(), deck);
        setWillNotDraw(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        top = AndroidUtilities.statusBarHeight;
        int offset = Math.round(top / AndroidUtilities.density) + 10;
        addView(RewindUi.icon(context, R.drawable.baseline_close_24, R.string.Close, art.ink, v -> activity.finishFragment()),
                LayoutHelper.createFrame(48, 48, Gravity.TOP | Gravity.RIGHT, 0, offset, 6, 0));
        play = RewindUi.icon(context, R.drawable.baseline_pause_24, R.string.AccActionPause, art.ink, v -> {
            if (index == deck.cards.size() - 1 && position >= PAGE_MS) {
                go(0);
                paused = false;
            } else {
                paused = !paused;
            }
            updatePlay();
            invalidate();
        });
        addView(play, LayoutHelper.createFrame(48, 48, Gravity.TOP | Gravity.RIGHT, 0, offset, 54, 0));
        addView(RewindUi.icon(context, R.drawable.ic_ab_other, R.string.LinkiRewind, art.ink, v -> activity.menu()),
                LayoutHelper.createFrame(48, 48, Gravity.LEFT | Gravity.TOP, 6, offset, 0, 0));
        addView(RewindUi.button(context, R.string.ShareFile, art.primary, RewindArt.legible(art.surface, art.primary),
                        v -> activity.share()),
                LayoutHelper.createFrame(-2, 50, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 12, 0, 12, 16));
        AccessibilityManager accessibility = (AccessibilityManager) context.getSystemService(Context.ACCESSIBILITY_SERVICE);
        paused = accessibility != null && accessibility.isTouchExplorationEnabled();
        updatePlay();
        describe();
    }

    private void updatePlay() {
        play.setImageResource(paused ? R.drawable.ic_action_play : R.drawable.baseline_pause_24);
        play.setContentDescription(getString(paused ? R.string.AccActionPlay : R.string.AccActionPause));
        lastFrame = 0;
    }

    void foreground(boolean visible) {
        foreground = visible;
        held = false;
        lastFrame = 0;
        motion = LinkiMotion.active(LinkiMotion.Key.NAV);
        if (visible) invalidate();
    }

    @Override public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        lastFrame = 0;
        if (hasWindowFocus) invalidate();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        art.attach();
    }

    @Override protected void onDetachedFromWindow() {
        art.detach();
        super.onDetachedFromWindow();
    }

    Card card() { return deck.cards.get(index); }
    int index() { return index; }
    void summary() { go(deck.cards.size() - 1); }

    private void go(int target) {
        if (target >= deck.cards.size()) {
            activity.finishFragment();
            return;
        }
        target = Math.max(0, target);
        previous = target != index && motion && !paused ? index : -1;
        index = target;
        position = 0;
        lastFrame = 0;
        describe();
        invalidate();
    }

    private void describe() {
        Card card = card();
        StringBuilder text = new StringBuilder(card.heading).append(". ").append(card.value).append(" ").append(card.detail);
        if (card.list != null) {
            for (YearReport.Rank rank : card.list) text.append(". ").append(rank.label).append(" ").append(rank.value);
        }
        YearReport r = deck.report;
        if (card.kind == RewindDeck.Kind.CAMERA) {
            text.append(". ").append(getString(R.string.AutoDownloadPhotos)).append(" ").append(r.photos)
                    .append(". ").append(getString(R.string.AutoDownloadVideos)).append(" ").append(r.videos);
        } else if (card.kind == RewindDeck.Kind.NOTES) {
            text.append(". ").append(getString(R.string.PrivacyVoiceMessages)).append(" ").append(r.voice)
                    .append(". ").append(getString(R.string.SendMediaPermissionRound)).append(" ").append(r.round);
        } else if (card.kind == RewindDeck.Kind.SUMMARY) {
            text.append(". ").append(deck.sent(r.sent)).append(". ").append(getString(R.string.CountReceived))
                    .append(" ").append(r.received).append(". ").append(getString(R.string.RewindDays)).append(" ").append(r.activeDays);
        }
        setContentDescription(text.append(". ").append(deck.source));
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setScrollable(true);
        if (index > 0) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
        if (index + 1 < deck.cards.size()) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
    }

    @Override public boolean performAccessibilityAction(int action, Bundle args) {
        if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD || action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            go(index + (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? 1 : -1));
            return true;
        }
        return super.performAccessibilityAction(action, args);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                held = true;
                downX = event.getX();
                downY = event.getY();
                lastFrame = 0;
                getParent().requestDisallowInterceptTouchEvent(true);
                break;
            case MotionEvent.ACTION_UP:
                if (!held) break;
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                boolean horizontal = Math.abs(dx) >= Math.abs(dy);
                if (Math.max(Math.abs(dx), Math.abs(dy)) >= Math.max(2 * slop, dp(36))) {
                    go(index + ((horizontal ? dx * direction : dy) < 0 ? 1 : -1));
                } else if (Math.max(Math.abs(dx), Math.abs(dy)) < slop && event.getEventTime() - event.getDownTime() < 350) {
                    performClick();
                    go(index + (downX < getWidth() * .5f ? -direction : direction));
                }
                // fall through
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_POINTER_DOWN:
                held = false;
                lastFrame = 0;
                invalidate();
                break;
        }
        return true;
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }

    private void page(Canvas canvas, Card card, float x, float reveal, float angle) {
        canvas.save();
        canvas.translate(x, 0);
        art.draw(canvas, getWidth(), getHeight(), top + dp(58), dp(74), card, reveal, angle, false);
        canvas.restore();
    }

    @Override protected void onDraw(Canvas canvas) {
        boolean playing = foreground && !held && !paused && hasWindowFocus() && activity.getVisibleDialog() == null;
        long now = SystemClock.uptimeMillis();
        if (playing && lastFrame != 0) position += Math.min(125, now - lastFrame);
        lastFrame = playing ? now : 0;
        if (position >= PAGE_MS && playing) {
            if (index + 1 == deck.cards.size()) {
                paused = true;
                updatePlay();
            } else {
                go(index + 1);
            }
        }
        boolean light = LinkiMotion.light();
        boolean animate = motion && !light && !paused;
        int transition = LinkiMotion.time(LinkiMotion.Key.NAV, (int) TRANSITION_MS);
        float fraction = animate && transition > 0 ? Math.min(1f, (float) position / transition) : 1;
        float slide = 0;
        if (previous != -1 && fraction < 1) {
            float remaining = 1 - fraction;
            slide = getWidth() * direction * (index > previous ? 1 : -1) * remaining * remaining * remaining;
            page(canvas, deck.cards.get(previous), slide - Math.copySign(getWidth(), slide), 1, 0);
        } else previous = -1;
        boolean micro = LinkiMotion.active(LinkiMotion.Key.MICRO) && !light;
        float reveal = animate && micro ? Math.min(1f, position / 940f) : 1f;
        reveal = 1 - (1 - reveal) * (1 - reveal) * (1 - reveal);
        page(canvas, card(), slide, reveal, micro ? position * .00087f : 0);
        int n = deck.cards.size();
        float width = (getWidth() - dp(22) - dp(2) * (n - 1)) / (float) n;
        float y = top + dp(6);
        for (int i = 0; i < n; i++) {
            float start = dp(11) + (direction == 1 ? i : n - i - 1) * (width + dp(2));
            progress.setColor(ColorUtils.setAlphaComponent(art.ink, 43));
            canvas.drawRoundRect(start, y, start + width, y + dp(3), dp(2), dp(2), progress);
            float f = i < index ? 1 : i == index ? Math.min(1, (float) position / PAGE_MS) : 0;
            progress.setColor(art.ink);
            float x = direction == 1 ? start : start + (1 - f) * width;
            canvas.drawRoundRect(x, y, x + width * f, y + dp(3), dp(2), dp(2), progress);
        }
        if (playing) {
            if (fraction < 1 || reveal < 1) postInvalidateOnAnimation();
            else postInvalidateDelayed(micro ? 32 : 90);
        }
    }
}
