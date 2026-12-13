package app.nimarkogram.messenger.appearance;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Build;
import android.os.SystemClock;
import android.text.Editable;
import android.text.Layout;
import android.text.NoCopySpan;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextWatcher;
import android.text.style.CharacterStyle;
import android.text.style.ReplacementSpan;
import android.text.style.UpdateAppearance;
import android.widget.EditText;

import org.telegram.messenger.ApplicationLoader;

import java.util.ArrayList;
import java.util.Random;

public final class TextAnimation implements TextWatcher {
    public enum Option {
        MASTER("", false), APPEAR("Appear", true), CURSOR("Cursor", true),
        DELETE("Delete", true), SPOILER("Spoiler", false);

        private final String key;
        private boolean enabled;

        Option(String suffix, boolean initial) {
            key = "nimarkoTextAnim" + suffix;
            enabled = preferences().getBoolean(key, initial);
        }

        private static SharedPreferences preferences() {
            return ApplicationLoader.applicationContext.getSharedPreferences("nimarkoconfig", Context.MODE_PRIVATE);
        }

        public boolean enabled() {
            return enabled;
        }

        public void toggle() {
            enabled = !enabled;
            preferences().edit().putBoolean(key, enabled).apply();
        }
    }

    private static final int REVEAL_MS = 110;
    private static final Random random = new Random();
    private final EditText editor;
    private final ArrayList<Letter> letters = new ArrayList<>();
    private final ArrayList<Particle> particles = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Editable draft;

    public TextAnimation(EditText editor) {
        this.editor = editor;
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(1.4f);
    }

    public static boolean enabled(EditText editor) {
        return Option.MASTER.enabled() && editor.getTransformationMethod() == null
                && (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled());
    }

    private static final class Letter extends CharacterStyle implements NoCopySpan, UpdateAppearance {
        final long start = SystemClock.uptimeMillis();
        final boolean spoiler = Option.SPOILER.enabled();
        final boolean slide = Option.APPEAR.enabled();
        final int duration;

        Letter(boolean replacement) {
            duration = replacement ? 200 : 300;
        }

        @Override
        public void updateDrawState(TextPaint paint) {
            long age = SystemClock.uptimeMillis() - start - (spoiler ? REVEAL_MS : 0);
            if (age <= 0) {
                paint.setAlpha(0);
                return;
            }
            if (age >= duration) return;
            float remaining = (float) Math.pow(1f - (float) age / duration, 5);
            if (slide) {
                if (duration == 300) paint.baselineShift -= Math.round(20 * remaining);
                if (remaining > .02f) paint.setShadowLayer(10 * remaining, 0, 0, paint.getColor());
            }
            paint.setAlpha(Math.round(paint.getAlpha() * (1f - remaining)));
        }
    }

    private static final class Particle {
        final float x, y, vx, vy, size, decay;
        final long start = SystemClock.uptimeMillis();

        Particle(float x, float y, float width, float height) {
            this.x = x + random.nextFloat() * width;
            this.y = y - random.nextFloat() * .6f * height;
            vx = (random.nextFloat() - .5f) * 4;
            vy = -1 - random.nextFloat() * 3;
            size = height * (random.nextFloat() / 6f + .1f);
            decay = .02f + random.nextFloat() * .04f;
        }
    }

    @Override
    public void beforeTextChanged(CharSequence text, int start, int count, int after) {
        Layout layout = editor.getLayout();
        if (!Option.DELETE.enabled() || count == 0 || count > 3 || layout == null
                || start + count > layout.getText().length() || !enabled(editor)) return;
        for (int i = start; i < start + count; i++) {
            if (Character.isWhitespace(text.charAt(i)) || Character.isSurrogate(text.charAt(i))) continue;
            float x = layout.getPrimaryHorizontal(i);
            float y = layout.getLineBaseline(layout.getLineForOffset(i));
            float width = editor.getPaint().measureText(text, i, i + 1);
            for (int j = 0; j < 5 && particles.size() < 100; j++) {
                particles.add(new Particle(x, y, width, editor.getTextSize()));
            }
        }
    }

    @Override
    public void onTextChanged(CharSequence text, int start, int before, int count) {
        if (draft != text) {
            clearLetters();
            draft = editor.getText();
        }
        if (draft != text || count == 0 || count > 24 || !enabled(editor)
                || (!Option.APPEAR.enabled() && !Option.SPOILER.enabled())) return;
        for (int i = start; i < start + count; i++) {
            char c = text.charAt(i);
            if (!Character.isLetterOrDigit(c) || Character.isSurrogate(c)
                    || draft.getSpans(i, i + 1, ReplacementSpan.class).length != 0) continue;
            Letter letter = new Letter(before > 0);
            draft.setSpan(letter, i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            letters.add(letter);
        }
    }

    @Override
    public void afterTextChanged(Editable text) {
        if (!letters.isEmpty() || !particles.isEmpty()) editor.postInvalidateOnAnimation();
    }

    private void clearLetters() {
        for (int i = letters.size() - 1; i >= 0; i--) draft.removeSpan(letters.get(i));
        letters.clear();
        draft = null;
    }

    public void clear() {
        clearLetters();
        particles.clear();
    }

    public void draw(Canvas canvas) {
        if (letters.isEmpty() && particles.isEmpty()) return;
        Layout layout = editor.getLayout();
        if (layout == null || !enabled(editor)) {
            clear();
            return;
        }
        long now = SystemClock.uptimeMillis();
        canvas.save();
        canvas.translate(editor.getTotalPaddingLeft(), editor.getTotalPaddingTop());
        paint.setColor(editor.getCurrentTextColor());
        for (int i = letters.size() - 1; i >= 0; i--) {
            Letter letter = letters.get(i);
            int index = draft.getSpanStart(letter);
            long age = now - letter.start;
            if (index < 0 || index >= layout.getText().length()
                    || age >= letter.duration + (letter.spoiler ? REVEAL_MS : 0)) {
                draft.removeSpan(letter);
                letters.remove(i);
                continue;
            }
            // TextView caches hardware display lists per text block, even after invalidate().
            if (!letter.spoiler || age >= REVEAL_MS) {
                draft.setSpan(letter, index, draft.getSpanEnd(letter), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else {
                float x = layout.getPrimaryHorizontal(index);
                float width = layout.getPrimaryHorizontal(index + 1) - x;
                float y = layout.getLineBaseline(layout.getLineForOffset(index));
                float fade = Math.min(1f, Math.min(age / 18f, (REVEAL_MS - age) / 35f));
                for (int j = 0; j < 15; j++) {
                    paint.setAlpha(Math.round(fade * (75 + random.nextInt(181))));
                    canvas.drawPoint(x + random.nextFloat() * width,
                            y - random.nextFloat() * editor.getTextSize() * .8f, paint);
                }
            }
        }
        for (int i = particles.size() - 1; i >= 0; i--) {
            Particle p = particles.get(i);
            float frames = (now - p.start) * .06f;
            float life = 1f - frames * p.decay;
            if (life <= 0) {
                particles.remove(i);
            } else {
                paint.setAlpha(Math.round(255 * life));
                canvas.drawCircle(p.x + frames * p.vx, p.y + frames * p.vy, p.size / 2f, paint);
            }
        }
        canvas.restore();
        editor.postInvalidateOnAnimation();
    }
}
