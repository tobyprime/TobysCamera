package dev.tobyscamera.fabric.photography;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Small dependency-free store for the photographic camera settings. */
public final class CameraSettingsStore {
    private static final Logger LOGGER = LoggerFactory.getLogger("TobysCamera/CameraSettingsStore");
    private final Path file;

    public CameraSettingsStore(Path file) {
        this.file = file;
    }

    public CameraSettings load() {
        if (!Files.isRegularFile(file)) return CameraSettings.DEFAULT;
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(file)) {
            properties.load(input);
            CameraMode mode;
            try {
                mode = CameraMode.valueOf(properties.getProperty("mode", CameraMode.P.name()));
            } catch (IllegalArgumentException exception) {
                LOGGER.warn("Ignoring unknown camera mode '{}' in {}; using program auto",
                        properties.getProperty("mode"), file);
                mode = CameraMode.P;
            }
            return new CameraSettings(
                    Boolean.parseBoolean(properties.getProperty("real_mode", "true")),
                    mode,
                    parseFloat(properties, "aperture", CameraSettings.DEFAULT.aperture()),
                    parseFloat(properties, "shutter", CameraSettings.DEFAULT.shutterSeconds()),
                    parseFloat(properties, "iso", CameraSettings.DEFAULT.iso()),
                    parseFloat(properties, "focal", CameraSettings.DEFAULT.focalLengthMm()),
                    parseFloat(properties, "focus", CameraSettings.DEFAULT.focusDistanceM()),
                    Boolean.parseBoolean(properties.getProperty("auto_iso", "false")),
                    Boolean.parseBoolean(properties.getProperty("focus_auto", "true")),
                    Boolean.parseBoolean(properties.getProperty("ae_lock", "false")),
                    parseFloat(properties, "ev_comp", CameraSettings.DEFAULT.evComp()),
                    parseFloat(properties, "white_balance", CameraSettings.DEFAULT.whiteBalanceK()),
                    parseFloat(properties, "grain", CameraSettings.DEFAULT.grain()),
                    parseFloat(properties, "vignette", CameraSettings.DEFAULT.vignette()),
                    parseFloat(properties, "flash_strength", CameraSettings.DEFAULT.flashStrength()),
                    SensorFormat.fromId(properties.getProperty("sensor", "full_frame")),
                    Boolean.parseBoolean(properties.getProperty("save_local", "true")),
                    migrateSaveDirectory(properties.getProperty("save_directory", CameraSettings.DEFAULT_SAVE_DIRECTORY)));
        } catch (IOException | IllegalArgumentException | NullPointerException exception) {
            LOGGER.warn("Could not load camera settings from {}; using defaults", file, exception);
            return CameraSettings.DEFAULT;
        }
    }

    public void save(CameraSettings settings) throws IOException {
        Properties properties = new Properties();
        properties.setProperty("real_mode", Boolean.toString(settings.realModeEnabled()));
        properties.setProperty("mode", settings.mode().name());
        properties.setProperty("aperture", Float.toString(settings.aperture()));
        properties.setProperty("shutter", Float.toString(settings.shutterSeconds()));
        properties.setProperty("iso", Float.toString(settings.iso()));
        properties.setProperty("focal", Float.toString(settings.focalLengthMm()));
        properties.setProperty("focus", Float.toString(settings.focusDistanceM()));
        properties.setProperty("auto_iso", Boolean.toString(settings.autoIso()));
        properties.setProperty("focus_auto", Boolean.toString(settings.focusAuto()));
        properties.setProperty("ae_lock", Boolean.toString(settings.aeLock()));
        properties.setProperty("ev_comp", Float.toString(settings.evComp()));
        properties.setProperty("white_balance", Float.toString(settings.whiteBalanceK()));
        properties.setProperty("grain", Float.toString(settings.grain()));
        properties.setProperty("vignette", Float.toString(settings.vignette()));
        properties.setProperty("flash_strength", Float.toString(settings.flashStrength()));
        properties.setProperty("sensor", settings.sensorFormat().id());
        properties.setProperty("save_local", Boolean.toString(settings.saveLocal()));
        properties.setProperty("save_directory", settings.saveDirectory());
        Path parent = file.getParent();
        if (parent != null) Files.createDirectories(parent);
        try (OutputStream output = Files.newOutputStream(file)) {
            properties.store(output, String.format(Locale.ROOT, "TobysCamera photographic settings"));
        }
    }


    private static String migrateSaveDirectory(String directory) {
        if (directory == null || directory.isBlank()) return CameraSettings.DEFAULT_SAVE_DIRECTORY;
        String normalized = directory.trim().replace('\\', '/');
        while (normalized.endsWith("/")) normalized = normalized.substring(0, normalized.length() - 1);
        return normalized.equals(CameraSettings.LEGACY_SAVE_DIRECTORY)
                ? CameraSettings.DEFAULT_SAVE_DIRECTORY : directory;
    }

    private static float parseFloat(Properties properties, String key, float fallback) {
        String raw = properties.getProperty(key);
        if (raw == null) return fallback;
        try {
            return Float.parseFloat(raw);
        } catch (NumberFormatException exception) {
            LOGGER.warn("Ignoring invalid camera setting {}='{}'; using {}", key, raw, fallback);
            return fallback;
        }
    }
}
