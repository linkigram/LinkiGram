package app.exteraless.camera;

import org.telegram.messenger.camera.Size;

import java.util.List;

public final class AttachmentVideoProfile {
    private AttachmentVideoProfile() {
    }

    /** Picks a size with the existing preview aspect ratio, preferring the requested short side. */
    public static Size selectPreview(List<Size> sizes, Size defaultSize, int requestedShortSide) {
        if (requestedShortSide <= 0) return defaultSize;
        Size best = null;
        int bestSide = 0;
        for (Size candidate : sizes) {
            if (candidate.getWidth() <= 0 || candidate.getHeight() <= 0) continue;
            int side = Math.min(candidate.getWidth(), candidate.getHeight());
            if ((long) candidate.getWidth() * defaultSize.getHeight()
                    != (long) candidate.getHeight() * defaultSize.getWidth()) continue;
            if (best == null || side <= requestedShortSide && (bestSide > requestedShortSide || side > bestSide)
                    || side > requestedShortSide && bestSide > requestedShortSide && side < bestSide) {
                best = candidate;
                bestSide = side;
            }
        }
        return best != null ? best : defaultSize;
    }

    public static int[] selectHighFrameRate(List<int[]> supported, int requestedFps) {
        if (requestedFps != 60 || supported == null) return null;
        int[] best = null;
        for (int[] range : supported) {
            if (range == null || range.length < 2 || range[0] < 30_000 || range[1] != 60_000
                    || range[0] > range[1]) continue;
            if (best == null || range[0] > best[0]) best = range;
        }
        return best;
    }
}
