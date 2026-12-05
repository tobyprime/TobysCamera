package dev.tobyscamera.fabric.photography;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Writes the developed PNG directly into the screenshots directory with camera metadata. */
public final class LocalPhotoWriter {
    private static final Logger LOGGER = LoggerFactory.getLogger("TobysCamera/LocalPhotoWriter");
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss", Locale.ROOT);

    public Optional<Path> save(BufferedImage image, CameraSnapshot snapshot, Path gameDirectory) {
        if (image == null || snapshot == null) return Optional.empty();
        if (!snapshot.settings().saveLocal()) return Optional.empty();
        Path root = resolveRoot(snapshot.settings().saveDirectory(), gameDirectory);
        return saveTo(image, snapshot, root, uniqueBaseName(root, snapshot));
    }

    /** Writes a PNG with the usual extended metadata to an explicit directory/name. */
    public Optional<Path> saveTo(BufferedImage image, CameraSnapshot snapshot, Path directory, String baseName) {
        if (image == null || snapshot == null || directory == null || baseName == null) {
            return Optional.empty();
        }
        Path pngTemp = null;
        Path annotatedTemp = null;
        try {
            Files.createDirectories(directory);
            Path png = directory.resolve(baseName + ".png");
            pngTemp = directory.resolve(baseName + ".png.raw.tmp");
            annotatedTemp = directory.resolve(baseName + ".png.annotated.tmp");
            if (!ImageIO.write(image, "png", pngTemp.toFile())) {
                throw new IOException("No PNG writer is available");
            }
            byte[] pngBytes = Files.readAllBytes(pngTemp);
            Files.write(annotatedTemp, PngMetadata.withText(pngBytes,
                    metadata(snapshot, image.getWidth(), image.getHeight())));
            moveAtomically(annotatedTemp, png);
            return Optional.of(png);
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Could not save TobysCamera test photo", exception);
            return Optional.empty();
        } finally {
            deleteQuietly(pngTemp);
            deleteQuietly(annotatedTemp);
        }
    }

    private static Path resolveRoot(String configured, Path gameDirectory) {
        Path root = Path.of(configured.trim());
        return root.isAbsolute() ? root : gameDirectory.resolve(root);
    }

    private static String uniqueBaseName(Path root, CameraSnapshot snapshot) {
        String world = sanitize(snapshot.world().isEmpty() ? "unknown" : snapshot.world());
        String base = String.format(Locale.ROOT, "%s_%s_%d_%d_%d",
                snapshot.capturedAt().atZone(ZoneId.systemDefault()).format(FILE_TIME),
                world,
                (int) Math.floor(snapshot.x()),
                (int) Math.floor(snapshot.y()),
                (int) Math.floor(snapshot.z()));
        String candidate = base;
        for (int index = 2; Files.exists(root.resolve(candidate + ".png")); index++) {
            candidate = base + "_" + index;
        }
        return candidate;
    }

    private static String sanitize(String value) {
        String sanitized = value.replaceAll("[^A-Za-z0-9._-]+", "_");
        if (sanitized.length() > 64) sanitized = sanitized.substring(0, 64);
        return sanitized.isEmpty() ? "unknown" : sanitized;
    }

    private static void moveAtomically(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException exception) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteQuietly(Path path) {
        if (path == null) return;
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // Best effort cleanup of temporary files.
        }
    }

    private static Map<String, String> metadata(CameraSnapshot snapshot, int width, int height) {
        CameraEffective effective = snapshot.effective();
        CameraMeterReading meter = snapshot.meter();
        SensorFormat sensor = snapshot.settings().sensorFormat();
        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put("Software", "Toby's Camera");
        metadata.put("tobyscamera:format", "tobyscamera-photo/v1");
        metadata.put("tobyscamera:captured_at", snapshot.capturedAt().toString());
        metadata.put("tobyscamera:world", snapshot.world());
        metadata.put("tobyscamera:x", number(snapshot.x()));
        metadata.put("tobyscamera:y", number(snapshot.y()));
        metadata.put("tobyscamera:z", number(snapshot.z()));
        metadata.put("tobyscamera:image_width", Integer.toString(width));
        metadata.put("tobyscamera:image_height", Integer.toString(height));
        metadata.put("tobyscamera:real_mode", Boolean.toString(snapshot.realMode()));
        metadata.put("tobyscamera:mode", effective.mode().name());
        metadata.put("tobyscamera:aperture_fstop", number(effective.aperture()));
        metadata.put("tobyscamera:shutter_seconds", number(effective.shutterSeconds()));
        metadata.put("tobyscamera:iso", number(effective.iso()));
        metadata.put("tobyscamera:focal_length_mm", number(effective.focalLengthMm()));
        metadata.put("tobyscamera:focus_distance_m", distance(effective.focusDistanceM()));
        metadata.put("tobyscamera:sensor_format", sensor.id());
        metadata.put("tobyscamera:sensor_width_mm", number(sensor.widthMm()));
        metadata.put("tobyscamera:sensor_height_mm", number(sensor.heightMm()));
        metadata.put("tobyscamera:coc_limit_mm", number(sensor.cocLimitMm()));
        metadata.put("tobyscamera:exposure_stops", number(effective.exposureStops()));
        metadata.put("tobyscamera:ev_compensation", number(effective.evComp()));
        metadata.put("tobyscamera:metered_stops", meter.usable() ? number(effective.meteredStops()) : "null");
        metadata.put("tobyscamera:deviation_stops", Float.isFinite(effective.deviationStops())
                ? number(effective.deviationStops()) : "null");
        metadata.put("tobyscamera:meter_available", Boolean.toString(effective.meterAvailable()));
        metadata.put("tobyscamera:white_balance_k", number(effective.whiteBalanceK()));
        metadata.put("tobyscamera:grain", number(effective.grain()));
        metadata.put("tobyscamera:vignette", number(effective.vignette()));
        metadata.put("tobyscamera:dof_near_m", number(effective.dofNearM()));
        metadata.put("tobyscamera:dof_far_m", distance(effective.dofFarM()));
        metadata.put("tobyscamera:dof_coc_px", number(effective.cocPixels()));
        metadata.put("tobyscamera:pack_name", snapshot.packName());
        return metadata;
    }

    private static String distance(float value) {
        if (!Float.isFinite(value) || value >= CameraLadders.INFINITY_FOCUS * 0.5f) return "null";
        return number(value);
    }

    private static String number(float value) {
        if (!Float.isFinite(value)) return "null";
        return String.format(Locale.ROOT, "%.4f", value);
    }

    private static String number(double value) {
        if (!Double.isFinite(value)) return "null";
        return String.format(Locale.ROOT, "%.4f", value);
    }
}
