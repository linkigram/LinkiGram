package app.exteraless.motion;

import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.Cells.ChatMessageCell;
import org.telegram.ui.Components.ChatAvatarContainer;
import org.telegram.ui.ProfileActivity;
import static app.exteraless.motion.LinkiMotion.Key.*;

/** UI-thread masks. Contours share winding and a top-centre origin for interpolation.
 * Original LinkiGram MargyAvatars geometry (d778c090), with aligned samples. */
public final class AvatarMask {
    private static final int N = Contours.N;
    private static final float[] from = new float[N*2], current = new float[N*2];
    private static final Path unit = new Path(), placed = new Path(), segment = new Path();
    private static final Matrix matrix = new Matrix();
    private static final PathMeasure measure = new PathMeasure();
    private static long changed, sampled = -1;
    private static int sampledShape = -1;
    private static float radius;
    private static boolean morph;
    public static boolean drawing;

    static void beforeChange() {
        update(SystemClock.uptimeMillis());
        System.arraycopy(current,0,from,0,current.length);
        changed = SystemClock.uptimeMillis();
        sampled = -1;
    }

    private static void update(long now) {
        int shape = SHAPE.value;
        if (shape == sampledShape && (!morph || sampled == now)) return;
        sampledShape = shape;
        sampled = now;
        float[] to = Contours.points(shape);
        float t = changed == 0 || !LinkiMotion.active(ENABLE) ? 1 :
                Math.max(0, Math.min(1, (now-changed)/(float)LinkiMotion.time(ENABLE,360)));
        morph = t < 1;
        t = t*t*(3-2*t);
        unit.rewind();
        float max = 1;
        for (int i=0;i<current.length;i+=2) {
            float x = current[i] = from[i]+(to[i]-from[i])*t;
            float y = current[i+1] = from[i+1]+(to[i+1]-from[i+1])*t;
            max = Math.max(max,x*x+y*y);
            if (i==0) unit.moveTo(x,y); else unit.lineTo(x,y);
        }
        unit.close();
        radius = (float)Math.sqrt(max);
    }

    // A single display callback for all visible receivers. References last one frame.
    private static final android.util.ArraySet<View> pending = new android.util.ArraySet<>();
    private static final android.view.Choreographer.FrameCallback redraw = frame -> {
        for (int i = pending.size()-1; i >= 0; --i) {
            View v = pending.valueAt(i);
            if (v.isAttachedToWindow() && v.isShown()) v.invalidate();
        }
        pending.clear();
    };

    private static void requestFrame(View view) {
        if (pending.isEmpty()) android.view.Choreographer.getInstance().postFrameCallback(redraw);
        pending.add(view);
    }

    private static long tick;
    private static float degrees;
    private static float rotation(long now) {
        if (now > tick) {
            if (tick != 0 && now-tick < 200) {
                degrees = (degrees + (REVERSE.on() ? -1 : 1)*(now-tick)*.36f/PERIOD.value + 360f)%360f;
                LinkiMotion.frame(now-tick,AndroidUtilities.screenRefreshRate);
            }
            tick = now;
        }
        return degrees;
    }

    private final Physics spin = new Physics();
    private long last;
    private boolean pressed, rotating, opened;
    private int mode = -1;
    private float angle;

    public static boolean enabled() { return MASK.on(); }

    public void prepare(View view, boolean preview) {
        long now = view == null ? 0 : view.getDrawingTime();
        if (now == 0) now = SystemClock.uptimeMillis();
        update(now);
        if (now == last && !preview && mode >= 0) return;
        boolean profile = view instanceof ProfileActivity.AvatarImageView;
        boolean chat = view instanceof ChatMessageCell || view != null && view.getParent() instanceof ChatAvatarContainer;
        boolean allowed = preview || (profile ? PERSONAL : chat ? CHAT : LIST).on();
        int next = allowed && LinkiMotion.active(ENABLE) && !LinkiMotion.saving()
                && (PHOTO.on() || SHAPE.on()) ? MODE.value : 0;
        boolean visible = view != null && view.isShown() && view.getWindowVisibility() == View.VISIBLE
                && !ApplicationLoader.mainInterfacePaused && ApplicationLoader.isScreenOn;
        long elapsed = last == 0 ? 0 : now-last;
        boolean down = view != null && (view instanceof ChatMessageCell ? ((ChatMessageCell)view).isAvatarPressed() : view.isPressed() || view.getParent() instanceof View && ((View)view.getParent()).isPressed());
        if (next != mode || elapsed > 500 && mode == 1) {
            mode = next;
            opened = false;
            spin.snap(0);
            pressed = false;
        }
        if (visible && mode == 4 && (profile || preview) && !opened) {
            opened = true;
            spin.target = 360;
        }
        rotating = mode > 0 && (mode != 4 || profile || preview);
        boolean running = morph;
        if (rotating && visible) {
            if (mode == 1) {
                angle = rotation(now);
                running = true;
            } else {
                if (down && !pressed && (mode == 2 || preview && mode == 4)) spin.target += 360;
                if (mode == 3) spin.target = down ? 32 : 0;
                pressed = down;
                if (spin.target != spin.x || spin.velocity != 0) {
                    float dt = Math.min(32,Math.max(0,elapsed))*.001f * LinkiMotion.speed() * 8 / PERIOD.value;
                    running |= spin.step(dt,LinkiMotion.force()*(mode == 3 ? 1 : .22f),
                            mode == 2 ? .98f : LinkiMotion.damping(),.05f);
                    if (spin.x == spin.target && spin.target >= 360) spin.snap(0);
                }
                angle = spin.x;
            }
            if (mode != 1 && REVERSE.on()) angle = -angle;
            if (mode != 1 && running) LinkiMotion.frame(elapsed,AndroidUtilities.screenRefreshRate);
        } else angle = 0;
        last = now;
        if (running && visible) {
            requestFrame(view);
            if ((profile || view instanceof ChatMessageCell) && view.getParent() instanceof View)
                requestFrame((View)view.getParent());
        }
    }

    private Path path(float x,float y,float w,float h) {
        float fit = rotating ? 1/radius : 1;
        matrix.setRotate(angle);
        matrix.postScale(w*.5f*fit,h*.5f*fit);
        matrix.postTranslate(x+w*.5f,y+h*.5f);
        placed.rewind();
        placed.addPath(unit,matrix);
        return placed;
    }

    public void clip(Canvas canvas,float x,float y,float w,float h) {
        canvas.clipPath(path(x,y,w,h));
        if (PHOTO.on()) canvas.rotate(angle,x+w*.5f,y+h*.5f);
    }

    public void refreshRing(View view) {
        if ((rotating && mode == 1 || spin.x != spin.target || morph) && view.isShown()
                && ApplicationLoader.isScreenOn && !ApplicationLoader.mainInterfacePaused) requestFrame(view);
    }

    public void ring(Canvas c,RectF r,Paint paint,float start,float end) {
        Path p = path(r.left,r.top,r.width(),r.height());
        if (end-start >= 360) { c.drawPath(p,paint); return; }
        measure.setPath(p,true);
        float len = measure.getLength();
        float a = ((start+90)%360+360)%360 * len/360;
        float b = a + (end-start)*len/360;
        segment.rewind();
        measure.getSegment(a,Math.min(b,len),segment,true);
        if (b>len) measure.getSegment(0,b-len,segment,true);
        c.drawPath(segment,paint);
    }
}
