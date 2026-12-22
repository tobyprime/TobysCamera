package dev.tobyscamera.fabric.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class MapPaletteTest {
    private final MapPalette palette = MapPalette.vanilla();

    @Test
    void lookupMatchesTheExhaustiveSearchForSampledColours() {
        SplittableRandom random = new SplittableRandom(0x7C4A_11L);
        for (int sample = 0; sample < 300_000; sample++) {
            int r = random.nextInt(256), g = random.nextInt(256), b = random.nextInt(256);
            assertEquals(palette.nearestIdExhaustive(r, g, b), palette.nearestId(r, g, b), () -> "rgb " + r + "," + g + "," + b);
        }
    }

    @Test
    void lookupMatchesTheExhaustiveSearchOnCellBoundariesAndPaletteColours() {
        int[] edges = {0, 1, 7, 8, 9, 63, 64, 127, 128, 191, 247, 248, 254, 255};
        for (int r : edges) for (int g : edges) for (int b : edges) {
            assertEquals(palette.nearestIdExhaustive(r, g, b), palette.nearestId(r, g, b));
        }
        for (int id = MapPalette.FIRST_ID; id < MapPalette.END_ID; id++) {
            int rgb = palette.rgb(id);
            int r = (rgb >>> 16) & 0xff, g = (rgb >>> 8) & 0xff, b = rgb & 0xff;
            int expected = palette.nearestIdExhaustive(r, g, b);
            assertEquals(expected, palette.nearestId(r, g, b));
            assertEquals(0, squaredDistance(palette.rgb(expected), rgb), "a palette colour maps to an identical colour");
        }
    }

    @Test
    void neverReturnsTransparentOrUndefinedIds() {
        for (int value = 0; value < 256; value += 5) {
            int id = palette.nearestId(value, 255 - value, value / 2);
            assertTrue(id >= MapPalette.FIRST_ID && id < MapPalette.END_ID);
        }
    }

    @Test
    void scansOnlyAFewCandidatesInsteadOfTheWholePalette() {
        assertTrue(palette.averageCandidates() < 12.0, () -> "average candidates " + palette.averageCandidates());
    }

    @Test
    void lookupIsMuchFasterThanTheExhaustiveSearch() {
        int[] colours = new SplittableRandom(42).ints(400_000, 0, 1 << 24).toArray();
        palette.nearestId(0, 0, 0); // build the table outside the measurement
        long exhaustive = Long.MAX_VALUE, lookup = Long.MAX_VALUE;
        int checksum = 0;
        for (int round = 0; round < 5; round++) {
            long start = System.nanoTime();
            for (int colour : colours) checksum += palette.nearestIdExhaustive(colour >>> 16, (colour >>> 8) & 0xff, colour & 0xff);
            exhaustive = Math.min(exhaustive, System.nanoTime() - start);
            start = System.nanoTime();
            for (int colour : colours) checksum -= palette.nearestId(colour >>> 16, (colour >>> 8) & 0xff, colour & 0xff);
            lookup = Math.min(lookup, System.nanoTime() - start);
        }
        assertEquals(0, checksum);
        long fastest = lookup, slowest = exhaustive;
        assertTrue(fastest * 4 < slowest, () -> "lookup " + fastest / 1_000 + "us vs exhaustive " + slowest / 1_000 + "us");
    }

    private static int squaredDistance(int left, int right) {
        int dr = ((left >>> 16) & 0xff) - ((right >>> 16) & 0xff);
        int dg = ((left >>> 8) & 0xff) - ((right >>> 8) & 0xff);
        int db = (left & 0xff) - (right & 0xff);
        return dr * dr + dg * dg + db * db;
    }
}
