package dev.tobyscamera.fabric.photography;

/** Values actually sent to the shader pack and shown by the HUD. */
public record CameraEffective(
        CameraMode mode,
        float aperture,
        float shutterSeconds,
        float iso,
        float focalLengthMm,
        float focusDistanceM,
        float exposureStops,
        float evComp,
        float meteredStops,
        float deviationStops,
        boolean meterAvailable,
        boolean autoIso,
        boolean aeLock,
        boolean focusAuto,
        float whiteBalanceK,
        float grain,
        float vignette,
        float dofNearM,
        float dofFarM,
        float cocPixels,
        float zoom) {

    public static CameraEffective neutral() {
        CameraSettings defaults = CameraSettings.DEFAULT;
        return new CameraEffective(CameraMode.P, defaults.aperture(), defaults.shutterSeconds(), defaults.iso(),
                defaults.focalLengthMm(), CameraLadders.INFINITY_FOCUS, 0.0f, 0.0f, 0.0f, 0.0f, false,
                defaults.autoIso(), false, defaults.focusAuto(), defaults.whiteBalanceK(), defaults.grain(),
                defaults.vignette(), 0.0f, Float.POSITIVE_INFINITY, 0.0f, 1.0f);
    }

    public String settingsLabel() {
        return String.format(java.util.Locale.ROOT, "%s  %s  %s  %s  %s",
                mode.label(),
                CameraLadders.apertureLabel(aperture),
                CameraLadders.shutterLabel(shutterSeconds),
                CameraLadders.isoLabel(iso),
                CameraLadders.focalLabel(focalLengthMm));
    }

    public String focusLabel() {
        String focus = CameraLadders.focusLabel(focusDistanceM);
        String near = CameraLadders.focusLabel(dofNearM);
        String far = dofFarM == Float.POSITIVE_INFINITY ? "∞" : CameraLadders.focusLabel(dofFarM);
        return String.format(java.util.Locale.ROOT, "FOCUS %s  DOF %s-%s", focus, near, far);
    }

    public String exposureLabel() {
        if (!meterAvailable) {
            return String.format(java.util.Locale.ROOT, "%s  EV --", CameraLadders.evLabel(exposureStops));
        }
        float deviation = Float.isFinite(deviationStops) ? deviationStops : 0.0f;
        String sign = deviation > 0.0001f ? "+" : "";
        return String.format(java.util.Locale.ROOT, "%s  METER %s%.1f EV", CameraLadders.evLabel(exposureStops), sign, deviation);
    }
}
