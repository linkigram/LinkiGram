"""JVM checks for preserving LinkiGram's settings icon palette."""

import shutil
import subprocess
from pathlib import Path

import pytest


JAVA_SOURCES = {
    "android/content/SharedPreferences.java": """
        package android.content;
        public interface SharedPreferences {
            int getInt(String key, int fallback);
            Editor edit();
            interface Editor {
                Editor putInt(String key, int value);
                void apply();
            }
        }
    """,
    "android/content/Context.java": """
        package android.content;
        import java.util.HashMap;
        import java.util.Map;
        public class Context {
            public static final int MODE_PRIVATE = 0;
            public final Map<String, Object> values = new HashMap<>();
            public SharedPreferences getSharedPreferences(String name, int mode) {
                if (!name.equals("nimarkoconfig") || mode != MODE_PRIVATE) throw new AssertionError(name);
                return new SharedPreferences() {
                    public int getInt(String key, int fallback) {
                        return (int) values.getOrDefault(key, fallback);
                    }
                    public Editor edit() {
                        return new Editor() {
                            final Map<String, Integer> pending = new HashMap<>();
                            public Editor putInt(String key, int value) {
                                pending.put(key, value);
                                return this;
                            }
                            public void apply() { values.putAll(pending); }
                        };
                    }
                };
            }
        }
    """,
    "androidx/core/graphics/ColorUtils.java": """
        package androidx.core.graphics;
        public class ColorUtils {
            public static int blendARGB(int from, int to, float ratio) {
                if (ratio != .12f && ratio != .22f) throw new AssertionError("incorrect blend fraction");
                return (from & 0xFFFF0000) | (to & 0x0000FFFF);
            }
        }
    """,
    "org/telegram/messenger/ApplicationLoader.java": """
        package org.telegram.messenger;
        public class ApplicationLoader {
            public static final android.content.Context applicationContext = new android.content.Context();
        }
    """,
    "org/telegram/ui/ActionBar/Theme.java": """
        package org.telegram.ui.ActionBar;
        public class Theme {
            public interface ResourcesProvider { boolean isDark(); }
            public static final int key_windowBackgroundWhiteBlueText = 1;
            public static final int key_windowBackgroundWhite = 2;
            public static boolean isCurrentThemeDark() { return false; }
            public static int getColor(int key, ResourcesProvider provider) {
                return key == key_windowBackgroundWhiteBlueText ? 0xFFAABBCC : 0xFF123456;
            }
        }
    """,
    "PaletteFixture.java": """
        import app.nimarkogram.messenger.appearance.SettingsIconColors;
        import org.telegram.messenger.ApplicationLoader;

        class PaletteFixture {
            static void expect(boolean condition, String scenario) {
                if (!condition) throw new AssertionError(scenario);
            }

            public static void main(String[] args) {
                var values = ApplicationLoader.applicationContext.values;
                var light = SettingsIconColors.resolve(11, 12, null);
                var dark = SettingsIconColors.resolve(11, 12, () -> true);
                expect(light.top == 0xFFE6E6EB && light.glyph == 0xFF17171A, "neutral light default");
                expect(dark.top == 0xFF2E2E33 && dark.glyph == 0xFFF2F2F7, "neutral dark default");

                values.put("settingsIconColorMode", 3);
                values.put("settingsIconCustomColor", 0x0102ABCD);
                expect(SettingsIconColors.customColorLabel().equals("#02ABCD"), "old color survives with opaque alpha");
                var custom = SettingsIconColors.resolve(11, 12, null);
                expect(custom.glyph == 0xFF02ABCD && custom.top == custom.bottom, "old custom palette");
                long before = SettingsIconColors.styleToken();
                expect(!SettingsIconColors.setCustomColor("#221") && SettingsIconColors.styleToken() == before,
                        "invalid hex does not change settings");
                expect(SettingsIconColors.setCustomColor(" c4dE13 "), "hex without prefix accepted");
                expect(values.get("settingsIconCustomColor").equals(0xFFC4DE13) && SettingsIconColors.mode() == 3,
                        "valid color writes original keys");
                expect(SettingsIconColors.styleToken() != before, "custom color changes invalidation token");

                SettingsIconColors.setMode(SettingsIconColors.ACCENT);
                expect(SettingsIconColors.resolve(11, 12, null).glyph == 0xFFAABBCC, "accent follows theme");
                SettingsIconColors.setMode(SettingsIconColors.ORIGINAL);
                var original = SettingsIconColors.resolve(11, 12, null);
                expect(original.top == 11 && original.bottom == 12 && original.glyph == -1, "original gradient");
                expect(SettingsIconColors.customColor() == 0xFFC4DE13, "other modes keep custom color");

                values.put("settingsIconColorMode", 99);
                expect(SettingsIconColors.mode() == SettingsIconColors.NEUTRAL, "invalid mode defaults to neutral");
                values.put("settingsIconColorMode", "corrupt");
                values.put("settingsIconCustomColor", true);
                expect(SettingsIconColors.mode() == SettingsIconColors.NEUTRAL
                        && SettingsIconColors.customColor() == 0xFF7E72DE, "malformed values default safely");
            }
        }
    """,
}


def test_settings_icon_palette(tmp_path):
    javac = shutil.which("javac")
    java = shutil.which("java")
    if javac is None or java is None:
        pytest.skip("This test needs a JDK")

    fixtures = []
    for name, source in JAVA_SOURCES.items():
        path = tmp_path / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(source, encoding="utf-8")
        fixtures.append(str(path))
    root = Path(__file__).resolve().parents[1]
    source = root / "TMessagesProj/src/main/java/app/nimarkogram/messenger/appearance/SettingsIconColors.java"
    subprocess.run([javac, "-d", str(tmp_path), str(source), *fixtures], check=True, timeout=30)
    subprocess.run([java, "-cp", str(tmp_path), "PaletteFixture"], check=True, timeout=30)
