package dev.tobyscamera.fabric.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PrintLayoutTest {
    @Test
    void selectsFourByTwoMapsForSixteenByNineAtFourX() {
        PrintLayout layout = PrintLayout.forMaximumSide(4, AspectRatio.of(16, 9));

        assertEquals(4, layout.gridWidth());
        assertEquals(2, layout.gridHeight());
    }

    @Test
    void selectsFourByThreeMapsForThreeByTwoAtFourX() {
        PrintLayout layout = PrintLayout.forMaximumSide(4, AspectRatio.of(3, 2));

        assertEquals(4, layout.gridWidth());
        assertEquals(3, layout.gridHeight());
    }

    @Test
    void parsesCustomAspectRatio() {
        assertEquals(2.5, AspectRatio.parse("5:2").value());
    }

    @Test
    void containsSquarePhotoOnTransparentCanvasWithoutCropping() {
        ArgbImage source = new ArgbImage(4, 4);
        for (int y = 0; y < 4; y++) for (int x = 0; x < 4; x++) source.setRGB(x, y, 0xffff0000);

        ArgbImage result = new PrintCanvasProcessor().process(source, PrintLayout.forMaximumSide(4, AspectRatio.of(16, 9)));

        assertEquals(512, result.width());
        assertEquals(256, result.height());
        assertEquals(0x00000000, result.getRGB(0, 0));
        assertEquals(0xffff0000, result.getRGB(128, 0));
    }

    @Test
    void keepsPortraitCompositionInsideOneSquareMapWithTransparentSideBars() {
        ArgbImage source = new ArgbImage(4, 4);
        for (int y = 0; y < 4; y++) for (int x = 0; x < 4; x++) source.setRGB(x, y, 0xffff0000);

        ArgbImage result = new PrintCanvasProcessor().process(source, PrintLayout.forMaximumSide(1, AspectRatio.of(2, 3)));

        assertEquals(128, result.width());
        assertEquals(128, result.height());
        assertEquals(0x00000000, result.getRGB(0, 64));
        assertEquals(0xffff0000, result.getRGB(64, 64));
    }
}
