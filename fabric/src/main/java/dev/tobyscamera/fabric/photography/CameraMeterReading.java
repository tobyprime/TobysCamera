package dev.tobyscamera.fabric.photography;

/** One metering sample reported by the shader pack. */
public record CameraMeterReading(float meterStops, float averageLogLuminance, float centerDepthM, boolean packSentinel,
                                 long capturedAtMillis) {
    public static final CameraMeterReading INVALID = new CameraMeterReading(Float.NaN, Float.NaN, 0.0f, false, 0L);

    public boolean usable() {
        return packSentinel && Float.isFinite(meterStops);
    }

    public boolean fresh(long nowMillis, long maxAgeMillis) {
        return usable() && nowMillis - capturedAtMillis <= maxAgeMillis;
    }
}
