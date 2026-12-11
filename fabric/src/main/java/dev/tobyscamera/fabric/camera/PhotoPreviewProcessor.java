package dev.tobyscamera.fabric.camera;

import java.util.EnumMap;
import java.util.Map;

/** CPU-only preparation for a photo confirmation preview; safe to execute off the render thread. */
public final class PhotoPreviewProcessor {
    private final MapTileEncoder encoder = new MapTileEncoder();
    private final PrintCanvasProcessor canvasProcessor = new PrintCanvasProcessor();
    /** The bag preview only depends on the dithering mode, so it is reused across print-size changes. */
    private final Map<MapTileEncoder.DitheringMode, byte[]> bagPreviews = new EnumMap<>(MapTileEncoder.DitheringMode.class);
    private CapturedFrame bagPreviewFrame;

    public Result process(CapturedFrame frame, int printSize, MapTileEncoder.DitheringMode dithering) {
        PrintLayout layout = PrintLayout.forMaximumSide(printSize, frame.composition().aspectRatio());
        ArgbImage canvas = canvasProcessor.process(frame.image(), layout);
        MapTileEncoder.EncodedPhoto photo = encoder.encode(canvas, dithering);
        byte[] bagPreview = bagPreview(frame, layout, photo, dithering);
        return new Result(photo, encoder.palettePreview(photo), bagPreview);
    }

    private byte[] bagPreview(CapturedFrame frame, PrintLayout layout, MapTileEncoder.EncodedPhoto photo, MapTileEncoder.DitheringMode dithering) {
        byte[] cached;
        synchronized (bagPreviews) {
            if (bagPreviewFrame != frame) { bagPreviews.clear(); bagPreviewFrame = frame; }
            cached = bagPreviews.get(dithering);
        }
        if (cached != null) return cached;
        // A 1x1 print already is the single-tile bag rendering; encoding it a second time would be identical.
        byte[] preview = layout.gridWidth() == 1 && layout.gridHeight() == 1
                ? photo.tiles().getFirst()
                : encoder.bagPreview(canvasProcessor.process(frame.image(), PrintLayout.forMaximumSide(1, frame.composition().aspectRatio())), dithering);
        synchronized (bagPreviews) { if (bagPreviewFrame == frame) bagPreviews.putIfAbsent(dithering, preview); }
        return preview;
    }

    public record Result(MapTileEncoder.EncodedPhoto photo, ArgbImage image, byte[] bagPreview) { }
}
