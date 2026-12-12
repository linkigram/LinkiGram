package app.nimarkogram.messenger.appearance;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.voip.VoIPService;
import org.telegram.ui.Cells.ChatMessageCell;
import org.telegram.ui.Components.ChatActivityEnterView;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class FunOverlay implements ViewTreeObserver.OnPreDrawListener {
    private static final int[] SOUNDS = {R.raw.linki_bark, R.raw.linki_ahh, R.raw.linki_rraaah};
    private static final int[][] BEATS = {{180, 555}, {750}, {335}};
    private static FunOverlay active;

    private final Activity activity;
    private final SharedPreferences prefs = preferences();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Rect visible = new Rect();
    private final Rect surface = new Rect();
    private final int[] location = new int[2];
    private final Runnable tick = this::update;
    private final Runnable pulse = this::animateScare;
    private View window;
    private View anchor;
    private BitmapDrawable pet;
    private BitmapDrawable meme;
    private MediaPlayer player;
    private long nextScare, nextMove, retrySpot;
    private int sound, petSize, candidates, priority;
    private float side;

    public static SharedPreferences preferences() {
        return ApplicationLoader.applicationContext.getSharedPreferences("linki_fun", Context.MODE_PRIVATE);
    }

    private FunOverlay(Activity activity) {
        this.activity = activity;
    }

    public static void onResume(Activity activity) {
        if (active != null) active.stop();
        active = new FunOverlay(activity);
        refresh();
    }

    public static void onPause(Activity activity) {
        if (active != null && active.activity == activity) {
            active.stop();
            active = null;
        }
    }

    public static void refresh() {
        if (active == null) return;
        active.stop();
        if (active.prefs.getBoolean("scare", false)) active.scheduleScare();
        if (active.prefs.getBoolean("pet", false)) {
            active.petSize = dp(32 + 16 * active.option("size", 1, 4));
            active.pet = active.image(R.raw.linki_serost, active.petSize);
            active.pet.setAlpha(255 - 51 * active.option("transparency", 0, 3));
        }
        active.update();
    }

    public static void relocate() {
        if (active != null && active.pet != null) active.chooseSpot();
    }

    public static void preview() {
        if (active == null) return;
        active.finishScare();
        active.showOn(active.focusedWindow());
        if (active.window != null && active.canPlay()) active.play();
        else if (active.pet == null) active.showOn(null);
    }

    private int option(String key, int initial, int max) {
        return Math.max(0, Math.min(max, prefs.getInt(key, initial)));
    }

    private BitmapDrawable image(int resource, int width) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeResource(activity.getResources(), resource, options);
        options.inJustDecodeBounds = false;
        options.inSampleSize = Math.max(1, Integer.highestOneBit(options.outWidth / width));
        return new BitmapDrawable(activity.getResources(),
                BitmapFactory.decodeResource(activity.getResources(), resource, options));
    }

    private void stop() {
        handler.removeCallbacksAndMessages(null);
        finishScare();
        showOn(null);
        pet = null;
        nextScare = 0;
    }

    private View focusedWindow() {
        if (SharedConfig.appLocked || SharedConfig.isWaitingForPasscodeEnter || activity.isFinishing()) return null;
        View decor = activity.getWindow().getDecorView();
        if (decor.hasWindowFocus()) return decor;
        List<View> roots = AndroidUtilities.allGlobalViews();
        if (roots != null) {
            for (View root : roots) {
                if (root.hasWindowFocus() && root.isShown() && root.getDisplay() == decor.getDisplay()) return root;
            }
        }
        return null;
    }

    private void showOn(View root) {
        if (window == root) return;
        if (window != null) {
            if (pet != null) window.getOverlay().remove(pet);
            if (meme != null) window.getOverlay().remove(meme);
            ViewTreeObserver observer = window.getViewTreeObserver();
            if (observer.isAlive()) observer.removeOnPreDrawListener(this);
        }
        window = root;
        anchor = null;
        if (root != null) {
            if (pet != null) {
                root.getOverlay().add(pet);
                root.getViewTreeObserver().addOnPreDrawListener(this);
                chooseSpot();
            }
            if (meme != null) root.getOverlay().add(meme);
        }
    }

    private void update() {
        if (pet == null && nextScare == 0) return;
        long now = SystemClock.uptimeMillis();
        if (pet != null || now >= nextScare) showOn(focusedWindow());
        if (window != null && pet != null && (now >= nextMove || anchor == null && now >= retrySpot)) {
            chooseSpot();
        }
        if (nextScare != 0 && now >= nextScare) {
            if (window != null && player == null && canPlay()) play();
            if (player == null && pet == null) showOn(null);
            scheduleScare();
        }
        handler.postDelayed(tick, pet == null ? Math.max(1, nextScare - now) : 500);
    }

    private void scheduleScare() {
        int frequency = option("frequency", 1, 2);
        int minutes = frequency == 0 ? 1 : frequency == 1 ? 5 : 20;
        nextScare = SystemClock.uptimeMillis() + minutes * ThreadLocalRandom.current().nextLong(60000, 180001);
    }

    private void chooseSpot() {
        if (window == null) return;
        anchor = null;
        candidates = priority = 0;
        side = ThreadLocalRandom.current().nextFloat();
        updateVisibleBounds();
        if (!visible.isEmpty()) findSurface(window);
        retrySpot = SystemClock.uptimeMillis() + 1500;
        int move = option("move", 2, 3);
        int seconds = move == 1 ? 5 : move == 2 ? 15 : 60;
        nextMove = move == 0 ? Long.MAX_VALUE :
                SystemClock.uptimeMillis() + seconds * ThreadLocalRandom.current().nextLong(1000, 2001);
        positionPet();
    }

    private void findSurface(View view) {
        if (view.getVisibility() != View.VISIBLE || view.getAlpha() < .5f || view.getWidth() == 0) return;
        boolean chat = view instanceof ChatMessageCell || view instanceof ChatActivityEnterView;
        if (chat || view.getParent() instanceof RecyclerView && view.getWidth() >= dp(120)) {
            int rank = chat ? 2 : 1;
            if (rank >= priority && bounds(view)) {
                if (rank > priority) candidates = 0;
                priority = rank;
                if (ThreadLocalRandom.current().nextInt(++candidates) == 0) anchor = view;
            }
            if (chat) return;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) findSurface(group.getChildAt(i));
        }
    }

    private boolean bounds(View view) {
        if (!view.getLocalVisibleRect(surface)) return false;
        if (view instanceof ChatMessageCell cell) {
            if (!surface.intersect(cell.getBackgroundDrawableLeft(), cell.getBackgroundDrawableTop(),
                    cell.getBackgroundDrawableRight(), cell.getBackgroundDrawableBottom())) return false;
        }
        view.getLocationInWindow(location);
        surface.offset(location[0], location[1]);
        return surface.top >= visible.top + petSize && surface.top < visible.bottom
                && surface.width() >= petSize && surface.left < visible.right && surface.right > visible.left;
    }

    private void positionPet() {
        if (visible.width() < petSize || visible.height() < petSize) {
            pet.setBounds(0, 0, 0, 0);
            return;
        }
        if (anchor == null || !anchor.isShown() || !bounds(anchor)) {
            anchor = null;
            surface.set(visible.left, visible.bottom - dp(60), visible.right, visible.bottom);
        }
        int x = surface.left + Math.round((surface.width() - petSize) * side);
        x = Math.max(visible.left, Math.min(x, visible.right - petSize));
        int bottom = Math.max(visible.top + petSize, surface.top);
        int top = bottom - Math.round(petSize * .914f);
        Rect old = pet.getBounds();
        if (old.left != x || old.top != top || old.right != x + petSize || old.bottom != bottom) {
            pet.setBounds(x, top, x + petSize, bottom);
            pet.invalidateSelf();
        }
    }

    private void updateVisibleBounds() {
        window.getWindowVisibleDisplayFrame(visible);
        window.getLocationOnScreen(location);
        visible.offset(-location[0], -location[1]);
        if (!visible.intersect(0, 0, window.getWidth(), window.getHeight())) visible.setEmpty();
    }

    @Override
    public boolean onPreDraw() {
        if (window != null && pet != null) {
            updateVisibleBounds();
            positionPet();
        }
        return true;
    }

    private boolean canPlay() {
        return VoIPService.getSharedInstance() == null && !MediaController.getInstance().isRecordingAudio();
    }

    private void play() {
        int selection = option("sound", 0, SOUNDS.length);
        sound = selection == 0 ? ThreadLocalRandom.current().nextInt(SOUNDS.length) : selection - 1;
        player = new MediaPlayer();
        try {
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            player.setDataSource(activity, Uri.parse("android.resource://" + activity.getPackageName() + "/" + SOUNDS[sound]));
            float volume = option("volume", 1, 4) / 4f;
            player.setVolume(volume, volume);
            player.setOnErrorListener((mp, what, extra) -> {
                if (mp == player) finishScare();
                return true;
            });
            player.setOnCompletionListener(mp -> {
                if (mp == player) finishScare();
            });
            player.setOnPreparedListener(mp -> {
                if (mp != player) return;
                if (window == null || !window.hasWindowFocus() || !canPlay()) {
                    finishScare();
                    return;
                }
                meme = image(R.raw.linki_screamer, 512);
                window.getOverlay().add(meme);
                mp.start();
                animateScare();
            });
            player.prepareAsync();
        } catch (IOException | RuntimeException e) {
            FileLog.e(e);
            finishScare();
        }
    }

    private void animateScare() {
        if (window == null || !window.hasWindowFocus() || SharedConfig.appLocked
                || SharedConfig.isWaitingForPasscodeEnter || !canPlay()) {
            finishScare();
            return;
        }
        int time = player.getCurrentPosition();
        int[] beats = BEATS[sound];
        float strength = 0;
        for (int beat : beats) {
            if (time >= beat) strength = Math.max(strength, 1f - (time - beat) / 240f);
        }
        int width = window.getWidth(), height = window.getHeight();
        float fraction = .4f + .2f * option("picture", 2, 3);
        int half = Math.round(Math.min(width, height) * fraction * (.42f + .08f * strength));
        meme.setBounds(width / 2 - half, height / 2 - half, width / 2 + half, height / 2 + half);
        int fade = Math.min(time - beats[0], player.getDuration() - time);
        meme.setAlpha(Math.max(0, Math.min(255, fade * 4)));
        handler.postDelayed(pulse, 32);
    }

    private void finishScare() {
        handler.removeCallbacks(pulse);
        if (player != null) player.release();
        player = null;
        if (window != null && meme != null) window.getOverlay().remove(meme);
        meme = null;
        if (pet == null) showOn(null);
    }
}
