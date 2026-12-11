package dev.tobyscamera.fabric.viewfinder;

/**
 * Times the world capture: waits one full frame after the shutter so the HUD is hidden, hands out the
 * capture once, and tracks it until its background processing finishes. A capture that is lost
 * (no frame rendered, screenshot callback never ran) or never processed times out instead of leaving
 * the viewfinder stuck in its hidden {@code CAPTURING} state.
 */
public final class CaptureService {
    /** Client ticks a capture may take from the shutter to a finished frame (~15 s). */
    static final int TIMEOUT_TICKS = 300;
    private int delayedFrames = -1;
    private int gridSize;
    private boolean captureReady;
    private boolean active;
    private int activeTicks;
    private long generation;

    public void requestAfterNextFrame(int gridSize) {
        if (gridSize < 1) throw new IllegalArgumentException("grid size must be positive");
        this.gridSize = gridSize;
        captureReady = false;
        delayedFrames = 1;
        active = true;
        activeTicks = 0;
        generation++;
    }

    public boolean tick() {
        if (active) activeTicks++;
        if (delayedFrames < 0) return false;
        if (delayedFrames-- > 0) return false;
        delayedFrames = -1;
        captureReady = true;
        return true;
    }

    public int takeGridSize() {
        if (!captureReady || gridSize == 0) throw new IllegalStateException("no capture ready");
        int result = gridSize;
        gridSize = 0;
        captureReady = false;
        return result;
    }

    public boolean captureReady() { return captureReady; }

    /** Identifies the current capture so late results of an abandoned capture can be discarded. */
    public long generation() { return generation; }

    /** True once the current capture has been pending for longer than {@link #TIMEOUT_TICKS}. */
    public boolean timedOut() { return active && activeTicks > TIMEOUT_TICKS; }

    /** Marks capture {@code captureGeneration} finished; false if it was reset or superseded meanwhile. */
    public boolean completeProcessing(long captureGeneration) {
        if (captureGeneration != generation || !active) return false;
        active = false;
        return true;
    }

    /** Forgets any pending or in-flight capture; results that arrive later are ignored. */
    public void reset() {
        delayedFrames = -1;
        gridSize = 0;
        captureReady = false;
        active = false;
        activeTicks = 0;
        generation++;
    }
}
