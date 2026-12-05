package dev.tobyscamera.fabric.camera;

import dev.tobyscamera.fabric.photography.CameraSnapshot;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Session-local gallery. Entries can only be produced by the capture pipeline; there is no
 * file import path. Local PNG files are archival output and are intentionally never re-read
 * into this gallery.
 */
public final class PhotoGallery {
    private static final int MAX_ENTRIES = 8;
    private static final List<Entry> ENTRIES = new ArrayList<>();
    private static int nextId = 1;

    private PhotoGallery() {
    }

    public record Entry(int id, BufferedImage image, CameraSnapshot snapshot, AspectRatio aspectRatio,
                        float rollDegrees, int gridSize, Instant capturedAt) {
    }

    public static synchronized Entry add(BufferedImage image, CameraSnapshot snapshot, AspectRatio aspectRatio,
                                         float rollDegrees, int gridSize) {
        Entry entry = new Entry(nextId++, image, snapshot, aspectRatio, rollDegrees, Math.max(1, gridSize), Instant.now());
        ENTRIES.add(entry);
        while (ENTRIES.size() > MAX_ENTRIES) ENTRIES.removeFirst();
        return entry;
    }

    public static synchronized List<Entry> entries() {
        return List.copyOf(ENTRIES);
    }

    public static synchronized Entry get(int id) {
        for (Entry entry : ENTRIES) if (entry.id() == id) return entry;
        return null;
    }

    public static synchronized int size() {
        return ENTRIES.size();
    }
}
