package com.exteragram.messenger.utils.system;

import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;

import app.exteraless.chats.ChatsConfig;
import app.exteraless.utils.AppUtils;

public final class SystemUtils {

    private SystemUtils() {
    }

    public static int getRoundVideoResolution() {
        ChatsConfig.ensureLoaded();
        int size = ChatsConfig.roundVideoSize.Int();
        return switch (size) {
            case 240, 384, 512, 720 -> size;
            default -> AppUtils.getRoundVideoResolution(
                    MessagesController.getInstance(UserConfig.selectedAccount).roundVideoSize);
        };
    }

    public static int getRoundVideoBitrate() {
        ChatsConfig.ensureLoaded();
        int bitrate = ChatsConfig.roundVideoBitrate.Int();
        return bitrate >= 64 && bitrate <= 8000 ? bitrate
                : MessagesController.getInstance(UserConfig.selectedAccount).roundVideoBitrate;
    }

    public static int getRoundAudioBitrate() {
        ChatsConfig.ensureLoaded();
        int bitrate = ChatsConfig.roundAudioBitrate.Int();
        return bitrate >= 16 && bitrate <= 256 ? bitrate
                : MessagesController.getInstance(UserConfig.selectedAccount).roundAudioBitrate;
    }

    public static long getRoundVideoMaxDurationMs() {
        return Utilities.clamp(83886080000L / ((Math.max(1, getRoundVideoBitrate())
                + Math.max(0, getRoundAudioBitrate())) * 1024L), 60000L, 10000L);
    }
}
