package dev.tobyscamera.fabric.viewfinder;

public final class CaptureService {
    private static final int WARMUP_TICKS = 8;

    private int delayedFrames = -1;
    private int warmupTicks = -1;
    private long shutterCloseNanos = -1L;
    private boolean dilated;
    private boolean flashPending;
    private float dilatedRemainingSeconds;
    private long lastDilatedFrameNanos = -1L;
    private int gridSize;
    private boolean captureReady;

    public void requestAfterNextFrame(int gridSize) {
        requestAfterFrames(gridSize, 1);
    }

    public void requestAfterFrames(int gridSize, int frames) {
        if (gridSize < 1) throw new IllegalArgumentException("grid size must be positive");
        resetState();
        this.gridSize = gridSize;
        delayedFrames = Math.max(1, frames);
    }

    /**
     * Keep the shutter open for the selected exposure time. The shader integrates
     * scene radiance for exactly this duration; the client waits at least as long
     * (plus the usual warm-up) before the screenshot is taken.
     */
    public void requestForShutter(int gridSize, float shutterSeconds) {
        if (gridSize < 1) throw new IllegalArgumentException("grid size must be positive");
        resetState();
        this.gridSize = gridSize;
        flashPending = true;
        warmupTicks = WARMUP_TICKS;
        long shutterNanos = Math.max(0L, (long) (shutterSeconds * 1_000_000_000.0));
        // One tick of margin so the shader has actually integrated the full shutter
        // interval before the screenshot is taken (it clamps at the shutter time).
        shutterCloseNanos = System.nanoTime() + shutterNanos + 50_000_000L;
    }

    /**
     * Fixed-sample-rate exposure. The client game clock advances by one sample
     * interval per rendered frame, so the exposure ends after a deterministic
     * number of frames even when the real frame rate is below the sample rate.
     */
    public void requestForDilatedExposure(int gridSize, float shutterSeconds) {
        if (gridSize < 1) throw new IllegalArgumentException("grid size must be positive");
        resetState();
        this.gridSize = gridSize;
        flashPending = true;
        dilated = true;
        dilatedRemainingSeconds = Math.max(shutterSeconds, 1.0e-5f);
        lastDilatedFrameNanos = System.nanoTime();
    }

    /** Called once at the start of every rendered world frame. */
    public void onFrame(long nowNanos) {
        if (!dilated) return;
        float wallSeconds = (nowNanos - lastDilatedFrameNanos) * 1.0e-9f;
        lastDilatedFrameNanos = nowNanos;
        float sampleSeconds = ExposureClock.sampleSeconds();
        float simulatedSeconds = Math.max(0.0f, Math.min(wallSeconds, sampleSeconds));
        dilatedRemainingSeconds -= simulatedSeconds;
        if (dilatedRemainingSeconds <= 0.0f) {
            dilated = false;
            captureReady = true;
        }
    }

    public boolean tick() {
        if (dilated) return false;
        if (warmupTicks >= 0) {
            if (warmupTicks > 0) {
                warmupTicks--;
                return false;
            }
            if (System.nanoTime() < shutterCloseNanos) return false;
            warmupTicks = -1;
            shutterCloseNanos = -1L;
            captureReady = true;
            return true;
        }
        if (delayedFrames < 0) return false;
        if (delayedFrames-- > 0) return false;
        delayedFrames = -1;
        captureReady = true;
        return true;
    }

    /** Returns true once, on the first rendered frame of the exposure. */
    public boolean takeFlashSample() {
        if (!flashPending) return false;
        flashPending = false;
        return true;
    }

    public void cancel() {
        resetState();
        gridSize = 0;
    }

    private void resetState() {
        delayedFrames = -1;
        warmupTicks = -1;
        shutterCloseNanos = -1L;
        dilated = false;
        flashPending = false;
        dilatedRemainingSeconds = 0.0f;
        lastDilatedFrameNanos = -1L;
        captureReady = false;
    }

    public int takeGridSize() {
        if (!captureReady || gridSize == 0) throw new IllegalStateException("no capture ready");
        int result = gridSize;
        gridSize = 0;
        captureReady = false;
        return result;
    }

    public boolean captureReady() { return captureReady; }
}
