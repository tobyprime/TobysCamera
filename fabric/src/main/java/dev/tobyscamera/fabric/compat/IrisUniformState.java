package dev.tobyscamera.fabric.compat;

/** Camera values pushed into Iris uniforms by the bridge mixin. */
public final class IrisUniformState {
    public static volatile float bridgePresent;
    public static volatile float realMode;
    public static volatile float viewfinderOpen;
    public static volatile float captureActive;
    public static volatile float captureSampleSeconds;
    public static volatile float flashEnabled;
    public static volatile float flashStrength;
    public static volatile float flashEnergy;
    public static volatile float mode;
    public static volatile float aperture;
    public static volatile float shutterSeconds;
    public static volatile float iso;
    public static volatile float focalLengthMm;
    public static volatile float focusDistanceM;
    public static volatile float sensorWidthMm;
    public static volatile float sensorHeightMm;
    public static volatile float cocLimitMm;
    public static volatile float exposureStops;
    public static volatile float evComp;
    public static volatile float whiteBalanceK;
    public static volatile float grain;
    public static volatile float vignette;
    public static volatile float dofEnabled;
    public static volatile float motionBlur;
    public static volatile float dofMaxRadiusPx;
    public static volatile float debugView;

    private IrisUniformState() {
    }

    public static void neutral() {
        bridgePresent = 0.0f;
        realMode = 0.0f;
        viewfinderOpen = 0.0f;
        captureActive = 0.0f;
        captureSampleSeconds = 0.0f;
        flashEnabled = 0.0f;
        flashStrength = 1.5f;
        flashEnergy = 0.0f;
        mode = 0.0f;
        aperture = 5.6f;
        shutterSeconds = 1.0f / 125.0f;
        iso = 100.0f;
        focalLengthMm = 50.0f;
        focusDistanceM = 1_000_000_000.0f;
        sensorWidthMm = 36.0f;
        sensorHeightMm = 24.0f;
        cocLimitMm = 0.03f;
        exposureStops = 0.0f;
        evComp = 0.0f;
        whiteBalanceK = 6500.0f;
        grain = 0.0f;
        vignette = 0.0f;
        dofEnabled = 0.0f;
        motionBlur = 0.0f;
        dofMaxRadiusPx = 96.0f;
        debugView = 0.0f;
    }
}
