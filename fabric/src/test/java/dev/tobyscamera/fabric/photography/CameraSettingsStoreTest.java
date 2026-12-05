package dev.tobyscamera.fabric.photography;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CameraSettingsStoreTest {
    @TempDir
    Path directory;

    @Test
    void roundTripsCameraSettings() throws Exception {
        CameraSettingsStore store = new CameraSettingsStore(directory.resolve("camera.properties"));
        CameraSettings settings = CameraSettings.DEFAULT.withMode(CameraMode.A).withAperture(2.8f)
                .withShutter(1.0f / 250.0f).withIso(400f).withFocalLength(85f).withFocus(4.2f)
                .withWhiteBalance(4200f).withGrain(0.2f).withVignette(0.3f).withSaveLocal(false);
        store.save(settings);
        CameraSettings loaded = store.load();
        assertEquals(settings.mode(), loaded.mode());
        assertEquals(settings.aperture(), loaded.aperture(), 0.0001f);
        assertEquals(settings.shutterSeconds(), loaded.shutterSeconds(), 1e-6f);
        assertEquals(settings.iso(), loaded.iso(), 0.0001f);
        assertEquals(settings.whiteBalanceK(), loaded.whiteBalanceK(), 0.0001f);
        assertEquals(settings.saveLocal(), loaded.saveLocal());
    }

    @Test
    void malformedFileFallsBackToDefaults() throws Exception {
        Path file = directory.resolve("camera.properties");
        Files.writeString(file, "mode=NOPE\naperture=not-a-number\n");
        CameraSettings loaded = new CameraSettingsStore(file).load();
        assertEquals(CameraSettings.DEFAULT.mode(), loaded.mode());
    }
}
