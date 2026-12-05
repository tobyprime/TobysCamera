package dev.tobyscamera.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import dev.tobyscamera.common.protocol.PacketCodec;
import dev.tobyscamera.common.protocol.Packets;
import dev.tobyscamera.fabric.camera.CameraComposition;
import dev.tobyscamera.fabric.camera.CapturedFrame;
import dev.tobyscamera.fabric.camera.CompositionCropProcessor;
import dev.tobyscamera.fabric.camera.HeldCameraChecker;
import dev.tobyscamera.fabric.camera.PhotoGallery;
import dev.tobyscamera.fabric.camera.NativePixelFormat;
import dev.tobyscamera.fabric.camera.PhotoRenderPolicy;
import dev.tobyscamera.fabric.camera.PhotoUploadController;
import dev.tobyscamera.fabric.camera.ResizeToGridProcessor;
import dev.tobyscamera.fabric.camera.UploadProgress;
import dev.tobyscamera.fabric.input.CameraKeyBindings;
import dev.tobyscamera.fabric.input.CameraKeyCategory;
import dev.tobyscamera.fabric.input.ShutterMouseInput;
import dev.tobyscamera.fabric.net.CameraPayload;
import dev.tobyscamera.fabric.photography.CameraController;
import dev.tobyscamera.fabric.photography.CameraSnapshot;
import dev.tobyscamera.fabric.photography.LocalPhotoWriter;
import dev.tobyscamera.fabric.viewfinder.CameraControlsScreen;
import dev.tobyscamera.fabric.viewfinder.PhotoGalleryScreen;
import dev.tobyscamera.fabric.viewfinder.CaptureService;
import dev.tobyscamera.fabric.viewfinder.PreviewScreen;
import dev.tobyscamera.fabric.viewfinder.ViewfinderControlsScreen;
import dev.tobyscamera.fabric.viewfinder.ViewfinderInputController;
import dev.tobyscamera.fabric.viewfinder.ViewfinderOverlay;
import dev.tobyscamera.fabric.viewfinder.ViewfinderSession;
import dev.tobyscamera.fabric.viewfinder.ViewfinderSettings;
import dev.tobyscamera.fabric.viewfinder.ViewfinderSettingsStore;
import dev.tobyscamera.fabric.viewfinder.ExposureClock;
import dev.tobyscamera.fabric.viewfinder.ViewfinderState;
import dev.tobyscamera.fabric.test.TestCommands;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Screenshot;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.InteractionResult;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

/** Client camera flow for still photographs. */
public final class TobysCameraClient implements ClientModInitializer {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final PhotoUploadController UPLOADS = new PhotoUploadController();
    private static final ViewfinderSession VIEWFINDER = new ViewfinderSession();
    private static final CaptureService CAPTURE = new CaptureService();
    private static volatile dev.tobyscamera.fabric.camera.CameraComposition captureComposition
            = dev.tobyscamera.fabric.camera.CameraComposition.DEFAULT;
    private static volatile boolean testMode;
    private static volatile int testGridSize = 4;
    private static volatile Path testOutputDirectory;
    private static volatile String testShotName = "shot";
    private static volatile boolean testCaptureDone;
    private static volatile String testCapturePath = "";
    private static final LocalPhotoWriter PHOTO_WRITER = new LocalPhotoWriter();
    private static final ExecutorService PHOTO_PROCESSOR_EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "TobysCamera photo processor");
        thread.setDaemon(true);
        return thread;
    });
    private static ViewfinderSettingsStore settingsStore;
    private static ViewfinderSettings pendingSettings;
    private static long settingsSaveAfterMillis;
    private static CameraController CAMERA;
    private static ViewfinderOverlay OVERLAY;
    private static final ViewfinderInputController INPUTS = new ViewfinderInputController(
            VIEWFINDER, TobysCameraClient::heldCameraGridSize, TobysCameraClient::startLocalCapture);
    private static final KeyMapping VIEWFINDER_KEY = ClientPlatform.registerKeyMapping(new KeyMapping(
            "key.tobyscamera.viewfinder", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, CameraKeyCategory.value()));
    private static final KeyMapping GRID_KEY = ClientPlatform.registerKeyMapping(new KeyMapping(
            "key.tobyscamera.grid", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CameraKeyCategory.value()));
    private static final KeyMapping ZOOM_IN_KEY = ClientPlatform.registerKeyMapping(new KeyMapping(
            "key.tobyscamera.zoom_in", InputConstants.Type.KEYSYM, CameraKeyBindings.defaultZoomInKey(), CameraKeyCategory.value()));
    private static final KeyMapping ZOOM_OUT_KEY = ClientPlatform.registerKeyMapping(new KeyMapping(
            "key.tobyscamera.zoom_out", InputConstants.Type.KEYSYM, CameraKeyBindings.defaultZoomOutKey(), CameraKeyCategory.value()));
    private static final KeyMapping SHUTTER_KEY = ClientPlatform.registerKeyMapping(CameraKeyBindings.shutter());
    private static final KeyMapping COMPOSITION_KEY = ClientPlatform.registerKeyMapping(new KeyMapping(
            "key.tobyscamera.composition", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CameraKeyCategory.value()));
    private static final KeyMapping CAMERA_KEY = ClientPlatform.registerKeyMapping(new KeyMapping(
            "key.tobyscamera.camera_panel", InputConstants.Type.KEYSYM, CameraKeyBindings.defaultCameraPanelKey(), CameraKeyCategory.value()));
    private static final KeyMapping AUTOFOCUS_KEY = ClientPlatform.registerKeyMapping(new KeyMapping(
            "key.tobyscamera.autofocus", InputConstants.Type.KEYSYM, CameraKeyBindings.defaultAutofocusKey(), CameraKeyCategory.value()));
    private static final KeyMapping AE_LOCK_KEY = ClientPlatform.registerKeyMapping(new KeyMapping(
            "key.tobyscamera.ae_lock", InputConstants.Type.KEYSYM, CameraKeyBindings.defaultAeLockKey(), CameraKeyCategory.value()));
    private static final KeyMapping GALLERY_KEY = ClientPlatform.registerKeyMapping(new KeyMapping(
            "key.tobyscamera.gallery", InputConstants.Type.KEYSYM, CameraKeyBindings.defaultGalleryKey(), CameraKeyCategory.value()));
    private static final KeyMapping DEBUG_KEY = ClientPlatform.registerKeyMapping(new KeyMapping(
            "key.tobyscamera.debug_view", InputConstants.Type.KEYSYM, CameraKeyBindings.defaultDebugViewKey(), CameraKeyCategory.value()));
    private static final KeyMapping FLASH_KEY = ClientPlatform.registerKeyMapping(new KeyMapping(
            "key.tobyscamera.flash", InputConstants.Type.KEYSYM, CameraKeyBindings.defaultFlashKey(), CameraKeyCategory.value()));

    @Override
    public void onInitializeClient() {
        settingsStore = new ViewfinderSettingsStore(FabricLoader.getInstance().getConfigDir().resolve("tobyscamera-client.properties"));
        CAMERA = new CameraController(FabricLoader.getInstance().getConfigDir().resolve("tobyscamera-camera.properties"));
        OVERLAY = new ViewfinderOverlay(VIEWFINDER, ZOOM_IN_KEY, ZOOM_OUT_KEY, GRID_KEY, COMPOSITION_KEY, SHUTTER_KEY,
                TobysCameraClient::heldCameraFilm, TobysCameraClient::heldCameraGridSize,
                TobysCameraClient::uploadProgress, CAMERA, CAMERA_KEY, AUTOFOCUS_KEY, AE_LOCK_KEY);
        VIEWFINDER.applySettings(settingsStore.load());
        VIEWFINDER.setSettingsListener(settings -> { pendingSettings = settings; settingsSaveAfterMillis = System.currentTimeMillis() + 300L; });
        ClientPlatform.registerPayloads();
        ClientPlatform.registerViewfinderHud(OVERLAY);
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!level.isClientSide() || !HeldCameraChecker.isCamera(player.getItemInHand(hand))) return InteractionResult.PASS;
            if (VIEWFINDER.state() == ViewfinderState.CLOSED) VIEWFINDER.open();
            return InteractionResult.FAIL;
        });
        ClientPlayNetworking.registerGlobalReceiver(CameraPayload.TYPE,
                (payload, context) -> handleServerPacket(PacketCodec.decode(payload.data())));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> resetPlayConnectionState());
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> resetPlayConnectionState());
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        TestCommands.register();
    }

    private static void handleServerPacket(dev.tobyscamera.common.protocol.CameraPacket packet) {
        UPLOADS.handleServerPacket(packet);
        if (packet instanceof Packets.RateLimited || packet instanceof Packets.UploadRejected || packet instanceof Packets.PhotoCreated) {
            VIEWFINDER.finishUpload();
        }
    }

    private void tick(net.minecraft.client.Minecraft client) {
        savePendingSettings();
        OVERLAY.tick();
        if (client.player == null) {
            VIEWFINDER.close();
            CAMERA.cancelCapture();
            return;
        }
        boolean holdingCamera = testMode
                || HeldCameraChecker.isCamera(client.player.getMainHandItem())
                || HeldCameraChecker.isCamera(client.player.getOffhandItem());
        if (VIEWFINDER.state() != ViewfinderState.CLOSED && !holdingCamera) {
            VIEWFINDER.close();
            CAMERA.cancelCapture();
        }
        if (CAMERA.isCaptureActive() && VIEWFINDER.state() != ViewfinderState.CAPTURING) {
            // The viewfinder was closed or replaced during the exposure; release
            // the fixed-rate clock and restore the server tick rate.
            CAMERA.cancelCapture();
        }
        CAMERA.tick(client, VIEWFINDER.zoomActive(), AUTOFOCUS_KEY.isDown());
        while (VIEWFINDER_KEY.consumeClick()) {
            if (VIEWFINDER.state() == ViewfinderState.CLOSED && holdingCamera) VIEWFINDER.open(); else VIEWFINDER.close();
            if (VIEWFINDER.state() == ViewfinderState.CLOSED) CAMERA.cancelCapture();
        }
        while (GRID_KEY.consumeClick()) if (VIEWFINDER.state() == ViewfinderState.VIEWFINDER) VIEWFINDER.cycleGrid();
        while (CAMERA_KEY.consumeClick()) toggleCameraPanel(client);
        while (AUTOFOCUS_KEY.consumeClick()) CAMERA.triggerAutoFocus(client);
        while (AE_LOCK_KEY.consumeClick()) CAMERA.toggleAeLock();
        while (GALLERY_KEY.consumeClick()) toggleGallery(client);
        while (DEBUG_KEY.consumeClick()) cycleDebugView(client);
        while (FLASH_KEY.consumeClick()) toggleFlash(client);
        while (ZOOM_IN_KEY.consumeClick()) {
            if (VIEWFINDER.state() == ViewfinderState.VIEWFINDER) {
                if (CAMERA.isRealModeActive()) CAMERA.stepFocal(1.0f); else VIEWFINDER.adjustZoom(1.0);
            }
        }
        while (ZOOM_OUT_KEY.consumeClick()) {
            if (VIEWFINDER.state() == ViewfinderState.VIEWFINDER) {
                if (CAMERA.isRealModeActive()) CAMERA.stepFocal(-1.0f); else VIEWFINDER.adjustZoom(-1.0);
            }
        }
        while (COMPOSITION_KEY.consumeClick()) toggleCompositionEditor(client);
        if (VIEWFINDER.state() == ViewfinderState.CAPTURING) CAPTURE.tick();
        UPLOADS.tick();
    }

    private static void savePendingSettings() {
        if (pendingSettings == null || System.currentTimeMillis() < settingsSaveAfterMillis) return;
        try {
            settingsStore.save(pendingSettings);
            pendingSettings = null;
        } catch (IOException exception) {
            settingsSaveAfterMillis = System.currentTimeMillis() + 5_000L;
            LOGGER.warn("Could not save TobysCamera client settings", exception);
        }
    }

    public static void captureWorldBeforeHand(net.minecraft.client.Minecraft client) {
        if (CAMERA.usesIrisFramePath()) return;
        if (VIEWFINDER.state() != ViewfinderState.CAPTURING || !CAPTURE.captureReady()) return;
        int gridSize = CAPTURE.takeGridSize();
        CameraSnapshot snapshot = CAMERA.endCapture();
        VIEWFINDER.captureFinished();
        Screenshot.takeScreenshot(client.getMainRenderTarget(), nativeImage -> PHOTO_PROCESSOR_EXECUTOR.execute(() -> {
            processCapture(client, nativeImage, gridSize, snapshot);
        }));
    }

    /** Called by the Iris GUI hook after Iris has finished the world and before the GUI is drawn. */
    public static void captureIrisFrame() {
        if (CAMERA == null || !CAMERA.usesIrisFramePath()) return;
        if (VIEWFINDER.state() != ViewfinderState.CAPTURING || !CAPTURE.captureReady()) return;
        int gridSize = CAPTURE.takeGridSize();
        CameraSnapshot snapshot = CAMERA.endCapture();
        net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
        VIEWFINDER.captureFinished();
        Screenshot.takeScreenshot(client.getMainRenderTarget(), nativeImage -> PHOTO_PROCESSOR_EXECUTOR.execute(() -> {
            processCapture(client, nativeImage, gridSize, snapshot);
        }));
    }

    public static void beginTestMode(Path outputDirectory) {
        testMode = true;
        testGridSize = 4;
        testOutputDirectory = outputDirectory;
        testCaptureDone = false;
        testCapturePath = "";
    }

    public static void endTestMode() {
        testMode = false;
        testGridSize = 4;
        testOutputDirectory = null;
        testCaptureDone = false;
        testCapturePath = "";
    }

    public static boolean isTestMode() {
        return testMode;
    }

    public static void setTestShotName(String name) {
        testShotName = name == null || name.isBlank() ? "shot" : name;
        testCaptureDone = false;
        testCapturePath = "";
    }

    public static boolean takeTestCaptureDone() {
        boolean done = testCaptureDone;
        testCaptureDone = false;
        return done;
    }

    public static String takeTestCapturePath() {
        String path = testCapturePath;
        testCapturePath = "";
        return path;
    }

    /** Opens the viewfinder for the test command, if the player is holding a camera. */
    public static boolean openViewfinderForTest() {
        net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
        if (client.player == null) return false;
        boolean holding = testMode
                || HeldCameraChecker.isCamera(client.player.getMainHandItem())
                || HeldCameraChecker.isCamera(client.player.getOffhandItem());
        if (!holding) return false;
        if (VIEWFINDER.state() == ViewfinderState.CLOSED) VIEWFINDER.open();
        return VIEWFINDER.state() != ViewfinderState.CLOSED;
    }

    /** Starts a capture through the normal exposure path. Called by the test command. */
    public static boolean triggerTestCapture() {
        if (VIEWFINDER.state() != ViewfinderState.VIEWFINDER) return false;
        int gridSize = heldCameraGridSize();
        if (gridSize <= 0) return false;
        if (!VIEWFINDER.pressShutter(gridSize)) return false;
        startLocalCapture(gridSize);
        return true;
    }

    public static boolean closeViewfinder() {
        net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
        if (client.screen instanceof ViewfinderControlsScreen || client.screen instanceof CameraControlsScreen) {
            client.setScreen(null);
            return true;
        }
        return INPUTS.close();
    }

    private static void toggleCompositionEditor(net.minecraft.client.Minecraft client) {
        if (VIEWFINDER.state() != ViewfinderState.VIEWFINDER) return;
        if (client.screen instanceof ViewfinderControlsScreen) client.setScreen(null);
        else client.setScreen(new ViewfinderControlsScreen(VIEWFINDER, COMPOSITION_KEY, TobysCameraClient::heldCameraGridSize));
    }

    private static void toggleCameraPanel(net.minecraft.client.Minecraft client) {
        if (client.screen instanceof CameraControlsScreen) {
            client.setScreen(null);
            return;
        }
        if (VIEWFINDER.state() != ViewfinderState.VIEWFINDER && VIEWFINDER.state() != ViewfinderState.CAPTURING) return;
        client.setScreen(new CameraControlsScreen(CAMERA, CAMERA_KEY, AUTOFOCUS_KEY, AE_LOCK_KEY));
    }

    private static int heldCameraGridSize() {
        if (testMode) return Math.max(1, testGridSize);
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player == null) return 0;
        return Math.max(HeldCameraChecker.maximumGridSize(player.getMainHandItem()), HeldCameraChecker.maximumGridSize(player.getOffhandItem()));
    }

    private static int heldCameraFilm() {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player == null) return 0;
        return HeldCameraChecker.isCamera(player.getMainHandItem())
                ? HeldCameraChecker.remainingFilm(player.getMainHandItem()) : HeldCameraChecker.remainingFilm(player.getOffhandItem());
    }

    private static void startLocalCapture(int gridSize) {
        net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
        captureComposition = VIEWFINDER.composition();
        if (!testMode) UPLOADS.requestCapture();
        OVERLAY.flashShutter();
        boolean real = CAMERA.isRealModeActive();
        float shutter = real ? Math.max(CAMERA.shutterSeconds(), 1.0e-5f) : 0.0f;
        boolean dilated = real && shutter > ExposureClock.sampleSeconds()
                && ExposureClock.begin(client, shutter);
        CAMERA.beginCapture(client, dilated ? ExposureClock.sampleSeconds() : 0.0f);
        if (!real) {
            CAPTURE.requestAfterNextFrame(gridSize);
        } else if (dilated) {
            CAPTURE.requestForDilatedExposure(gridSize, shutter);
        } else {
            CAPTURE.requestForShutter(gridSize, shutter);
        }
    }

    /** Called once per rendered frame from the Minecraft mixin, before the world renders. */
    public static void onRenderFrame(long nowNanos) {
        // Keep the shader's shutter integration exactly on the client's simulated
        // clock: at most one sample interval per rendered frame while dilating.
        dev.tobyscamera.fabric.compat.IrisUniformState.captureSampleSeconds = ExposureClock.isDilating()
                ? Math.min(ExposureClock.lastFrameSeconds(), ExposureClock.sampleSeconds())
                : 0.0f;
        float flashEnergy = 0.0f;
        if (CAPTURE.takeFlashSample() && CAMERA.flashEnabled()) {
            float sampleSeconds = ExposureClock.isDilating()
                    ? Math.min(ExposureClock.lastFrameSeconds(), ExposureClock.sampleSeconds())
                    : Math.max(ExposureClock.lastFrameSeconds(), 1.0e-4f);
            flashEnergy = Math.min(1.0f,
                    ExposureClock.FLASH_DURATION_SECONDS / Math.max(sampleSeconds, 1.0e-5f));
        }
        dev.tobyscamera.fabric.compat.IrisUniformState.flashEnergy = flashEnergy;
        CAPTURE.onFrame(nowNanos);
    }

    public static boolean handleShutterKey(KeyEvent event) {
        return shutterInputAllowed() && SHUTTER_KEY.matches(event) && INPUTS.pressShutter();
    }

    public static boolean handleShutterMouse(net.minecraft.client.input.MouseButtonEvent event) {
        return ShutterMouseInput.consumeRightClickClose(event, TobysCameraClient::shutterInputAllowed, TobysCameraClient::closeViewfinder)
                || ShutterMouseInput.consume(SHUTTER_KEY, event, TobysCameraClient::shutterInputAllowed, INPUTS::pressShutter);
    }

    private static boolean shutterInputAllowed() {
        // A GUI (gallery, chat, pause, camera panel) owns the mouse; never fire the shutter there.
        return net.minecraft.client.Minecraft.getInstance().screen == null;
    }

    private static UploadProgress uploadProgress() { return UPLOADS.progress(); }
    private static void resetPlayConnectionState() { UPLOADS.abortPendingUpload(); VIEWFINDER.close(); CAMERA.cancelCapture(); }
    public static void logViewfinderKeyEvent(int action, KeyEvent event) { }
    public static float viewfinderZoom() {
        if (VIEWFINDER.zoomActive() && CAMERA != null && CAMERA.isRealModeActive()) return CAMERA.viewfinderZoom();
        return VIEWFINDER.zoomActive() ? VIEWFINDER.targetZoom() : 1.0f;
    }
    public static float viewfinderRollRadians() { return VIEWFINDER.zoomActive() ? (float) Math.toRadians(VIEWFINDER.composition().rollDegrees()) : 0.0f; }
    public static boolean hideNameTagsForPhoto() { return PhotoRenderPolicy.hideNameTags(VIEWFINDER.state(), CAPTURE.captureReady()); }
    public static boolean hideWorldOverlays() { return PhotoRenderPolicy.hideWorldOverlays(VIEWFINDER.state()); }
    public static CameraController camera() { return CAMERA; }
    public static boolean hideLocalAvatar() {
        return VIEWFINDER.state() == ViewfinderState.VIEWFINDER || VIEWFINDER.state() == ViewfinderState.CAPTURING;
    }

    private static void toggleGallery(net.minecraft.client.Minecraft client) {
        if (client.screen instanceof PhotoGalleryScreen) {
            client.setScreen(null);
            return;
        }
        if (client.player == null) return;
        client.setScreen(new PhotoGalleryScreen(PhotoGallery.entries(), selected -> printFromGallery(client, selected),
                () -> client.setScreen(null)));
    }

    private static void toggleFlash(net.minecraft.client.Minecraft client) {
        CAMERA.toggleFlash();
        if (client.player != null) {
            client.player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "tobyscamera.camera.flash_toggle",
                    net.minecraft.network.chat.Component.translatable(
                            CAMERA.flashEnabled() ? "options.on" : "options.off")), false);
        }
    }

    private static void cycleDebugView(net.minecraft.client.Minecraft client) {
        int view = CAMERA.cycleDebugView();
        if (client.player != null) {
            client.player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "tobyscamera.debug.mode",
                    net.minecraft.network.chat.Component.translatable("tobyscamera.debug." + view)), true);
        }
    }

    private static void printFromGallery(net.minecraft.client.Minecraft client, PhotoGallery.Entry entry) {
        CapturedFrame full = new CapturedFrame(entry.image(), entry.gridSize(),
                new dev.tobyscamera.fabric.camera.CameraComposition(entry.aspectRatio(), entry.rollDegrees()));
        CapturedFrame resized = new ResizeToGridProcessor().process(full);
        client.setScreen(new PreviewScreen(resized, VIEWFINDER.printSize(), VIEWFINDER.publicAddress(),
                VIEWFINDER.publicPhotographer(), VIEWFINDER.publicCapturedTime(),
                (photo, presentation) -> {
                    UPLOADS.requestCapture();
                    if (UPLOADS.confirm(photo.photo(), photo.bagPreview(), presentation)) {
                        client.setScreen(null);
                    }
                },
                () -> client.setScreen(null), VIEWFINDER::setPublicAddress, VIEWFINDER::setPublicPhotographer,
                VIEWFINDER::setPublicCapturedTime));
    }

    private static PhotoGallery.Entry processCapture(net.minecraft.client.Minecraft client,
                                                     com.mojang.blaze3d.platform.NativeImage nativeImage,
                                                     int gridSize, CameraSnapshot snapshot) {
        try {
            BufferedImage full = toImage(nativeImage);
            CameraComposition composition = captureComposition;
            CapturedFrame cropped = new CompositionCropProcessor().process(
                    new CapturedFrame(full, gridSize, composition));
            if (testMode) {
                Path directory = testOutputDirectory;
                if (directory != null && snapshot != null) {
                    PHOTO_WRITER.saveTo(cropped.image(), snapshot, directory, testShotName)
                            .ifPresentOrElse(path -> {
                                testCapturePath = path.toString();
                                testCaptureDone = true;
                            }, () -> testCaptureDone = true);
                } else {
                    testCaptureDone = true;
                }
                return new PhotoGallery.Entry(0, cropped.image(), snapshot, composition.aspectRatio(),
                        composition.rollDegrees(), gridSize, java.time.Instant.now());
            }
            if (snapshot != null) {
                PHOTO_WRITER.save(cropped.image(), snapshot, client.gameDirectory.toPath());
            }
            return PhotoGallery.add(cropped.image(), snapshot, composition.aspectRatio(),
                    composition.rollDegrees(), gridSize);
        } finally {
            nativeImage.close();
        }
    }

    private static BufferedImage toImage(com.mojang.blaze3d.platform.NativeImage nativeImage) {
        BufferedImage image = new BufferedImage(nativeImage.getWidth(), nativeImage.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
            image.setRGB(x, y, NativePixelFormat.toArgb(nativeImage.getPixel(x, y)));
        }
        return image;
    }
}
