package dev.tobyscamera.fabric.photography;

import java.util.Objects;

/** Persisted client-side camera body and lens settings. */
public record CameraSettings(
        boolean realModeEnabled,
        CameraMode mode,
        float aperture,
        float shutterSeconds,
        float iso,
        float focalLengthMm,
        float focusDistanceM,
        boolean autoIso,
        boolean focusAuto,
        boolean aeLock,
        float evComp,
        float whiteBalanceK,
        float grain,
        float vignette,
        float flashStrength,
        SensorFormat sensorFormat,
        boolean saveLocal,
        String saveDirectory) {

    public static final String DEFAULT_SAVE_DIRECTORY = "screenshots";
    public static final String LEGACY_SAVE_DIRECTORY = "screenshots/tobyscamera";

    public static final CameraSettings DEFAULT = new CameraSettings(
            true,
            CameraMode.P,
            5.6f,
            1.0f / 125.0f,
            100f,
            50f,
            10f,
            false,
            true,
            false,
            0f,
            6500f,
            0.08f,
            0.12f,
            1.5f,
            SensorFormat.FULL_FRAME,
            true,
            DEFAULT_SAVE_DIRECTORY);

    public CameraSettings {
        mode = mode == null ? CameraMode.P : mode;
        aperture = CameraLadders.snapAperture(aperture);
        shutterSeconds = CameraLadders.snapShutter(shutterSeconds);
        iso = CameraLadders.snapIso(iso);
        focalLengthMm = Math.clamp(focalLengthMm, CameraLadders.MIN_FOCAL, CameraLadders.MAX_FOCAL);
        focusDistanceM = focusDistanceM >= CameraLadders.INFINITY_FOCUS * 0.5f
                ? CameraLadders.INFINITY_FOCUS
                : Math.clamp(focusDistanceM, CameraLadders.MIN_FOCUS, CameraLadders.INFINITY_FOCUS);
        evComp = Math.clamp(evComp, CameraLadders.MIN_EV, CameraLadders.MAX_EV);
        whiteBalanceK = Math.clamp(whiteBalanceK, CameraLadders.MIN_WHITE_BALANCE, CameraLadders.MAX_WHITE_BALANCE);
        grain = Math.clamp(grain, 0f, 1f);
        vignette = Math.clamp(vignette, 0f, 1f);
        flashStrength = Math.clamp(flashStrength, 0f, 4f);
        sensorFormat = Objects.requireNonNullElse(sensorFormat, SensorFormat.FULL_FRAME);
        saveDirectory = Objects.requireNonNullElse(saveDirectory, DEFAULT_SAVE_DIRECTORY).trim();
        if (saveDirectory.isEmpty()) saveDirectory = DEFAULT_SAVE_DIRECTORY;
    }

    public CameraSettings withRealMode(boolean value) {
        return copy(value, mode, aperture, shutterSeconds, iso, focalLengthMm, focusDistanceM, autoIso, focusAuto,
                aeLock, evComp, whiteBalanceK, grain, vignette, flashStrength, sensorFormat, saveLocal, saveDirectory);
    }

    public CameraSettings withMode(CameraMode value) {
        return copy(realModeEnabled, value, aperture, shutterSeconds, iso, focalLengthMm, focusDistanceM, autoIso,
                focusAuto, aeLock, evComp, whiteBalanceK, grain, vignette, flashStrength, sensorFormat, saveLocal, saveDirectory);
    }

    public CameraSettings withAperture(float value) {
        return copy(realModeEnabled, mode, value, shutterSeconds, iso, focalLengthMm, focusDistanceM, autoIso,
                focusAuto, aeLock, evComp, whiteBalanceK, grain, vignette, flashStrength, sensorFormat, saveLocal, saveDirectory);
    }

    public CameraSettings withShutter(float value) {
        return copy(realModeEnabled, mode, aperture, value, iso, focalLengthMm, focusDistanceM, autoIso,
                focusAuto, aeLock, evComp, whiteBalanceK, grain, vignette, flashStrength, sensorFormat, saveLocal, saveDirectory);
    }

    public CameraSettings withIso(float value) {
        return copy(realModeEnabled, mode, aperture, shutterSeconds, value, focalLengthMm, focusDistanceM, autoIso,
                focusAuto, aeLock, evComp, whiteBalanceK, grain, vignette, flashStrength, sensorFormat, saveLocal, saveDirectory);
    }

    public CameraSettings withFocalLength(float value) {
        // The camera UI exposes whole-millimetre focal lengths.
        float quantized = Math.clamp((float) Math.round(value), CameraLadders.MIN_FOCAL,
                CameraLadders.MAX_FOCAL);
        return copy(realModeEnabled, mode, aperture, shutterSeconds, iso, quantized, focusDistanceM, autoIso, focusAuto,
                aeLock, evComp, whiteBalanceK, grain, vignette, flashStrength, sensorFormat, saveLocal, saveDirectory);
    }

    public CameraSettings withFocus(float value) {
        return copy(realModeEnabled, mode, aperture, shutterSeconds, iso, focalLengthMm, value, autoIso, false,
                aeLock, evComp, whiteBalanceK, grain, vignette, flashStrength, sensorFormat, saveLocal, saveDirectory);
    }

    public CameraSettings withFocusDistance(float value) {
        return copy(realModeEnabled, mode, aperture, shutterSeconds, iso, focalLengthMm, value, autoIso,
                focusAuto, aeLock, evComp, whiteBalanceK, grain, vignette, flashStrength, sensorFormat, saveLocal, saveDirectory);
    }

    public CameraSettings withFocusAuto(boolean value) {
        return copy(realModeEnabled, mode, aperture, shutterSeconds, iso, focalLengthMm, focusDistanceM, autoIso,
                value, aeLock, evComp, whiteBalanceK, grain, vignette, flashStrength, sensorFormat, saveLocal, saveDirectory);
    }

    public CameraSettings withAutoIso(boolean value) {
        return copy(realModeEnabled, mode, aperture, shutterSeconds, iso, focalLengthMm, focusDistanceM, value,
                focusAuto, aeLock, evComp, whiteBalanceK, grain, vignette, flashStrength, sensorFormat, saveLocal, saveDirectory);
    }

    public CameraSettings withAeLock(boolean value) {
        return copy(realModeEnabled, mode, aperture, shutterSeconds, iso, focalLengthMm, focusDistanceM, autoIso,
                focusAuto, value, evComp, whiteBalanceK, grain, vignette, flashStrength, sensorFormat, saveLocal, saveDirectory);
    }

    public CameraSettings withEvComp(float value) {
        return copy(realModeEnabled, mode, aperture, shutterSeconds, iso, focalLengthMm, focusDistanceM, autoIso,
                focusAuto, aeLock, value, whiteBalanceK, grain, vignette, flashStrength, sensorFormat, saveLocal, saveDirectory);
    }

    public CameraSettings withWhiteBalance(float value) {
        float quantized = Math.clamp((float) (Math.round(value / 100.0f) * 100),
                CameraLadders.MIN_WHITE_BALANCE, CameraLadders.MAX_WHITE_BALANCE);
        return copy(realModeEnabled, mode, aperture, shutterSeconds, iso, focalLengthMm, focusDistanceM, autoIso,
                focusAuto, aeLock, evComp, quantized, grain, vignette, flashStrength, sensorFormat, saveLocal, saveDirectory);
    }

    public CameraSettings withGrain(float value) {
        return copy(realModeEnabled, mode, aperture, shutterSeconds, iso, focalLengthMm, focusDistanceM, autoIso,
                focusAuto, aeLock, evComp, whiteBalanceK, value, vignette, flashStrength, sensorFormat, saveLocal, saveDirectory);
    }

    public CameraSettings withVignette(float value) {
        return copy(realModeEnabled, mode, aperture, shutterSeconds, iso, focalLengthMm, focusDistanceM, autoIso,
                focusAuto, aeLock, evComp, whiteBalanceK, grain, value, flashStrength, sensorFormat, saveLocal, saveDirectory);
    }

    public CameraSettings withSensorFormat(SensorFormat value) {
        return copy(realModeEnabled, mode, aperture, shutterSeconds, iso, focalLengthMm, focusDistanceM, autoIso,
                focusAuto, aeLock, evComp, whiteBalanceK, grain, vignette, flashStrength, value, saveLocal, saveDirectory);
    }

    public CameraSettings withSaveLocal(boolean value) {
        return copy(realModeEnabled, mode, aperture, shutterSeconds, iso, focalLengthMm, focusDistanceM, autoIso,
                focusAuto, aeLock, evComp, whiteBalanceK, grain, vignette, flashStrength, sensorFormat, value, saveDirectory);
    }

    public CameraSettings withFlashStrength(float value) {
        return copy(realModeEnabled, mode, aperture, shutterSeconds, iso, focalLengthMm, focusDistanceM, autoIso,
                focusAuto, aeLock, evComp, whiteBalanceK, grain, vignette, value, sensorFormat, saveLocal, saveDirectory);
    }

    private static CameraSettings copy(
            boolean realModeEnabled, CameraMode mode, float aperture, float shutterSeconds, float iso,
            float focalLengthMm, float focusDistanceM, boolean autoIso, boolean focusAuto, boolean aeLock,
            float evComp, float whiteBalanceK, float grain, float vignette, float flashStrength, SensorFormat sensorFormat,
            boolean saveLocal, String saveDirectory) {
        return new CameraSettings(realModeEnabled, mode, aperture, shutterSeconds, iso, focalLengthMm, focusDistanceM,
                autoIso, focusAuto, aeLock, evComp, whiteBalanceK, grain, vignette, flashStrength, sensorFormat, saveLocal, saveDirectory);
    }
}
