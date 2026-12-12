package app.nimarkogram.messenger.appearance;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.voip.VoIPService;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class FunOverlay {
    private static final int[] SOUNDS = {R.raw.linki_bark, R.raw.linki_ahh, R.raw.linki_rraaah};
    private static final int[][] BEATS = {{180, 555}, {750}, {335}};
    private static final int[] CUSTOM_BEAT = {0};
    private static FunOverlay active;

    private final Activity activity;
    private final SharedPreferences prefs = preferences();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::update;
    private final Runnable pulse = this::animateScare;
    private View window;
    private SerostView pet;
    private BitmapDrawable meme;
    private MediaPlayer player;
    private long nextScare;
    private int sound, playbackId;
    private Bitmap picture;

    public static SharedPreferences preferences() {
        return ApplicationLoader.applicationContext.getSharedPreferences("linki_fun", Context.MODE_PRIVATE);
    }

    private FunOverlay(Activity activity) {
        this.activity = activity;
    }

    public static File customFile(boolean audio) {
        return new File(ApplicationLoader.applicationContext.getFilesDir(), audio ? "fun_sound" : "fun_picture");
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
            int size = dp(32 + 16 * active.option("size", 1, 4));
            active.pet = new SerostView(active.activity, active.image(R.raw.linki_serost, size).getBitmap(), size);
        }
        active.update();
    }

    public static void relocate() {
        if (active != null && active.pet != null) active.pet.relocate();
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
            if (pet != null && pet.getParent() instanceof ViewGroup parent) parent.removeView(pet);
            if (meme != null) window.getOverlay().remove(meme);
        }
        window = root;
        if (root != null) {
            if (pet != null && root instanceof FrameLayout frame) {
                frame.addView(pet, new FrameLayout.LayoutParams(-1, -1));
            }
            if (meme != null) root.getOverlay().add(meme);
        }
    }

    private void update() {
        if (pet == null && nextScare == 0) return;
        long now = SystemClock.uptimeMillis();
        if (pet != null || now >= nextScare) showOn(focusedWindow());
        if (nextScare != 0 && now >= nextScare) {
            if (window != null && player == null && canPlay()) play();
            else if (pet == null && player == null) showOn(null);
            scheduleScare();
        }
        handler.postDelayed(tick, pet == null ? Math.max(1, nextScare - now) : 500);
    }

    private void scheduleScare() {
        int frequency = option("frequency", 1, 2);
        int minutes = frequency == 0 ? 1 : frequency == 1 ? 5 : 20;
        nextScare = SystemClock.uptimeMillis() + minutes * ThreadLocalRandom.current().nextLong(60000, 180001);
    }

    static boolean canPlay() {
        return VoIPService.getSharedInstance() == null && !MediaController.getInstance().isRecordingAudio();
    }

    private void play() {
        File file = customFile(false);
        if (prefs.getBoolean("customPicture", false) && file.exists()) {
            int request = ++playbackId;
            Utilities.globalQueue.postRunnable(() -> {
                Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
                AndroidUtilities.runOnUIThread(() -> {
                    if (active != this || playbackId != request) return;
                    if (window != null && window.hasWindowFocus() && player == null && canPlay()) {
                        picture = bitmap;
                        startAudio();
                    } else {
                        finishScare();
                    }
                });
            });
        } else {
            startAudio();
        }
    }

    private void startAudio() {
        int selection = option("sound", 0, SOUNDS.length);
        sound = selection == 0 ? ThreadLocalRandom.current().nextInt(SOUNDS.length) : selection - 1;
        File custom = customFile(true);
        if (prefs.getBoolean("customAudio", false) && custom.exists()) sound = -1;
        player = new MediaPlayer();
        try {
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            if (sound < 0) player.setDataSource(custom.getAbsolutePath());
            else player.setDataSource(activity, Uri.parse("android.resource://" + activity.getPackageName() + "/" + SOUNDS[sound]));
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
                meme = picture == null ? image(R.raw.linki_screamer, 512)
                        : new BitmapDrawable(activity.getResources(), picture);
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
        int[] beats = sound < 0 ? CUSTOM_BEAT : BEATS[sound];
        float strength = 0;
        for (int beat : beats) {
            if (time >= beat) strength = Math.max(strength, 1f - (time - beat) / 240f);
        }
        int width = window.getWidth(), height = window.getHeight();
        float fraction = .4f + .2f * option("picture", 2, 3);
        float scale = Math.min((float) width / meme.getIntrinsicWidth(), (float) height / meme.getIntrinsicHeight())
                * fraction * (.42f + .08f * strength);
        int halfWidth = Math.round(meme.getIntrinsicWidth() * scale);
        int halfHeight = Math.round(meme.getIntrinsicHeight() * scale);
        meme.setBounds(width / 2 - halfWidth, height / 2 - halfHeight, width / 2 + halfWidth, height / 2 + halfHeight);
        int fade = Math.min(time - beats[0], player.getDuration() - time);
        meme.setAlpha(Math.max(0, Math.min(255, fade * 4)));
        handler.postDelayed(pulse, 32);
    }

    private void finishScare() {
        playbackId++;
        handler.removeCallbacks(pulse);
        if (player != null) player.release();
        player = null;
        if (window != null && meme != null) window.getOverlay().remove(meme);
        meme = null;
        picture = null;
        if (pet == null) showOn(null);
    }
}
