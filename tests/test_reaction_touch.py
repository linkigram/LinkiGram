from pathlib import Path
import subprocess


def test_reaction_button_owns_tap_and_uses_animated_position(tmp_path):
    source = Path("TMessagesProj/src/main/java/org/telegram/ui/Components/Reactions/ReactionsLayoutInBubble.java").read_text()
    start = source.index("    private float reactionTouchDownX;")
    end = source.index("    private boolean hasGradientService()", start)
    java = """
import java.util.List;

class ReactionTouchTest {
    static class MotionEvent {
        static final int ACTION_DOWN = 0, ACTION_UP = 1, ACTION_MOVE = 2,
                ACTION_CANCEL = 3, ACTION_POINTER_DOWN = 5;
        int action;
        float x, y;
        MotionEvent(int action, float x, float y) {
            this.action = action;
            this.x = x;
            this.y = y;
        }
        int getActionMasked() { return action; }
        float getX() { return x; }
        float getY() { return y; }
    }
    interface IMessageCell {}
    static class View {
        int getPaddingTop() { return 0; }
    }
    static class ChatActionCell extends View implements IMessageCell {
        int sideMenuWidth;
    }
    static class AndroidUtilities {
        static Runnable pending;
        static void runOnUIThread(Runnable task, int delay) { pending = task; }
        static void cancelRunOnUIThread(Runnable task) {
            if (pending == task) pending = null;
        }
        static float lerp(float from, float to, float progress) {
            return from + (to - from) * progress;
        }
    }
    static class ViewConfiguration {
        static int getLongPressTimeout() { return 500; }
    }
    static class Owner {
        Object reactions = new Object();
    }
    static class Message {
        Owner messageOwner = new Owner();
    }
    static class Bounce {
        boolean pressed;
        void setPressed(boolean pressed) { this.pressed = pressed; }
    }
    static final int ANIMATION_TYPE_MOVE = 1;
    static class ReactionButton {
        int x = 30, y = 0, width = 25, height = 20;
        int animateFromX = 0, animateFromY = 0;
        int animationType = ANIMATION_TYPE_MOVE;
        Object reactionCount = new Object();
        Bounce bounce = new Bounce();
    }
    float x = 100, y = 20, fromX = 0, fromY = 20;
    float touchAnimationProgress = .25f;
    boolean animateMove = true, isEmpty, isSmall;
    int touchSlop = 8, taps, longPresses;
    Message messageObject = new Message();
    View parentView = new View();
    List<ReactionButton> reactionButtons = List.of(new ReactionButton());
    void didPressReaction(Object count, boolean longPress, float x, float y) {
        if (longPress) longPresses++;
        else taps++;
    }
    GESTURE

    boolean event(int action, float x, float y) {
        return checkTouchEvent(new MotionEvent(action, x, y));
    }
    static void verify(boolean condition) {
        if (!condition) throw new AssertionError();
    }
    public static void main(String[] args) {
        ReactionTouchTest layout = new ReactionTouchTest();
        verify(layout.event(MotionEvent.ACTION_DOWN, 43, 30));
        verify(layout.event(MotionEvent.ACTION_UP, 43, 30));
        verify(layout.taps == 1 && AndroidUtilities.pending == null);
        verify(!layout.event(MotionEvent.ACTION_DOWN, 142, 30));
        verify(!layout.event(MotionEvent.ACTION_UP, 142, 30));
        verify(layout.event(MotionEvent.ACTION_DOWN, 43, 30));
        verify(layout.event(MotionEvent.ACTION_MOVE, 43, 45));
        verify(layout.event(MotionEvent.ACTION_UP, 43, 45));
        verify(layout.taps == 1 && AndroidUtilities.pending == null);
        verify(layout.event(MotionEvent.ACTION_DOWN, 43, 30));
        AndroidUtilities.pending.run();
        verify(layout.event(MotionEvent.ACTION_UP, 43, 30));
        verify(layout.taps == 1 && layout.longPresses == 1);
        verify(layout.event(MotionEvent.ACTION_DOWN, 43, 30));
        verify(layout.event(MotionEvent.ACTION_CANCEL, 43, 30));
        verify(!layout.event(MotionEvent.ACTION_UP, 43, 30));
        verify(layout.taps == 1 && AndroidUtilities.pending == null);
    }
}
""".replace("GESTURE", source[start:end])
    path = tmp_path / "ReactionTouchTest.java"
    path.write_text(java)
    subprocess.run(["javac", str(path)], check=True, capture_output=True, text=True)
    subprocess.run(["java", "-cp", str(tmp_path), "ReactionTouchTest"],
                   check=True, capture_output=True, text=True)
