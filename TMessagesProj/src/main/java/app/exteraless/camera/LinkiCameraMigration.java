package app.exteraless.camera;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.SharedConfig;

import java.util.Map;

/** Imports the camera preferences used by LinkiGram releases before the recode. */
public final class LinkiCameraMigration {
    static final String IMPORTED = "linkiGramCameraPreferencesImported";
    public static final String ROUND_SIZE = "LinkiRoundVideoSize";
    public static final String ROUND_BITRATE = "LinkiRoundVideoBitrate";
    public static final String ROUND_AUDIO_BITRATE = "LinkiRoundAudioBitrate";
    public static final String CAMERA_X_FPS_RANGE = "LinkiCameraXFpsRange";

    public static final String ATTACHMENT_VIDEO_SIZE = "LinkiAttachmentVideoSize";
    public static final String ATTACHMENT_VIDEO_FPS = "LinkiAttachmentVideoFps";
    private static final String ATTACHMENT_IMPORTED = "linkiGramAttachmentCameraImported";

    public static final String OPTICAL_STABILIZATION = "LinkiCameraOpticalStabilization";
    public static final String CONTINUOUS_FOCUS = "LinkiCameraContinuousFocus";
    public static final String NOISE_REDUCTION = "LinkiCameraNoiseReduction";
    public static final String FACE_DETECTION = "LinkiCameraFaceDetection";
    private static final String CONTROLS_IMPORTED = "linkiGramCameraControlsImported";

    public static final String CENTER_CAMERA_BUTTONS = "LinkiCenterCameraButtons";
    public static final String CAMERA_X_HIGH_FPS = "LinkiCameraXHighFps";
    private static final String PRESENTATION_IMPORTED = "linkiGramCameraPresentationImported";

    private LinkiCameraMigration() {
    }

    public static void migrate(Context context) {
        SharedPreferences current = context.getSharedPreferences("nkmrcfg", Context.MODE_PRIVATE);
        if (current.getBoolean(IMPORTED, false) && current.getBoolean(ATTACHMENT_IMPORTED, false)
                && current.getBoolean(CONTROLS_IMPORTED, false) && current.getBoolean(PRESENTATION_IMPORTED, false)) return;
        Map<String, ?> old = context.getSharedPreferences("nimarkoconfig", Context.MODE_PRIVATE).getAll();
        boolean cameraXSupported = !current.getBoolean(IMPORTED, false) && hasLegacyCamera(old)
                && SharedConfig.getDevicePerformanceClass() >= SharedConfig.PERFORMANCE_CLASS_AVERAGE;
        apply(current, context.getSharedPreferences("mainconfig", Context.MODE_PRIVATE), old, cameraXSupported);
        importAttachmentSettings(current, old);
        importCaptureControls(current, old);
        importPresentation(current, old);
    }

    static void apply(SharedPreferences current, SharedPreferences main, Map<String, ?> old, boolean cameraXSupported) {
        if (current.getBoolean(IMPORTED, false)) return;
        SharedPreferences.Editor editor = current.edit();
        if (hasLegacyCamera(old)) {
            int type = oldInt(old, "cameraType", cameraXSupported ? 1 : 0);
            if (type == 0 && !Boolean.TRUE.equals(old.get("cameraTypeMigratedToV20")) && cameraXSupported) {
                type = 1;
            }
            int destinationType = switch (type) {
                case 0 -> 4; // Camera1
                case 1 -> cameraXSupported ? 2 : 4;
                case 2 -> 1; // Camera2
                default -> 0;
            };
            putInt(current, editor, "OEChatsCameraType", destinationType);
            int facing = oldInt(old, "videoMessagesCamera", Boolean.TRUE.equals(old.get("rearCam")) ? 1 : 0);
            putInt(current, editor, "CameraInVideoMessages", facing >= 0 && facing <= 2 ? facing : 0);
            putBoolean(current, editor, "OEChatsCameraStabilization", Boolean.TRUE.equals(old.get("cameraStabilisation")));
            putBoolean(current, editor, "OEChatsStartWithWideAngleCamera", !Boolean.FALSE.equals(old.get("startFromUltraWideCam")));
            putBoolean(current, editor, "DisableInstantCamera", !Boolean.FALSE.equals(old.get("disableAttachCamera")));
            int fps = oldInt(old, "cameraXFpsRange", cameraXSupported ? 1 : 0);
            putInt(current, editor, CAMERA_X_FPS_RANGE, fps == 4 ? 3 : fps >= 0 && fps <= 3 ? fps : 0);
            putBoolean(current, editor, "OEChatsExtendedFps", fps == 3 || fps == 4);

            int size = oldInt(old, "videoMessagesResolution", 4);
            int bitrate = oldInt(old, "videoMessagesBitrateKbps", 1000);
            int audio = oldInt(old, "videoMessagesAudioBitrateKbps", 64);
            if (!Boolean.TRUE.equals(old.get("ngRoundDefaultsClamped"))) {
                if (size == 2 || size == 3) size = 4;
                bitrate = Math.min(bitrate, 1000);
                audio = Math.min(audio, 64);
            }
            putInt(current, editor, ROUND_SIZE, switch (size) {
                case 1 -> 240;
                case 2 -> 512;
                case 3 -> 720;
                default -> 384;
            });
            putInt(current, editor, ROUND_BITRATE, bitrate >= 64 && bitrate <= 8000 ? bitrate : 1000);
            putInt(current, editor, ROUND_AUDIO_BITRATE, audio >= 16 && audio <= 256 ? audio : 64);
            if (!main.contains("rounddual_available") && old.get("useDualCamera") instanceof Boolean dual) {
                main.edit().putBoolean("rounddual_available", dual).apply();
            }
        }
        editor.putBoolean(IMPORTED, true).apply();
    }

    static void importAttachmentSettings(SharedPreferences current, Map<String, ?> old) {
        if (current.getBoolean(ATTACHMENT_IMPORTED, false)) return;
        SharedPreferences.Editor editor = current.edit();
        int size = oldInt(old, "cameraResolution", 0);
        if (size == 720 || size == 1080 || size == 1440) {
            putInt(current, editor, ATTACHMENT_VIDEO_SIZE, size);
        }
        if (oldInt(old, "cameraVideoFps", 30) == 60) {
            putInt(current, editor, ATTACHMENT_VIDEO_FPS, 60);
        }
        editor.putBoolean(ATTACHMENT_IMPORTED, true).apply();
    }

    static void importCaptureControls(SharedPreferences current, Map<String, ?> old) {
        if (current.getBoolean(CONTROLS_IMPORTED, false)) return;
        SharedPreferences.Editor editor = current.edit();
        copyBoolean(current, editor, old, "cameraOpticalStabilization", OPTICAL_STABILIZATION);
        copyBoolean(current, editor, old, "cameraContinuousFocus", CONTINUOUS_FOCUS);
        copyBoolean(current, editor, old, "cameraNoiseReduction", NOISE_REDUCTION);
        copyBoolean(current, editor, old, "cameraFaceDetection", FACE_DETECTION);
        editor.putBoolean(CONTROLS_IMPORTED, true).apply();
    }

    private static void importPresentation(SharedPreferences current, Map<String, ?> old) {
        if (current.getBoolean(PRESENTATION_IMPORTED, false)) return;
        SharedPreferences.Editor editor = current.edit();
        copyBoolean(current, editor, old, "centerCameraControlButtons", CENTER_CAMERA_BUTTONS);
        copyBoolean(current, editor, old, "cameraXUseHighRange", CAMERA_X_HIGH_FPS);
        editor.putBoolean(PRESENTATION_IMPORTED, true).apply();
    }

    private static void copyBoolean(SharedPreferences current, SharedPreferences.Editor editor,
                                    Map<String, ?> old, String legacyKey, String currentKey) {
        if (old.get(legacyKey) instanceof Boolean value) putBoolean(current, editor, currentKey, value);
    }

    private static boolean hasLegacyCamera(Map<String, ?> old) {
        return old.containsKey("cameraTypeMigratedToV20") || old.containsKey("cameraType")
                || old.containsKey("videoMessagesCamera") || old.containsKey("rearCam")
                || old.containsKey("videoMessagesResolution") || old.containsKey("ngRoundDefaultsClamped");
    }

    private static int oldInt(Map<String, ?> old, String key, int fallback) {
        return old.get(key) instanceof Integer value ? value : fallback;
    }

    private static void putInt(SharedPreferences current, SharedPreferences.Editor editor, String key, int value) {
        if (!current.contains(key)) editor.putInt(key, value);
    }

    private static void putBoolean(SharedPreferences current, SharedPreferences.Editor editor, String key, boolean value) {
        if (!current.contains(key)) editor.putBoolean(key, value);
    }
}
