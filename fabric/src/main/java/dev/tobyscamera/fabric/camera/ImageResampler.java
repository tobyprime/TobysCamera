package dev.tobyscamera.fabric.camera;

import java.util.concurrent.CancellationException;

/**
 * Separable resampler for camera frames.
 *
 * <p>Downscaling uses exact area averaging (every source pixel contributes in proportion to the area it
 * covers in the target pixel), which avoids the aliasing of a four-tap bilinear lookup when a 4K frame is
 * reduced to a few map tiles. Upscaling, which only happens for tiny windows, uses bilinear filtering.
 * The source is read exactly once, row by row, so callers can release it right after this returns.
 */
public final class ImageResampler {
    private ImageResampler() {
    }

    /** Random-access ARGB pixels, e.g. an {@link ArgbImage} or a Minecraft {@code NativeImage} view. */
    public interface PixelSource {
        int width();
        int height();
        int argb(int x, int y);
    }

    public static ArgbImage resample(PixelSource source, int width, int height) {
        return resample(source, 0, 0, source.width(), source.height(), width, height);
    }

    /** Resamples the {@code sourceWidth × sourceHeight} rectangle at ({@code left}, {@code top}) to {@code width × height}. */
    public static ArgbImage resample(PixelSource source, int left, int top, int sourceWidth, int sourceHeight, int width, int height) {
        if (sourceWidth < 1 || sourceHeight < 1 || width < 1 || height < 1) throw new IllegalArgumentException("dimensions must be positive");
        if (left < 0 || top < 0 || left + sourceWidth > source.width() || top + sourceHeight > source.height()) {
            throw new IllegalArgumentException("source rectangle is outside the image");
        }
        Axis horizontal = Axis.of(sourceWidth, width);
        Axis vertical = Axis.of(sourceHeight, height);
        int[] sourceRow = new int[sourceWidth];
        int[] intermediate = new int[Math.multiplyExact(width, sourceHeight)];
        for (int y = 0; y < sourceHeight; y++) {
            checkCancelled();
            for (int x = 0; x < sourceWidth; x++) sourceRow[x] = source.argb(left + x, top + y);
            int rowOffset = y * width;
            for (int x = 0; x < width; x++) intermediate[rowOffset + x] = horizontal.sample(sourceRow, 0, 1, x);
        }
        int[] output = new int[Math.multiplyExact(width, height)];
        for (int y = 0; y < height; y++) {
            checkCancelled();
            int rowOffset = y * width;
            for (int x = 0; x < width; x++) output[rowOffset + x] = vertical.sample(intermediate, x, width, y);
        }
        return new ArgbImage(width, height, output);
    }

    private static void checkCancelled() {
        if (Thread.currentThread().isInterrupted()) throw new CancellationException();
    }

    /** Precomputed filter taps for one axis. */
    private static final class Axis {
        private final int[] first;
        private final int[] count;
        private final float[] weights;
        private final int stride;

        private Axis(int[] first, int[] count, float[] weights, int stride) {
            this.first = first;
            this.count = count;
            this.weights = weights;
            this.stride = stride;
        }

        static Axis of(int sourceLength, int targetLength) {
            return targetLength < sourceLength ? area(sourceLength, targetLength) : bilinear(sourceLength, targetLength);
        }

        private static Axis area(int sourceLength, int targetLength) {
            double scale = (double) sourceLength / targetLength;
            int stride = (int) Math.ceil(scale) + 1;
            int[] first = new int[targetLength];
            int[] count = new int[targetLength];
            float[] weights = new float[targetLength * stride];
            for (int target = 0; target < targetLength; target++) {
                double start = target * scale;
                double end = Math.min(sourceLength, (target + 1) * scale);
                int from = (int) Math.floor(start);
                int to = Math.min(sourceLength - 1, (int) Math.ceil(end) - 1);
                first[target] = from;
                count[target] = to - from + 1;
                for (int source = from; source <= to; source++) {
                    double coverage = Math.min(end, source + 1.0) - Math.max(start, source);
                    weights[target * stride + source - from] = (float) (coverage / scale);
                }
            }
            return new Axis(first, count, weights, stride);
        }

        private static Axis bilinear(int sourceLength, int targetLength) {
            int[] first = new int[targetLength];
            int[] count = new int[targetLength];
            float[] weights = new float[targetLength * 2];
            for (int target = 0; target < targetLength; target++) {
                double center = Math.clamp((target + 0.5) * sourceLength / targetLength - 0.5, 0.0, sourceLength - 1.0);
                int from = (int) Math.floor(center);
                double fraction = center - from;
                first[target] = from;
                if (from + 1 >= sourceLength || fraction == 0.0) {
                    count[target] = 1;
                    weights[target * 2] = 1.0f;
                } else {
                    count[target] = 2;
                    weights[target * 2] = (float) (1.0 - fraction);
                    weights[target * 2 + 1] = (float) fraction;
                }
            }
            return new Axis(first, count, weights, 2);
        }

        /** Filters {@code pixels[offset + (first..last) * step]} into one packed ARGB value. */
        int sample(int[] pixels, int offset, int step, int target) {
            float alpha = 0, red = 0, green = 0, blue = 0, total = 0;
            int base = target * stride;
            int index = offset + first[target] * step;
            for (int tap = 0; tap < count[target]; tap++, index += step) {
                float weight = weights[base + tap];
                int argb = pixels[index];
                alpha += weight * (argb >>> 24);
                red += weight * ((argb >>> 16) & 0xff);
                green += weight * ((argb >>> 8) & 0xff);
                blue += weight * (argb & 0xff);
                total += weight;
            }
            if (total <= 0) return 0;
            return channel(alpha / total) << 24 | channel(red / total) << 16 | channel(green / total) << 8 | channel(blue / total);
        }

        private static int channel(float value) {
            int rounded = Math.round(value);
            return rounded < 0 ? 0 : Math.min(255, rounded);
        }
    }
}
