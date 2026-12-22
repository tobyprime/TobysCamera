package dev.tobyscamera.fabric.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ImageResamplerTest {
    @Test
    void downscalingAveragesTheWholeAreaInsteadOfSamplingFourPixels() {
        ArgbImage checker = new ArgbImage(8, 8);
        for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) checker.setRGB(x, y, (x + y) % 2 == 0 ? 0xffffffff : 0xff000000);

        ArgbImage single = ImageResampler.resample(checker, 1, 1);

        assertEquals(0xff808080, single.getRGB(0, 0));
    }

    @Test
    void integerDownscaleIsAnExactBoxAverage() {
        ArgbImage source = new ArgbImage(4, 2);
        int[] reds = {0, 100, 200, 40, 10, 30, 60, 80};
        for (int index = 0; index < reds.length; index++) source.setRGB(index % 4, index / 4, 0xff000000 | reds[index] << 16);

        ArgbImage half = ImageResampler.resample(source, 2, 1);

        assertEquals(0xff000000 | 35 << 16, half.getRGB(0, 0));   // (0 + 100 + 10 + 30) / 4
        assertEquals(0xff000000 | 95 << 16, half.getRGB(1, 0));   // (200 + 40 + 60 + 80) / 4
    }

    @Test
    void fractionalDownscaleWeighsPartiallyCoveredPixels() {
        ArgbImage source = new ArgbImage(3, 1);
        source.setRGB(0, 0, 0xff000000);
        source.setRGB(1, 0, 0xff000000 | 90 << 16);
        source.setRGB(2, 0, 0xff000000 | 180 << 16);

        ArgbImage resized = ImageResampler.resample(source, 2, 1);

        assertEquals(30, (resized.getRGB(0, 0) >>> 16) & 0xff);  // 2/3 * 0 + 1/3 * 90
        assertEquals(150, (resized.getRGB(1, 0) >>> 16) & 0xff); // 1/3 * 90 + 2/3 * 180
    }

    @Test
    void uniformImagesStayUniformWhenUpscaled() {
        ArgbImage source = new ArgbImage(3, 2);
        for (int y = 0; y < 2; y++) for (int x = 0; x < 3; x++) source.setRGB(x, y, 0xff336699);

        ArgbImage resized = ImageResampler.resample(source, 7, 5);

        for (int y = 0; y < 5; y++) for (int x = 0; x < 7; x++) assertEquals(0xff336699, resized.getRGB(x, y));
    }

    @Test
    void readsEverySourcePixelOfTheCropExactlyOnce() {
        CountingSource source = new CountingSource(64, 48);

        ImageResampler.resample(source, 8, 4, 48, 40, 12, 10);

        assertEquals(48 * 40, source.reads);
        assertEquals(0, source.outside);
    }

    @Test
    void rejectsRectanglesOutsideTheSource() {
        assertThrows(IllegalArgumentException.class, () -> ImageResampler.resample(new ArgbImage(4, 4), 2, 2, 4, 4, 1, 1));
    }

    @Test
    void captureProcessingCropsAndResizesInOnePassLikeTheTwoStepPipeline() {
        ArgbImage capture = new ArgbImage(300, 200);
        for (int y = 0; y < 200; y++) for (int x = 0; x < 300; x++) capture.setRGB(x, y, 0xff000000 | (x * 255 / 299) << 16 | (y * 255 / 199) << 8);
        CameraComposition composition = new CameraComposition(AspectRatio.of(4, 3), 0.0f);

        CapturedFrame direct = CaptureFrameProcessor.process(capture, 4, composition);
        CapturedFrame twoStep = new ResizeToGridProcessor().process(new CompositionCropProcessor().process(new CapturedFrame(capture, 4, composition)));

        assertEquals(512, direct.image().width());
        assertEquals(384, direct.image().height());
        for (int y = 0; y < 384; y += 17) for (int x = 0; x < 512; x += 13) assertEquals(twoStep.image().getRGB(x, y), direct.image().getRGB(x, y));
        assertEquals(composition, direct.composition());
    }

    private static final class CountingSource implements ImageResampler.PixelSource {
        private final int width, height;
        private int reads, outside;

        CountingSource(int width, int height) { this.width = width; this.height = height; }
        @Override public int width() { return width; }
        @Override public int height() { return height; }
        @Override public int argb(int x, int y) {
            reads++;
            if (x < 8 || x >= 56 || y < 4 || y >= 44) outside++;
            return 0xff000000 | x << 8 | y;
        }
    }
}
