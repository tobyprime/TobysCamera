package dev.tobyscamera.fabric.camera;

import java.util.Arrays;
import java.util.function.IntUnaryOperator;
import net.minecraft.world.level.material.MapColor;

/**
 * Exact nearest-colour search over the vanilla map palette.
 *
 * <p>The original encoder compared every pixel against all 244 usable palette entries. This class
 * keeps that exact squared-Euclidean RGB result (including the "lowest id wins" tie break) but splits
 * RGB space into 32³ cells and pre-computes, per cell, the few palette entries that can possibly be the
 * nearest colour for any RGB value inside it. A lookup therefore scans a handful of candidates
 * instead of the whole palette.
 *
 * <p>Pruning rule: if {@code M} is the smallest worst-case distance from the cell to any palette entry,
 * an entry whose best-case distance to the cell exceeds {@code M} can never win for a point in the cell.
 * Every entry that ties with the true nearest also passes the rule, so results match brute force.
 */
public final class MapPalette {
    /** 0..3 are MapColor.NONE; 248..255 use undefined base colors and Paper skips them too. */
    public static final int FIRST_ID = 4;
    public static final int END_ID = 248;
    private static final int CELL_BITS = 3;
    private static final int CELL_SIZE = 1 << CELL_BITS;
    private static final int CELLS_PER_AXIS = 256 >> CELL_BITS;

    private static final MapPalette VANILLA = new MapPalette(id -> MapColor.getColorFromPackedId(id));

    private final int[] rgb = new int[256];
    private final int[] red = new int[END_ID];
    private final int[] green = new int[END_ID];
    private final int[] blue = new int[END_ID];
    private volatile Lookup lookup;

    /** Creates a palette from packed id → 0xRRGGBB colours (the alpha byte is ignored). */
    MapPalette(IntUnaryOperator colors) {
        for (int id = 0; id < 256; id++) rgb[id] = colors.applyAsInt(id) & 0x00ffffff;
        for (int id = FIRST_ID; id < END_ID; id++) {
            red[id] = (rgb[id] >>> 16) & 0xff;
            green[id] = (rgb[id] >>> 8) & 0xff;
            blue[id] = rgb[id] & 0xff;
        }
    }

    public static MapPalette vanilla() { return VANILLA; }

    /** The 0xRRGGBB colour vanilla renders for {@code packedId}. */
    public int rgb(int packedId) { return rgb[packedId & 0xff]; }

    /** The ARGB pixel shown for {@code packedId}; ids 0..3 and 248..255 are transparent. */
    public int argb(int packedId) {
        int id = packedId & 0xff;
        return (id < FIRST_ID || id >= END_ID ? 0 : 0xff000000) | rgb[id];
    }

    /** Nearest usable palette id for an RGB colour, identical to an exhaustive search. */
    public int nearestId(int r, int g, int b) {
        Lookup table = lookup();
        int cell = (r >> CELL_BITS) * CELLS_PER_AXIS * CELLS_PER_AXIS + (g >> CELL_BITS) * CELLS_PER_AXIS + (b >> CELL_BITS);
        int bestDistance = Integer.MAX_VALUE, bestId = FIRST_ID;
        for (int index = table.offsets[cell], end = table.offsets[cell + 1]; index < end; index++) {
            int id = table.candidates[index] & 0xff;
            int dr = r - red[id], dg = g - green[id], db = b - blue[id];
            int distance = dr * dr + dg * dg + db * db;
            if (distance < bestDistance) { bestDistance = distance; bestId = id; }
        }
        return bestId;
    }

    /** Reference implementation: the original O(palette) scan. */
    int nearestIdExhaustive(int r, int g, int b) {
        int bestDistance = Integer.MAX_VALUE, bestId = FIRST_ID;
        for (int id = FIRST_ID; id < END_ID; id++) {
            int dr = r - red[id], dg = g - green[id], db = b - blue[id];
            int distance = dr * dr + dg * dg + db * db;
            if (distance < bestDistance) { bestDistance = distance; bestId = id; }
        }
        return bestId;
    }

    /** Average number of candidates scanned per lookup, for tests and diagnostics. */
    double averageCandidates() {
        Lookup table = lookup();
        return (double) table.candidates.length / (table.offsets.length - 1);
    }

    private Lookup lookup() {
        Lookup table = lookup;
        if (table == null) {
            synchronized (this) {
                table = lookup;
                if (table == null) lookup = table = buildLookup();
            }
        }
        return table;
    }

    private Lookup buildLookup() {
        int cells = CELLS_PER_AXIS * CELLS_PER_AXIS * CELLS_PER_AXIS;
        int[] offsets = new int[cells + 1];
        byte[] candidates = new byte[cells * 8];
        int size = 0;
        int[] nearDistance = new int[END_ID];
        for (int cr = 0; cr < CELLS_PER_AXIS; cr++) for (int cg = 0; cg < CELLS_PER_AXIS; cg++) for (int cb = 0; cb < CELLS_PER_AXIS; cb++) {
            int r0 = cr << CELL_BITS, g0 = cg << CELL_BITS, b0 = cb << CELL_BITS;
            int bound = Integer.MAX_VALUE;
            for (int id = FIRST_ID; id < END_ID; id++) {
                nearDistance[id] = axisNear(red[id], r0) + axisNear(green[id], g0) + axisNear(blue[id], b0);
                int far = axisFar(red[id], r0) + axisFar(green[id], g0) + axisFar(blue[id], b0);
                if (far < bound) bound = far;
            }
            int cell = (cr * CELLS_PER_AXIS + cg) * CELLS_PER_AXIS + cb;
            offsets[cell] = size;
            for (int id = FIRST_ID; id < END_ID; id++) {
                if (nearDistance[id] > bound) continue;
                if (size == candidates.length) candidates = Arrays.copyOf(candidates, candidates.length * 2);
                candidates[size++] = (byte) id;
            }
        }
        offsets[cells] = size;
        return new Lookup(offsets, Arrays.copyOf(candidates, size));
    }

    /** Squared distance from {@code value} to the closest point of [low, low + CELL_SIZE - 1]. */
    private static int axisNear(int value, int low) {
        int high = low + CELL_SIZE - 1;
        int delta = value < low ? low - value : value > high ? value - high : 0;
        return delta * delta;
    }

    /** Squared distance from {@code value} to the farthest point of [low, low + CELL_SIZE - 1]. */
    private static int axisFar(int value, int low) {
        int delta = Math.max(Math.abs(value - low), Math.abs(value - (low + CELL_SIZE - 1)));
        return delta * delta;
    }

    private record Lookup(int[] offsets, byte[] candidates) { }
}
