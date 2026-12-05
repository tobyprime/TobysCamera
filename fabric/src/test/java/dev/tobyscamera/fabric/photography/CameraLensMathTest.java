package dev.tobyscamera.fabric.photography;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CameraLensMathTest {
    @Test
    void baselineSettingsProduceZeroExposureStops() {
        assertEquals(0.0f, CameraLensMath.exposureStops(5.6f, 1.0f / 125.0f, 100.0f), 0.0001f);
    }

    @Test
    void stopsMoveInTheExpectedDirection() {
        float longerShutter = CameraLensMath.exposureStops(5.6f, 1.0f / 60.0f, 100.0f);
        float widerAperture = CameraLensMath.exposureStops(2.8f, 1.0f / 125.0f, 100.0f);
        float higherIso = CameraLensMath.exposureStops(5.6f, 1.0f / 125.0f, 400.0f);
        assertTrue(longerShutter > 0.0f);
        assertTrue(widerAperture > 0.0f);
        assertTrue(higherIso > 0.0f);
    }

    @Test
    void focalLengthMapsToFullFrameVerticalFieldOfView() {
        assertEquals(46.40f, CameraLensMath.verticalFovForFocal(28f), 0.05f);
        assertEquals(26.99f, CameraLensMath.verticalFovForFocal(50f), 0.05f);
        assertEquals(6.87f, CameraLensMath.verticalFovForFocal(200f), 0.05f);
    }

    @Test
    void zoomIsOneAtTheSameFieldOfView() {
        assertEquals(1.0f, CameraLensMath.zoomForFocal(50f, CameraLensMath.verticalFovForFocal(50f)), 0.001f);
        assertTrue(CameraLensMath.zoomForFocal(200f, 70f) > 10.0f);
    }

    @Test
    void circleOfConfusionIsZeroAtFocusAndGrowsAwayFromIt() {
        assertEquals(0.0f, CameraLensMath.circleOfConfusionMm(50f, 2.8f, 5f, 5f), 0.0001f);
        assertTrue(CameraLensMath.circleOfConfusionMm(50f, 2.8f, 5f, 10f) > 0.0f);
        assertTrue(CameraLensMath.circleOfConfusionMm(50f, 2.8f, 5f, 10f)
                > CameraLensMath.circleOfConfusionMm(50f, 11f, 5f, 10f));
    }

    @Test
    void depthOfFieldRangeWidensWhenStoppedDown() {
        float[] wide = CameraLensMath.depthOfFieldRange(50f, 2.8f, 5f);
        float[] narrow = CameraLensMath.depthOfFieldRange(50f, 11f, 5f);
        assertTrue(narrow[0] < wide[0]);
        assertTrue(narrow[1] > wide[1]);
    }
}
