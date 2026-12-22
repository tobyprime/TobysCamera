package dev.tobyscamera.fabric.camera;

/**
 * Turns a raw world capture into the frame shown on the confirmation screen in a single pass:
 * the composition crop and the grid resize are one area-averaged resample read straight from the
 * capture, so no full-resolution intermediate copy is ever made.
 */
public final class CaptureFrameProcessor {
    private CaptureFrameProcessor() {
    }

    public static CapturedFrame process(ImageResampler.PixelSource capture, int gridSize, CameraComposition composition) {
        CompositionCropProcessor.CropRect crop = CompositionCropProcessor.cropRect(capture.width(), capture.height(), composition.aspectRatio());
        ResizeToGridProcessor.Size size = ResizeToGridProcessor.targetSize(crop.width(), crop.height(), gridSize);
        ArgbImage image = ImageResampler.resample(capture, crop.left(), crop.top(), crop.width(), crop.height(), size.width(), size.height());
        return new CapturedFrame(image, gridSize, composition);
    }
}
