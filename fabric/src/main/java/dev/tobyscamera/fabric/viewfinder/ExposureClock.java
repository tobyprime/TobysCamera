package dev.tobyscamera.fabric.viewfinder;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;

/**
 * Fixed-rate clock used while the shutter is open.
 *
 * <p>If the renderer cannot reach {@link #SAMPLE_RATE} frames per simulated second,
 * the client advances its game clock by exactly one sample interval per rendered
 * frame instead of by wall time. The integrated server is slowed to the matching
 * tick rate so the world advances one simulated second over the exposure while
 * the capture only contains {@link #SAMPLE_RATE} uniformly spaced samples.
 */
public final class ExposureClock {
    public static final float SAMPLE_RATE = 120.0f;
    public static final float FLASH_DURATION_SECONDS = 1.0f / 250.0f;

    private static long lastFrameNanos;
    private static float lastFrameSeconds = 1.0f / 60.0f;
    private static float smoothedFrameSeconds = 1.0f / 60.0f;
    private static boolean active;
    private static boolean dilating;
    private static IntegratedServer server;
    private static float previousTickRate = 20.0f;
    private static float tickRateUpdateSeconds;

    private ExposureClock() {
    }

    public static float sampleSeconds() {
        return 1.0f / SAMPLE_RATE;
    }

    /** Called once per rendered world frame, before the world is drawn. */
    public static void onRenderFrame(long nowNanos) {
        if (lastFrameNanos != 0 && nowNanos > lastFrameNanos) {
            float seconds = (nowNanos - lastFrameNanos) * 1.0e-9f;
            if (seconds > 0.0f && seconds < 1.0f) {
                lastFrameSeconds = seconds;
                smoothedFrameSeconds = smoothedFrameSeconds * 0.9f + seconds * 0.1f;
            }
        }
        lastFrameNanos = nowNanos;

        if (active && dilating) {
            tickRateUpdateSeconds += lastFrameSeconds;
            if (tickRateUpdateSeconds >= 1.0f) {
                tickRateUpdateSeconds = 0.0f;
                updateServerTickRate();
            }
        }
    }

    public static float lastFrameSeconds() {
        return lastFrameSeconds;
    }

    /**
     * Starts the fixed-rate exposure clock. Returns true when the game clock must
     * be slowed down to provide a uniform high sample rate.
     */
    public static boolean begin(Minecraft client, float shutterSeconds) {
        IntegratedServer integrated = client.getSingleplayerServer();
        boolean canDilate = integrated != null && !integrated.isPublished();
        dilating = canDilate && smoothedFrameSeconds > sampleSeconds();
        active = true;
        if (!dilating) return false;

        server = integrated;
        previousTickRate = integrated.tickRateManager().tickrate();
        tickRateUpdateSeconds = 0.0f;
        updateServerTickRate();
        return true;
    }

    private static void updateServerTickRate() {
        IntegratedServer target = server;
        if (target == null) return;
        float measuredFps = 1.0f / Math.max(smoothedFrameSeconds, 1.0e-4f);
        // 120 samples per simulated second = 20 ticks per second => one tick per
        // six rendered frames. The server runs at 20 * (fps / 120) wall ticks/s.
        float targetTickRate = Math.max(1.0f, Math.min(20.0f, measuredFps / 6.0f));
        target.executeIfPossible(() -> target.tickRateManager().setTickRate(targetTickRate));
    }

    public static boolean isActive() {
        return active;
    }

    public static boolean isDilating() {
        return active && dilating;
    }

    public static void end() {
        if (!active) return;
        active = false;
        boolean restore = dilating;
        dilating = false;
        IntegratedServer target = server;
        float rate = previousTickRate;
        server = null;
        if (restore && target != null) {
            target.executeIfPossible(() -> target.tickRateManager().setTickRate(rate));
        }
    }
}
