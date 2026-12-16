"""Exercise the actual tab touch handlers with deterministic View and MotionEvent fakes."""
from pathlib import Path
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
source = (root / "TMessagesProj/src/main/java/org/telegram/ui/MainTabsLayout.java").read_text()
start = source.index("    private View capsuleOrigin;")
end = source.index("    private float clampXToChildrenCenters", start)
methods = source[start:end]

java = """
import java.util.ArrayList;
import java.util.List;

public class TabPill extends Group {
    final List<GlassTabView> tabs = List.of(new GlassTabView(this, 220), new GlassTabView(this, 120), new GlassTabView(this, 20));
    GlassTabView selected = tabs.get(0);
    final View parent = new View();
    final List<Runnable> timers = new ArrayList<>();
    final Spring capsulePositionAnimation = new Spring(), capsuleLiftAnimation = new Spring(), capsuleStretchAnimation = new Spring();
    boolean drawCustomSelector;
    float capsuleX, capsuleLift, capsuleVelocity, lastCapsuleX, capsuleStretch;
    long lastCapsuleTime;
    final Runnable relaxCapsule = () -> {};
    static float dp(float value) { return value; }
    boolean isViewVisible(View view) { return view.visible; }
    View findSelectedTab() { return selected; }
    View findNearestVisibleChildByX(float x) {
        return tabs.stream().filter(this::isAvailableTab)
                .min(java.util.Comparator.comparingDouble(tab -> Math.abs(getCenterX(tab) - x))).orElse(null);
    }
    float clampXToChildrenCenters(float x) { return Math.max(50, Math.min(250, x)); }
    static float getCenterX(View view) { return view.getX() + view.getWidth() / 2f; }
    View getParent() { return parent; }
    Object getContext() { return null; }
    Object getBackground() { return null; }
    int getWidth() { return 300; }
    int getHeight() { return 64; }
    void postDelayed(Runnable task, long delay) { timers.add(task); }
    void removeCallbacks(Runnable task) { timers.remove(task); }
    void setCapsuleLift(float value) { capsuleLift = value; }
    void setCapsuleStretch(float value) { capsuleStretch = value; }
    boolean isLaidOut() { return true; }
    boolean canLiftSelector() { return true; }
    boolean isHardwareAccelerated() { return true; }
    int tuneCalls;
    void tuneCapsule() { tuneCalls++; }
    void invalidate() {}
    void setSkipDrawSelector(boolean value) { drawCustomSelector = value; }
    void event(int action, float x, float y, int id) { dispatchTouchEvent(new MotionEvent(action, x, y, id)); }
    void hold() { timers.remove(0).run(); }
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }

    public static void main(String[] args) {
        TabPill v = new TabPill();
        v.event(MotionEvent.ACTION_DOWN, 250, 32, 0);
        v.event(MotionEvent.ACTION_UP, 250, 32, 0);
        check(v.timers.isEmpty() && v.childUps == 1);

        v.event(MotionEvent.ACTION_DOWN, 250, 32, 0);
        v.hold();
        check(v.capsuleLift == 1 && v.childCancels == 1 && v.parent.disallowed);
        v.event(MotionEvent.ACTION_MOVE, 52, 33, 0);
        check(v.selected == v.tabs.get(0));
        v.event(MotionEvent.ACTION_CANCEL, 52, 33, 0);
        check(v.selected == v.tabs.get(0) && v.capsuleLift == 0 && !v.parent.disallowed);

        v.event(MotionEvent.ACTION_DOWN, 250, 32, 4);
        v.hold();
        v.event(MotionEvent.ACTION_MOVE, 52, 33, 4);
        v.event(MotionEvent.ACTION_POINTER_DOWN, 52, 33, 4);
        v.event(MotionEvent.ACTION_UP, 52, 33, 4);
        check(v.selected == v.tabs.get(0) && v.childUps == 1);

        v.event(MotionEvent.ACTION_DOWN, 250, 32, 3);
        v.hold();
        v.tabs.get(2).visible = false;
        v.event(MotionEvent.ACTION_MOVE, 52, 33, 3);
        check(v.selected == v.tabs.get(0));
        v.event(MotionEvent.ACTION_UP, 52, 33, 3);
        check(v.selected == v.tabs.get(1) && v.tabs.get(1).clicks == 1 && v.childUps == 1);

        v.event(MotionEvent.ACTION_DOWN, 150, 32, 0);
        v.hold();
        v.event(MotionEvent.ACTION_UP, 150, 32, 0);
        check(v.tabs.get(1).clicks == 1 && v.tabs.get(1).menus == 1);

        v.event(MotionEvent.ACTION_DOWN, 150, 32, 0);
        v.event(MotionEvent.ACTION_MOVE, 150, 45, 0);
        check(v.timers.isEmpty() && !v.drawCustomSelector);
        check(!v.parent.disallowed);
        v.event(MotionEvent.ACTION_UP, 150, 45, 0);
        v.event(MotionEvent.ACTION_DOWN, 150, 32, 0);
        check(v.parent.disallowed);
        v.event(MotionEvent.ACTION_MOVE, 155, 33, 0);
        check(!v.drawCustomSelector);
        v.event(MotionEvent.ACTION_MOVE, 226, 36, 0);
        check(v.drawCustomSelector && v.capsuleX == 226 && v.selected == v.tabs.get(1));
        check(!v.timers.contains(v.liftCapsule));
        v.event(MotionEvent.ACTION_UP, 250, 36, 0);
        check(v.selected == v.tabs.get(0) && v.tabs.get(0).clicks == 1 && !v.parent.disallowed);
        TabPill off = new TabPill();
        off.onTabSelectionChanged(false);
        off.selected = off.tabs.get(1);
        off.onTabSelectionChanged(true);
        check(off.tuneCalls == 0 && !off.drawCustomSelector);
        off.event(MotionEvent.ACTION_DOWN, 150, 32, 0);
        off.hold();
        off.event(MotionEvent.ACTION_MOVE, 220, 32, 0);
        check(off.capsuleStretch > 0);
        LinkiMotion.glass = true;
        TabPill on = new TabPill();
        on.onTabSelectionChanged(false);
        on.selected = on.tabs.get(1);
        on.onTabSelectionChanged(true);
        check(on.tuneCalls == 1 && on.drawCustomSelector && on.capsuleX == 150);
        on.event(MotionEvent.ACTION_DOWN, 150, 32, 0);
        on.hold();
        on.event(MotionEvent.ACTION_MOVE, 220, 32, 0);
        check(Math.abs(on.capsuleStretch - off.capsuleStretch * 0.5f) < 0.0001f);
        on.event(MotionEvent.ACTION_CANCEL, 220, 32, 0);
        check(on.capsuleStretch == 0 && on.selected == on.tabs.get(1));
        System.out.println("PASS: quick drag, tap, hold menu, RTL drag, hidden tab, cancel, multitouch and vertical slop");
    }

    static class GlassTabView extends View {
        final TabPill owner;
        int clicks, menus;
        GlassTabView(TabPill owner, float x) { this.owner = owner; this.x = x; }
        Object getParent() { return owner; }
        void performClick() { clicks++; owner.selected = this; }
        void performLongClick() { menus++; }
    }
    static class Spring {
        boolean isRunning() { return false; }
        void animateToFinalPosition(float value) {}
        void cancel() {}
        void setStartVelocity(float value) {}
    }
    enum Key { GLASS }
    enum Option { MOTION; int get(int fallback) { return fallback; } }
    static class LinkiMotion {
        static boolean glass;
        static boolean active(Key key) { return glass && key == Key.GLASS; }
        static float stretch() { return 0.5f; }
    }
    static class Build { static class VERSION { static int SDK_INT = 33; } }
    static class ValueAnimator { static boolean areAnimatorsEnabled() { return false; } }
    static class ViewConfiguration {
        static int getLongPressTimeout() { return 400; }
        static ViewConfiguration get(Object context) { return new ViewConfiguration(); }
        int getScaledTouchSlop() { return 8; }
    }
    static class SystemClock { static long uptimeMillis() { return 100; } }
    static class BlurredBackgroundDrawable { void setGlassLightPosition(float x, float press) {} }
METHODS
}
class View {
    static final int VISIBLE = 0;
    float x;
    boolean visible = true, disallowed;
    Object getParent() { return null; }
    int getVisibility() { return visible ? VISIBLE : 8; }
    boolean isEnabled() { return true; }
    boolean isClickable() { return true; }
    float getX() { return x; }
    float getY() { return 0; }
    int getWidth() { return 60; }
    int getHeight() { return 64; }
    void performClick() {}
    void performLongClick() {}
    void requestDisallowInterceptTouchEvent(boolean value) { disallowed = value; }
}
class Group {
    int childUps, childCancels;
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.action == MotionEvent.ACTION_UP) childUps++;
        if (event.action == MotionEvent.ACTION_CANCEL) childCancels++;
        return true;
    }
}
class MotionEvent {
    static final int ACTION_DOWN = 0, ACTION_MOVE = 1, ACTION_UP = 2,
        ACTION_CANCEL = 3, ACTION_POINTER_DOWN = 4, ACTION_POINTER_UP = 5;
    final int action, id;
    final float x, y;
    MotionEvent(int action, float x, float y, int id) {
        this.action = action; this.x = x; this.y = y; this.id = id;
    }
    static MotionEvent obtain(long start, long time, int action, float x, float y, int metaState) {
        return new MotionEvent(action, x, y, 0);
    }
    int getActionMasked() { return action; }
    int getPointerId(int index) { return id; }
    int findPointerIndex(int pointer) { return pointer == id ? 0 : -1; }
    long getDownTime() { return 0; }
    long getEventTime() { return 120; }
    float getX() { return x; }
    float getX(int index) { return x; }
    float getY() { return y; }
    float getY(int index) { return y; }
    void recycle() {}
}
""".replace("METHODS", methods)

with tempfile.TemporaryDirectory(prefix="tab-pill-") as directory:
    path = Path(directory) / "TabPill.java"
    path.write_text(java)
    subprocess.run(["java", str(path)], check=True)
