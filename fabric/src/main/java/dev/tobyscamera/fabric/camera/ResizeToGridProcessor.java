package dev.tobyscamera.fabric.camera;

/** Scales a frame so its longest side matches the capture grid (128 px per map). */
public final class ResizeToGridProcessor {
    public CapturedFrame process(CapturedFrame frame) {
        Size size = targetSize(frame.image().width(), frame.image().height(), frame.gridSize());
        return new CapturedFrame(ImageResampler.resample(frame.image(), size.width(), size.height()), frame.gridSize(), frame.composition());
    }

    public static Size targetSize(int width, int height, int gridSize) {
        int maximumSide = gridSize * 128;
        double scale = (double) maximumSide / Math.max(width, height);
        return new Size(Math.max(1, (int) Math.round(width * scale)), Math.max(1, (int) Math.round(height * scale)));
    }

    public record Size(int width, int height) { }
}
