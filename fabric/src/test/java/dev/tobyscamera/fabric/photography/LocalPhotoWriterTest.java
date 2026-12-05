package dev.tobyscamera.fabric.photography;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalPhotoWriterTest {
    @TempDir
    Path directory;

    @Test
    void writesFlatPngInScreenshotsWithMetadataAndOptionalJson() throws Exception {
        CameraSettings settings = CameraSettings.DEFAULT.withFocus(12f);
        CameraEffective effective = new CameraEffective(CameraMode.M, 2.8f, 1f / 125f, 400f, 50f, 12f,
                1.2f, 0f, 1.2f, 0f, true, false, false, false, 5600f, 0.1f, 0.15f,
                8.1f, 22f, 12f, 2f);
        CameraSnapshot snapshot = new CameraSnapshot(settings, effective,
                new CameraMeterReading(1.2f, -3.2f, 12f, true, 1L),
                "minecraft:overworld", 12.5, 64, -3.2, Instant.parse("2026-11-28T06:32:05Z"),
                "TobysRealCamera", true);
        BufferedImage image = new BufferedImage(64, 48, BufferedImage.TYPE_INT_ARGB);

        Path png = new LocalPhotoWriter().save(image, snapshot, directory).orElseThrow();
        assertTrue(png.startsWith(directory.resolve("screenshots")));
        assertTrue(Files.isRegularFile(png));
        assertTrue(png.getFileName().toString().endsWith(".png"));

        String pngBytes = new String(Files.readAllBytes(png), StandardCharsets.ISO_8859_1);
        assertTrue(pngBytes.contains("iTXt"));
        assertTrue(pngBytes.contains("tobyscamera:aperture_fstop"));
        assertTrue(pngBytes.contains("tobyscamera:sensor_format"));

        String jsonName = png.getFileName().toString().replace(".png", ".json");
        assertFalse(Files.exists(png.resolveSibling(jsonName)));
    }
}
