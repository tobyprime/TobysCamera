package dev.tobyscamera.fabric.camera;

import com.mojang.blaze3d.platform.NativeImage;

/** Bridges camera rasters and Minecraft-owned native images. */
public final class NativeImageConverter {
    private NativeImageConverter() { }

    public static NativeImage fromArgb(ArgbImage source) {
        NativeImage image = new NativeImage(source.width(), source.height(), false);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                image.setPixel(x, y, NativePixelFormat.toAbgr(source.argb(x, y)));
            }
        }
        return image;
    }

    /** A read-only ARGB view of {@code image}; it must stay open while the view is read. */
    public static ImageResampler.PixelSource view(NativeImage image) {
        return new ImageResampler.PixelSource() {
            @Override public int width() { return image.getWidth(); }
            @Override public int height() { return image.getHeight(); }
            @Override public int argb(int x, int y) { return NativePixelFormat.toArgb(image.getPixel(x, y)); }
        };
    }
}
