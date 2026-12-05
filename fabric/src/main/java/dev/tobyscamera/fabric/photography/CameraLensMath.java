package dev.tobyscamera.fabric.photography;

/** Thin-lens and exposure maths shared by the mod and the tests. */
public final class CameraLensMath {
    public static final float SENSOR_WIDTH_MM = 36.0f;
    public static final float SENSOR_HEIGHT_MM = 24.0f;
    public static final float COC_LIMIT_MM = 0.03f;

    /** log2 of the exposure at f/5.6, 1/125 s, ISO 100. */
    public static final float BASELINE_EXPOSURE_LOG = (float) (Math.log((1.0 / 125.0) / (5.6 * 5.6)) / Math.log(2.0));

    private CameraLensMath() {
    }

    public static float exposureStops(float aperture, float shutterSeconds, float iso, float sensorAreaScale) {
        double apertureValue = Math.max(0.7, aperture);
        double shutterValue = Math.max(1.0 / 8000.0, shutterSeconds);
        double isoValue = Math.max(25.0, iso);
        double base = Math.log((shutterValue * (isoValue / 100.0)) / (apertureValue * apertureValue)) / Math.log(2.0)
                - BASELINE_EXPOSURE_LOG;
        // A smaller sensor collects less total light. At the same ISO/aperture/shutter this reads
        // darker and is then dominated by its (also larger) sensor noise.
        base += Math.log(Math.clamp(sensorAreaScale, 0.05f, 4.0f)) / Math.log(2.0);
        return (float) base;
    }

    public static float exposureStops(float aperture, float shutterSeconds, float iso) {
        return exposureStops(aperture, shutterSeconds, iso, 1.0f);
    }

    public static float sensorExposureOffset(float sensorAreaScale) {
        return (float) (Math.log(Math.clamp(sensorAreaScale, 0.05f, 4.0f)) / Math.log(2.0));
    }

    public static float shutterForExposure(float aperture, float iso, float exposureStops) {
        double apertureValue = Math.max(0.7, aperture);
        double isoValue = Math.max(25.0, iso);
        double target = Math.pow(2.0, exposureStops + BASELINE_EXPOSURE_LOG);
        double shutter = target * apertureValue * apertureValue / (isoValue / 100.0);
        return (float) Math.max(1e-9, shutter);
    }

    public static float apertureForExposure(float shutterSeconds, float iso, float exposureStops) {
        double shutterValue = Math.max(1.0 / 8000.0, shutterSeconds);
        double isoValue = Math.max(25.0, iso);
        double target = Math.pow(2.0, exposureStops + BASELINE_EXPOSURE_LOG);
        return (float) Math.max(1e-9, Math.sqrt((shutterValue * (isoValue / 100.0)) / Math.max(target, 1e-9)));
    }

    public static float isoForExposure(float aperture, float shutterSeconds, float exposureStops) {
        double apertureValue = Math.max(0.7, aperture);
        double shutterValue = Math.max(1.0 / 8000.0, shutterSeconds);
        double target = Math.pow(2.0, exposureStops + BASELINE_EXPOSURE_LOG);
        return (float) Math.max(1e-9, 100.0 * target * apertureValue * apertureValue / shutterValue);
    }

    /** Vertical FOV in degrees for a given sensor height. */
    public static float verticalFovForFocal(float focalLengthMm, float sensorHeightMm) {
        double focal = Math.max(1.0, focalLengthMm);
        double height = Math.max(1.0, sensorHeightMm);
        return (float) Math.toDegrees(2.0 * Math.atan(height / (2.0 * focal)));
    }

    public static float verticalFovForFocal(float focalLengthMm) {
        return verticalFovForFocal(focalLengthMm, SENSOR_HEIGHT_MM);
    }

    /** Zoom scalar compatible with Minecraft's scalar FOV modifier. */
    public static float zoomForFocal(float focalLengthMm, float baseVerticalFovDegrees, float sensorHeightMm) {
        double base = Math.toRadians(Math.clamp(baseVerticalFovDegrees, 1.0f, 179.0f) * 0.5);
        double target = Math.toRadians(Math.clamp(verticalFovForFocal(focalLengthMm, sensorHeightMm), 0.5f, 179.0f) * 0.5);
        double zoom = Math.tan(base) / Math.tan(target);
        if (!Double.isFinite(zoom) || zoom <= 0.0) return 1.0f;
        return (float) Math.clamp(zoom, 0.15, 16.0);
    }

    public static float zoomForFocal(float focalLengthMm, float baseVerticalFovDegrees) {
        return zoomForFocal(focalLengthMm, baseVerticalFovDegrees, SENSOR_HEIGHT_MM);
    }

    /** Circle of confusion diameter on the sensor, in millimetres. */
    public static float circleOfConfusionMm(float focalLengthMm, float aperture, float focusDistanceM, float subjectDistanceM) {
        if (focusDistanceM >= CameraLadders.INFINITY_FOCUS * 0.5f) return 0.0f;
        double focal = Math.max(1.0, focalLengthMm);
        double fNumber = Math.max(0.7, aperture);
        double focus = Math.max(CameraLadders.MIN_FOCUS, focusDistanceM) * 1000.0;
        double subject = Math.max(0.001, subjectDistanceM) * 1000.0;
        if (focus <= focal) return 0.0f;
        double coc = (focal * focal / (fNumber * (focus - focal))) * Math.abs(subject - focus) / subject;
        return (float) Math.max(0.0, coc);
    }

    public static float cocPixels(float cocMm, float imageHeightPixels, float sensorHeightMm) {
        return (float) (0.5 * (cocMm / Math.max(1.0, sensorHeightMm)) * Math.max(1.0, imageHeightPixels));
    }

    public static float cocPixels(float cocMm, float imageHeightPixels) {
        return cocPixels(cocMm, imageHeightPixels, SENSOR_HEIGHT_MM);
    }

    public static float hyperfocalMetres(float focalLengthMm, float aperture, float cocLimitMm) {
        double focal = Math.max(1.0, focalLengthMm);
        double fNumber = Math.max(0.7, aperture);
        return (float) ((focal * focal / (fNumber * Math.max(cocLimitMm, 0.001f)) + focal) / 1000.0);
    }

    public static float hyperfocalMetres(float focalLengthMm, float aperture) {
        return hyperfocalMetres(focalLengthMm, aperture, COC_LIMIT_MM);
    }

    /** Returns [nearMetres, farMetres]; far is Float.POSITIVE_INFINITY when unbounded. */
    public static float[] depthOfFieldRange(float focalLengthMm, float aperture, float focusDistanceM,
                                            float cocLimitMm) {
        double focalMm = Math.max(1.0, focalLengthMm);
        double fNumber = Math.max(0.7, aperture);
        double hyperfocalMm = focalMm * focalMm / (fNumber * Math.max(cocLimitMm, 0.001f)) + focalMm;
        if (focusDistanceM >= CameraLadders.INFINITY_FOCUS * 0.5f) {
            return new float[]{(float) (hyperfocalMm / 1000.0), Float.POSITIVE_INFINITY};
        }
        double focusMm = Math.max(CameraLadders.MIN_FOCUS, focusDistanceM) * 1000.0;
        double nearMm = hyperfocalMm * focusMm / (hyperfocalMm + focusMm - focalMm);
        double farDenominator = hyperfocalMm - focusMm + focalMm;
        double farMm = farDenominator <= 0.0 ? Double.POSITIVE_INFINITY : hyperfocalMm * focusMm / farDenominator;
        return new float[]{(float) Math.max(0.0, nearMm / 1000.0), (float) Math.max(0.0, farMm / 1000.0)};
    }

    public static float[] depthOfFieldRange(float focalLengthMm, float aperture, float focusDistanceM) {
        return depthOfFieldRange(focalLengthMm, aperture, focusDistanceM, COC_LIMIT_MM);
    }
}
