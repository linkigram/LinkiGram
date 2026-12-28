"""Portable settings backup checks using synthetic preferences and JSON."""

import os
import shutil
import subprocess
from pathlib import Path

import pytest


PREFERENCES = """
package android.content;

import java.util.Map;
import java.util.Set;

public interface SharedPreferences {
    Map<String, ?> getAll();
    default boolean getBoolean(String key, boolean fallback) {
        return getAll().containsKey(key) ? (boolean) getAll().get(key) : fallback;
    }
    default int getInt(String key, int fallback) {
        return getAll().containsKey(key) ? (int) getAll().get(key) : fallback;
    }
    Editor edit();
    interface Editor {
        Editor putBoolean(String key, boolean value);
        Editor putInt(String key, int value);
        Editor putLong(String key, long value);
        Editor putFloat(String key, float value);
        Editor putString(String key, String value);
        Editor putStringSet(String key, Set<String> value);
        Editor remove(String key);
        boolean commit();
    }
}
"""

CONTEXT = """
package android.content;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class Context {
    public static final int MODE_PRIVATE = 0;
    private final Map<String, Store> stores = new HashMap<>();

    public Store getSharedPreferences(String name, int mode) {
        return stores.computeIfAbsent(name, key -> new Store());
    }

    public static final class Store implements SharedPreferences {
        public final Map<String, Object> values = new HashMap<>();
        public boolean failNextCommit;

        public Map<String, ?> getAll() { return new HashMap<>(values); }

        public Editor edit() {
            return new Editor() {
                final Map<String, Object> changes = new HashMap<>();
                Editor put(String key, Object value) { changes.put(key, value); return this; }
                public Editor putBoolean(String key, boolean value) { return put(key, value); }
                public Editor putInt(String key, int value) { return put(key, value); }
                public Editor putLong(String key, long value) { return put(key, value); }
                public Editor putFloat(String key, float value) { return put(key, value); }
                public Editor putString(String key, String value) { return put(key, value); }
                public Editor putStringSet(String key, Set<String> value) { return put(key, value); }
                public Editor remove(String key) { return put(key, null); }
                public boolean commit() {
                    changes.forEach((key, value) -> {
                        if (value == null) values.remove(key);
                        else values.put(key, value);
                    });
                    boolean success = !failNextCommit;
                    failNextCommit = false;
                    return success;
                }
            };
        }
    }
}
"""

FIXTURE = r'''
import android.content.Context;
import app.exteraless.backup.LinkiSettingsBackup;
import java.io.ByteArrayInputStream;
import java.io.IOException;

class BackupFixture {
    static void expect(boolean condition, String scenario) {
        if (!condition) throw new AssertionError(scenario);
    }

    public static void main(String[] args) throws Exception {
        var context = new Context();
        var legacy = context.getSharedPreferences("nimarkoconfig", 0).values;
        var settings = context.getSharedPreferences("nkmrcfg", 0).values;
        var ota = context.getSharedPreferences("nimarko_update", 0).values;
        var account = context.getSharedPreferences("userconfing", 0).values;
        account.put("passcodeHash", "test-local");
        settings.put("TypefaceUseDefault", true);
        String old = """
            {"magic":"nimarkoconfig","version":4,"namespaces":{
             "nimarkoconfig":{"systemFonts":{"t":"b","v":false},
                "settingsIconCustomColor":{"t":"i","v":1193046},
                "saveDeletedMessages":{"t":"b","v":true},
                "ghostOnline":{"t":"b","v":true},
                "ghostReadReceipts":{"t":"b","v":true},
                "ghostTyping":{"t":"b","v":true},
                "ghostStories":{"t":"b","v":false},
                "hideStoryViews":{"t":"b","v":true},
                "ghostReadAfterSend":{"t":"b","v":true},
                "settingsIconColorMode":{"t":"i","v":3},
                "downloadSpeedBoost":{"t":"i","v":2},
                "colorOs17ThemeEnabled":{"t":"b","v":true},
                "colorOs17PreviousYouTheme":{"t":"b","v":true},
                "linkigramYouSeedColor":{"t":"i","v":0},
                "linkigramYouRadius_bubble":{"t":"i","v":24},
                "linkigramYouRole_100_dark":{"t":"i","v":1193046},
                "nimarkoMediaAuthToken":{"t":"s","v":"synthetic-secret"}},
             "plugin_settings":{"plugin_enabled_demo":{"t":"b","v":true}},
             "nimarko_update":{"autoOTA":{"t":"b","v":false}},
             "userconfing":{"passcodeHash":{"t":"s","v":"attempted-change"}}},
             "pythonPluginSettings":{"test":{"permission":true}}}
            """;
        var plan = LinkiSettingsBackup.parse(old);
        expect(plan.size() == 10, "known settings only");
        for (int version : new int[]{2, 3}) {
            expect(LinkiSettingsBackup.parse(old.replace("\"version\":4", "\"version\":" + version)).size() == plan.size(),
                    "legacy namespace backup version " + version);
        }
        LinkiSettingsBackup.apply(context, plan);
        expect(settings.get("TypefaceUseDefault").equals(false), "mapped preference overrides installed value");
        for (String key : new String[]{"sendUploadProgress", "sendRecordingStatus", "sendReadStoriesPackets",
                "sendOnlinePackets", "sendReadMessagePackets", "markReadAfterSend", "EnableSaveDeletedMessages"}) {
            expect(!settings.containsKey(key), "retired key imported: " + key);
            settings.put(key, true);
        }
        expect(legacy.get("settingsIconCustomColor").equals(0xFF123456), "old RGB color promoted to opaque");
        expect(ota.get("autoOTA").equals(false), "OTA setting survives");
        expect(legacy.get("colorOs17ThemeEnabled").equals(true) && legacy.get("colorOs17PreviousYouTheme").equals(true),
                "legacy theme mode survives");
        expect(legacy.get("linkigramYouSeedColor").equals(0) && legacy.get("linkigramYouRadius_bubble").equals(24),
                "system accent and custom bubble radius survive");
        expect(legacy.get("linkigramYouRole_100_dark").equals(0xFF123456), "old override promoted to opaque");
        expect(settings.get("OEGeneralDownloadSpeedBoost").equals(2), "legacy download profile survives");
        expect(account.get("passcodeHash").equals("test-local") && !legacy.containsKey("nimarkoMediaAuthToken"),
                "account and secrets excluded");
        expect(context.getSharedPreferences("plugin_settings", 0).values.isEmpty(), "plugin permissions excluded");

        var v1 = LinkiSettingsBackup.parse("""
            {"magic":"nimarkoconfig","version":1,"data":{"drawSnowEverywhere":{"t":"b","v":true}}}
            """);
        LinkiSettingsBackup.apply(context, v1);
        expect(legacy.get("drawSnowEverywhere").equals(true), "version 1 root data accepted");
        expect(legacy.get("settingsIconColorMode").equals(3), "unmentioned keys preserved");
        legacy.put("unrelatedToken", "test-export-value");
        String current = LinkiSettingsBackup.export(context);
        expect(!current.contains("test-export-value") && !current.contains("test-local"), "safe export only");
        var restored = new Context();
        LinkiSettingsBackup.apply(restored, LinkiSettingsBackup.parse(current));
        expect(restored.getSharedPreferences("nimarkoconfig", 0).values.get("drawSnowEverywhere").equals(true),
                "portable export round trip");
        expect(restored.getSharedPreferences("nimarkoconfig", 0).values.get("linkigramYouRole_100_dark").equals(0xFF123456),
                "theme override survives portable export");
        expect(restored.getSharedPreferences("nkmrcfg", 0).values.get("OEGeneralDownloadSpeedBoost").equals(2),
                "download profile survives a portable backup");
        expect(!current.contains("sendReadStoriesPackets") && !current.contains("EnableSaveDeletedMessages")
                && !current.contains("sendOnlinePackets"), "retired settings not exported");

        expect(LinkiSettingsBackup.parse("{\"other\":true}") == null, "foreign format detected");
        try {
            LinkiSettingsBackup.parse(old.replace("\"v\":1193046", "\"v\":\"1193046\""));
            throw new AssertionError("invalid known entry passed validation");
        } catch (IllegalArgumentException expected) {}
        try {
            LinkiSettingsBackup.read(new ByteArrayInputStream(new byte[LinkiSettingsBackup.MAX_BYTES + 1]));
            throw new AssertionError("oversized settings file accepted");
        } catch (IOException expected) {}

        legacy.put("settingsIconColorMode", 1);
        ota.put("autoOTA", true);
        context.getSharedPreferences("nimarko_update", 0).failNextCommit = true;
        try {
            LinkiSettingsBackup.apply(context, plan);
            throw new AssertionError("failed commit reported success");
        } catch (IOException expected) {}
        expect(legacy.get("settingsIconColorMode").equals(1) && ota.get("autoOTA").equals(true),
                "partial commit is rolled back, including failed store's memory");
    }
}
'''


def test_portable_linkigram_settings_backup(tmp_path):
    javac = shutil.which("javac")
    java = shutil.which("java")
    if javac is None or java is None:
        pytest.skip("This test needs a JDK")

    gson = os.environ.get("LINKI_TEST_GSON_JAR")
    if not gson:
        cache = Path.home() / ".gradle/caches/modules-2/files-2.1/com.google.code.gson/gson"
        gson = next((str(path) for version in ("2.14.0", "2.11.0")
                     for path in (cache / version).glob("*/*.jar")), None)
    if not gson:
        pytest.skip("This test needs Gson 2.11 or later")

    sources = []
    for name, source in (
        ("android/content/SharedPreferences.java", PREFERENCES),
        ("android/content/Context.java", CONTEXT),
        ("BackupFixture.java", FIXTURE),
    ):
        path = tmp_path / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(source, encoding="utf-8")
        sources.append(str(path))

    root = Path(__file__).resolve().parents[1]
    source = root / "TMessagesProj/src/main/java/app/exteraless/backup/LinkiSettingsBackup.java"
    sources.extend(str(source.parent / name) for name in ("SyncArchive.java", "SyncSettings.java"))
    sources.append(str(root / "tests/SyncArchiveTest.java"))
    subprocess.run([javac, "-cp", gson, "-d", str(tmp_path), str(source), *sources], check=True, timeout=30)
    subprocess.run([java, "-cp", os.pathsep.join((str(tmp_path), gson)), "BackupFixture"], check=True, timeout=30)

    subprocess.run([java, "-ea", "-cp", os.pathsep.join((str(tmp_path), gson)),
                    "app.exteraless.backup.SyncArchiveTest"], check=True, timeout=30)
