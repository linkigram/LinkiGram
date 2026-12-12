#!/usr/bin/env python3
"""Source-contract checks for the chat wallpaper snow and winter decorations (no Android SDK)."""

import sys

OVERLAY = "TMessagesProj/src/main/java/app/nimarkogram/messenger/appearance/ChatWallpaperSnow.java"
CONFIG = "TMessagesProj/src/main/java/app/nimarkogram/messenger/appearance/WinterAppearance.java"
APPEARANCE = "TMessagesProj/src/main/java/app/exteraless/settings/OpenExteraAppearanceActivity.java"
LAUNCH = "TMessagesProj/src/main/java/org/telegram/ui/LaunchActivity.java"
CHAT = "TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java"
WALLPAPER = "TMessagesProj/src/main/java/org/telegram/ui/Components/SizeNotifierFrameLayout.java"

failures = []


def read(path):
    with open(path, encoding="utf-8") as handle:
        return handle.read()


def check(name, condition, detail=""):
    if condition:
        print("PASS", name)
    else:
        print("FAIL", name, detail)
        failures.append(name)


overlay = read(OVERLAY)
config = read(CONFIG)
appearance = read(APPEARANCE)
launch = read(LAUNCH)
chat = read(CHAT)
wallpaper = read(WALLPAPER)

check(
    "config key exists with enabled default",
    'SNOW_KEY = "drawSnowEverywhere"' in config and 'getBoolean(SNOW_KEY, true)' in config,
)
check(
    "config toggle persists the same key",
    'update(SNOW_KEY, enabled)' in config and 'putBoolean(key, enabled)' in config,
)
check(
    "snow renders from the chat wallpaper before UI children",
    "wallpaperSnow.draw(view, canvas)" in chat
    and "drawWallpaperDecorations(this, canvas);" in wallpaper
    and "SnowOverlay.install()" not in launch,
)
check(
    "hidden wallpapers and disabled settings stop redraws",
    "!WinterAppearance.hasWallpaperSnow() || !view.isShown()" in overlay
    and "LiteMode.FLAG_CHAT_BACKGROUND" in overlay,
)
check(
    "AyuGram spawn is bounded",
    "MAX_FLAKES = 300" in overlay and "flakes.size() < MAX_FLAKES" in overlay,
)
check(
    "expired flakes are recycled",
    "spareFlakes.add(flake)" in overlay and "spareFlakes.remove(" in overlay,
)
check(
    "AyuGram points preserve their two widths",
    "thinPaint.setStrokeWidth(AndroidUtilities.dp(1f))" in overlay
    and "thickPaint.setStrokeWidth(AndroidUtilities.dp(2.5f))" in overlay
    and "flake.thin ? thinPaint : thickPaint" in overlay
    and "canvas.drawPoint" in overlay,
)
check(
    "redraw is throttled",
    "nextFrameView == null && view.isAttachedToWindow()" in overlay
    and "postDelayed(invalidateNextFrame, FRAME_DELAY)" in overlay
    and "FRAME_DELAY = 16" in overlay,
)
check(
    "appearance screen wires the row",
    "wallpaperSnowRow" in appearance and "WinterAppearance.setWallpaperSnow(enabled)" in appearance,
)
check(
    "both tab surfaces draw garlands",
    all(
        "holidayGarland.draw(canvas" in read("TMessagesProj/src/main/java/org/telegram/ui/" + path)
        for path in ("MainTabsLayout.java", "Components/FilterTabsView.java")
    ),
)
check(
    "the main chat list draws its backdrop and owns its title badge",
    "holidaySnow.draw(canvas" in read("TMessagesProj/src/main/java/org/telegram/ui/DialogsActivity.java")
    and "title.getRightDrawable2() == holidayTitleBadge" in read("TMessagesProj/src/main/java/org/telegram/ui/DialogsActivity.java"),
)
check(
    "the chat header and message menu opt in to the same winter garland",
    chat.count("enableChatHolidayGarland()") == 2
    and "chatHolidayGarland.draw(canvas" in read("TMessagesProj/src/main/java/org/telegram/ui/ActionBar/ActionBar.java")
    and "holidayGarland.draw(canvas" in read("TMessagesProj/src/main/java/org/telegram/ui/ActionBar/ActionBarPopupWindow.java"),
)
if failures:
    print("\n%d check(s) failed" % len(failures))
    sys.exit(1)
print("\nALL SNOW CHECKS PASSED")
