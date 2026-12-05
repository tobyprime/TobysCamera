package dev.tobyscamera.fabric.test;

import com.mojang.brigadier.arguments.FloatArgumentType;
import dev.tobyscamera.fabric.TobysCameraClient;
import dev.tobyscamera.fabric.compat.IrisBridge;
import dev.tobyscamera.fabric.photography.CameraController;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

/**
 * Client-side test commands. These only set up the calibration scene and the
 * camera; they never run automatically. The camera shutter remains manual.
 */
public final class TestCommands {
    private TestCommands() {
    }

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ClientCommandManager.literal("tobysoptics")
                        .then(ClientCommandManager.literal("test")
                                .then(ClientCommandManager.literal("build")
                                        .executes(context -> runFunction(context.getSource(),
                                                "execute at @s run function tobysoptics:build", "calibration scene built")))
                                .then(ClientCommandManager.literal("conditions")
                                        .executes(context -> runFunction(context.getSource(),
                                                "function tobysoptics:conditions", "test conditions applied")))
                                .then(ClientCommandManager.literal("clear")
                                        .executes(context -> runFunction(context.getSource(),
                                                "execute at @s run function tobysoptics:clear", "calibration scene cleared")))
                                .then(ClientCommandManager.literal("lens")
                                        .then(ClientCommandManager.argument("focal", FloatArgumentType.floatArg(1.0f, 500.0f))
                                                .then(ClientCommandManager.argument("fstop", FloatArgumentType.floatArg(0.7f, 32.0f))
                                                        .then(ClientCommandManager.argument("focus", FloatArgumentType.floatArg(0.1f, 1000.0f))
                                                                .executes(context -> {
                                                                    CameraController camera = TobysCameraClient.camera();
                                                                    if (camera == null) {
                                                                        context.getSource().sendError(Component.literal("camera unavailable"));
                                                                        return 0;
                                                                    }
                                                                    camera.setRealMode(true);
                                                                    camera.setFocalLength(FloatArgumentType.getFloat(context, "focal"));
                                                                    camera.setAperture(FloatArgumentType.getFloat(context, "fstop"));
                                                                    camera.setFocus(FloatArgumentType.getFloat(context, "focus"));
                                                                    context.getSource().sendFeedback(Component.literal(
                                                                            "lens set: focal=" + FloatArgumentType.getFloat(context, "focal")
                                                                                    + "mm f/" + FloatArgumentType.getFloat(context, "fstop")
                                                                                    + " focus=" + FloatArgumentType.getFloat(context, "focus") + "m"));
                                                                    return 1;
                                                                })))))
                                .then(ClientCommandManager.literal("view")
                                        .executes(context -> {
                                            boolean opened = TobysCameraClient.openViewfinderForTest();
                                            context.getSource().sendFeedback(Component.literal(
                                                    opened ? "viewfinder opened" : "hold the camera item first"));
                                            return opened ? 1 : 0;
                                        }))
                                .then(ClientCommandManager.literal("capture")
                                        .executes(context -> {
                                            boolean started = TobysCameraClient.triggerTestCapture();
                                            context.getSource().sendFeedback(Component.literal(
                                                    started ? "capture started" : "open the viewfinder and hold the camera first"));
                                            return started ? 1 : 0;
                                        })
                                )
                                .then(ClientCommandManager.literal("status")
                                        .executes(context -> {
                                            CameraController camera = TobysCameraClient.camera();
                                            if (camera == null) return 0;
                                            context.getSource().sendFeedback(Component.literal(
                                                    "status=" + camera.bridgeStatus()
                                                            + " pack=" + camera.packName()
                                                            + " meter=" + camera.meter().usable()
                                                            + " sentinel=" + camera.meter().packSentinel()
                                                            + " " + IrisBridge.diagnostic()
                                                            + " error=" + IrisBridge.storedError()));
                                            return 1;
                                        })
                                )
                                .then(ClientCommandManager.literal("run")
                                        .executes(context -> {
                                            TestRunner.start(context.getSource().getClient());
                                            return 1;
                                        })
                                )
                        )
                ));
    }

    private static int runFunction(FabricClientCommandSource source, String command, String message) {
        if (source.getClient().player == null) return 0;
        source.getClient().player.connection.sendCommand(command);
        source.sendFeedback(Component.literal(message));
        return 1;
    }
}
