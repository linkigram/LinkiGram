"""Protect the launcher components Android remembers across an APK update."""

import re
import shutil
import subprocess
import xml.etree.ElementTree as ET
from pathlib import Path

import pytest


MAIN = Path("TMessagesProj/src/main")
CONTROLLER = MAIN / "java/org/telegram/ui/LauncherIconController.java"
ANDROID = "{http://schemas.android.com/apk/res/android}"


def test_released_launcher_aliases_are_kept():
    application = ET.parse(MAIN / "AndroidManifest.xml").find("application")
    launch_index = next(i for i, element in enumerate(application)
                        if element.get(ANDROID + "name") == "org.telegram.ui.LaunchActivity")
    launchers = {}
    for i, alias in enumerate(application):
        if alias.tag != "activity-alias" or alias.find(
                f"intent-filter/category[@{ANDROID}name='android.intent.category.LAUNCHER']") is None:
            continue
        if alias.get(ANDROID + "targetActivity") != "org.telegram.ui.LaunchActivity":
            continue
        assert i > launch_index
        launchers[alias.get(ANDROID + "name").rsplit(".", 1)[1]] = alias

    for suffix in ("Aurora", "Sunset", "Mint", "Neon", "Gold", "Midnight"):
        assert f"Linki{suffix}Icon" in launchers
    for i in range(1, 17):
        assert f"CustomIcon{i:02}" in launchers
    assert {key for key, alias in launchers.items() if alias.get(ANDROID + "enabled") == "true"} == {"DefaultIcon"}

    controlled = set(re.findall(r'^        [A-Z_\d]+\("([A-Za-z\d]+Icon\d*)",', CONTROLLER.read_text(), re.M))
    assert controlled <= launchers.keys()
    for alias in launchers.values():
        resource = alias.get(ANDROID + "icon")
        if resource:
            kind, name = resource.lstrip("@").split("/")
            assert any((MAIN / "res").glob(f"{kind}*/{name}.*")), resource


def test_featured_icons_share_the_default_cat_artwork():
    resources = MAIN / "res"
    adaptive = resources / "mipmap-anydpi-v26"
    target = ET.parse(adaptive / "ic_launcher_linkigram.xml").find("foreground").get(ANDROID + "drawable")
    assert target == "@mipmap/linkigram_icon_foreground"
    source = CONTROLLER.read_text()
    for name in ("graphite", "prism", "signal", "porcelain"):
        icon = ET.parse(adaptive / f"linki_icon_{name}.xml")
        for layer in ("foreground", "monochrome"):
            assert icon.find(layer).get(ANDROID + "drawable") == target
        legacy = ET.parse(resources / "drawable" / f"linki_icon_{name}_legacy.xml")
        assert legacy.findall("item")[-1].get(ANDROID + "drawable") == target
        assert re.search(rf'R\.drawable\.linki_icon_{name}_background,\s+R\.mipmap\.linkigram_icon_foreground', source)


@pytest.mark.skipif(not shutil.which("javac") or not shutil.which("java"), reason="JDK required")
def test_restored_selection_and_switching(tmp_path):
    source = CONTROLLER.read_text()
    resources = {}
    for kind, name in re.findall(r"R\.(\w+)\.(\w+)", source):
        resources.setdefault(kind, set()).add(name)
    resource_classes = "\n".join(
        f"public static class {kind} {{ " + "".join(f"public static final int {name} = 1;" for name in sorted(names)) + "}"
        for kind, names in resources.items()
    )
    files = {
        "org/telegram/ui/LauncherIconController.java": source,
        "org/telegram/messenger/R.java": f"package org.telegram.messenger; public class R {{ {resource_classes} }}",
        "org/telegram/messenger/ApplicationLoader.java": """
            package org.telegram.messenger;
            public class ApplicationLoader {
                public static final android.content.Context applicationContext = new android.content.Context();
            }
        """,
        "android/content/ComponentName.java": """
            package android.content;
            public record ComponentName(String pkg, String cls) {}
        """,
        "android/content/Context.java": """
            package android.content;
            import android.content.pm.PackageManager;
            public class Context {
                private final PackageManager manager = new PackageManager();
                public String getPackageName() { return "app.linkigram.messenger"; }
                public PackageManager getPackageManager() { return manager; }
            }
        """,
        "android/content/pm/PackageManager.java": """
            package android.content.pm;
            import android.content.ComponentName;
            import java.util.HashMap;
            public class PackageManager {
                public static final int COMPONENT_ENABLED_STATE_DEFAULT = 0, COMPONENT_ENABLED_STATE_ENABLED = 1,
                        COMPONENT_ENABLED_STATE_DISABLED = 2, DONT_KILL_APP = 1;
                private final HashMap<ComponentName, Integer> settings = new HashMap<>();
                public void setComponentEnabledSetting(ComponentName name, int state, int flags) {
                    if (state == COMPONENT_ENABLED_STATE_DISABLED && settings.values().stream().noneMatch(n -> n == 1)) {
                        throw new AssertionError("disabled the old launcher before enabling the new one");
                    }
                    settings.put(name, state);
                }
                public int getComponentEnabledSetting(ComponentName name) { return settings.getOrDefault(name, 0); }
            }
        """,
        "IconMigrationCheck.java": """
            import org.telegram.messenger.ApplicationLoader;
            import org.telegram.ui.LauncherIconController;
            import org.telegram.ui.LauncherIconController.LauncherIcon;
            import android.content.pm.PackageManager;

            class IconMigrationCheck {
                public static void main(String[] args) {
                    var context = ApplicationLoader.applicationContext;
                    var manager = context.getPackageManager();
                    if (LauncherIconController.current() != LauncherIcon.DEFAULT) throw new AssertionError("fresh install");
                    var retired = new android.content.ComponentName(context.getPackageName(),
                            "org.telegram.messenger.RedIcon");
                    manager.setComponentEnabledSetting(retired, 1, 1);
                    manager.setComponentEnabledSetting(LauncherIcon.DEFAULT.getComponentName(context), 2, 1);
                    LauncherIconController.tryFixLauncherIconIfNeeded();
                    if (!LauncherIconController.isEnabled(LauncherIcon.DEFAULT)
                            || manager.getComponentEnabledSetting(retired) != 2) {
                        throw new AssertionError("retired icon migration");
                    }
                    manager.setComponentEnabledSetting(LauncherIcon.CUSTOM_06.getComponentName(context), 1, 1);
                    manager.setComponentEnabledSetting(LauncherIcon.DEFAULT.getComponentName(context), 2, 1);
                    LauncherIconController.tryFixLauncherIconIfNeeded();
                    if (LauncherIconController.current() != LauncherIcon.CUSTOM_06) throw new AssertionError("old selection lost");
                    if (LauncherIcon.nearestCustom(0x1E88E5) != LauncherIcon.CUSTOM_06) throw new AssertionError("palette");
                    if (!LauncherIcon.CUSTOM_06.customColorLabel().equals("#1E88E5")) throw new AssertionError("label");
                    LauncherIconController.setIcon(LauncherIcon.LG_MINT);
                    if (LauncherIconController.current() != LauncherIcon.LG_MINT) throw new AssertionError("switch");
                    if (LauncherIconController.isEnabled(LauncherIcon.CUSTOM_06)) throw new AssertionError("duplicate launcher");
                    LauncherIconController.setIcon(LauncherIcon.DEFAULT);
                    if (!LauncherIconController.isEnabled(LauncherIcon.DEFAULT)) throw new AssertionError("restore default");
                }
            }
        """,
    }
    sources = []
    for name, content in files.items():
        path = tmp_path / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content)
        sources.append(str(path))
    subprocess.run(["javac", "-d", str(tmp_path), *sources], check=True)
    subprocess.run(["java", "-cp", str(tmp_path), "IconMigrationCheck"], check=True)
