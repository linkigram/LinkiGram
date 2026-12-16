package app.exteraless.player;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Matrix;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.os.PowerManager;
import android.view.TextureView;
import android.widget.FrameLayout;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.exoplayer.ExoPlayer;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.TLRPC;

import java.io.File;

import app.exteraless.appearance.AppearanceConfig;

final class MotionCover extends FrameLayout {
    private final CoverImage still;
    private final PowerManager power;
    private final Runnable refresh = this::update;
    private final BroadcastReceiver state = new BroadcastReceiver() {
        public void onReceive(Context context, Intent intent) {
            if (ConnectivityManager.CONNECTIVITY_ACTION.equals(intent.getAction())) {
                // ApplicationLoader also refreshes its cached network info from this broadcast.
                post(() -> {
                    if (!isAttachedToWindow() || closed) return;
                    boolean connected = ApplicationLoader.isConnectedToWiFi();
                    boolean regained = connected && !wifiConnected;
                    wifiConnected = connected;
                    if (regained && AppearanceConfig.motionWifi.Bool() && player == null) restart();
                });
                return;
            }
            restart();
        }
    };
    private MotionLoader request;
    private ExoPlayer player;
    private TextureView texture;
    private String album;
    private String trackKey;
    private String active;
    private boolean visible;
    private boolean wifiConnected;
    private boolean disc;
    private boolean closed;
    private float aspect;

    MotionCover(Context context) {
        super(context);
        power = context.getSystemService(PowerManager.class);
        still = new CoverImage(context, 120);
        addView(still, new LayoutParams(-1, -1));
        setClipToOutline(true);
    }

    void setListener(int seed, CoverImage.Listener listener) { still.setListener(seed, listener); }
    void setRadius(int radius) { still.setRadius(radius); invalidateOutline(); }
    int getRadius() { return still.getRadius(); }
    ImageReceiver getImageReceiver() { return still.getImageReceiver(); }
    void setColors(int bg, int fg) { still.setColors(bg, fg); }

    void setDisc(boolean value, int color) {
        still.setDisc(value, color);
        if (disc != value) {
            disc = value;
            restart();
        }
    }

    void bind(MessageObject message, String album) {
        String key = PlayerArt.key(message);
        if (!key.equals(trackKey)) {
            stop();
            trackKey = key;
        }
        this.album = album;
        still.setMessage(message);
        schedule();
    }

    void schedule() {
        removeCallbacks(refresh);
        if (isAttachedToWindow()) postDelayed(refresh, 120);
    }

    private void restart() {
        stop();
        schedule();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        filter.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
        wifiConnected = ApplicationLoader.isConnectedToWiFi();
        getContext().registerReceiver(state, filter);
        schedule();
    }

    @Override protected void onDetachedFromWindow() {
        getContext().unregisterReceiver(state);
        stop();
        super.onDetachedFromWindow();
    }

    @Override public void onVisibilityAggregated(boolean shown) {
        super.onVisibilityAggregated(shown);
        visible = shown;
        if (shown) schedule(); else stop();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) schedule(); else stop();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        crop();
        schedule();
    }

    private void update() {
        MessageObject message = still.getMessage();
        if (closed || !visible || !hasWindowFocus() || !isHardwareAccelerated() || disc || getWidth() == 0
                || !AppearanceConfig.motionEnabled.Bool() || !power.isInteractive()
                || AppearanceConfig.motionSavePower.Bool() && power.isPowerSaveMode()
                || message == null || !message.isMusic() || message.getDocument() == null) {
            stop();
            return;
        }
        for (TLRPC.DocumentAttribute a : message.getDocument().attributes) {
            if (!(a instanceof TLRPC.TL_documentAttributeAudio) || a.voice) continue;
            MotionCatalog.Track track = new MotionCatalog.Track(a.performer, a.title, album,
                    (int) Math.round(message.getDuration()), AppearanceConfig.motionQuality.Int(), getHeight() > getWidth() * 1.12f);
            int source = AppearanceConfig.motionSource.Int();
            boolean wifi = AppearanceConfig.motionWifi.Bool();
            String key = track.key(source) + wifi;
            if (key.equals(active)) return;
            stop();
            if (!track.valid()) return;
            active = key;
            request = new MotionLoader(track, source, wifi, this::play);
            return;
        }
        stop();
    }

    private void play(File file) {
        if (request == null || !isAttachedToWindow()) return;
        try {
            texture = new TextureView(getContext());
            texture.setAlpha(0.001f); // Keep TextureView drawing until the first frame.
            addView(texture, new LayoutParams(-1, -1));
            ExoPlayer decoder = new ExoPlayer.Builder(getContext()).build();
            player = decoder;
            decoder.setTrackSelectionParameters(decoder.getTrackSelectionParameters().buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build());
            decoder.setVolume(0);
            decoder.setRepeatMode(Player.REPEAT_MODE_ONE);
            decoder.addListener(new Player.Listener() {
                @Override public void onVideoSizeChanged(VideoSize size) {
                    if (player != decoder || size.height == 0) return;
                    aspect = size.width * size.pixelWidthHeightRatio / size.height;
                    crop();
                }

                @Override public void onRenderedFirstFrame() {
                    if (player == decoder) texture.animate().alpha(1f).setDuration(240).start();
                }

                @Override public void onPlayerError(PlaybackException error) {
                    if (player == decoder) failed();
                }
            });
            decoder.setVideoTextureView(texture);
            decoder.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)));
            decoder.prepare();
            decoder.play();
        } catch (RuntimeException e) {
            failed();
        }
    }

    private void failed() {
        if (request != null) request.broken();
        stop();
    }

    private void crop() {
        if (texture == null || aspect <= 0 || getHeight() == 0 || getWidth() == 0) return;
        float ratio = aspect * getHeight() / getWidth();
        Matrix matrix = new Matrix();
        matrix.setScale(Math.max(1f, ratio), Math.max(1f, 1f / ratio), getWidth() / 2f, getHeight() / 2f);
        texture.setTransform(matrix);
    }

    // Keep the TextureView attached and visible. The parent draws its layer inside
    // the moving clip instead of recreating a surface at each end of the morph.
    private boolean inMorph;
    void setInMorph(boolean value) {
        inMorph = value;
        invalidate();
    }

    @Override protected void dispatchDraw(android.graphics.Canvas canvas) {
        if (!inMorph) super.dispatchDraw(canvas);
    }

    void drawFrame(android.graphics.Canvas canvas, android.graphics.RectF bounds, float progress) {
        if (texture == null || texture.getAlpha() <= .001f || !texture.isAvailable()
                || texture.getWidth() == 0 || texture.getHeight() == 0 || !canvas.isHardwareAccelerated()) return;
        float scale = Math.max(bounds.width()/texture.getWidth(),bounds.height()/texture.getHeight());
        int save = canvas.saveLayerAlpha(bounds,(int)(255 * texture.getAlpha() * Math.min(1,progress*3)));
        canvas.translate(bounds.centerX()-texture.getWidth()*scale/2,bounds.centerY()-texture.getHeight()*scale/2);
        canvas.scale(scale,scale);
        texture.draw(canvas);
        canvas.restoreToCount(save);
    }

    void close() {
        closed = true;
        stop();
    }

    private void stop() {
        removeCallbacks(refresh);
        active = null;
        if (request != null) request.cancel();
        request = null;
        ExoPlayer previous = player;
        player = null;
        if (previous != null) previous.release();
        if (texture != null) {
            texture.animate().cancel();
            removeView(texture);
            texture = null;
        }
        aspect = 0;
    }
}
