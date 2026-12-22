package dev.tobyscamera.fabric.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SquareImageProcessorTest {
    @Test
    void cropsTheExactCenterSquare() {
        ArgbImage source = new ArgbImage(300, 200);
        source.setRGB(50, 0, 0xff00ff00);

        CapturedFrame cropped = new CompositionCropProcessor().process(new CapturedFrame(source, 2));

        assertEquals(200, cropped.image().width());
        assertEquals(200, cropped.image().height());
        assertEquals(0xff00ff00, cropped.image().getRGB(0, 0));
    }

    @Test
    void resizesSquareToTheServerGrid() {
        CameraComposition composition = new CameraComposition(AspectRatio.of(4, 3), 15.0f);
        CapturedFrame frame = new CapturedFrame(new ArgbImage(32, 32), 2, composition);

        CapturedFrame resized = new ResizeToGridProcessor().process(frame);

        assertEquals(256, resized.image().width());
        assertEquals(256, resized.image().height());
        assertEquals(composition, resized.composition());
    }

    @Test
    void cropsAndResizesToTheCapturedFourByThreeComposition() {
        CameraComposition composition = new CameraComposition(AspectRatio.of(4, 3), 0.0f);
        CapturedFrame frame = new CapturedFrame(new ArgbImage(300, 200), 4, composition);

        CapturedFrame cropped = new CompositionCropProcessor().process(frame);
        CapturedFrame resized = new ResizeToGridProcessor().process(cropped);

        assertEquals(267, cropped.image().width());
        assertEquals(200, cropped.image().height());
        assertEquals(512, resized.image().width());
        assertEquals(384, resized.image().height());
    }
}
