"""Run the LinkiGram appearance code on a JVM with Android API fakes."""

import argparse
import os
import re
import subprocess
import tempfile
from pathlib import Path


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--json-jar", required=True, type=Path)
    parser.add_argument("--material-jar", required=True, type=Path)
    args = parser.parse_args()
    classpath = os.pathsep.join(map(str, (args.json_jar, args.material_jar)))
    root = Path(__file__).resolve().parents[1] / "TMessagesProj/src/main/java"
    production = [root / "app/nimarkogram/messenger/appearance" / name
                  for name in ("ClientTheme.java", "LinkiGramYouTheme.java")]
    code = "\n".join(path.read_text() for path in production)
    keys = sorted(set(re.findall(r"Theme\.(key_\w+)", code)))
    assert set(keys) <= set(re.findall(r"int (key_\w+)\s*=", (root / "org/telegram/ui/ActionBar/Theme.java").read_text()))
    android_colors = sorted(set(re.findall(r"android\.R\.color\.(\w+)", code)))

    def fields(values):
        return "".join(f"public static final int {key} = {i};" for i, key in enumerate(values))

    stubs = {
        "android/R.java": "package android; public class R { public static class color {" + fields(android_colors) + "}}",
        "android/os/Build.java": """
            package android.os;
            public class Build {
                public static class VERSION { public static int SDK_INT = 35; }
                public static class VERSION_CODES { public static final int S = 31; }
            }
        """,
        "android/content/Context.java": """
            package android.content;
            public class Context {
                public static final int MODE_PRIVATE = 0;
                public int accent = 0xff008577;
                public final SharedPreferences preferences = new SharedPreferences();
                public int getColor(int id) { return accent; }
                public SharedPreferences getSharedPreferences(String name, int mode) {
                    if (!name.equals("nimarkoconfig")) throw new AssertionError(name);
                    return preferences;
                }
            }
        """,
        "android/content/SharedPreferences.java": """
            package android.content;
            import java.util.HashMap;
            public class SharedPreferences {
                private final HashMap<String, Object> values = new HashMap<>();
                public boolean getBoolean(String key, boolean fallback) { return (Boolean) values.getOrDefault(key, fallback); }
                public int getInt(String key, int fallback) { return (Integer) values.getOrDefault(key, fallback); }
                public Editor edit() { return new Editor(); }
                public class Editor {
                    private final HashMap<String, Object> changes = new HashMap<>();
                    public Editor putInt(String key, int value) { changes.put(key, value); return this; }
                    public Editor putBoolean(String key, boolean value) { changes.put(key, value); return this; }
                    public Editor remove(String key) { changes.put(key, null); return this; }
                    public void apply() {
                        changes.forEach((key, value) -> { if (value == null) values.remove(key); else values.put(key, value); });
                    }
                }
            }
        """,
        "android/graphics/Color.java": "package android.graphics; public class Color {public static final int BLACK=0xff000000, WHITE=0xffffffff;}",
        "android/graphics/Rect.java": "package android.graphics; public class Rect {public int left, top, right, bottom;}",
        "android/graphics/drawable/Drawable.java": """
            package android.graphics.drawable;
            public class Drawable {
                public boolean getPadding(android.graphics.Rect padding) {
                    padding.left = padding.right = 4;
                    padding.top = padding.bottom = 5;
                    return true;
                }
            }
        """,
        "android/graphics/drawable/GradientDrawable.java": """
            package android.graphics.drawable;
            public class GradientDrawable extends Drawable {
                public float radius;
                public void setColor(int color) {}
                public void setCornerRadius(float value) { radius = value; }
            }
        """,
        "android/graphics/drawable/InsetDrawable.java": """
            package android.graphics.drawable;
            public class InsetDrawable extends Drawable {
                public final Drawable child;
                private final int left, top, right, bottom;
                public InsetDrawable(Drawable d, int l, int t, int r, int b) {
                    child = d; left = l; top = t; right = r; bottom = b;
                }
                public boolean getPadding(android.graphics.Rect p) {
                    p.left = left; p.top = top; p.right = right; p.bottom = bottom; return true;
                }
            }
        """,
        "android/util/SparseIntArray.java": """
            package android.util;
            public class SparseIntArray {
                private final java.util.TreeMap<Integer,Integer> map = new java.util.TreeMap<>();
                public SparseIntArray() {}
                public SparseIntArray(int capacity) {}
                public int size() { return map.size(); }
                public int keyAt(int index) { return new java.util.ArrayList<>(map.keySet()).get(index); }
                public int valueAt(int index) { return map.get(keyAt(index)); }
                public void append(int k, int v) { map.put(k, v); }
                public void put(int k, int v) { map.put(k, v); }
                public int get(int k, int d) { return map.getOrDefault(k, d); }
            }
        """,
        "androidx/core/graphics/ColorUtils.java": """
            package androidx.core.graphics;
            public class ColorUtils {
                public static int blendARGB(int a, int b, float t) {
                    int result = 0;
                    for (int s : new int[]{0, 8, 16, 24}) {
                        result |= ((int)(((a >>> s) & 255) * (1-t) + ((b >>> s) & 255) * t)) << s;
                    }
                    return result;
                }
                public static double calculateLuminance(int c) {
                    double[] v = new double[3];
                    for (int i = 0; i < 3; i++) {
                        double x = ((c >> (16-i*8)) & 255) / 255.0;
                        v[i] = x <= .04045 ? x/12.92 : Math.pow((x+.055)/1.055, 2.4);
                    }
                    return .2126*v[0] + .7152*v[1] + .0722*v[2];
                }
            }
        """,
        "org/telegram/messenger/AndroidUtilities.java": "package org.telegram.messenger; public class AndroidUtilities {public static int dp(float n){return (int)n;}}",
        "org/telegram/messenger/ApplicationLoader.java": "package org.telegram.messenger; public class ApplicationLoader {public static android.content.Context applicationContext;}",
        "org/telegram/ui/ActionBar/Theme.java": """
            package org.telegram.ui.ActionBar;
            public class Theme {
                public static class ThemeInfo {
                    public String name = "Default";
                    public boolean isMonetAmoled() { return name.equals("Monet AMOLED"); }
                }
                private static final ThemeInfo active = new ThemeInfo();
                public static ThemeInfo getActiveTheme() { return active; }
                public static boolean isCurrentThemeDark() { return false; }
                public static int multAlpha(int c, float a) { return (c & 0xffffff) | (Math.round((c >>> 24)*a) << 24); }
        """ + fields(keys) + "}",
    }
    stubs["ClientThemeCheck.java"] = r"""
        import android.content.Context;
        import android.graphics.Rect;
        import android.graphics.drawable.*;
        import android.os.Build;
        import app.nimarkogram.messenger.appearance.*;
        import org.telegram.messenger.ApplicationLoader;
        import org.telegram.ui.ActionBar.Theme;

        class ClientThemeCheck {
            static void check(boolean passed, String label) {
                if (!passed) throw new AssertionError(label);
            }

            static int resolve(int key, boolean dark) {
                return ClientTheme.resolveColor(key, 0x11223344, dark);
            }

            public static void main(String[] args) throws Exception {
                check(ClientTheme.mode() == ClientTheme.Mode.STANDARD, "Theme is safe before application startup");
                Context context = ApplicationLoader.applicationContext = new Context();
                context.preferences.edit().putBoolean("linkigramYouEnabled", true).apply();
                check(ClientTheme.mode() == ClientTheme.Mode.YOU, "legacy mode");
                int lightBubble = resolve(Theme.key_chat_outBubble, false);
                int darkBubble = resolve(Theme.key_chat_outBubble, true);
                check(lightBubble != darkBubble, "provider light and dark palettes differ");
                for (boolean dark : new boolean[]{false, true}) {
                    check(resolve(Theme.key_windowBackgroundWhite, dark) != resolve(Theme.key_windowBackgroundGray, dark),
                          "section gaps visible on tinted palette");
                    int fill = resolve(Theme.key_chat_outBubble, dark);
                    check(ClientTheme.dialogRowColor(true, dark) != ClientTheme.dialogRowColor(false, dark),
                            "pinned dialogs stand out");
                    check(LinkiGramYouTheme.contrastRatio(resolve(Theme.key_chat_unreadMessagesStartText, dark),
                            resolve(Theme.key_chat_unreadMessagesStartBackground, dark)) >= 4.5, "unread divider contrast");
                    check(LinkiGramYouTheme.contrastRatio(resolve(Theme.key_chat_messageTextIn, dark),
                            resolve(Theme.key_chat_inBubble, dark)) >= 4.5, "incoming bubble text");
                    int text = resolve(Theme.key_chat_messageTextOut, dark);
                    int link = resolve(Theme.key_chat_messageLinkOut, dark);
                    check(LinkiGramYouTheme.contrastRatio(text, fill) >= 4.5, "bubble text");
                    check(LinkiGramYouTheme.contrastRatio(link, fill) >= 4.5, "bubble link");
                    check(resolve(Theme.key_chat_outBubbleSelected, dark) != fill, "selection visible");
                    check(resolve(Theme.key_chat_outBubbleGradient1, dark) == 0, "legacy gradients disabled");
                }
                LinkiGramYouTheme.setRoleOverride(LinkiGramYouTheme.CUSTOM_IN_BUBBLE, false, 0xffefeedd);
                check(resolve(Theme.key_chat_inBubble, false) == 0xffefeedd, "manual bubble overrides tonal defaults");
                LinkiGramYouTheme.clearRoleOverride(LinkiGramYouTheme.CUSTOM_IN_BUBBLE, false);
                LinkiGramYouTheme.setRoleOverride(ClientTheme.SURFACE, true, 0xff112233);
                check(resolve(Theme.key_windowBackgroundWhite, true) == 0xff112233, "cached dark override invalidated");
                check(resolve(Theme.key_windowBackgroundWhite, false) != 0xff112233, "light palette unaffected");
                LinkiGramYouTheme.setRadius("bubble", 36);
                check(ClientTheme.bubbleRadius(12) == 32, "legacy custom radius clamped and applied");
                LinkiGramYouTheme.setRadius("popup", 24);
                InsetDrawable shape = (InsetDrawable) ClientTheme.shapeBackground(new Drawable(), true);
                Rect padding = new Rect();
                shape.getPadding(padding);
                check(((GradientDrawable) shape.child).radius == 24 && padding.left == 4 && padding.top == 5,
                      "popup uses custom radius and retains padding");

                String exported = LinkiGramYouTheme.exportPreset();
                LinkiGramYouTheme.clearRoleOverrides();
                LinkiGramYouTheme.importPreset(exported);
                check(resolve(Theme.key_windowBackgroundWhite, true) == 0xff112233, "palette round trip");
                try {
                    LinkiGramYouTheme.importPreset("{\"format\":\"linkigram-you\",\"version\":2,\"seed\":121,\"colors\":{\"2_dark\":\"invalid\"}}");
                    throw new AssertionError("invalid preset accepted");
                } catch (org.json.JSONException expected) {}
                check(LinkiGramYouTheme.getSeedColor() == 0 && resolve(Theme.key_windowBackgroundWhite, true) == 0xff112233,
                      "invalid preset leaves preferences intact");
                LinkiGramYouTheme.importPreset("{\"format\":\"linkigram-you\",\"version\":1,\"seed\":255}");
                check(LinkiGramYouTheme.getSeedColor() == 0xff0000ff
                      && LinkiGramYouTheme.getRoleOverride(ClientTheme.SURFACE, true) == 0, "legacy preset import");
                LinkiGramYouTheme.setSeedColor(0);
                int original = resolve(Theme.key_dialogButton, false);
                context.accent = 0xffb24a20;
                ClientTheme.invalidatePalette();
                check(resolve(Theme.key_dialogButton, false) != original, "wallpaper palette refreshed");
                LinkiGramYouTheme.setSystemPalette(true);
                for (boolean dark : new boolean[]{false, true}) {
                    check(resolve(Theme.key_windowBackgroundWhite, dark) != resolve(Theme.key_windowBackgroundGray, dark),
                          "section gaps visible on system palette");
                }
                check(LinkiGramYouTheme.usesSystemPalette() && resolve(Theme.key_dialogTextBlack, false) == 0xff141414,
                      "system palette keeps the on-surface fallback");
                LinkiGramYouTheme.setSeedColor(0xff285499);
                check(!LinkiGramYouTheme.usesSystemPalette() && resolve(Theme.key_dialogButton, false) == 0xff285499,
                      "manual seed is effective even after system palette selection");
                LinkiGramYouTheme.setSeedColor(0);
                Build.VERSION.SDK_INT = 24;
                check(LinkiGramYouTheme.paletteSeed() == 0xff3f6fd8, "pre-Monet fallback");

                check(!ClientTheme.isSpaceUnlocked(), "space hidden before first hold");
                ClientTheme.selectPreset(0xff008877);
                int winter = resolve(Theme.key_windowBackgroundWhite, true);
                ClientTheme.toggleSpace();
                check(resolve(Theme.key_windowBackgroundWhite, true) != winter, "space palette");
                for (boolean dark : new boolean[]{true, false}) {
                    ClientTheme.Palette palette = ClientTheme.materialPalette(dark);
                    int violet = new com.google.android.material.color.utilities.SchemeTonalSpot(
                            com.google.android.material.color.utilities.Hct.fromInt(ClientTheme.SPACE_SEED),
                            dark, 0).getPrimary();
                    check(palette.color(ClientTheme.PRIMARY) == violet, "cosmic banner accent");
                    for (int key : new int[]{Theme.key_dialogButton, Theme.key_windowBackgroundWhiteBlueText4,
                            Theme.key_glass_tabSelected, Theme.key_chat_messagePanelSend, Theme.key_progressCircle,
                            Theme.key_telegram_color_dialogsLogo, Theme.key_share_linkText, Theme.key_chat_attachActiveTab,
                            Theme.key_inappPlayerPlayPause, Theme.key_chat_compact_progress,
                            Theme.key_chats_sentCheck, Theme.key_chats_sentReadCheck, Theme.key_chats_actionMessage,
                            Theme.key_windowBackgroundWhiteValueText, Theme.key_chats_attachMessage}) {
                        check(resolve(key, dark) == violet, "cosmic accent for key " + key);
                    }
                    check(LinkiGramYouTheme.contrastRatio(resolve(Theme.key_chat_inAudioProgress, dark),
                            resolve(Theme.key_chat_inLoader, dark)) >= 4.5, "incoming progress ring contrast");
                    check(LinkiGramYouTheme.contrastRatio(resolve(Theme.key_chat_outMediaIcon, dark),
                            resolve(Theme.key_chat_outLoader, dark)) >= 4.5, "outgoing media icon contrast");
                    check(LinkiGramYouTheme.contrastRatio(resolve(Theme.key_chat_attachIcon, dark),
                            resolve(Theme.key_chat_attachGalleryBackground, dark)) >= 4.5, "attachment icon contrast");
                    check(resolve(Theme.key_chat_outBubble, dark) == palette.color(ClientTheme.CONTAINER),
                            "cosmic bubble shares the banner container");
                    check(resolve(Theme.key_chat_wallpaper, dark) == palette.color(ClientTheme.BACKGROUND),
                            "cosmic wallpaper");
                    check(LinkiGramYouTheme.contrastRatio(resolve(Theme.key_glass_tabSelectedText, dark),
                            resolve(Theme.key_glass_targetMainTabs, dark)) >= 4.5, "selected tab contrast");
                    check(LinkiGramYouTheme.contrastRatio(resolve(Theme.key_chats_unreadCounterText, dark),
                            resolve(Theme.key_chats_unreadCounterMuted, dark)) >= 4.5, "muted badge contrast");
                    check(LinkiGramYouTheme.contrastRatio(resolve(Theme.key_chat_messageTextOut, dark),
                            resolve(Theme.key_chat_outBubble, dark)) >= 4.5, "space bubble contrast");
                }
                for (String theme : new String[]{"AMOLED", "Monet AMOLED"}) {
                    Theme.getActiveTheme().name = theme;
                    ClientTheme.invalidatePalette();
                    check(resolve(Theme.key_windowBackgroundGray, true) == 0xff000000, "AMOLED background");
                    check(resolve(Theme.key_windowBackgroundGray, false) != 0xff000000, "light palette isolated");
                }
                Theme.getActiveTheme().name = "Default";
                ClientTheme.invalidatePalette();
                ClientTheme.toggleSpace();
                check(resolve(Theme.key_windowBackgroundWhite, true) == winter, "restore preset");
                check(ClientTheme.isSpaceUnlocked() && !ClientTheme.isSpace(), "space stays in the gallery");
                ClientTheme.toggleSpace();
                ClientTheme.selectPreset(0xff008877);
                check(ClientTheme.isSpaceUnlocked() && !ClientTheme.isSpace(), "choosing another palette keeps unlock");
                ClientTheme.selectPreset(0);
                ClientTheme.toggleColorOs();
                check(ClientTheme.mode() == ClientTheme.Mode.COLOR_OS && resolve(Theme.key_dialogBackground, true) == 0xff1c1c1e,
                      "ColorOS applies its own palette");
                ClientTheme.toggleSpace();
                ClientTheme.toggleSpace();
                check(ClientTheme.mode() == ClientTheme.Mode.COLOR_OS, "restore ColorOS");
                check(ClientTheme.bubbleRadius(12) == 20
                      && !context.preferences.getBoolean("linkigramYouEnabled", true), "ColorOS stores exclusive mode");
                ClientTheme.toggleColorOs();
                check(ClientTheme.mode() == ClientTheme.Mode.YOU && ClientTheme.bubbleRadius(12) == 32,
                      "switching back restores You and its geometry");
                ClientTheme.toggleYou();
                check(ClientTheme.mode() == ClientTheme.Mode.STANDARD
                      && resolve(Theme.key_chat_outBubble, true) == 0x11223344
                      && ClientTheme.bubbleRadius(12) == 12, "standard palette and geometry untouched");
                ClientTheme.toggleColorOs();
                ClientTheme.toggleColorOs();
                check(ClientTheme.mode() == ClientTheme.Mode.STANDARD, "ColorOS restores standard mode when appropriate");
            }
        }
    """
    with tempfile.TemporaryDirectory(prefix="linkigram-theme-") as directory:
        stage = Path(directory)
        inputs = []
        for name, body in stubs.items():
            path = stage / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(body)
            inputs.append(str(path))
        subprocess.run(["javac", "-cp", classpath, "-d", directory, *map(str, production), *inputs], check=True)
        subprocess.run(["java", "-cp", os.pathsep.join((directory, classpath)), "ClientThemeCheck"], check=True)
    print("LinkiGram You and ColorOS palette, migration, contrast, shapes and presets passed")


if __name__ == "__main__":
    main()
