package dev.tobyscamera.fabric.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.platform.NativeImage;
import org.junit.jupiter.api.Test;

class NativeImageConverterTest {
    @Test
    void preservesArgbPixelsWhenCreatingANativeImage() {
        ArgbImage source = new ArgbImage(2, 1);
        source.setRGB(1, 0, 0xFF112233);

        try (NativeImage image = NativeImageConverter.fromArgb(source)) {
            assertEquals(2, image.getWidth());
            assertEquals(1, image.getHeight());
            assertEquals(0xFF112233, NativePixelFormat.toArgb(image.getPixel(1, 0)));
        }
    }
}
