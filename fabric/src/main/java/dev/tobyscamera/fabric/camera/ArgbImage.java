package dev.tobyscamera.fabric.camera;

import java.util.Objects;

/**
 * A plain row-major ARGB raster.
 *
 * <p>The camera pipeline runs on worker threads, so it deliberately avoids {@code java.awt}: AWT image
 * classes can initialise the AWT toolkit next to GLFW (problematic on macOS) and every
 * {@code BufferedImage} conversion of a full-resolution frame costs another large copy.
 */
public final class ArgbImage implements ImageResampler.PixelSource {
    private final int width;
    private final int height;
    private final int[] pixels;

    public ArgbImage(int width, int height) {
        this(width, height, new int[checkedArea(width, height)]);
    }

    /** Wraps {@code pixels} without copying; the caller hands over ownership of the array. */
    public ArgbImage(int width, int height, int[] pixels) {
        int area = checkedArea(width, height);
        Objects.requireNonNull(pixels, "pixels");
        if (pixels.length != area) throw new IllegalArgumentException("pixel count must match image size");
        this.width = width;
        this.height = height;
        this.pixels = pixels;
    }

    private static int checkedArea(int width, int height) {
        if (width < 1 || height < 1) throw new IllegalArgumentException("image dimensions must be positive");
        return Math.multiplyExact(width, height);
    }

    @Override public int width() { return width; }
    @Override public int height() { return height; }
    @Override public int argb(int x, int y) { return pixels[y * width + x]; }
    public int getRGB(int x, int y) { return argb(x, y); }
    public void setRGB(int x, int y, int argb) { pixels[y * width + x] = argb; }

    /** The backing array, exposed for tight loops inside the camera package. */
    int[] pixels() { return pixels; }
}
