package dev.tobyscamera.fabric.camera;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class MapTileEncoder {
    public static final DitheringMode DEFAULT_DITHERING = DitheringMode.FLOYD_STEINBERG;
    private final MapPalette palette;

    public MapTileEncoder() { this(MapPalette.vanilla()); }

    MapTileEncoder(MapPalette palette) { this.palette = palette; }

    public EncodedPhoto encode(CapturedFrame frame) {
        return encode(frame, DitheringMode.OFF);
    }

    public EncodedPhoto encode(CapturedFrame frame, DitheringMode ditheringMode) {
        return encode(frame.image(), frame.gridSize(), ditheringMode);
    }

    public EncodedPhoto encode(ArgbImage source) {
        return encode(source, DitheringMode.OFF);
    }

    public EncodedPhoto encode(ArgbImage source, DitheringMode ditheringMode) {
        int gridWidth = Math.max(1, (source.width() + 127) / 128);
        int gridHeight = Math.max(1, (source.height() + 127) / 128);
        return encode(source, gridWidth, gridHeight, ditheringMode);
    }

    public ArgbImage palettePreview(ArgbImage source, DitheringMode ditheringMode) {
        return palettePreview(encode(source, ditheringMode));
    }

    public ArgbImage palettePreview(EncodedPhoto photo) {
        int width = photo.gridWidth() * 128;
        ArgbImage preview = new ArgbImage(width, photo.gridHeight() * 128);
        int[] pixels = preview.pixels();
        for (int tileY = 0; tileY < photo.gridHeight(); tileY++) for (int tileX = 0; tileX < photo.gridWidth(); tileX++) {
            byte[] tile = photo.tiles().get(tileY * photo.gridWidth() + tileX);
            for (int y = 0; y < 128; y++) {
                int row = (tileY * 128 + y) * width + tileX * 128;
                for (int x = 0; x < 128; x++) pixels[row + x] = palette.argb(tile[y * 128 + x]);
            }
        }
        return preview;
    }

    /** Renders the complete source image directly to the single map tile used by a photo bag. */
    public byte[] bagPreview(ArgbImage source, DitheringMode ditheringMode) {
        return encode(source, 1, 1, ditheringMode).tiles().getFirst();
    }

    private EncodedPhoto encode(ArgbImage source, int gridSize, DitheringMode ditheringMode) {
        int expectedSize = gridSize * 128;
        if (source.width() != expectedSize || source.height() != expectedSize) {
            throw new IllegalArgumentException("prepared frame size must match server grid");
        }
        return encode(source, gridSize, gridSize, ditheringMode);
    }

    private EncodedPhoto encode(ArgbImage source, int gridWidth, int gridHeight, DitheringMode ditheringMode) {
        if (ditheringMode == null) throw new IllegalArgumentException("dithering mode is required");
        int targetWidth = gridWidth * 128;
        int targetHeight = gridHeight * 128;
        byte[] pixels = ditheringMode == DitheringMode.FLOYD_STEINBERG
                ? floydSteinbergPixels(source, targetWidth, targetHeight)
                : nearestColorPixels(source, targetWidth, targetHeight);
        List<byte[]> tiles = new ArrayList<>(gridWidth * gridHeight);
        for (int tileY = 0; tileY < gridHeight; tileY++) for (int tileX = 0; tileX < gridWidth; tileX++) {
            byte[] tile = new byte[16_384];
            for (int y = 0; y < 128; y++) {
                System.arraycopy(pixels, (tileY * 128 + y) * targetWidth + tileX * 128, tile, y * 128, 128);
            }
            tiles.add(tile);
        }
        return new EncodedPhoto(gridWidth, gridHeight, List.copyOf(tiles));
    }

    private byte[] nearestColorPixels(ArgbImage source, int targetWidth, int targetHeight) {
        byte[] pixels = new byte[targetWidth * targetHeight];
        for (int y = 0; y < targetHeight; y++) { checkCancelled(); for (int x = 0; x < targetWidth; x++) {
            int argb = source.argb(sourceX(source, x, targetWidth), sourceY(source, y, targetHeight));
            pixels[y * targetWidth + x] = (argb >>> 24) == 0 ? 0 : (byte) palette.nearestId((argb >>> 16) & 0xff, (argb >>> 8) & 0xff, argb & 0xff);
        } }
        return pixels;
    }

    private byte[] floydSteinbergPixels(ArgbImage source, int targetWidth, int targetHeight) {
        byte[] pixels = new byte[targetWidth * targetHeight];
        double[] currentRed = new double[targetWidth + 2], currentGreen = new double[targetWidth + 2], currentBlue = new double[targetWidth + 2];
        double[] nextRed = new double[targetWidth + 2], nextGreen = new double[targetWidth + 2], nextBlue = new double[targetWidth + 2];
        for (int y = 0; y < targetHeight; y++) {
            checkCancelled();
            for (int x = 0; x < targetWidth; x++) {
                int argb = source.argb(sourceX(source, x, targetWidth), sourceY(source, y, targetHeight));
                if ((argb >>> 24) == 0) {
                    pixels[y * targetWidth + x] = 0;
                    continue;
                }
                int red = clamp(((argb >>> 16) & 0xff) + currentRed[x + 1]);
                int green = clamp(((argb >>> 8) & 0xff) + currentGreen[x + 1]);
                int blue = clamp((argb & 0xff) + currentBlue[x + 1]);
                int id = palette.nearestId(red, green, blue);
                pixels[y * targetWidth + x] = (byte) id;
                int color = palette.rgb(id);
                distribute(red - ((color >>> 16) & 0xff), currentRed, nextRed, x);
                distribute(green - ((color >>> 8) & 0xff), currentGreen, nextGreen, x);
                distribute(blue - (color & 0xff), currentBlue, nextBlue, x);
            }
            double[] previousRed = currentRed; currentRed = nextRed; nextRed = previousRed; Arrays.fill(nextRed, 0.0);
            double[] previousGreen = currentGreen; currentGreen = nextGreen; nextGreen = previousGreen; Arrays.fill(nextGreen, 0.0);
            double[] previousBlue = currentBlue; currentBlue = nextBlue; nextBlue = previousBlue; Arrays.fill(nextBlue, 0.0);
        }
        return pixels;
    }

    private static void distribute(double error, double[] current, double[] next, int x) {
        current[x + 2] += error * 7.0 / 16.0;
        next[x] += error * 3.0 / 16.0;
        next[x + 1] += error * 5.0 / 16.0;
        next[x + 2] += error / 16.0;
    }

    private static int sourceX(ArgbImage source, int x, int targetWidth) {
        return Math.min(source.width() - 1, x * source.width() / targetWidth);
    }

    private static int sourceY(ArgbImage source, int y, int targetHeight) {
        return Math.min(source.height() - 1, y * source.height() / targetHeight);
    }

    private static int clamp(double value) { return (int) Math.max(0, Math.min(255, Math.round(value))); }
    private static void checkCancelled() { if (Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException(); }

    public enum DitheringMode { OFF, FLOYD_STEINBERG }

    public record EncodedPhoto(int gridWidth, int gridHeight, List<byte[]> tiles) { }
}
