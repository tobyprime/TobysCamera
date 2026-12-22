package dev.tobyscamera.fabric.camera;

/** Letterboxes a frame onto a transparent print canvas without distorting it. */
public final class PrintCanvasProcessor {
    public ArgbImage process(ArgbImage source, PrintLayout layout) {
        return process(source, layout.pixelWidth(), layout.pixelHeight(), layout.aspectRatio());
    }

    public ArgbImage preview(ArgbImage source, AspectRatio aspectRatio) {
        int width = 512;
        int height = (int) Math.round(width / aspectRatio.value());
        if (height > 512) {
            height = 512;
            width = (int) Math.round(height * aspectRatio.value());
        }
        return process(source, width, height, aspectRatio);
    }

    private ArgbImage process(ArgbImage source, int targetWidth, int targetHeight, AspectRatio aspectRatio) {
        int compositionWidth = targetWidth;
        int compositionHeight = (int) Math.round(compositionWidth / aspectRatio.value());
        if (compositionHeight > targetHeight) {
            compositionHeight = targetHeight;
            compositionWidth = (int) Math.round(compositionHeight * aspectRatio.value());
        }
        double scale = Math.min((double) compositionWidth / source.width(), (double) compositionHeight / source.height());
        int width = Math.clamp(Math.round(source.width() * scale), 1, targetWidth);
        int height = Math.clamp(Math.round(source.height() * scale), 1, targetHeight);
        ArgbImage scaled = width == source.width() && height == source.height() ? source : ImageResampler.resample(source, width, height);
        ArgbImage canvas = new ArgbImage(targetWidth, targetHeight);
        int left = (targetWidth - width) / 2;
        int top = (targetHeight - height) / 2;
        for (int y = 0; y < height; y++) {
            System.arraycopy(scaled.pixels(), y * width, canvas.pixels(), (top + y) * targetWidth + left, width);
        }
        return canvas;
    }
}
