package dev.tobyscamera.fabric.viewfinder;

import com.mojang.blaze3d.platform.NativeImage;
import dev.tobyscamera.fabric.camera.NativeImageConverter;
import dev.tobyscamera.fabric.camera.PhotoGallery;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Session-local gallery; photos can only enter it through the capture pipeline. */
public final class PhotoGalleryScreen extends Screen {
    private final List<PhotoGallery.Entry> entries;
    private final Consumer<PhotoGallery.Entry> printAction;
    private final Runnable closeAction;
    private int selected;
    private Identifier textureId;
    private boolean released;
    private int imageWidth;
    private int imageHeight;
    private Button printButton;

    public PhotoGalleryScreen(List<PhotoGallery.Entry> entries, Consumer<PhotoGallery.Entry> printAction, Runnable closeAction) {
        super(Component.translatable("tobyscamera.gallery.title"));
        this.entries = List.copyOf(entries);
        this.printAction = printAction;
        this.closeAction = closeAction;
        this.selected = this.entries.size() - 1;
    }

    @Override
    protected void init() {
        if (entries.isEmpty()) {
            addRenderableWidget(Button.builder(Component.translatable("tobyscamera.gallery.close"), button -> onClose())
                    .bounds(width / 2 - 75, height - 32, 150, 20).build());
            return;
        }
        selected = Math.clamp(selected, 0, entries.size() - 1);
        registerCurrentTexture();
        int buttonY = height - 32;
        addRenderableWidget(Button.builder(Component.literal("<"), button -> move(-1))
                .bounds(width / 2 - 224, buttonY, 40, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), button -> move(1))
                .bounds(width / 2 - 178, buttonY, 40, 20).build());
        printButton = addRenderableWidget(Button.builder(Component.translatable("tobyscamera.gallery.print"), button -> printSelected())
                .bounds(width / 2 - 70, buttonY, 140, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("tobyscamera.gallery.close"), button -> onClose())
                .bounds(width / 2 + 78, buttonY, 90, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        extractTransparentBackground(graphics);
        if (entries.isEmpty()) {
            graphics.centeredText(font, Component.translatable("tobyscamera.gallery.empty"), width / 2, height / 2, 0xFFFFFFFF);
            super.extractRenderState(graphics, mouseX, mouseY, partialTick);
            return;
        }
        PreviewScreen.TextureBlit blit = PreviewScreen.textureBlit(20, 40, imageWidth, imageHeight, width - 40, height - 110);
        graphics.blit(RenderPipelines.GUI_TEXTURED, textureId, blit.left(), blit.top(), 0.0f, 0.0f,
                blit.width(), blit.height(), blit.sourceWidth(), blit.sourceHeight(), blit.textureWidth(), blit.textureHeight());
        PhotoGallery.Entry entry = entries.get(selected);
        Component label = Component.translatable("tobyscamera.gallery.counter", selected + 1, entries.size(), entry.capturedAt().toString());
        graphics.centeredText(font, label, width / 2, 20, 0xFFFFFFFF);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        releaseTexture();
        closeAction.run();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        releaseTexture();
    }

    private void move(int delta) {
        if (entries.isEmpty()) return;
        selected = Math.clamp(selected + delta, 0, entries.size() - 1);
        registerCurrentTexture();
    }

    private void printSelected() {
        if (entries.isEmpty() || printButton == null) return;
        PhotoGallery.Entry entry = entries.get(selected);
        releaseTexture();
        printAction.accept(entry);
    }

    private void registerCurrentTexture() {
        if (entries.isEmpty()) return;
        releaseTexture();
        textureId = Identifier.fromNamespaceAndPath("tobyscamera", "gallery/" + UUID.randomUUID());
        released = false;
        PhotoGallery.Entry entry = entries.get(selected);
        imageWidth = entry.image().getWidth();
        imageHeight = entry.image().getHeight();
        NativeImage image = NativeImageConverter.fromBufferedImage(entry.image());
        minecraft.getTextureManager().register(textureId, new DynamicTexture(() -> "tobyscamera-gallery", image));
        if (printButton != null) printButton.active = true;
    }

    private void releaseTexture() {
        if (!released && textureId != null) {
            minecraft.getTextureManager().release(textureId);
            released = true;
        }
    }
}
