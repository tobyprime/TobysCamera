package dev.tobyscamera.fabric.photography;

import java.util.Locale;

/** Discrete camera ladders and their display labels. */
public final class CameraLadders {
    public static final float[] APERTURES = {
            1.4f, 1.6f, 1.8f, 2.0f, 2.2f, 2.5f, 2.8f, 3.2f, 3.5f, 4.0f, 4.5f, 5.0f, 5.6f,
            6.3f, 7.1f, 8.0f, 9.0f, 10.0f, 11.0f, 13.0f, 14.0f, 16.0f, 18.0f, 20.0f, 22.0f
    };
    public static final String[] APERTURE_LABELS = {
            "f/1.4", "f/1.6", "f/1.8", "f/2.0", "f/2.2", "f/2.5", "f/2.8", "f/3.2", "f/3.5",
            "f/4.0", "f/4.5", "f/5.0", "f/5.6", "f/6.3", "f/7.1", "f/8.0", "f/9.0", "f/10",
            "f/11", "f/13", "f/14", "f/16", "f/18", "f/20", "f/22"
    };

    public static final float[] SHUTTERS = {
            1.0f / 8000.0f, 1.0f / 6400.0f, 1.0f / 5000.0f, 1.0f / 4000.0f, 1.0f / 3200.0f,
            1.0f / 2500.0f, 1.0f / 2000.0f, 1.0f / 1600.0f, 1.0f / 1250.0f, 1.0f / 1000.0f,
            1.0f / 800.0f, 1.0f / 640.0f, 1.0f / 500.0f, 1.0f / 400.0f, 1.0f / 320.0f,
            1.0f / 250.0f, 1.0f / 200.0f, 1.0f / 160.0f, 1.0f / 125.0f, 1.0f / 100.0f,
            1.0f / 80.0f, 1.0f / 60.0f, 1.0f / 50.0f, 1.0f / 40.0f, 1.0f / 30.0f,
            1.0f / 25.0f, 1.0f / 20.0f, 1.0f / 15.0f, 1.0f / 13.0f, 1.0f / 10.0f,
            1.0f / 8.0f, 1.0f / 6.0f, 1.0f / 5.0f, 1.0f / 4.0f, 1.0f / 3.0f,
            1.0f / 2.5f, 1.0f / 2.0f, 1.0f / 1.6f, 1.0f / 1.3f, 1.0f
    };
    public static final String[] SHUTTER_LABELS = {
            "1/8000", "1/6400", "1/5000", "1/4000", "1/3200", "1/2500", "1/2000", "1/1600",
            "1/1250", "1/1000", "1/800", "1/640", "1/500", "1/400", "1/320", "1/250", "1/200",
            "1/160", "1/125", "1/100", "1/80", "1/60", "1/50", "1/40", "1/30", "1/25", "1/20",
            "1/15", "1/13", "1/10", "1/8", "1/6", "1/5", "1/4", "1/3", "1/2.5", "1/2", "1/1.6",
            "1/1.3", "1s"
    };

    public static final float[] ISOS = {
            25f, 32f, 40f, 50f, 64f, 80f, 100f, 125f, 160f, 200f, 250f, 320f, 400f, 500f,
            640f, 800f, 1000f, 1250f, 1600f, 2000f, 2500f, 3200f, 4000f, 5000f, 6400f,
            8000f, 10000f, 12800f
    };

    public static final float[] FOCAL_PRESETS = {14f, 24f, 35f, 50f, 85f, 135f, 200f};
    public static final float MIN_FOCAL = 14f;
    public static final float MAX_FOCAL = 200f;

    public static final float MIN_FOCUS = 0.5f;
    public static final float INFINITY_FOCUS = 1_000_000_000f;

    public static final float MIN_WHITE_BALANCE = 2500f;
    public static final float MAX_WHITE_BALANCE = 12000f;

    public static final float MIN_EV = -3f;
    public static final float MAX_EV = 3f;

    private CameraLadders() {
    }

    public static int nearestLog(float[] values, float target) {
        if (target <= 0f) return 0;
        int best = 0;
        double bestDistance = Double.MAX_VALUE;
        for (int index = 0; index < values.length; index++) {
            double distance = Math.abs(Math.log(values[index] / (double) target));
            if (distance < bestDistance) {
                bestDistance = distance;
                best = index;
            }
        }
        return best;
    }

    public static int nearestLinear(float[] values, float target) {
        int best = 0;
        float bestDistance = Float.MAX_VALUE;
        for (int index = 0; index < values.length; index++) {
            float distance = Math.abs(values[index] - target);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = index;
            }
        }
        return best;
    }

    public static float snapLog(float[] values, float target) {
        return values[nearestLog(values, target)];
    }

    public static float snapAperture(float value) {
        return snapLog(APERTURES, value);
    }

    public static float snapShutter(float value) {
        return snapLog(SHUTTERS, value);
    }

    public static float snapIso(float value) {
        return snapLog(ISOS, value);
    }

    public static float stepAperture(float value, int direction) {
        int index = Math.clamp(nearestLog(APERTURES, value) + direction, 0, APERTURES.length - 1);
        return APERTURES[index];
    }

    public static float stepShutter(float value, int direction) {
        int index = Math.clamp(nearestLog(SHUTTERS, value) + direction, 0, SHUTTERS.length - 1);
        return SHUTTERS[index];
    }

    public static float stepIso(float value, int direction) {
        int index = Math.clamp(nearestLog(ISOS, value) + direction, 0, ISOS.length - 1);
        return ISOS[index];
    }

    public static float stepFocal(float value, int direction) {
        return Math.clamp(value + direction, MIN_FOCAL, MAX_FOCAL);
    }

    public static float nextFocalPreset(float value, int direction) {
        int current = nearestLog(FOCAL_PRESETS, value);
        int index = Math.clamp(current + direction, 0, FOCAL_PRESETS.length - 1);
        return FOCAL_PRESETS[index];
    }

    public static float stepEv(float value, int direction) {
        return Math.clamp(value + direction / 3f, MIN_EV, MAX_EV);
    }

    public static String apertureLabel(float value) {
        return APERTURE_LABELS[nearestLog(APERTURES, value)];
    }

    public static String shutterLabel(float value) {
        return SHUTTER_LABELS[nearestLog(SHUTTERS, value)];
    }

    public static String isoLabel(float value) {
        return "ISO " + (int) Math.round(value);
    }

    public static String focalLabel(float value) {
        return String.format(Locale.ROOT, "%.0fmm", value);
    }

    public static String evLabel(float value) {
        float snapped = Math.round(value * 3f) / 3f;
        if (Math.abs(snapped) < 0.0001f) return "0 EV";
        return String.format(Locale.ROOT, "%+.2f EV", snapped);
    }

    public static String focusLabel(float distance) {
        if (distance >= INFINITY_FOCUS * 0.5f) return "∞";
        return String.format(Locale.ROOT, "%.2fm", distance);
    }

    public static String whiteBalanceLabel(float kelvin) {
        return String.format(Locale.ROOT, "%.0fK", kelvin);
    }
}
