package dev.tobyscamera.fabric.camera;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Reads the camera markers the server plugin stores in an item's custom data.
 *
 * <p>These checks run every client tick and several times per viewfinder frame. {@link CustomData}
 * only exposes its tag through {@link CustomData#copyTag()}, a deep copy, so the parsed result is cached
 * by the identity of the (immutable) component instance: an unchanged stack costs one reference
 * comparison, and the tag is copied once whenever the server actually changes the item.
 */
public final class HeldCameraChecker {
    private static final String CAMERA_KEY = "tobyscamera:camera";
    private static final String FILM_REMAINING_KEY = "tobyscamera:film_remaining";
    private static final String MAX_GRID_SIZE_KEY = "tobyscamera:max_grid_size";
    private static final String NO_FILM_REQUIRED_KEY = "tobyscamera:no_film_required";
    /** Single-use photo cameras are film-free on the server as well (CameraFilmService#isFilmFree). */
    private static final String MAGIC_PHOTO_KEY = "tobyscamera:magic_photo";
    static final CameraInfo NOT_A_CAMERA = new CameraInfo(false, 0, false, 0);
    // Main hand and offhand are queried alternately; two slots keep both hot.
    private static final Slot[] CACHE = {new Slot(), new Slot()};
    private static int nextSlot;
    private static long parses;

    private HeldCameraChecker() { }

    public static boolean isCamera(ItemStack stack) {
        return info(stack).camera();
    }

    /** Returns the largest square capture grid which the held camera can currently print. */
    public static int maximumGridSize(ItemStack stack) {
        return info(stack).maximumGridSize();
    }

    public static int remainingFilm(ItemStack stack) {
        return info(stack).remainingFilm();
    }

    static CameraInfo info(ItemStack stack) {
        return stack == null || stack.isEmpty() ? NOT_A_CAMERA : info(stack.get(DataComponents.CUSTOM_DATA));
    }

    static CameraInfo info(CustomData data) {
        if (data == null || data.isEmpty()) return NOT_A_CAMERA;
        synchronized (CACHE) {
            for (Slot slot : CACHE) if (slot.data == data) return slot.info;
            CameraInfo info = parse(data.copyTag());
            Slot slot = CACHE[nextSlot];
            nextSlot = (nextSlot + 1) % CACHE.length;
            slot.data = data;
            slot.info = info;
            parses++;
            return info;
        }
    }

    /** Number of tag copies performed so far; lets tests prove repeated checks are copy-free. */
    static long parseCount() {
        synchronized (CACHE) { return parses; }
    }

    private static CameraInfo parse(CompoundTag tag) {
        if (!tag.contains(CAMERA_KEY)) return NOT_A_CAMERA;
        return new CameraInfo(true, tag.getIntOr(MAX_GRID_SIZE_KEY, 4), tag.contains(NO_FILM_REQUIRED_KEY) || tag.contains(MAGIC_PHOTO_KEY),
                Math.max(0, tag.getIntOr(FILM_REMAINING_KEY, 0)));
    }

    record CameraInfo(boolean camera, int componentMaximum, boolean noFilmRequired, int film) {
        int maximumGridSize() {
            if (!camera) return 0;
            if (noFilmRequired) return Math.max(1, componentMaximum);
            return Math.min(Math.max(1, componentMaximum), (int) Math.sqrt(film));
        }

        /** Remaining film, or -1 when the camera needs none. */
        int remainingFilm() {
            if (!camera) return 0;
            return noFilmRequired ? -1 : film;
        }
    }

    private static final class Slot {
        private CustomData data;
        private CameraInfo info;
    }
}
