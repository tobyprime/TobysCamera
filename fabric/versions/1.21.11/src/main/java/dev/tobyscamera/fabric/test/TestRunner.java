package dev.tobyscamera.fabric.test;

import dev.tobyscamera.fabric.TobysCameraClient;
import dev.tobyscamera.fabric.photography.CameraController;
import dev.tobyscamera.fabric.photography.CameraMode;
import dev.tobyscamera.fabric.photography.CameraLadders;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Runs the lens calibration series without any further player input. */
public final class TestRunner {
    private record Shot(float focalMm, float fstop, float focusM, String name) {
    }

    private static final DateTimeFormatter RUN_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss", Locale.ROOT);

    private static final List<Shot> SHOTS = List.of(
            // Aperture sweep at 50 mm, focused on the middle subject.
            new Shot(50f, 1.86f, 2f, "aperture_f1.86"),
            new Shot(50f, 2.8f, 2f, "aperture_f2.8"),
            new Shot(50f, 4f, 2f, "aperture_f4"),
            new Shot(50f, 5.6f, 2f, "aperture_f5.6"),
            new Shot(50f, 8f, 2f, "aperture_f8"),
            new Shot(50f, 11f, 2f, "aperture_f11"),
            new Shot(50f, 16f, 2f, "aperture_f16"),
            // Focal sweep at the widest aperture.
            new Shot(16f, 1.86f, 2f, "focal_16mm"),
            new Shot(24f, 1.86f, 2f, "focal_24mm"),
            new Shot(35f, 1.86f, 2f, "focal_35mm"),
            new Shot(50f, 1.86f, 2f, "focal_50mm"),
            new Shot(85f, 1.86f, 2f, "focal_85mm"),
            new Shot(135f, 1.86f, 2f, "focal_135mm"),
            new Shot(200f, 1.86f, 2f, "focal_200mm"),
            // Long focal close focus: the scaled prescription cannot reach
            // 0.5 m from the entrance pupil here, so this also exposes the
            // physical minimum-focus clamp.
            new Shot(200f, 1.86f, 0.5f, "focal_200mm_close"),
            // Focus sweep at 50 mm, widest aperture.
            new Shot(50f, 1.86f, 0.5f, "focus_0.5m"),
            new Shot(50f, 1.86f, 1f, "focus_1m"),
            new Shot(50f, 1.86f, 2f, "focus_2m"),
            new Shot(50f, 1.86f, 5f, "focus_5m"),
            new Shot(50f, 1.86f, CameraLadders.INFINITY_FOCUS, "focus_infinity"));

    private static boolean active;
    private static boolean tickRegistered;
    private static int phase;
    private static int waitTicks;
    private static int index;
    private static int timeoutTicks;
    private static Shot current;
    private static Path outputDir;

    private static final int PHASE_WAIT_BUILD = 0;
    private static final int PHASE_WAIT_NEXT = 1;
    private static final int PHASE_SETTLE = 2;
    private static final int PHASE_WAIT_CAPTURE = 3;

    private TestRunner() {
    }

    public static void start(Minecraft client) {
        CameraController camera = TobysCameraClient.camera();
        if (camera == null || client.player == null) {
            client.player.displayClientMessage(Component.literal("Test run: camera not ready"), false);
            return;
        }
        if (active) {
            client.player.displayClientMessage(Component.literal("Test run already active"), false);
            return;
        }

        outputDir = client.gameDirectory.toPath()
                .resolve("test-output")
                .resolve(LocalDateTime.now().format(RUN_TIME));
        TobysCameraClient.beginTestMode(outputDir);
        camera.setRealMode(true);
        camera.setMode(CameraMode.M);
        camera.setFocusAuto(false);
        camera.setIso(400f);
        camera.setShutter(1f / 125f);
        camera.setWhiteBalance(6500f);
        camera.setGrain(0f);
        camera.setVignette(0f);

        active = true;
        index = 0;
        phase = PHASE_WAIT_BUILD;
        waitTicks = 400; // Iris compiles the pack asynchronously after selection.
        timeoutTicks = 0;
        client.player.connection.sendCommand("execute at @s run function tobysoptics:build");
        client.player.displayClientMessage(Component.literal(
                "Test run started; output: " + client.gameDirectory.toPath().relativize(outputDir)), false);

        if (!tickRegistered) {
            tickRegistered = true;
            ClientTickEvents.END_CLIENT_TICK.register(TestRunner::tick);
        }
    }

    private static void tick(Minecraft client) {
        if (!active) return;
        if (client.player == null) {
            stop(client, "player disconnected");
            return;
        }

        if (phase == PHASE_WAIT_BUILD) {
            CameraController camera = TobysCameraClient.camera();
            if (camera != null && camera.isPackActive()) {
                if (!TobysCameraClient.openViewfinderForTest()) {
                    stop(client, "could not open the viewfinder");
                    return;
                }
                phase = PHASE_WAIT_NEXT;
                waitTicks = 8;
                return;
            }
            if (--waitTicks > 0) return;
            stop(client, "shader pack inactive after wait (status=" + (camera == null ? "null" : camera.bridgeStatus())
                    + ", pack=" + (camera == null ? "" : camera.packName())
                    + ", sentinel=" + (camera == null ? "?" : camera.meter().packSentinel())
                    + ", " + dev.tobyscamera.fabric.compat.IrisBridge.diagnostic()
                    + ", error=" + dev.tobyscamera.fabric.compat.IrisBridge.storedError() + ")");
            return;
        }

        if (phase == PHASE_WAIT_NEXT) {
            if (--waitTicks > 0) return;
            if (index >= SHOTS.size()) {
                finish(client);
                return;
            }
            current = SHOTS.get(index);
            CameraController camera = TobysCameraClient.camera();
            camera.setFocalLength(current.focalMm());
            camera.setAperture(current.fstop());
            camera.setFocus(current.focusM());
            TobysCameraClient.setTestShotName(current.name());
            // CameraController computes its effective values at the start of the
            // client tick, before this handler runs. Freezing the exposure in the
            // same tick would therefore capture the previous shot's settings, so
            // let one full tick recompute and push them first.
            phase = PHASE_SETTLE;
            waitTicks = 2;
            return;
        }

        if (phase == PHASE_SETTLE) {
            if (--waitTicks > 0) return;
            CameraController camera = TobysCameraClient.camera();
            if (camera == null || !TobysCameraClient.triggerTestCapture()) {
                stop(client, "capture could not start at " + current.name());
                return;
            }
            phase = PHASE_WAIT_CAPTURE;
            timeoutTicks = 600; // 30 s at 20 ticks/s
            return;
        }

        if (phase == PHASE_WAIT_CAPTURE) {
            if (--timeoutTicks <= 0) {
                client.player.displayClientMessage(Component.literal(
                        "Test run: timeout at " + current.name()), false);
                index++;
                phase = PHASE_WAIT_NEXT;
                waitTicks = 4;
                return;
            }
            if (TobysCameraClient.takeTestCaptureDone()) {
                String path = TobysCameraClient.takeTestCapturePath();
                client.player.displayClientMessage(Component.literal(
                        "Test " + (index + 1) + "/" + SHOTS.size() + " " + current.name()
                                + (path.isEmpty() ? " (not written)" : " -> " + path)), false);
                index++;
                phase = PHASE_WAIT_NEXT;
                waitTicks = 4;
            }
        }
    }

    private static void finish(Minecraft client) {
        TobysCameraClient.endTestMode();
        TobysCameraClient.closeViewfinder();
        active = false;
        if (client.player != null) {
            client.player.displayClientMessage(Component.literal(
                    "Test run complete: " + SHOTS.size() + " shots -> " + outputDir), false);
        }
    }

    private static void stop(Minecraft client, String reason) {
        TobysCameraClient.endTestMode();
        TobysCameraClient.closeViewfinder();
        active = false;
        if (client.player != null) {
            client.player.displayClientMessage(Component.literal("Test run stopped: " + reason), false);
        }
    }
}
