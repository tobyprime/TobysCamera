package dev.tobyscamera.fabric.photography;

import java.util.Locale;

/** Mirrors a real camera exposure mode: M, A, S, P with optional auto ISO. */
public final class CameraExposureSolver {
    private static final double IDEAL_LOG_SHUTTER = Math.log(1.0 / 60.0) / Math.log(2.0);
    private static final double IDEAL_APERTURE_LOG = Math.log(6.3) / Math.log(2.0);

    public CameraEffective solve(CameraSettings settings, CameraMeterReading meter, int imageHeightPixels,
                                 float baseVerticalFovDegrees) {
        boolean meterAvailable = meter != null && meter.usable();
        float targetStops = meterAvailable ? meter.meterStops() + settings.evComp() : 0.0f;
        float sensorOffset = CameraLensMath.sensorExposureOffset(settings.sensorFormat().areaScale());
        float targetForSolve = targetStops - sensorOffset;

        float aperture = settings.aperture();
        float shutter = settings.shutterSeconds();
        float iso = settings.iso();

        if (!meterAvailable) {
            // Without a meter the camera behaves like a manual body with the selected values.
            aperture = settings.aperture();
            shutter = settings.shutterSeconds();
            iso = settings.iso();
        } else {
            switch (settings.mode()) {
                case M -> {
                    if (settings.autoIso()) {
                        iso = quantizeIso(CameraLensMath.isoForExposure(aperture, shutter, targetForSolve), iso);
                    }
                }
                case A -> {
                    float rawShutter = CameraLensMath.shutterForExposure(aperture, iso, targetForSolve);
                    if (settings.autoIso() && shutterOutside(rawShutter)) {
                        // Auto ISO rescues the aperture-priority shutter into its physical range.
                        float clampedShutter = Math.clamp(rawShutter,
                                CameraLadders.SHUTTERS[0], CameraLadders.SHUTTERS[CameraLadders.SHUTTERS.length - 1]);
                        iso = quantizeIso(CameraLensMath.isoForExposure(aperture, clampedShutter, targetForSolve), iso);
                        rawShutter = CameraLensMath.shutterForExposure(aperture, iso, targetForSolve);
                    }
                    shutter = quantizeShutter(rawShutter);
                }
                case S -> {
                    float rawAperture = CameraLensMath.apertureForExposure(shutter, iso, targetForSolve);
                    if (settings.autoIso() && apertureOutside(rawAperture)) {
                        // Auto ISO rescues the shutter-priority aperture into its physical range.
                        float clampedAperture = Math.clamp(rawAperture,
                                CameraLadders.APERTURES[0], CameraLadders.APERTURES[CameraLadders.APERTURES.length - 1]);
                        iso = quantizeIso(CameraLensMath.isoForExposure(clampedAperture, shutter, targetForSolve), iso);
                        rawAperture = CameraLensMath.apertureForExposure(shutter, iso, targetForSolve);
                    }
                    aperture = quantizeAperture(rawAperture);
                }
                case P -> {
                    if (settings.autoIso()) {
                        ProgramPair pair = programLine(settings, targetForSolve, 100.0f);
                        aperture = pair.aperture();
                        shutter = pair.shutter();
                        iso = quantizeIso(CameraLensMath.isoForExposure(aperture, shutter, targetForSolve), iso);
                        if (isoOutside(iso)) {
                            pair = programLine(settings, targetForSolve, iso);
                            aperture = pair.aperture();
                            shutter = pair.shutter();
                            iso = quantizeIso(CameraLensMath.isoForExposure(aperture, shutter, targetForSolve), iso);
                        }
                    } else {
                        ProgramPair pair = programLine(settings, targetForSolve, iso);
                        aperture = pair.aperture();
                        shutter = pair.shutter();
                    }
                }
            }
        }

        float exposureStops = CameraLensMath.exposureStops(aperture, shutter, iso, settings.sensorFormat().areaScale());
        float deviation = meterAvailable ? exposureStops - targetStops : Float.NaN;
        SensorFormat sensor = settings.sensorFormat();
        float[] range = CameraLensMath.depthOfFieldRange(settings.focalLengthMm(), aperture,
                settings.focusDistanceM(), sensor.cocLimitMm());
        float imageHeight = Math.max(1, imageHeightPixels);
        // Representative CoC at four times the focus distance, used by the HUD readout.
        float representativeDistance = settings.focusDistanceM() >= CameraLadders.INFINITY_FOCUS * 0.5f
                ? CameraLadders.INFINITY_FOCUS
                : Math.max(0.001f, settings.focusDistanceM() * 4.0f);
        float coc = CameraLensMath.cocPixels(
                CameraLensMath.circleOfConfusionMm(settings.focalLengthMm(), aperture, settings.focusDistanceM(),
                        representativeDistance), imageHeight, sensor.heightMm());
        float zoom = CameraLensMath.zoomForFocal(settings.focalLengthMm(), baseVerticalFovDegrees, sensor.heightMm());

        return new CameraEffective(settings.mode(), aperture, shutter, iso, settings.focalLengthMm(),
                settings.focusDistanceM(), exposureStops, settings.evComp(),
                meterAvailable ? meter.meterStops() : Float.NaN, deviation, meterAvailable, settings.autoIso(),
                settings.aeLock(), settings.focusAuto(), settings.whiteBalanceK(), settings.grain(),
                settings.vignette(), range[0], range[1], coc, zoom);
    }

    public CameraSettings applyAutoValues(CameraSettings settings, CameraEffective effective) {
        // Persist the last auto solution so manual mode starts from a sensible place.
        return settings.withAperture(effective.aperture())
                .withShutter(effective.shutterSeconds())
                .withIso(effective.iso());
    }

    public static String deviationLabel(float deviation) {
        if (!Float.isFinite(deviation)) return "--";
        return String.format(Locale.ROOT, "%s%.1f", deviation > 0 ? "+" : "", deviation);
    }

    private ProgramPair programLine(CameraSettings settings, float targetStops, float iso) {
        ProgramPair best = null;
        double bestScore = Double.MAX_VALUE;
        for (float candidateAperture : CameraLadders.APERTURES) {
            float shutter = CameraLensMath.shutterForExposure(candidateAperture, iso, targetStops);
            if (shutter < CameraLadders.SHUTTERS[0] || shutter > CameraLadders.SHUTTERS[CameraLadders.SHUTTERS.length - 1]) {
                continue;
            }
            float snappedShutter = quantizeShutter(shutter);
            if (snappedShutter < CameraLadders.SHUTTERS[0] || snappedShutter > CameraLadders.SHUTTERS[CameraLadders.SHUTTERS.length - 1]) {
                continue;
            }
            double score = Math.abs(Math.log(snappedShutter / Math.exp(IDEAL_LOG_SHUTTER)));
            score += 0.75 * Math.abs(Math.log(candidateAperture / Math.exp(IDEAL_APERTURE_LOG)));
            // Prefer pairs near the current body state to avoid visible jumps.
            score += 0.25 * Math.abs(Math.log(candidateAperture / settings.aperture()));
            score += 0.25 * Math.abs(Math.log(snappedShutter / settings.shutterSeconds()));
            if (!settings.autoIso()) score += 0.5 * Math.abs(Math.log(iso / 100.0));
            if (score < bestScore) {
                bestScore = score;
                best = new ProgramPair(candidateAperture, snappedShutter);
            }
        }
        if (best != null) return best;
        // No pair fits the physical range: choose the closest pair and let the user see the deviation.
        float fallbackAperture = settings.aperture();
        float fallbackShutter = quantizeShutter(CameraLensMath.shutterForExposure(fallbackAperture, iso, targetStops));
        if (fallbackShutter < CameraLadders.SHUTTERS[0]) fallbackShutter = CameraLadders.SHUTTERS[0];
        if (fallbackShutter > CameraLadders.SHUTTERS[CameraLadders.SHUTTERS.length - 1]) {
            fallbackShutter = CameraLadders.SHUTTERS[CameraLadders.SHUTTERS.length - 1];
        }
        return new ProgramPair(fallbackAperture, fallbackShutter);
    }

    private float solveIsoFor(float aperture, float shutter, float targetStops, float fallbackIso) {
        float solved = CameraLensMath.isoForExposure(aperture, shutter, targetStops);
        if (Float.isFinite(solved) && solved >= CameraLadders.ISOS[0] && solved <= CameraLadders.ISOS[CameraLadders.ISOS.length - 1]) {
            return quantizeIso(solved, fallbackIso);
        }
        return fallbackIso;
    }

    private static boolean shutterOutside(float value) {
        return value < CameraLadders.SHUTTERS[0] || value > CameraLadders.SHUTTERS[CameraLadders.SHUTTERS.length - 1];
    }

    private static boolean apertureOutside(float value) {
        return value < CameraLadders.APERTURES[0] || value > CameraLadders.APERTURES[CameraLadders.APERTURES.length - 1];
    }

    private static boolean isoOutside(float value) {
        return value < CameraLadders.ISOS[0] || value > CameraLadders.ISOS[CameraLadders.ISOS.length - 1];
    }

    private static float quantizeAperture(float value) {
        return CameraLadders.snapAperture(value);
    }

    private static float quantizeShutter(float value) {
        return CameraLadders.snapShutter(value);
    }

    private static float quantizeIso(float value, float fallback) {
        if (!Float.isFinite(value)) return fallback;
        return CameraLadders.snapIso(value);
    }

    private record ProgramPair(float aperture, float shutter) {
    }
}
