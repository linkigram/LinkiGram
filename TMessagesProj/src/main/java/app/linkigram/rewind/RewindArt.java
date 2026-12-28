package app.linkigram.rewind;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.LongSparseArray;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.R;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;

import app.linkigram.rewind.RewindDeck.Card;
import app.linkigram.rewind.RewindDeck.Kind;
import app.nimarkogram.messenger.appearance.ClientTheme;
import app.nimarkogram.messenger.appearance.MaterialYou;

import static org.telegram.messenger.LocaleController.getString;

/** A single vector composition for the live story, the privacy preview and the 9:16 share image. */
final class RewindArt {
    private static final float TAU = (float) Math.PI * 2;
    private static final int[] LIGHT = {0xff622bc5, 0xffaa2052, 0xff005d62, 0xff9a3914, 0xff3146ae};
    private static final int[] DARK = {0xffc7abff, 0xffff9fb3, 0xff65e3ce, 0xffffbc85, 0xffa5bcff};
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint type = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Typeface bold, medium;
    private final Drawable logo, stickerIcon;
    private final Path path = new Path();
    private final RewindDeck deck;
    private final YearReport r;
    private final ImageReceiver avatar;
    private final LongSparseArray<ImageReceiver> peers = new LongSparseArray<>();
    private boolean attached;
    private View preview;
    private final ImageReceiver[] stickers;
    private final boolean you;
    private final int[] accents;
    private final Shader[] glows;
    final int surface, ink, primary;
    private int accent, contrast, soft, second;
    private float t, phase;
    private Canvas c;

    RewindArt(View host, int account, RewindDeck deck) {
        this.deck = deck;
        r = deck.report;
        boolean dark = Theme.isCurrentThemeDark();
        ClientTheme.Palette palette = ClientTheme.materialPalette(dark);
        you = palette != null;
        surface = you ? palette.color(ClientTheme.BACKGROUND) : dark ? 0xff141223 : 0xfffff8ef;
        int content = you ? palette.color(ClientTheme.ON_SURFACE) : dark ? 0xfffff7fb : 0xff191527;
        ink = legible(content, surface);
        int[] hues = dark ? DARK : LIGHT;
        accents = new int[hues.length];
        glows = new Shader[hues.length];
        for (int i = 0; i < hues.length; i++) {
            int color = hues[i];
            if (you) {
                int role = i % 2 == 0 ? ClientTheme.PRIMARY : ClientTheme.TERTIARY;
                color = mix(palette.color(role), color, i == 0 ? 0 : .36f);
            }
            accents[i] = legible(color, surface);
            glows[i] = new RadialGradient(0, 0, 1, ColorUtils.setAlphaComponent(color, dark ? 59 : 51),
                    ColorUtils.setAlphaComponent(color, 0), Shader.TileMode.CLAMP);
        }
        primary = accents[0];
        bold = Typeface.create(you ? "sans-serif-black" : "sans-serif", Typeface.BOLD);
        medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        type.setTextAlign(Paint.Align.CENTER);
        logo = ContextCompat.getDrawable(host.getContext(), R.drawable.linkigram_brand_mark).mutate();
        stickerIcon = ContextCompat.getDrawable(host.getContext(), R.drawable.msg_sticker).mutate();
        avatar = receiver(host, account);
        if (deck.user != null) {
            setAvatar(avatar, account, deck.user);
        }
        for (YearReport.Rank contact : r.contacts) addPeer(host, account, contact);
        if (r.group != null) addPeer(host, account, r.group);
        stickers = new ImageReceiver[r.stickerList.size()];
        for (int i = 0; i < stickers.length; i++) {
            YearReport.Rank rank = r.stickerList.get(i);
            TLRPC.Document doc = stickerDocument(rank);
            if (doc == null) {
                doc = MediaDataController.getInstance(account).getStickerByIds(MediaDataController.TYPE_IMAGE).get(rank.id);
            }
            if (doc == null) continue;
            ImageReceiver receiver = stickers[i] = receiver(host, account);
            receiver.setAspectFit(true);
            TLRPC.PhotoSize thumb = FileLoader.getClosestPhotoSizeWithSize(doc.thumbs, 180);
            ImageLocation thumbnail = thumb == null ? null : ImageLocation.getForDocument(thumb, doc);
            receiver.setImage(ImageLocation.getForDocument(doc), "192_192_firstframe", thumbnail, "96_96",
                    null, doc.size, stickerExtension(doc), MessageObject.getInputStickerSet(doc), 1);
        }
    }

    private static TLRPC.Document stickerDocument(YearReport.Rank rank) {
        if (rank.stickerDocument == null) return null;
        SerializedData data = new SerializedData(rank.stickerDocument);
        try {
            TLRPC.Document document = TLRPC.Document.TLdeserialize(data, data.readInt32(false), false);
            return document != null && document.id == rank.id ? document : null;
        } catch (RuntimeException e) {
            return null;
        } finally {
            data.cleanup();
        }
    }

    private ImageReceiver receiver(View host, int account) {
        ImageReceiver receiver = new ImageReceiver(host);
        receiver.setCurrentAccount(account);
        receiver.setInvalidateAll(true);
        receiver.setAllowLoadingOnAttachedOnly(true);
        receiver.setDelegate((image, set, thumb, memCache) -> {
            host.invalidate();
            if (preview != null) preview.invalidate();
        });
        return receiver;
    }

    private void addPeer(View host, int account, YearReport.Rank rank) {
        ImageReceiver receiver = receiver(host, account);
        peers.put(rank.id, receiver);
        AvatarDrawable fallback = new AvatarDrawable();
        fallback.setInfo(rank.id, rank.label, null);
        receiver.setImageBitmap(fallback);
        MessagesController controller = MessagesController.getInstance(account);
        TLObject peer = rank.id > 0 ? controller.getUser(rank.id) : controller.getChat(-rank.id);
        if (peer != null) {
            setAvatar(receiver, account, peer);
            return;
        }
        MessagesStorage storage = MessagesStorage.getInstance(account);
        storage.getStorageQueue().postRunnable(() -> {
            TLObject cached = rank.id > 0 ? storage.getUser(rank.id) : storage.getChat(-rank.id);
            if (cached != null) AndroidUtilities.runOnUIThread(() -> setAvatar(receiver, account, cached));
        });
    }

    private static void setAvatar(ImageReceiver receiver, int account, TLObject peer) {
        AvatarDrawable fallback = new AvatarDrawable();
        fallback.setInfo(account, peer);
        receiver.setForUserOrChat(peer, fallback);
    }

    void setPreview(View preview) {
        this.preview = preview;
    }

    private static String stickerExtension(TLRPC.Document doc) {
        if ("application/x-tgsticker".equals(doc.mime_type)) return "tgs";
        if ("video/webm".equals(doc.mime_type)) return "webm";
        return "webp";
    }

    void attach() {
        if (attached) return;
        attached = true;
        avatar.onAttachedToWindow();
        for (int i = 0; i < peers.size(); i++) peers.valueAt(i).onAttachedToWindow();
        for (ImageReceiver sticker : stickers) if (sticker != null) sticker.onAttachedToWindow();
    }

    void detach() {
        if (!attached) return;
        attached = false;
        avatar.onDetachedFromWindow();
        for (int i = 0; i < peers.size(); i++) peers.valueAt(i).onDetachedFromWindow();
        for (ImageReceiver sticker : stickers) if (sticker != null) sticker.onDetachedFromWindow();
    }

    static int legible(int color, int backdrop) {
        backdrop = ColorUtils.setAlphaComponent(backdrop, 255);
        if (ColorUtils.calculateContrast(color, backdrop) >= 4.5) return color;
        return ColorUtils.calculateLuminance(backdrop) > .179 ? Color.BLACK : Color.WHITE;
    }

    private static int mix(int a, int b, float weight) {
        return ColorUtils.blendARGB(a, b, weight);
    }

    private void glow(int index, float x, float y, float radius) {
        c.save();
        c.translate(x, y);
        c.scale(radius, radius);
        p.setShader(glows[index % glows.length]);
        p.setAlpha(255);
        c.drawCircle(0, 0, 1, p);
        p.setShader(null);
        c.restore();
    }

    void draw(Canvas canvas, int width, int height, int top, int bottom, Card card, float reveal, float angle, boolean hide) {
        int state = canvas.save();
        try {
            c = canvas;
            t = reveal;
            phase = angle;
            int k = card.kind.ordinal() % accents.length;
            accent = accents[k];
            second = accents[(k + 2) % accents.length];
            contrast = legible(surface, accent);
            soft = mix(surface, accent, you ? .19f : .14f);
            c.clipRect(0, 0, width, height);
            c.drawColor(surface);
            float radius = Math.max(width, height) * .69f;
            glow(k, width * (.09f + .2f * cos(phase)), height * .13f, radius);
            glow(k + 2, width * (.88f + .19f * sin(phase)), height * .85f, radius);
            float scale = Math.min(width / 360f, Math.max(1, height - top - bottom) / 560f);
            c.translate(width * .5f - 180 * scale, top + (height - top - bottom) * .5f - 280 * scale);
            c.scale(scale, scale);
            mark(34, 24, 13);
            label("LinkiRewind", 106, 24, 17, 114, ink, true);
            box(272, 9, 339, 39, 15, soft);
            label(deck.yearLabel, 305, 24, 15, 55, ink, true);

            c.save();
            c.translate(0, (1 - t) * 18);
            label(card.heading, 180, 85, you ? MaterialYou.Type.HEADLINE_LARGE.sizeSp : 30, 322, ink, true);
            switch (card.kind) {
                case CONTACTS: case WORDS:
                    chartList(card, hide);
                    break;
                case EMOJI: case STICKERS:
                    tokens(card, hide);
                    break;
                case NOTES: case CAMERA:
                    pair(card.kind == Kind.CAMERA);
                    break;
                case SUMMARY:
                    summary(card);
                    break;
                default:
                    hero(card, hide);
                    break;
            }
            c.restore();
            label(deck.source, 180, 525, 13, 322, mix(ink, surface, .20f), false);
            label(deck.snapshot, 180, 545, 11, 312, mix(ink, surface, .27f), false);
        } finally {
            canvas.restoreToCount(state);
            c = null;
        }
    }

    private void hero(Card card, boolean hide) {
        c.save();
        c.translate(180, 250);
        float zoom = .8f + .2f * t;
        c.scale(zoom, zoom);
        switch (card.kind) {
            case HELLO:
                seal(117, 12, phase * 7, soft);
                seal(104, 12, -phase * 9, accent);
                if (hide || deck.user == null) mark(0, 0, 67);
                else {
                    drawAvatar(avatar, 0, 0, 78);
                }
                break;
            case SENT:
                bubbles();
                break;
            case RECEIVED:
                float share = (float) r.received / ((long) r.received + r.sent);
                arc(0, 0, 94, 0, 360, 32, soft);
                arc(0, 0, 94, -90, 360 * share * t, 32, accent);
                label(deck.numbers.format(Math.round(100 * share * t)) + "%", 0, 0, 39, 136, ink, true);
                break;
            case FRIEND:
                seal(117, 10, phase * 5, accent);
                if (hide) plane(0, 0, 60, contrast);
                else drawAvatar(peers.get(r.contacts.get(0).id), 0, 0, 86);
                break;
            case GROUP:
                if (!hide) {
                    seal(117, 10, phase * 5, accent);
                    drawAvatar(peers.get(r.group.id), 0, 0, 86);
                    break;
                }
                for (int i = -1; i <= 1; i++) {
                    float x = i * 87, y = Math.abs(i) * 16;
                    circle(x, y - 28, 29, second);
                    box(x - 45, y + 9, x + 45, y + 72, 31, second);
                }
                circle(0, -47, 42, accent);
                box(-67, 5, 67, 88, 42, accent);
                break;
            case MONTH: case PLAYER:
                months(card.kind == Kind.PLAYER);
                break;
            case DAY: case DAYS:
                calendar(card.kind == Kind.DAY);
                break;
            case PERIOD:
                clock();
                break;
            case VOICE:
                cassette();
                break;
            case LETTER:
                c.rotate(-6 + sin(phase) * 3);
                box(-86, -102, 91, 112, 12, accent);
                box(-98, -114, 78, 100, 12, soft);
                for (int i = 0; i < 10; i++) {
                    float w = i == 9 ? 77 : i % 3 == 2 ? 110 : 132;
                    box(-77, -86 + i * 17, -77 + w * t, -80 + i * 17, 3, i < 2 ? accent : second);
                }
                mark(68, 79, 45);
                break;
            case TRACK:
                record();
                break;
            case ARTIST:
                for (int i = 5; i >= 1; i--) {
                    arc(0, 0, 26 + 18 * i, 90 + phase * 18 * i, 255, 11, i % 2 == 0 ? second : accent);
                }
                circle(0, -7, 17, ink);
                box(-28, 14, 28, 41, 14, ink);
                break;
            case TIME:
                arc(0, 0, 100, -205, 230, 15, accent);
                box(-116, -10, -63, 83, 24, accent);
                box(63, -10, 116, 83, 24, accent);
                waveform(0, 16, 95, 48, second);
                break;
            case TITLE:
                c.rotate(12);
                box(-58, 2, -4, 112, 6, second);
                box(4, 2, 58, 112, 6, second);
                c.translate(0, -20);
                seal(107, 14, phase * 5, accent);
                arc(0, 0, 75, 0, 360, 2, contrast);
                plane(0, 0, 57, contrast);
                break;
            default:
                break;
        }
        c.restore();
        String value = card.counter >= 0 ? counter(card) : card.value(hide);
        float size = card.counter >= 0 ? 85 : card.kind == Kind.TITLE ? 50 : 56;
        label(value, 180, card.detail.isEmpty() ? 437 : 423, size, 324, ink, true);
        if (!card.detail.isEmpty()) label(card.detail, 180, 482, 19, 315, accent, true);
    }

    private String counter(Card card) {
        return t >= 1 ? card.value : deck.numbers.format(Math.round(card.counter * (double) t));
    }

    private void chartList(Card card, boolean hide) {
        int count = card.list.size();
        float y = 306 - (count - 1) * 36;
        for (int i = 0; i < count; i++, y += 72) {
            YearReport.Rank rank = card.list.get(i);
            float ratio = rank.value / (float) card.list.get(0).value;
            float radius = you ? (i == 0 ? 30 : 14) : 11;
            box(19, y - 31, 341, y + 31, radius, soft);
            box(19, y - 31, 19 + 322 * ratio * t, y + 31, radius, mix(soft, accent, .18f));
            if (card.kind == Kind.CONTACTS) {
                if (hide) {
                    circle(48, y, 18, accent);
                    label(String.valueOf(i + 1), 48, y, 15, 31, contrast, true);
                } else {
                    drawAvatar(peers.get(rank.id), 48, y, 21);
                }
            } else {
                label("#", 46, y, 21, 28, accent, true);
            }
            label(card.rank(i, hide), 154, y, 21, 162, ink, true);
            label(deck.numbers.format(rank.value), 287, y, 18, 82, ink, false);
        }
    }

    private void tokens(Card card, boolean hide) {
        int n = card.list.size();
        for (int i = 0; i < n; i++) {
            float x = i == 0 ? 180 : 180 + (i - (float) n / 2) * 81;
            float y = (i == 0 ? n == 1 ? 300 : 232 : 419) + 4 * sin(phase + i);
            float size = (i == 0 ? 89 : 36) * (.8f + t * .2f);
            c.save();
            c.translate(x, y);
            if (card.kind == Kind.STICKERS) {
                c.rotate(i % 2 == 0 ? -7 : 7);
                box(-size, -size, size, size, size * .24f, soft);
            } else {
                seal(size, i == 0 ? 10 : 7, phase * 6, soft);
            }
            ImageReceiver sticker = card.kind == Kind.STICKERS && !hide ? stickers[i] : null;
            if (sticker != null && sticker.hasBitmapImage()) {
                float side = size * 1.65f;
                sticker.setImageCoords(-side / 2, -side / 2, side, side);
                sticker.draw(c);
            } else if (card.kind == Kind.STICKERS) {
                int edge = Math.round(size * .56f);
                stickerIcon.setBounds(-edge, -edge, edge, edge);
                stickerIcon.setTint(accent);
                stickerIcon.draw(c);
            } else {
                label(card.rank(i, hide), 0, -2, size, size * 1.6f, ink, true);
            }
            c.restore();
            label(deck.numbers.format(card.list.get(i).value), x, y + size + 22, i == 0 ? 24 : 15, i == 0 ? 150 : 72, ink, true);
        }
    }

    private void drawAvatar(ImageReceiver receiver, float x, float y, int radius) {
        if (receiver == null) return;
        receiver.setRoundRadius(radius);
        receiver.setImageCoords(x - radius, y - radius, radius * 2f, radius * 2f);
        receiver.draw(c);
    }

    private void pair(boolean camera) {
        c.save();
        c.translate(180, 236);
        if (camera) {
            c.rotate(-11);
            box(-119, -92, 63, 61, 21, soft);
            circle(-66, -49, 21, second);
            path.rewind();
            path.moveTo(-107, 34);
            path.lineTo(-38, -28);
            path.lineTo(32, 34);
            path.close();
            fill(accent);
            c.drawPath(path, p);
            c.rotate(23);
            box(-20, -32, 120, 81, 26, accent);
            path.rewind();
            path.moveTo(36, 0);
            path.lineTo(76, 24);
            path.lineTo(36, 48);
            path.close();
            fill(contrast);
            c.drawPath(path, p);
        } else {
            box(-145, -80, 85, 8, 44, accent);
            waveform(-32, -36, 175, 47, contrast);
            circle(78, 35, 75, second);
            circle(78, 35, 64, surface);
            circle(78, 21, 23, second);
            box(40, 50, 116, 83, 17, second);
        }
        c.restore();
        for (int i = 0; i < 2; i++) {
            int value = camera ? i == 0 ? r.photos : r.videos : i == 0 ? r.voice : r.round;
            int hint = camera ? i == 0 ? R.string.AutoDownloadPhotos : R.string.AutoDownloadVideos
                    : i == 0 ? R.string.PrivacyVoiceMessages : R.string.SendMediaPermissionRound;
            float x = 97 + i * 166;
            box(x - 78, 372, x + 78, 487, you ? 32 : 16, soft);
            label(deck.numbers.format(Math.round(value * t)), x, 419, 48, 134, ink, true);
            label(getString(hint), x, 463, 15, 139, ink, false);
        }
    }

    private void summary(Card card) {
        label(counter(card), 180, 158, 70, 312, ink, true);
        label(card.detail, 180, 212, 19, 305, accent, true);
        row(257, R.string.CountSent, deck.numbers.format(r.sent));
        row(308, R.string.CountReceived, deck.numbers.format(r.received));
        row(359, R.string.RewindDays, deck.numbers.format(r.activeDays));
        row(410, R.string.Chats, deck.numbers.format(r.scannedChats));
        if (r.listenedMs > 0) row(461, R.string.Music, RewindDeck.duration(r.listenedMs));
        else if (r.title() != null) {
            for (Card page : deck.cards) if (page.kind == Kind.TITLE) label(page.value, 180, 463, 23, 308, accent, true);
        }
    }

    private void row(int y, int title, String value) {
        box(21, y - 23, 339, y + 23, you ? 20 : 10, soft);
        label(getString(title), 113, y, 16, 171, ink, false);
        label(value, 265, y, 22, 126, ink, true);
    }

    private void months(boolean music) {
        long peak = 1;
        if (music) {
            for (long ms : r.listening) peak = Math.max(peak, ms);
        } else peak = r.months[deck.month];
        for (int i = 0; i < 12; i++) {
            float x = -143 + i * 26;
            long value = music ? r.listening[i] : r.months[i];
            float h = 180 * t * value / peak;
            int color = value == peak ? accent : mix(soft, second, .65f);
            box(x - 10, 78 - h, x + 10, 82, you ? 10 : 5, value == 0 ? soft : color);
            label(String.valueOf(i + 1), x, 103, 11, 22, ink, value == peak);
        }
    }

    private void calendar(boolean oneMonth) {
        int peak = r.days[deck.day];
        int n = oneMonth ? deck.dayMonthSize : deck.dayCount;
        int offset = oneMonth ? deck.dayWeekOffset : 0;
        int columns = oneMonth ? 7 : 24;
        float step = oneMonth ? 37 : 12.6f;
        int rows = (n + offset + columns - 1) / columns;
        for (int i = 0; i < n; i++) {
            int d = i + (oneMonth ? deck.dayMonthStart : 0);
            float x = ((i + offset) % columns - (columns - 1) / 2f) * step;
            float y = ((i + offset) / columns - (rows - 1) / 2f) * step;
            float h = Math.min(1, Math.max(0, (t * 1.3f - (float) i / n * .3f) * 1.5f));
            int color = d == deck.day ? accent : r.days[d] == 0 ? soft :
                    mix(soft, second, .30f + .7f * (float) Math.sqrt((float) r.days[d] / peak));
            circle(x, y, step * .42f * h, color);
            if (oneMonth && h > .8f) label(Integer.toString(i + 1), x, y, 13, 26, legible(ink, color), d == deck.day);
        }
    }

    private void clock() {
        int peak = r.hours[YearReport.peak(r.hours)];
        arc(0, 0, 67, deck.period * 90 - 90, 90 * t, 9, accent);
        for (int h = 0; h < 24; h++) {
            c.save();
            c.rotate(h * 15);
            float length = t * 43 * r.hours[h] / peak;
            box(-6, -84 - length, 6, -76, 6, h / 6 == deck.period ? accent : second);
            c.restore();
        }
        if (deck.period == 0 || deck.period == 3) {
            circle(0, 0, 37, accent);
            circle(15, -12, 31, surface);
        } else {
            seal(43, 12, phase * 9, second);
        }
    }

    private void bubbles() {
        for (int i = 0; i < 3; i++) {
            c.save();
            c.translate(30 - i * 17 + 6 * sin(phase + i), (i - 1) * 72);
            int color = i == 2 ? accent : mix(soft, accent, i * .30f);
            box(-105, -31, 105, 31, 31, color);
            box(80, 12, 105, 31, 2, color);
            for (int j = -1; j <= 1; j++) circle(25 * j, 4 * sin(phase * 3 + j), 7, i == 2 ? contrast : ink);
            c.restore();
        }
    }

    private void record() {
        circle(0, 0, 113, ink);
        for (int i = 0; i < 8; i++) {
            arc(0, 0, 56 + 7 * i, phase * 60, 315, 1.5f, mix(ink, surface, .3f));
        }
        circle(0, 0, 49, accent);
        circle(0, 0, 10, surface);
        c.save();
        c.translate(110, -91);
        c.rotate(21);
        box(-6, 0, 6, 127, 6, second);
        box(-12, 103, 12, 145, 7, second);
        c.restore();
    }

    private void cassette() {
        box(-139, -88, 139, 88, 22, accent);
        box(-119, -64, 119, 39, 18, soft);
        for (int i = -1; i <= 1; i += 2) {
            c.save();
            c.translate(62 * i, -13);
            circle(0, 0, 38, ink);
            seal(21, 7, phase * 65, soft);
            circle(0, 0, 10, ink);
            c.restore();
        }
        box(-65, 55, 65, 67, 6, contrast);
    }

    private void waveform(float x, float y, float width, float height, int color) {
        for (int i = -8; i <= 8; i++) {
            float a = x + width * i / 17;
            float h = 4 + height * (.26f + .2f * sin(i * 1.2f + phase * 2));
            float w = width / 55;
            box(a - w, y - h, a + w, y + h, w, color);
        }
    }

    private void seal(float radius, int lobes, float rotation, int color) {
        if (!you) {
            circle(0, 0, radius, color);
            return;
        }
        c.save();
        c.rotate(rotation);
        path.rewind();
        for (int i = 0; i < 144; i++) {
            float a = TAU * i / 144;
            float distance = radius * (.94f + .06f * sin(a * lobes));
            if (i == 0) path.moveTo(distance, 0);
            else path.lineTo(cos(a) * distance, sin(a) * distance);
        }
        path.close();
        fill(color);
        c.drawPath(path, p);
        c.restore();
    }

    private void mark(int x, int y, int radius) {
        circle(x, y, radius, accent);
        plane(x, y, Math.round(radius * .78f), contrast);
    }

    private void plane(int x, int y, int radius, int tint) {
        logo.setTint(tint);
        logo.setBounds(x - radius, y - radius, x + radius, y + radius);
        logo.draw(c);
    }

    private void label(String text, float x, float y, float size, float width, int color, boolean heavy) {
        if (text == null || text.isEmpty()) return;
        type.setTypeface(heavy ? bold : medium);
        type.setColor(color);
        type.setLetterSpacing(heavy && size >= 28 ? -.035f : 0);
        type.setTextSize(size);
        float length = type.measureText(text);
        if (length > width) {
            type.setTextSize(Math.max(Math.min(14, size), size * width / length));
            if (type.measureText(text) > width) {
                text = TextUtils.ellipsize(text, type, width, TextUtils.TruncateAt.END).toString();
            }
        }
        c.drawText(text, x, y - (type.ascent() + type.descent()) * .5f, type);
    }

    private void arc(float x, float y, float radius, float from, float length, float stroke, int color) {
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(stroke);
        c.drawArc(x - radius, y - radius, x + radius, y + radius, from, length, false, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void fill(int color) {
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
    }

    private void box(float l, float top, float right, float b, float radius, int color) {
        fill(color);
        c.drawRoundRect(l, top, right, b, radius, radius, p);
    }

    private void circle(float x, float y, float radius, int color) {
        fill(color);
        c.drawCircle(x, y, radius, p);
    }

    private static float cos(float a) { return (float) Math.cos(a); }
    private static float sin(float a) { return (float) Math.sin(a); }
}
