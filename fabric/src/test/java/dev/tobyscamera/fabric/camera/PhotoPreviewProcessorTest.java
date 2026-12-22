package dev.tobyscamera.fabric.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import org.junit.jupiter.api.Test;

class PhotoPreviewProcessorTest {
    @Test
    void preparesTheExactMapPalettePreviewAndTilesAwayFromTheScreen() {
        ArgbImage image = new ArgbImage(256, 256);
        image.setRGB(20, 20, 0xffff4000);
        CapturedFrame frame = new CapturedFrame(image, 2);

        PhotoPreviewProcessor.Result result = new PhotoPreviewProcessor().process(frame, 2, MapTileEncoder.DitheringMode.FLOYD_STEINBERG);

        assertEquals(4, result.photo().tiles().size());
        assertEquals(256, result.image().width());
        assertEquals(256, result.image().height());
    }

    @Test
    void producesTheSameUndistortedThreeByTwoBagPreviewAtEveryPrintSize() {
        ArgbImage image = new ArgbImage(300, 200);
        for (int y = 0; y < image.height(); y++) for (int x = 0; x < image.width(); x++) {
            int shade = (x * 255 / (image.width() - 1) + y * 255 / (image.height() - 1)) / 2;
            image.setRGB(x, y, 0xff000000 | shade << 16 | shade << 8 | shade);
        }
        CapturedFrame frame = new CapturedFrame(image, 3, new CameraComposition(new AspectRatio(3, 2), 0.0f));
        MapTileEncoder encoder = new MapTileEncoder();
        PhotoPreviewProcessor processor = new PhotoPreviewProcessor();

        PhotoPreviewProcessor.Result twoByTwo = processor.process(frame, 2, MapTileEncoder.DitheringMode.FLOYD_STEINBERG);
        PhotoPreviewProcessor.Result threeByThree = processor.process(frame, 3, MapTileEncoder.DitheringMode.FLOYD_STEINBERG);
        var oneByOneCanvas = new PrintCanvasProcessor().process(image, PrintLayout.forMaximumSide(1, frame.composition().aspectRatio()));
        byte[] expected = encoder.bagPreview(oneByOneCanvas, MapTileEncoder.DitheringMode.FLOYD_STEINBERG);

        assertArrayEquals(expected, twoByTwo.bagPreview());
        assertArrayEquals(expected, threeByThree.bagPreview());
    }

    @Test
    void reusingAProcessorForAnotherFrameDoesNotReuseTheOldBagPreview() {
        ArgbImage black = new ArgbImage(128, 128);
        ArgbImage white = new ArgbImage(128, 128);
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) { black.setRGB(x, y, 0xff000000); white.setRGB(x, y, 0xffffffff); }
        PhotoPreviewProcessor processor = new PhotoPreviewProcessor();

        byte[] first = processor.process(new CapturedFrame(black, 2), 2, MapTileEncoder.DitheringMode.OFF).bagPreview();
        byte[] second = processor.process(new CapturedFrame(white, 2), 2, MapTileEncoder.DitheringMode.OFF).bagPreview();

        org.junit.jupiter.api.Assertions.assertFalse(java.util.Arrays.equals(first, second));
    }

    @Test
    void nonFiniteRollFromASettingsFileIsReset() {
        assertEquals(0.0f, new CameraComposition(AspectRatio.of(1, 1), Float.NaN).rollDegrees());
        assertEquals(0.0f, new CameraComposition(AspectRatio.of(1, 1), Float.POSITIVE_INFINITY).rollDegrees());
    }
}
