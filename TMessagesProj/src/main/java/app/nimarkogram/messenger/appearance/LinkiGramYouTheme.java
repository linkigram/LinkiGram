package app.nimarkogram.messenger.appearance;

import android.content.Context;
import android.graphics.Color;
import android.os.Build;

import androidx.core.graphics.ColorUtils;

import com.google.android.material.color.utilities.Hct;
import com.google.android.material.color.utilities.SchemeTonalSpot;

import org.json.JSONException;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.Theme;

/** Colours and user overrides for the LinkiGram You appearance. */
public final class LinkiGramYouTheme {
    private static final int DEFAULT_SEED = 0xFF3F6FD8;
    private static final float SURFACE_DARKEN = 0.30f;

    private static final String PREF_SEED = "linkigramYouSeedColor";
    private static final String PREF_MONET = "margy_monet";

    /** Pseudo-roles for the two chat bubble colours, which are keyed separately. */
    public static final int CUSTOM_OUT_BUBBLE = 100;
    public static final int CUSTOM_IN_BUBBLE = 101;
    /** Colour roles the customization screen can override on top of the seeded palette. */
    public static final int[] OVERRIDABLE_ROLES = {
            ClientTheme.BACKGROUND,
            ClientTheme.SURFACE,
            ClientTheme.SURFACE_HIGH,
            ClientTheme.ON_SURFACE,
            ClientTheme.SECONDARY,
            ClientTheme.PRIMARY,
            ClientTheme.CONTAINER,
            ClientTheme.OUTLINE,
            CUSTOM_OUT_BUBBLE,
            CUSTOM_IN_BUBBLE,
    };

    private LinkiGramYouTheme() { }

    public static int radius(String element, int fallback) {
        return Math.max(4, Math.min(32, ClientTheme.readInt("linkigramYouRadius_" + element, fallback)));
    }

    public static void setRadius(String element, int value) {
        ClientTheme.preferences().edit().putInt("linkigramYouRadius_" + element, Math.max(4, Math.min(32, value))).apply();
        ClientTheme.invalidatePalette();
    }

    public static int getSeedColor() {
        return ClientTheme.readInt(PREF_SEED, 0);
    }

    public static void setSeedColor(int color) {
        var editor = ClientTheme.preferences().edit().putInt(PREF_SEED, opaque(color));
        if (color != 0) editor.putBoolean(PREF_MONET, false);
        editor.apply();
        ClientTheme.invalidatePalette();
    }

    private static int opaque(int color) {
        return color == 0 ? 0 : color | 0xFF000000;
    }

    private static String roleOverrideKey(int role, boolean dark) {
        return "linkigramYouRole_" + presetKey(role, dark);
    }

    public static int getRoleOverride(int role, boolean dark) {
        return ClientTheme.readInt(roleOverrideKey(role, dark), 0);
    }

    public static void setRoleOverride(int role, boolean dark, int color) {
        ClientTheme.preferences().edit().putInt(roleOverrideKey(role, dark), opaque(color)).apply();
        ClientTheme.invalidatePalette();
    }

    public static void clearRoleOverride(int role, boolean dark) {
        ClientTheme.preferences().edit().remove(roleOverrideKey(role, dark)).apply();
        ClientTheme.invalidatePalette();
    }

    public static void clearRoleOverrides() {
        var editor = ClientTheme.preferences().edit();
        for (int role : OVERRIDABLE_ROLES) {
            editor.remove(roleOverrideKey(role, false));
            editor.remove(roleOverrideKey(role, true));
        }
        editor.apply();
        ClientTheme.invalidatePalette();
    }

    public static String exportPreset() throws JSONException {
        JSONObject colors = new JSONObject();
        for (int role : OVERRIDABLE_ROLES) {
            for (boolean dark : new boolean[]{false, true}) {
                int value = getRoleOverride(role, dark);
                if (value != 0) colors.put(presetKey(role, dark), value);
            }
        }
        return new JSONObject().put("format", "linkigram-you").put("version", 2)
                .put("seed", getSeedColor()).put("colors", colors).toString();
    }

    public static void importPreset(String input) throws JSONException {
        if (input.length() > 4096) throw new JSONException("Palette is too large");
        JSONObject preset = new JSONObject(input);
        int version = jsonInteger(preset, "version");
        if (!"linkigram-you".equals(preset.get("format")) || (version != 1 && version != 2)) {
            throw new JSONException("Unsupported palette format");
        }
        int seed = jsonInteger(preset, "seed");
        JSONObject colors = version == 2 && preset.has("colors") ? preset.getJSONObject("colors") : new JSONObject();

        var editor = ClientTheme.preferences().edit().putInt(PREF_SEED, opaque(seed));
        if (seed != 0) editor.putBoolean(PREF_MONET, false);
        for (int role : OVERRIDABLE_ROLES) {
            for (boolean dark : new boolean[]{false, true}) {
                String key = presetKey(role, dark);
                if (colors.has(key)) editor.putInt(roleOverrideKey(role, dark), opaque(jsonInteger(colors, key)));
                else editor.remove(roleOverrideKey(role, dark));
            }
        }
        editor.apply();
        ClientTheme.invalidatePalette();
    }

    private static String presetKey(int role, boolean dark) {
        return role + (dark ? "_dark" : "_light");
    }

    private static int jsonInteger(JSONObject object, String key) throws JSONException {
        Object value = object.get(key);
        if (value instanceof Integer) return (Integer) value;
        if (value instanceof Long number && number >= Integer.MIN_VALUE && number <= Integer.MAX_VALUE) return number.intValue();
        throw new JSONException("Invalid palette number");
    }

    /**
     * The accent the expressive scheme is built from: the explicit user seed when
     * set, otherwise the system wallpaper accent, otherwise the LinkiGram default.
     */
    public static int paletteSeed() {
        if (usesSystemPalette()) {
            return systemColor(android.R.color.system_accent1_500, DEFAULT_SEED);
        }
        int custom = getSeedColor();
        if (custom != 0) return custom;
        Context context = ApplicationLoader.applicationContext;
        if (context != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try { return context.getColor(android.R.color.system_accent1_500); }
            catch (RuntimeException ignored) { }
        }
        return DEFAULT_SEED;
    }

    /** Цвет системной палитры Android (Monet) или запасной, если его нет. */
    private static int systemColor(int resId, int fallback) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return fallback;
        }
        Context context = ApplicationLoader.applicationContext;
        if (context != null) {
            try { return context.getColor(resId); }
            catch (RuntimeException ignored) { }
        }
        return fallback;
    }

    /** Monet: роли берутся из палитры обоев, а не строятся смешиванием seed. */
    public static boolean usesSystemPalette() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && ClientTheme.readBoolean(PREF_MONET, false);
    }

    public static void setSystemPalette(boolean enabled) {
        ClientTheme.preferences().edit().putBoolean(PREF_MONET, enabled).apply();
        ClientTheme.invalidatePalette();
    }

    private static int monetRole(int role, boolean dark, int fallback) {
        switch (role) {
            case ClientTheme.PRIMARY:
                return systemColor(dark ? android.R.color.system_accent1_200 : android.R.color.system_accent1_500, fallback);
            case ClientTheme.ON_PRIMARY:
                return systemColor(dark ? android.R.color.system_accent1_900 : android.R.color.system_accent1_100, fallback);
            case ClientTheme.CONTAINER:
                return systemColor(dark ? android.R.color.system_accent1_700 : android.R.color.system_accent1_100, fallback);
            case ClientTheme.ON_CONTAINER:
                return systemColor(dark ? android.R.color.system_accent1_100 : android.R.color.system_accent1_900, fallback);
            case ClientTheme.CONTAINER_SELECTED:
                return systemColor(dark ? android.R.color.system_neutral1_800 : android.R.color.system_neutral1_200, fallback);
            case ClientTheme.SURFACE_SELECTED:
                return systemColor(dark ? android.R.color.system_neutral1_700 : android.R.color.system_neutral1_200, fallback);
            case ClientTheme.TRACK:
                return systemColor(dark ? android.R.color.system_neutral1_800 : android.R.color.system_neutral1_200, fallback);
            case ClientTheme.OUTLINE:
                return systemColor(android.R.color.system_neutral2_500, fallback);
            case ClientTheme.SECONDARY:
                return systemColor(dark ? android.R.color.system_neutral2_200 : android.R.color.system_neutral2_700, fallback);
            default:
                return fallback;
        }
    }

    private static int monetSurface(boolean dark, int role) {
        if (role == ClientTheme.SURFACE_HIGH) {
            return systemColor(dark ? android.R.color.system_neutral1_800 : android.R.color.system_neutral1_100,
                    dark ? 0xFF2A2A2E : 0xFFF2F2F5);
        }
        return systemColor(dark ? android.R.color.system_neutral1_900 : android.R.color.system_neutral1_50,
                dark ? 0xFF121214 : 0xFFF8F8FA);
    }

    /** Yougram expressive tonal roles, computed directly from the accent seed. */
    public static int roleColor(int seed, boolean dark, int role) {
        if (role == ClientTheme.BACKGROUND || role == ClientTheme.SURFACE || role == ClientTheme.SURFACE_HIGH) {
            return surfaceRole(seed, dark, role);
        }
        final int override = getRoleOverride(role, dark);
        if (override != 0) return override;
        final int primary = primary(seed, dark);
        if (usesSystemPalette()) {
            int systemColor = monetRole(role, dark, 0);
            if (systemColor != 0) return systemColor;
        }
        switch (role) {
            case ClientTheme.PRIMARY:
                return primary;
            case ClientTheme.ON_PRIMARY:
                return ensureContrast(dark ? Color.BLACK : Color.WHITE, primary, 4.5f);
            case ClientTheme.CONTAINER:
                return dark ? mix(seed, Color.BLACK, 0.35f) : mix(seed, Color.WHITE, 0.75f);
            case ClientTheme.ON_CONTAINER: {
                int containerOverride = getRoleOverride(ClientTheme.CONTAINER, dark);
                if (containerOverride != 0) return ensureContrast(dark ? Color.WHITE : Color.BLACK, containerOverride, 4.5f);
                return dark ? mix(seed, Color.WHITE, 0.90f) : mix(seed, Color.BLACK, 0.65f);
            }
            case ClientTheme.SECONDARY:
                // onSurfaceVariant in Yougram: light grey on dark, muted grey on light.
                return dark ? 0xFFD0D0D0 : 0xFF4A4A4A;
            case ClientTheme.CONTAINER_SELECTED:
                return dark ? mix(0xFF121212, seed, 0.28f) : mix(0xFFFCFCFC, seed, 0.25f);
            case ClientTheme.ON_SURFACE:
                return dark ? 0xFFF2F2F2 : 0xFF141414;
            case ClientTheme.TRACK:
                return dark ? mix(0xFF242424, primary, 0.09f) : mix(0xFFE6E6E6, primary, 0.09f);
            case ClientTheme.OUTLINE:
                return dark ? 0xFF8A8A8A : 0xFF7A7A7A;
            case ClientTheme.SELECTOR:
                return Theme.multAlpha(primary, dark ? 0.14f : 0.10f);
            case ClientTheme.ERROR:
                return dark ? 0xFFFFB4AB : 0xFFBA1A1A;
            case ClientTheme.INVERSE:
                return dark ? 0xFFE5E5E7 : 0xFF303033;
            case ClientTheme.ON_INVERSE:
                return dark ? 0xFF222224 : 0xFFF5F5F5;
            case ClientTheme.SURFACE_SELECTED:
                return mix(surfaceRole(seed, dark, ClientTheme.SURFACE), primary, 0.08f);
            case ClientTheme.DIVIDER:
                return mix(surfaceRole(seed, dark, ClientTheme.BACKGROUND), dark ? 0xFF8A8A8A : 0xFF7A7A7A, 0.24f);
            default:
                return primary;
        }
    }

    /** Dark primary is lightened from the seed; light primary is the seed itself. */
    private static int primary(int seed, boolean dark) {
        int override = getRoleOverride(ClientTheme.PRIMARY, dark);
        if (override != 0) return override;
        return dark ? mix(seed, Color.WHITE, 0.20f) : seed;
    }

    /** Yougram derives every background from the accent rather than using a neutral grey. */
    private static int surfaceRole(int seed, boolean dark, int role) {
        int override = getRoleOverride(role, dark);
        if (override != 0) return override;
        if (usesSystemPalette()) {
            return separateBackground(monetSurface(dark, role), dark, role);
        }
        final int primary = primary(seed, dark);
        int surface = mix(dark ? 0xFF121212 : 0xFFFCFCFC, primary, dark ? 0.12f : 0.07f);
        if (dark) surface = mix(surface, Color.BLACK, SURFACE_DARKEN);
        if (role == ClientTheme.BACKGROUND || role == ClientTheme.SURFACE) return separateBackground(surface, dark, role);
        // surfaceContainerHigh: one tonal step above the base surface.
        if (dark) {
            int lift = mix(primary, Color.WHITE, 0.20f);
            int container = mix(mix(0xFF121212, primary, 0.12f), lift, 0.13f);
            return mix(container, Color.BLACK, SURFACE_DARKEN);
        }
        return mix(surface, primary, 0.10f);
    }

    private static int separateBackground(int surface, boolean dark, int role) {
        if (role != ClientTheme.BACKGROUND) return surface;
        return mix(surface, Color.BLACK, dark ? 0.34f : 0.055f);
    }

    public static int mix(int from, int to, float fraction) {
        return ColorUtils.blendARGB(from, to, fraction);
    }

    /** Contrast correction ported from Yougram's {@code ensureContrast}. */
    public static int ensureContrast(int foreground, int background, float minimum) {
        if (contrastRatio(foreground, background) >= minimum) return foreground;
        final int target = contrastRatio(Color.WHITE, background) >= contrastRatio(Color.BLACK, background)
                ? Color.WHITE : Color.BLACK;
        int result = foreground;
        for (int i = 0; i < 10; i++) {
            result = mix(result, target, 0.2f);
            if (contrastRatio(result, background) >= minimum) return result;
        }
        return target;
    }

    public static float contrastRatio(int first, int second) {
        double a = ColorUtils.calculateLuminance(first) + 0.05;
        double b = ColorUtils.calculateLuminance(second) + 0.05;
        return (float) (Math.max(a, b) / Math.min(a, b));
    }

    /**
     * Yougram bubble palette. The argument is the Telegram theme key (not a
     * resolved colour), so incoming and outgoing bubbles, their text, links and
     * metadata each get their own contrast-checked colour.
     *
     * @return the colour to use, or {@code 0} when the key is not a bubble colour.
     */
    public static int resolveMessageColor(int key, boolean dark, int seed) {
        SchemeTonalSpot scheme = new SchemeTonalSpot(Hct.fromInt(seed), dark, 0);
        return resolveMessageColor(key, dark, messageRoles(scheme, dark, primary(seed, dark)));
    }

    static int[] messageRoles(SchemeTonalSpot scheme, boolean dark, int accent) {
        int[] roles = new int[ClientTheme.DIVIDER + 1];
        int incoming = getRoleOverride(CUSTOM_IN_BUBBLE, dark);
        int outgoing = getRoleOverride(CUSTOM_OUT_BUBBLE, dark);
        roles[ClientTheme.SURFACE_HIGH] = incoming != 0 ? incoming : scheme.getSurfaceContainerHigh();
        roles[ClientTheme.CONTAINER] = outgoing != 0 ? outgoing : scheme.getPrimaryContainer();
        roles[ClientTheme.ON_SURFACE] = scheme.getOnSurface();
        roles[ClientTheme.ON_CONTAINER] = scheme.getOnPrimaryContainer();
        roles[ClientTheme.PRIMARY] = accent;
        return roles;
    }

    static int resolveMessageColor(int key, boolean dark, int[] roles) {
        final boolean outgoing = key == Theme.key_chat_outBubble || key == Theme.key_chat_outBubbleSelected
                || key == Theme.key_chat_messageTextOut || key == Theme.key_chat_messageLinkOut
                || key == Theme.key_chat_outTimeText || key == Theme.key_chat_outTimeSelectedText
                || key == Theme.key_chat_outViews || key == Theme.key_chat_outViewsSelected
                || key == Theme.key_chat_outReplyLine || key == Theme.key_chat_outReplyLine2
                || key == Theme.key_chat_outReplyNameText || key == Theme.key_chat_outReplyMessageText
                || key == Theme.key_chat_outForwardedNameText || key == Theme.key_chat_outAdminText
                || key == Theme.key_chat_outAdminSelectedText;
        final boolean incoming = key == Theme.key_chat_inBubble || key == Theme.key_chat_inBubbleSelected
                || key == Theme.key_chat_messageTextIn || key == Theme.key_chat_messageLinkIn
                || key == Theme.key_chat_inTimeText || key == Theme.key_chat_inTimeSelectedText
                || key == Theme.key_chat_inViews || key == Theme.key_chat_inViewsSelected
                || key == Theme.key_chat_inReplyLine || key == Theme.key_chat_inReplyNameText
                || key == Theme.key_chat_inReplyMessageText || key == Theme.key_chat_inForwardedNameText
                || key == Theme.key_chat_inAdminText || key == Theme.key_chat_inAdminSelectedText;
        if (!outgoing && !incoming) return 0;
        final int accent = roles[ClientTheme.PRIMARY];
        int bubble = roles[outgoing ? ClientTheme.CONTAINER : ClientTheme.SURFACE_HIGH];
        if (dark) bubble = ensureContrast(bubble, Color.WHITE, 4.5f);
        if (key == Theme.key_chat_inBubbleSelected || key == Theme.key_chat_outBubbleSelected
                || key == Theme.key_chat_inTimeSelectedText || key == Theme.key_chat_outTimeSelectedText
                || key == Theme.key_chat_inViewsSelected || key == Theme.key_chat_outViewsSelected
                || key == Theme.key_chat_inAdminSelectedText || key == Theme.key_chat_outAdminSelectedText) {
            bubble = mix(bubble, dark ? Color.WHITE : Color.BLACK, 0.10f);
            if (dark) bubble = ensureContrast(bubble, Color.WHITE, 4.5f);
        }
        final int text = ensureContrast(roles[outgoing ? ClientTheme.ON_CONTAINER : ClientTheme.ON_SURFACE],
                bubble, 4.5f);
        final int secondary = ensureContrast(mix(text, bubble, 0.35f), bubble, 3.0f);
        final int link = ensureContrast(accent, bubble, 4.5f);
        if (key == Theme.key_chat_inBubble || key == Theme.key_chat_inBubbleSelected
                || key == Theme.key_chat_outBubble || key == Theme.key_chat_outBubbleSelected) return bubble;
        if (key == Theme.key_chat_messageTextIn || key == Theme.key_chat_messageTextOut
                || key == Theme.key_chat_inReplyMessageText || key == Theme.key_chat_outReplyMessageText) return text;
        if (key == Theme.key_chat_inTimeText || key == Theme.key_chat_outTimeText
                || key == Theme.key_chat_inTimeSelectedText || key == Theme.key_chat_outTimeSelectedText
                || key == Theme.key_chat_inViews || key == Theme.key_chat_outViews
                || key == Theme.key_chat_inViewsSelected || key == Theme.key_chat_outViewsSelected
                || key == Theme.key_chat_inAdminText || key == Theme.key_chat_outAdminText
                || key == Theme.key_chat_inAdminSelectedText || key == Theme.key_chat_outAdminSelectedText) return secondary;
        return link;
    }

}
