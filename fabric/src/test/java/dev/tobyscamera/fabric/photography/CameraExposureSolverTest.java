package dev.tobyscamera.fabric.photography;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CameraExposureSolverTest {
    private final CameraExposureSolver solver = new CameraExposureSolver();

    @Test
    void manualModeDeviatesFromTheMeter() {
        CameraSettings settings = CameraSettings.DEFAULT.withMode(CameraMode.M).withAperture(5.6f)
                .withShutter(1.0f / 125.0f).withIso(100f).withAutoIso(false);
        CameraEffective effective = solver.solve(settings, new CameraMeterReading(3.0f, 0f, 0f, true, 1L), 1080, 70f);
        assertEquals(0.0f, effective.exposureStops(), 0.0001f);
        assertEquals(-3.0f, effective.deviationStops(), 0.0001f);
    }

    @Test
    void aperturePrioritySolvesTheShutterForTheMeter() {
        CameraSettings settings = CameraSettings.DEFAULT.withMode(CameraMode.A).withAperture(2.8f).withIso(100f)
                .withAutoIso(false);
        CameraEffective effective = solver.solve(settings, new CameraMeterReading(0.0f, 0f, 0f, true, 1L), 1080, 70f);
        assertTrue(Math.abs(effective.exposureStops()) < 0.35f);
        assertEquals(2.8f, effective.aperture(), 0.001f);
    }

    @Test
    void shutterPrioritySolvesTheApertureForTheMeter() {
        CameraSettings settings = CameraSettings.DEFAULT.withMode(CameraMode.S).withShutter(1.0f / 60.0f)
                .withIso(100f).withAutoIso(false);
        CameraEffective effective = solver.solve(settings, new CameraMeterReading(2.0f, 0f, 0f, true, 1L), 1080, 70f);
        assertTrue(Math.abs(effective.exposureStops() - 2.0f) < 0.35f);
        assertEquals(1.0f / 60.0f, effective.shutterSeconds(), 0.0001f);
    }

    @Test
    void programModeChoosesAReasonablePair() {
        CameraSettings settings = CameraSettings.DEFAULT.withMode(CameraMode.P).withAutoIso(false);
        CameraEffective effective = solver.solve(settings, new CameraMeterReading(0.0f, 0f, 0f, true, 1L), 1080, 70f);
        assertTrue(effective.aperture() >= 1.4f && effective.aperture() <= 22f);
        assertTrue(effective.shutterSeconds() >= 1.0f / 8000.0f && effective.shutterSeconds() <= 1.0f);
        assertTrue(Math.abs(effective.exposureStops()) < 0.35f);
    }

    @Test
    void autoIsoAdjustsManualExposure() {
        CameraSettings settings = CameraSettings.DEFAULT.withMode(CameraMode.M).withAperture(5.6f)
                .withShutter(1.0f / 125.0f).withAutoIso(true);
        CameraEffective effective = solver.solve(settings, new CameraMeterReading(3.0f, 0f, 0f, true, 1L), 1080, 70f);
        assertTrue(effective.iso() > 100f);
        assertTrue(Math.abs(effective.exposureStops() - 3.0f) < 0.35f);
    }

    @Test
    void missingMeterFallsBackToManualValues() {
        CameraSettings settings = CameraSettings.DEFAULT.withMode(CameraMode.A);
        CameraEffective effective = solver.solve(settings, CameraMeterReading.INVALID, 1080, 70f);
        assertEquals(settings.aperture(), effective.aperture(), 0.001f);
        assertEquals(settings.shutterSeconds(), effective.shutterSeconds(), 0.0001f);
        assertEquals(CameraSettings.DEFAULT.iso(), effective.iso(), 0.001f);
    }
}
