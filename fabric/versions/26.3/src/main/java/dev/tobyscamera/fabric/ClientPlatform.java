package dev.tobyscamera.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import dev.tobyscamera.fabric.net.CameraPayload;
import dev.tobyscamera.fabric.viewfinder.ViewfinderOverlay;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

final class ClientPlatform {
    private ClientPlatform() {
    }

    static KeyMapping registerKeyMapping(KeyMapping keyMapping) {
        return KeyMappingHelper.registerKeyMapping(keyMapping);
    }

    static void registerPayloads() {
        PayloadTypeRegistry.serverboundPlay().register(CameraPayload.TYPE, CameraPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(CameraPayload.TYPE, CameraPayload.CODEC);
    }

    static void registerViewfinderHud(ViewfinderOverlay overlay) {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("tobyscamera", "viewfinder"), (graphics, delta) -> overlay.extractRenderState(graphics));
    }

    static Screen screen(Minecraft client) {
        return client.gui.screen();
    }

    static void setScreen(Minecraft client, Screen screen) {
        client.gui.setScreen(screen);
    }

    static void takeScreenshot(Minecraft client, Consumer<NativeImage> consumer) {
        Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), consumer);
    }

    /** Shows a short status line above the hotbar. */
    static void showActionBar(Minecraft client, Component message) {
        if (client.player != null) client.player.sendOverlayMessage(message);
    }
}
