package dev.tobyscamera.fabric.viewfinder;

import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Debounced, off-thread persistence of viewfinder settings.
 *
 * <p>Dragging a slider changes settings every frame; the writer keeps only the newest value, waits for
 * the input to settle and performs file I/O on a background thread instead of the client thread.
 * {@link #close()} flushes whatever is still pending so a quick change right before quitting is kept.
 */
public final class ViewfinderSettingsWriter implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger(ViewfinderSettingsWriter.class);
    static final long DEBOUNCE_MILLIS = 300L;
    static final long RETRY_MILLIS = 5_000L;
    private final ViewfinderSettingsStore store;
    private final ExecutorService executor;
    private ViewfinderSettings pending;
    private long saveAfterMillis;
    private boolean closed;

    public ViewfinderSettingsWriter(ViewfinderSettingsStore store) {
        this(store, Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "TobysCamera settings writer");
            thread.setDaemon(true);
            return thread;
        }));
    }

    ViewfinderSettingsWriter(ViewfinderSettingsStore store, ExecutorService executor) {
        this.store = Objects.requireNonNull(store, "store");
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    /** Records the newest settings; they are written once no further change arrives for a short while. */
    public synchronized void schedule(ViewfinderSettings settings, long nowMillis) {
        if (closed) return;
        pending = Objects.requireNonNull(settings, "settings");
        saveAfterMillis = nowMillis + DEBOUNCE_MILLIS;
    }

    /** Hands settled settings to the background writer. Called from the client tick. */
    public void tick(long nowMillis) {
        ViewfinderSettings settings;
        synchronized (this) {
            if (closed || pending == null || nowMillis < saveAfterMillis) return;
            settings = pending;
            pending = null;
        }
        try {
            executor.execute(() -> write(settings, nowMillis));
        } catch (RejectedExecutionException exception) {
            requeue(settings, nowMillis);
        }
    }

    synchronized boolean hasPending() { return pending != null; }

    private void write(ViewfinderSettings settings, long nowMillis) {
        try {
            store.save(settings);
        } catch (IOException exception) {
            LOGGER.warn("Could not save TobysCamera client settings", exception);
            requeue(settings, nowMillis + RETRY_MILLIS - DEBOUNCE_MILLIS);
        }
    }

    private synchronized void requeue(ViewfinderSettings settings, long nowMillis) {
        // A newer change supersedes the failed write.
        if (pending == null && !closed) {
            pending = settings;
            saveAfterMillis = nowMillis + DEBOUNCE_MILLIS;
        }
    }

    /** Finishes queued writes and synchronously saves anything still pending. */
    @Override
    public void close() {
        ViewfinderSettings settings;
        synchronized (this) {
            if (closed) return;
            closed = true;
        }
        executor.shutdown();
        try {
            if (!executor.awaitTermination(2, TimeUnit.SECONDS)) LOGGER.warn("TobysCamera settings writer did not finish in time");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
        synchronized (this) {
            settings = pending;
            pending = null;
        }
        if (settings == null) return;
        try {
            store.save(settings);
        } catch (IOException exception) {
            LOGGER.warn("Could not save TobysCamera client settings", exception);
        }
    }
}
