package dev.tobyscamera.fabric.camera;

/** Crops a screen capture to the aspect ratio selected when it was taken. */
public final class CompositionCropProcessor {
    public CapturedFrame process(CapturedFrame frame) {
        ArgbImage source = frame.image();
        CropRect crop = cropRect(source.width(), source.height(), frame.composition().aspectRatio());
        ArgbImage output = new ArgbImage(crop.width(), crop.height());
        for (int y = 0; y < crop.height(); y++) {
            System.arraycopy(source.pixels(), (crop.top() + y) * source.width() + crop.left(), output.pixels(), y * crop.width(), crop.width());
        }
        return new CapturedFrame(output, frame.gridSize(), frame.composition());
    }

    /** The centred rectangle of a {@code sourceWidth × sourceHeight} frame that matches {@code ratio}. */
    public static CropRect cropRect(int sourceWidth, int sourceHeight, AspectRatio ratio) {
        if (sourceWidth < 1 || sourceHeight < 1) throw new IllegalArgumentException("source image must be non-empty");
        double value = ratio.value();
        int cropWidth = sourceWidth;
        int cropHeight = (int) Math.round(cropWidth / value);
        if (cropHeight > sourceHeight) {
            cropHeight = sourceHeight;
            cropWidth = (int) Math.round(cropHeight * value);
        }
        cropWidth = Math.clamp(cropWidth, 1, sourceWidth);
        cropHeight = Math.clamp(cropHeight, 1, sourceHeight);
        return new CropRect((sourceWidth - cropWidth) / 2, (sourceHeight - cropHeight) / 2, cropWidth, cropHeight);
    }

    public record CropRect(int left, int top, int width, int height) { }
}
