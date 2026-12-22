package dev.tobyscamera.fabric.viewfinder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tobyscamera.fabric.camera.AspectRatio;
import dev.tobyscamera.fabric.camera.CameraComposition;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ViewfinderSettingsWriterTest {
    @TempDir Path directory;

    @Test
    void writesOnTheBackgroundExecutorOnlyAfterChangesSettle() {
        Path file = directory.resolve("client.properties");
        QueuedExecutor executor = new QueuedExecutor();
        ViewfinderSettingsWriter writer = new ViewfinderSettingsWriter(new ViewfinderSettingsStore(file), executor);

        writer.schedule(settings(2.0f), 1_000);
        writer.schedule(settings(3.0f), 1_100);
        writer.tick(1_200);
        assertTrue(executor.queue.isEmpty(), "still debouncing");

        writer.tick(1_100 + ViewfinderSettingsWriter.DEBOUNCE_MILLIS);
        assertEquals(1, executor.queue.size());
        assertFalse(Files.exists(file), "the client tick itself performs no file I/O");

        executor.runAll();
        assertEquals(3.0f, new ViewfinderSettingsStore(file).load().zoom());
    }

    @Test
    void closeFlushesChangesThatAreStillDebouncing() {
        Path file = directory.resolve("client.properties");
        ViewfinderSettingsWriter writer = new ViewfinderSettingsWriter(new ViewfinderSettingsStore(file), new QueuedExecutor());

        writer.schedule(settings(2.5f), 1_000);
        writer.close();

        assertEquals(2.5f, new ViewfinderSettingsStore(file).load().zoom());
        assertFalse(Files.exists(directory.resolve("client.properties.tmp")));
    }

    private static ViewfinderSettings settings(float zoom) {
        return new ViewfinderSettings(CompositionGrid.THIRDS, zoom, new CameraComposition(AspectRatio.of(5, 4), 0.0f), 2);
    }

    private static final class QueuedExecutor extends AbstractExecutorService {
        private final List<Runnable> queue = new ArrayList<>();
        private boolean shutdown;

        void runAll() { while (!queue.isEmpty()) queue.removeFirst().run(); }
        @Override public void execute(Runnable command) { queue.add(command); }
        @Override public void shutdown() { shutdown = true; runAll(); }
        @Override public List<Runnable> shutdownNow() { shutdown = true; return List.copyOf(queue); }
        @Override public boolean isShutdown() { return shutdown; }
        @Override public boolean isTerminated() { return shutdown && queue.isEmpty(); }
        @Override public boolean awaitTermination(long timeout, TimeUnit unit) { return isTerminated(); }
    }
}
