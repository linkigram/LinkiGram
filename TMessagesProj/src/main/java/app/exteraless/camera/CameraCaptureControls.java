package app.exteraless.camera;

import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CaptureRequest;

import java.util.function.BiConsumer;
import java.util.function.Function;

public final class CameraCaptureControls {
    private CameraCaptureControls() {
    }

    public static boolean apply(
            Function<CameraCharacteristics.Key<int[]>, int[]> modes,
            BiConsumer<CaptureRequest.Key<Integer>, Integer> request,
            boolean optical, boolean continuousFocus, boolean noiseReduction, boolean faceDetection,
            boolean highQualityNoiseReduction) {
        int[] opticalModes = modes.apply(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION);
        boolean useOptical = optical && supports(opticalModes, CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON);
        setSupported(request, CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE, opticalModes,
                useOptical ? CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
                        : CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF);

        int[] focus = modes.apply(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);
        if (continuousFocus && supports(focus, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)) {
            request.accept(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO);
        } else {
            setSupported(request, CaptureRequest.CONTROL_AF_MODE, focus, CaptureRequest.CONTROL_AF_MODE_AUTO);
        }

        int[] noise = modes.apply(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES);
        int noiseMode = CaptureRequest.NOISE_REDUCTION_MODE_OFF;
        if (noiseReduction) {
            noiseMode = highQualityNoiseReduction && supports(noise, CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY)
                    ? CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY : CaptureRequest.NOISE_REDUCTION_MODE_FAST;
        }
        setSupported(request, CaptureRequest.NOISE_REDUCTION_MODE, noise, noiseMode);

        int[] faces = modes.apply(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_FACE_DETECT_MODES);
        int faceMode = CaptureRequest.STATISTICS_FACE_DETECT_MODE_OFF;
        if (faceDetection) {
            faceMode = supports(faces, CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE)
                    ? CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE : CaptureRequest.STATISTICS_FACE_DETECT_MODE_FULL;
        }
        setSupported(request, CaptureRequest.STATISTICS_FACE_DETECT_MODE, faces, faceMode);
        return useOptical;
    }

    public static void setSupported(BiConsumer<CaptureRequest.Key<Integer>, Integer> request,
                                    CaptureRequest.Key<Integer> key, int[] modes, int value) {
        if (supports(modes, value)) request.accept(key, value);
    }

    private static boolean supports(int[] modes, int value) {
        if (modes == null) return false;
        for (int mode : modes) {
            if (mode == value) return true;
        }
        return false;
    }
}
