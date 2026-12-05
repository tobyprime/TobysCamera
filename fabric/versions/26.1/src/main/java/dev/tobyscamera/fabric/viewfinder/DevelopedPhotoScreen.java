package dev.tobyscamera.fabric.viewfinder;

import com.mojang.blaze3d.platform.NativeImage;
import dev.tobyscamera.fabric.camera.NativeImageConverter;
import dev.tobyscamera.fabric.camera.PhotoGallery;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Shows the developed photograph at full quality; map processing happens later in the gallery. */
public final class DevelopedPhotoScreen extends Screen {
    private final PhotoGallery.Entry entry;
    private final Runnable continueAction;
    private final Runnable galleryAction;
    private Identifier textureId;
    private boolean released;
    private int imageWidth;
    private int imageHeight;

    public DevelopedPhotoScreen(PhotoGallery.Entry entry, Runnable continueAction, Runnable galleryAction) {
        super(Component.translatable("tobyscamera.developed.title"));
        this.entry = entry;
        this.continueAction = continueAction;
        this.galleryAction = galleryAction;
    }

    @Override
    protected void init() {
        textureId = Identifier.fromNamespaceAndPath("tobyscamera", "developed/" + UUID.randomUUID());
        released = false;
        imageWidth = entry.image().getWidth();
        imageHeight = entry.image().getHeight();
        NativeImage image = NativeImageConverter.fromBufferedImage(entry.image());
        minecraft.getTextureManager().register(textureId, new DynamicTexture(() -> "tobyscamera-developed", image));
        int buttonY = height - 32;
        addRenderableWidget(Button.builder(Component.translatable("tobyscamera.developed.continue"), button -> close())
                .bounds(width / 2 - 155, buttonY, 150, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("tobyscamera.developed.gallery"), button -> galleryAction.run())
                .bounds(width / 2 + 5, buttonY, 150, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        extractTransparentBackground(graphics);
        PreviewScreen.TextureBlit blit = PreviewScreen.textureBlit(20, 20, imageWidth, imageHeight, width - 40, height - 100);
        graphics.blit(RenderPipelines.GUI_TEXTURED, textureId, blit.left(), blit.top(), 0.0f, 0.0f,
                blit.width(), blit.height(), blit.sourceWidth(), blit.sourceHeight(), blit.textureWidth(), blit.textureHeight());
        graphics.centeredText(font, Component.translatable("tobyscamera.developed.help"), width / 2, blit.top() + blit.height() + 6, 0xFFFFFFFF);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        close();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        releaseTexture();
    }

    private void close() {
        continueAction.run();
    }

    private void releaseTexture() {
        if (!released && textureId != null) {
            minecraft.getTextureManager().release(textureId);
            released = true;
        }
    }
}
