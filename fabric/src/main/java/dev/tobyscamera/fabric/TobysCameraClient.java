package dev.tobyscamera.fabric;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import dev.tobyscamera.fabric.camera.CameraComposition;
import dev.tobyscamera.fabric.camera.CaptureFrameProcessor;
import dev.tobyscamera.fabric.camera.CapturedFrame;
import dev.tobyscamera.fabric.camera.HeldCameraChecker;
import dev.tobyscamera.fabric.camera.NativeImageConverter;
import dev.tobyscamera.fabric.camera.PhotoUploadController;
import dev.tobyscamera.fabric.camera.UploadProgress;
import dev.tobyscamera.fabric.input.CameraKeyBindings;
import dev.tobyscamera.fabric.input.ShutterMouseInput;
import dev.tobyscamera.fabric.net.CameraPayload;
import dev.tobyscamera.fabric.viewfinder.CaptureService;
import dev.tobyscamera.fabric.viewfinder.LocalizedText;
import dev.tobyscamera.fabric.viewfinder.PreviewScreen;
import dev.tobyscamera.fabric.viewfinder.ViewfinderControlsScreen;
import dev.tobyscamera.fabric.viewfinder.ViewfinderInputController;
import dev.tobyscamera.fabric.viewfinder.ViewfinderOverlay;
import dev.tobyscamera.fabric.viewfinder.ViewfinderSession;
import dev.tobyscamera.fabric.viewfinder.ViewfinderSettingsStore;
import dev.tobyscamera.fabric.viewfinder.ViewfinderSettingsWriter;
import dev.tobyscamera.fabric.viewfinder.ViewfinderState;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;

/**
 * Client camera flow for still photographs.
 *
 * <p>Static state is limited to plain holders so that loading this class has no side effects; key
 * mappings, the HUD, executors and listeners are all created in {@link #onInitializeClient()}. Mixins
 * query {@link CameraRuntimeState} on their hot paths and only call in here once the camera is in use.
 */
public final class TobysCameraClient implements ClientModInitializer {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final PhotoUploadController UPLOADS = new PhotoUploadController();
    private static final ViewfinderSession VIEWFINDER = new ViewfinderSession();
    private static final CaptureService CAPTURE = new CaptureService();
    private static final Object PHOTO_PROCESSOR_LOCK = new Object();
    private static ExecutorService photoProcessor;
    private static boolean stopping;
    private static ViewfinderSettingsWriter settingsWriter;
    private static ViewfinderInputController inputs;
    private static ViewfinderOverlay overlay;
    private static KeyMapping viewfinderKey;
    private static KeyMapping gridKey;
    private static KeyMapping zoomInKey;
    private static KeyMapping zoomOutKey;
    private static KeyMapping shutterKey;
    private static KeyMapping compositionKey;

    @Override
    public void onInitializeClient() {
        CameraRuntimeState.bind(VIEWFINDER, CAPTURE);
        viewfinderKey = ClientPlatform.registerKeyMapping(CameraKeyBindings.viewfinder());
        gridKey = ClientPlatform.registerKeyMapping(CameraKeyBindings.grid());
        zoomInKey = ClientPlatform.registerKeyMapping(CameraKeyBindings.zoomIn());
        zoomOutKey = ClientPlatform.registerKeyMapping(CameraKeyBindings.zoomOut());
        shutterKey = ClientPlatform.registerKeyMapping(CameraKeyBindings.shutter());
        compositionKey = ClientPlatform.registerKeyMapping(CameraKeyBindings.composition());
        inputs = new ViewfinderInputController(VIEWFINDER, TobysCameraClient::heldCameraGridSize, TobysCameraClient::serverSupportsCamera,
                TobysCameraClient::startLocalCapture, TobysCameraClient::shutterRejected);
        overlay = new ViewfinderOverlay(VIEWFINDER, zoomInKey, zoomOutKey, gridKey, compositionKey, shutterKey,
                TobysCameraClient::heldCameraFilm, TobysCameraClient::heldCameraGridSize, TobysCameraClient::uploadProgress);

        ViewfinderSettingsStore settingsStore = new ViewfinderSettingsStore(FabricLoader.getInstance().getConfigDir().resolve("tobyscamera-client.properties"));
        VIEWFINDER.applySettings(settingsStore.load());
        settingsWriter = new ViewfinderSettingsWriter(settingsStore);
        VIEWFINDER.setSettingsListener(settings -> settingsWriter.schedule(settings, monotonicMillis()));
        UPLOADS.setOutcomeListener(TobysCameraClient::handleUploadOutcome);

        ClientPlatform.registerPayloads();
        ClientPlatform.registerViewfinderHud(overlay);
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!level.isClientSide() || !HeldCameraChecker.isCamera(player.getItemInHand(hand))) return InteractionResult.PASS;
            if (VIEWFINDER.state() == ViewfinderState.CLOSED) openViewfinder();
            return InteractionResult.FAIL;
        });
        // Decoding is guarded inside receive(): an incompatible server packet is reported, never thrown
        // into the network layer where it would disconnect the player.
        ClientPlayNetworking.registerGlobalReceiver(CameraPayload.TYPE, (payload, context) -> UPLOADS.receive(payload.data()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> resetPlayConnectionState());
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> resetPlayConnectionState());
        ClientTickEvents.END_CLIENT_TICK.register(TobysCameraClient::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> shutdown());
    }

    private static void tick(Minecraft client) {
        settingsWriter.tick(monotonicMillis());
        overlay.tick();
        var player = client.player;
        if (player == null) {
            if (VIEWFINDER.state() != ViewfinderState.CLOSED) endViewfinder(client);
            return;
        }
        boolean holdingCamera = HeldCameraChecker.isCamera(player.getMainHandItem()) || HeldCameraChecker.isCamera(player.getOffhandItem());
        boolean canUseCamera = holdingCamera && !player.isDeadOrDying();
        if (VIEWFINDER.state() != ViewfinderState.CLOSED && !canUseCamera) endViewfinder(client);
        // Another screen (a server container, another mod) can replace the preview without closing it;
        // treat that as a retake so the session never stays in an invisible PREVIEW state.
        if (VIEWFINDER.state() == ViewfinderState.PREVIEW && !(ClientPlatform.screen(client) instanceof PreviewScreen)) VIEWFINDER.retake();
        while (viewfinderKey.consumeClick()) {
            if (VIEWFINDER.state() == ViewfinderState.CLOSED) {
                if (canUseCamera) openViewfinder();
            } else {
                endViewfinder(client);
            }
        }
        while (gridKey.consumeClick()) if (VIEWFINDER.state() == ViewfinderState.VIEWFINDER) VIEWFINDER.cycleGrid();
        while (zoomInKey.consumeClick()) if (VIEWFINDER.state() == ViewfinderState.VIEWFINDER) VIEWFINDER.adjustZoom(1.0);
        while (zoomOutKey.consumeClick()) if (VIEWFINDER.state() == ViewfinderState.VIEWFINDER) VIEWFINDER.adjustZoom(-1.0);
        while (compositionKey.consumeClick()) toggleCompositionEditor(client);
        if (VIEWFINDER.state() == ViewfinderState.CAPTURING) {
            CAPTURE.tick();
            if (CAPTURE.timedOut()) {
                LOGGER.warn("TobysCamera capture did not complete in time; returning to the viewfinder");
                CAPTURE.reset();
                if (VIEWFINDER.abortCapture()) showMessage(client, new LocalizedText("tobyscamera.message.capture_failed"));
            }
        }
        UPLOADS.tick();
    }

    /** Opens the viewfinder; a camera reopened while an earlier upload still runs shows that upload's progress. */
    private static void openViewfinder() {
        if (VIEWFINDER.open() && UPLOADS.hasPendingUpload()) VIEWFINDER.resumeUpload();
    }

    /** Called from the render thread right before the first-person hand is drawn. */
    public static void captureWorldBeforeHand(Minecraft client) {
        if (!CameraRuntimeState.captureReady()) return;
        int gridSize = CAPTURE.takeGridSize();
        long generation = CAPTURE.generation();
        // Snapshot on the render thread: the worker must not read the live, still-editable session.
        CameraComposition composition = VIEWFINDER.composition();
        try {
            ClientPlatform.takeScreenshot(client, nativeImage -> processCapture(client, nativeImage, gridSize, composition, generation));
        } catch (RuntimeException exception) {
            LOGGER.error("Could not capture the TobysCamera frame", exception);
            captureFailed(client, generation);
        }
    }

    private static void processCapture(Minecraft client, NativeImage nativeImage, int gridSize, CameraComposition composition, long generation) {
        try {
            photoProcessor().execute(() -> {
                CapturedFrame frame;
                try {
                    frame = CaptureFrameProcessor.process(NativeImageConverter.view(nativeImage), gridSize, composition);
                } catch (CancellationException exception) { // the client is shutting down
                    return;
                } catch (Throwable throwable) {
                    LOGGER.error("Could not process the TobysCamera photo", throwable);
                    client.execute(() -> captureFailed(client, generation));
                    return;
                } finally {
                    nativeImage.close();
                }
                client.execute(() -> openPreview(client, frame, generation));
            });
        } catch (RejectedExecutionException exception) {
            nativeImage.close();
            captureFailed(client, generation);
        }
    }

    private static void captureFailed(Minecraft client, long generation) {
        if (!CAPTURE.completeProcessing(generation)) return;
        if (VIEWFINDER.abortCapture()) showMessage(client, new LocalizedText("tobyscamera.message.capture_failed"));
    }

    private static void openPreview(Minecraft client, CapturedFrame frame, long generation) {
        if (!CAPTURE.completeProcessing(generation) || !VIEWFINDER.captureComplete()) return;
        ClientPlatform.setScreen(client, new PreviewScreen(frame, VIEWFINDER.printSize(), VIEWFINDER.publicAddress(), VIEWFINDER.publicPhotographer(), VIEWFINDER.publicCapturedTime(),
                (photo, presentation) -> {
                    if (!serverSupportsCamera()) {
                        showMessage(client, new LocalizedText("tobyscamera.message.server_unsupported"));
                        VIEWFINDER.retake();
                    } else if (VIEWFINDER.beginUpload() && !UPLOADS.confirm(photo.photo(), photo.bagPreview(), presentation)) {
                        VIEWFINDER.finishUpload();
                    }
                    ClientPlatform.setScreen(client, null);
                },
                () -> { VIEWFINDER.retake(); ClientPlatform.setScreen(client, null); },
                VIEWFINDER::setPublicAddress, VIEWFINDER::setPublicPhotographer, VIEWFINDER::setPublicCapturedTime));
    }

    private static void toggleCompositionEditor(Minecraft client) {
        if (VIEWFINDER.state() != ViewfinderState.VIEWFINDER) return;
        if (ClientPlatform.screen(client) instanceof ViewfinderControlsScreen) ClientPlatform.setScreen(client, null);
        else ClientPlatform.setScreen(client, new ViewfinderControlsScreen(VIEWFINDER, compositionKey, TobysCameraClient::heldCameraGridSize));
    }

    private static int heldCameraGridSize() {
        ItemStack camera = heldCamera();
        return camera == null ? 0 : HeldCameraChecker.maximumGridSize(camera);
    }

    private static int heldCameraFilm() {
        ItemStack camera = heldCamera();
        return camera == null ? 0 : HeldCameraChecker.remainingFilm(camera);
    }

    /** The camera the server will charge: main hand first, then offhand (CameraFilmService#heldCamera). */
    private static ItemStack heldCamera() {
        var player = Minecraft.getInstance().player;
        if (player == null) return null;
        return HeldCameraChecker.isCamera(player.getMainHandItem()) ? player.getMainHandItem() : player.getOffhandItem();
    }

    private static void startLocalCapture(int gridSize) {
        if (!UPLOADS.requestCapture()) {
            VIEWFINDER.abortCapture();
            showMessage(Minecraft.getInstance(), new LocalizedText("tobyscamera.message.capture_failed"));
            return;
        }
        overlay.flashShutter();
        CAPTURE.requestAfterNextFrame(gridSize);
    }

    private static boolean serverSupportsCamera() {
        return ClientPlayNetworking.canSend(CameraPayload.TYPE);
    }

    private static void shutterRejected(ViewfinderInputController.ShutterRejection rejection) {
        showMessage(Minecraft.getInstance(), new LocalizedText(switch (rejection) {
            case NO_FILM -> "tobyscamera.message.no_film";
            case SERVER_UNSUPPORTED -> "tobyscamera.message.server_unsupported";
        }));
    }

    private static void handleUploadOutcome(PhotoUploadController.Outcome outcome) {
        VIEWFINDER.finishUpload();
        LocalizedText message = switch (outcome) {
            case PhotoUploadController.Outcome.Completed ignored -> null;
            case PhotoUploadController.Outcome.Rejected rejected -> new LocalizedText("tobyscamera.message.upload_rejected", rejected.reason());
            case PhotoUploadController.Outcome.RateLimited limited ->
                    new LocalizedText("tobyscamera.message.rate_limited", Math.max(0.1, limited.retryAfterMillis() / 1_000.0));
            case PhotoUploadController.Outcome.TimedOut ignored -> new LocalizedText("tobyscamera.message.upload_timeout");
            case PhotoUploadController.Outcome.ProtocolMismatch ignored -> new LocalizedText("tobyscamera.message.protocol_mismatch");
        };
        if (message != null) showMessage(Minecraft.getInstance(), message);
    }

    private static void showMessage(Minecraft client, LocalizedText message) {
        ClientPlatform.showActionBar(client, message.toComponent());
    }

    public static boolean handleShutterKey(KeyEvent event) {
        return shutterInputAllowed() && shutterKey.matches(event) && inputs.pressShutter();
    }

    public static boolean handleShutterMouse(MouseButtonEvent event) {
        return ShutterMouseInput.consumeRightClickClose(event, TobysCameraClient::shutterInputAllowed, TobysCameraClient::closeViewfinder)
                || ShutterMouseInput.consume(shutterKey, event, TobysCameraClient::shutterInputAllowed, inputs::pressShutter);
    }

    /**
     * Escape closes the viewfinder controls, or the viewfinder itself while no screen is open. Any other
     * screen (chat, inventory, pause menu, screens of other mods) keeps its own Escape handling.
     */
    public static boolean handleEscape() {
        Minecraft client = Minecraft.getInstance();
        Screen screen = ClientPlatform.screen(client);
        if (screen instanceof ViewfinderControlsScreen) {
            ClientPlatform.setScreen(client, null);
            return true;
        }
        return screen == null && closeViewfinder();
    }

    private static boolean closeViewfinder() {
        if (!inputs.close()) return false;
        endViewfinder(Minecraft.getInstance());
        return true;
    }

    /** The shutter and right-click close only act on the bare game view, never through an open screen. */
    private static boolean shutterInputAllowed() {
        return ClientPlatform.screen(Minecraft.getInstance()) == null;
    }

    private static UploadProgress uploadProgress() { return UPLOADS.progress(); }

    /**
     * Leaves the camera: forgets any capture in progress and closes the camera screens. An upload the
     * server already accepted keeps running in the background (bounded by the upload timeout) because the
     * server charged the film when it granted it; a single-use camera is even consumed at that point.
     */
    private static void endViewfinder(Minecraft client) {
        CAPTURE.reset();
        VIEWFINDER.close();
        Screen screen = ClientPlatform.screen(client);
        if (screen instanceof ViewfinderControlsScreen || screen instanceof PreviewScreen) ClientPlatform.setScreen(client, null);
    }

    /** The connection changed, so nothing pending can complete any more. */
    private static void resetPlayConnectionState() {
        UPLOADS.abortPendingUpload();
        CAPTURE.reset();
        VIEWFINDER.close();
    }

    private static ExecutorService photoProcessor() {
        synchronized (PHOTO_PROCESSOR_LOCK) {
            if (stopping) throw new RejectedExecutionException("client is stopping");
            if (photoProcessor == null) {
                photoProcessor = Executors.newSingleThreadExecutor(runnable -> {
                    Thread thread = new Thread(runnable, "TobysCamera photo processor");
                    thread.setDaemon(true);
                    return thread;
                });
            }
            return photoProcessor;
        }
    }

    private static void shutdown() {
        synchronized (PHOTO_PROCESSOR_LOCK) {
            stopping = true;
            if (photoProcessor != null) photoProcessor.shutdownNow();
        }
        if (settingsWriter != null) settingsWriter.close();
    }

    private static long monotonicMillis() { return System.nanoTime() / 1_000_000L; }
}
