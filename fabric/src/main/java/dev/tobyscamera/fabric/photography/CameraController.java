package dev.tobyscamera.fabric.photography;

import dev.tobyscamera.fabric.compat.IrisBridge;
import dev.tobyscamera.fabric.compat.IrisBridgeState;
import dev.tobyscamera.fabric.compat.IrisUniformState;
import dev.tobyscamera.fabric.viewfinder.ExposureClock;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Owns the photographic settings, metering, autofocus and uniforms for one client. */
public final class CameraController {
    private static final Logger LOGGER = LoggerFactory.getLogger("TobysCamera/CameraController");
    private static final long SAVE_DELAY_MILLIS = 300L;

    private final CameraSettingsStore store;
    private final IrisBridge bridge = new IrisBridge();
    private final CameraExposureSolver solver = new CameraExposureSolver();
    private CameraSettings settings;
    private CameraEffective effective = CameraEffective.neutral();
    private CameraMeterReading meter = CameraMeterReading.INVALID;
    private CameraSnapshot pendingSnapshot;
    private CameraSnapshot lastSnapshot;
    private CameraEffective captureEffective;
    private boolean flashEnabled;
    private boolean dirty;
    private long saveAfterMillis;
    private boolean captureActive;
    private boolean realModeActive;
    private boolean viewfinderOpen;
    private boolean wasViewfinderOpen;
    private boolean focusInitialized;
    private boolean focusLocked;
    private boolean afWasDown;
    private float focusTarget;
    private float focusCurrent;
    private AutoFocus.FocusTarget focusLock;
    private float lockedMeterStops = Float.NaN;
    private float smoothedMeterStops = Float.NaN;
    private int aeLockSamples;
    private String observedPackName = "";
    private IrisBridge.Status observedStatus = IrisBridge.Status.IRIS_MISSING;
    private int debugView;

    public CameraController(Path settingsFile) {
        this.store = new CameraSettingsStore(settingsFile);
        this.settings = store.load();
        this.focusTarget = settings.focusDistanceM();
        this.focusCurrent = settings.focusDistanceM();
    }

    public CameraSettings settings() {
        return settings;
    }

    public CameraEffective effective() {
        return effective;
    }

    /** Shutter time actually in use for this frame (solved in auto modes). */
    public float shutterSeconds() {
        return effective.shutterSeconds();
    }

    public boolean flashEnabled() {
        return flashEnabled;
    }

    public float flashStrength() {
        return settings.flashStrength();
    }

    public void setFlashStrength(float value) {
        update(settings.withFlashStrength(value));
        IrisUniformState.flashStrength = realModeActive ? settings.flashStrength() : 0.0f;
    }

    public void toggleFlash() {
        flashEnabled = !flashEnabled;
        IrisUniformState.flashEnabled = realModeActive && flashEnabled ? 1.0f : 0.0f;
    }

    public void setFlash(boolean value) {
        flashEnabled = value;
        IrisUniformState.flashEnabled = realModeActive && flashEnabled ? 1.0f : 0.0f;
    }

    public CameraMeterReading meter() {
        return meter;
    }

    public CameraSnapshot lastSnapshot() {
        return lastSnapshot;
    }

    public boolean isRealModeActive() {
        return realModeActive;
    }

    public boolean isPackActive() {
        return bridge.packActive();
    }

    public boolean isMeterReady() {
        return meter.usable();
    }

    public boolean isCaptureActive() {
        return captureActive;
    }

    /** True when Iris is rendering the world and the capture must run after its final pass. */
    public boolean usesIrisFramePath() {
        return IrisBridge.isIrisLoaded() && IrisBridgeState.guiCaptureApplied;
    }

    public IrisBridge.Status bridgeStatus() {
        return bridge.status();
    }

    public String packName() {
        return bridge.packName();
    }

    public float viewfinderZoom() {
        if (!realModeActive || !viewfinderOpen) return 1.0f;
        return effective.zoom();
    }

    public void tick(Minecraft client, boolean viewfinderOpen, boolean autofocusDown) {
        this.viewfinderOpen = viewfinderOpen;
        boolean opened = viewfinderOpen && !wasViewfinderOpen;

        bridge.update(opened, viewfinderOpen);
        if (bridge.status() != observedStatus || !bridge.packName().equals(observedPackName)) {
            // A shader reload or pack switch can change what the meter measures;
            // keep AE-L from pinning an exposure calibrated by the old pipeline.
            observedStatus = bridge.status();
            observedPackName = bridge.packName();
            lockedMeterStops = Float.NaN;
            aeLockSamples = 0;
        }
        if (opened) {
            aeLockSamples = 0;
            if (settings.aeLock()) lockedMeterStops = Float.NaN;
        }
        realModeActive = settings.realModeEnabled() && bridge.packActive();
        IrisBridge.setSuppressHand(viewfinderOpen && IrisBridge.isIrisLoaded());
        if (opened && IrisBridge.isIrisLoaded() && !IrisBridgeState.handMixinApplied) {
            LOGGER.warn("The Iris hand-hiding hook has not run; the first-person hand may appear in the viewfinder");
        }

        if (realModeActive && !captureActive && settings.focusAuto()) {
            updateFocus(client, opened, autofocusDown);
        } else if (!captureActive) {
            focusTarget = settings.focusDistanceM();
            focusCurrent = focusTarget;
            focusInitialized = false;
            focusLocked = false;
        }
        afWasDown = autofocusDown;

        CameraMeterReading bridgeMeter = bridge.meter();
        CameraMeterReading currentMeter = bridgeMeter;
        this.meter = bridgeMeter;
        if (!viewfinderOpen) {
            smoothedMeterStops = Float.NaN;
        } else if (bridgeMeter.usable() && !settings.aeLock()) {
            if (!Float.isFinite(smoothedMeterStops)) {
                smoothedMeterStops = bridgeMeter.meterStops();
            } else {
                smoothedMeterStops += (bridgeMeter.meterStops() - smoothedMeterStops) * 0.12f;
            }
            currentMeter = new CameraMeterReading(smoothedMeterStops, bridgeMeter.averageLogLuminance(),
                    bridgeMeter.centerDepthM(), true, bridgeMeter.capturedAtMillis());
        }
        if (settings.aeLock() && viewfinderOpen && bridgeMeter.usable()) {
            // AE-L can be loaded from disk with no latched value, and toggling it
            // before the meter is ready also leaves NaN. Wait for a few usable
            // readings so a stale first frame cannot pin the whole exposure.
            if (!Float.isFinite(lockedMeterStops)) {
                aeLockSamples++;
                if (aeLockSamples >= 4) {
                    lockedMeterStops = bridgeMeter.meterStops();
                    LOGGER.info("AE-L locked at {} stops (pack={})", lockedMeterStops, bridge.packName());
                }
            }
            if (Float.isFinite(lockedMeterStops)) {
                currentMeter = new CameraMeterReading(lockedMeterStops, bridgeMeter.averageLogLuminance(),
                        bridgeMeter.centerDepthM(), true, bridgeMeter.capturedAtMillis());
            }
        }

        CameraSettings effectiveSettings = settings.withFocusDistance(focusCurrent);
        int imageHeight = Math.max(1, client.getWindow().getHeight());
        float baseFov = 70.0f;
        try {
            baseFov = client.options.fov().get().floatValue();
        } catch (RuntimeException ignored) {
            // Keep the vanilla default.
        }
        if (realModeActive) {
            // Freeze aperture, shutter, ISO and focus while the shutter is open so
            // the accumulated exposure represents one consistent exposure.
            if (captureActive && captureEffective != null) {
                effective = captureEffective;
            } else {
                effective = solver.solve(effectiveSettings, currentMeter, imageHeight, baseFov);
            }
        } else {
            effective = CameraEffective.neutral();
        }

        pushUniforms();
        saveIfDue();
        wasViewfinderOpen = viewfinderOpen;
    }

    /** Autofocus fallback: measured centre depth when the raycast finds nothing. */
    private float fallbackFocus() {
        CameraMeterReading reading = meter;
        if (reading != null && reading.usable()) {
            float depth = reading.centerDepthM();
            if (Float.isFinite(depth) && depth >= CameraLadders.MIN_FOCUS
                    && depth < CameraLadders.INFINITY_FOCUS * 0.5f) {
                return depth;
            }
        }
        return CameraLadders.INFINITY_FOCUS;
    }

    private void updateFocus(Minecraft client, boolean opened, boolean autofocusDown) {
        if (!viewfinderOpen) {
            focusLock = null;
            focusInitialized = false;
            focusLocked = false;
            focusTarget = settings.focusDistanceM();
            focusCurrent = focusTarget;
            return;
        }
        if (opened) {
            focusInitialized = false;
            focusLocked = false;
            focusLock = null;
        }

        float fov = viewfinderFovDegrees(client);

        if (autofocusDown) {
            AutoFocus.FocusTarget target = AutoFocus.acquire(client, 0.0f, fov);
            focusLock = target;
            if (target != null) {
                focusTarget = Math.max(CameraLadders.MIN_FOCUS, target.distance());
                focusInitialized = true;
                focusLocked = false;
            } else {
                focusTarget = fallbackFocus();
                focusInitialized = true;
                focusLocked = false;
            }
        } else {
            if (!focusInitialized) {
                AutoFocus.FocusTarget target = AutoFocus.acquire(client, 0.0f, fov);
                AutoFocus.Result result = target != null ? target.result()
                        : new AutoFocus.Result(CameraLadders.INFINITY_FOCUS,
                                Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, 0);
                LOGGER.info("Autofocus: distance={} block={} entity={} hits={}",
                        result.distance(), result.blockDistance(), result.entityDistance(), result.entityHits());
                focusLock = target;
                focusTarget = target != null
                        ? Math.max(CameraLadders.MIN_FOCUS, target.distance())
                        : fallbackFocus();
                focusInitialized = true;
                focusLocked = target != null;
            } else if (afWasDown) {
                focusLocked = focusLock != null;
            }
        }

        // Continuous AF: keep a locked block/entity point in focus while the
        // player or the subject moves, even after the AF key is released.
        if (focusLock != null) {
            float tracked = AutoFocus.distanceToTarget(focusLock, client, 0.0f);
            if (Float.isFinite(tracked)) {
                focusTarget = Math.max(CameraLadders.MIN_FOCUS, tracked);
                if (!autofocusDown) focusLocked = true;
            } else {
                focusLock = null;
                focusLocked = false;
            }
        }

        if (focusTarget >= CameraLadders.INFINITY_FOCUS * 0.5f) {
            focusCurrent = CameraLadders.INFINITY_FOCUS;
        } else if (focusCurrent >= CameraLadders.INFINITY_FOCUS * 0.5f) {
            focusCurrent = focusTarget;
        } else {
            focusCurrent += (focusTarget - focusCurrent) * 0.25f;
        }
    }

    private float viewfinderFovDegrees(Minecraft client) {
        float baseFov = 70.0f;
        try {
            baseFov = client.options.fov().get().floatValue();
        } catch (RuntimeException ignored) {
            // Keep the vanilla default.
        }
        float zoom = effective == null ? 1.0f : effective.zoom();
        if (!Float.isFinite(zoom) || zoom <= 0.0f) zoom = 1.0f;
        return Math.max(1.0f, baseFov / zoom);
    }


    public int cycleDebugView() {
        debugView = (debugView + 1) % 7;
        return debugView;
    }

    public int debugView() {
        return debugView;
    }
    private void pushUniforms() {
        IrisUniformState.realMode = realModeActive ? 1.0f : 0.0f;
        IrisUniformState.viewfinderOpen = viewfinderOpen ? 1.0f : 0.0f;
        IrisUniformState.captureActive = captureActive ? 1.0f : 0.0f;
        IrisUniformState.dofEnabled = realModeActive ? 1.0f : 0.0f;
        IrisUniformState.motionBlur = 0.0f;
        IrisUniformState.dofMaxRadiusPx = 96.0f;
        IrisUniformState.debugView = debugView;
        IrisUniformState.flashEnabled = realModeActive && flashEnabled ? 1.0f : 0.0f;
        IrisUniformState.flashStrength = realModeActive ? settings.flashStrength() : 0.0f;

        if (realModeActive) {
            IrisUniformState.mode = effective.mode().ordinal();
            IrisUniformState.aperture = effective.aperture();
            IrisUniformState.shutterSeconds = effective.shutterSeconds();
            IrisUniformState.iso = effective.iso();
            IrisUniformState.focalLengthMm = effective.focalLengthMm();
            IrisUniformState.focusDistanceM = effective.focusDistanceM();
            IrisUniformState.exposureStops = effective.exposureStops();
            IrisUniformState.evComp = effective.evComp();
            IrisUniformState.whiteBalanceK = effective.whiteBalanceK();
            IrisUniformState.grain = effective.grain();
            IrisUniformState.vignette = effective.vignette();
        } else {
            IrisUniformState.mode = CameraMode.M.ordinal();
            IrisUniformState.aperture = 5.6f;
            IrisUniformState.shutterSeconds = 1.0f / 125.0f;
            IrisUniformState.iso = 100.0f;
            IrisUniformState.focalLengthMm = 50.0f;
            IrisUniformState.focusDistanceM = CameraLadders.INFINITY_FOCUS;
            IrisUniformState.exposureStops = 0.0f;
            IrisUniformState.evComp = 0.0f;
            IrisUniformState.whiteBalanceK = 6500.0f;
            IrisUniformState.grain = 0.0f;
            IrisUniformState.vignette = 0.0f;
        }
        IrisUniformState.sensorWidthMm = settings.sensorFormat().widthMm();
        IrisUniformState.sensorHeightMm = settings.sensorFormat().heightMm();
        IrisUniformState.cocLimitMm = settings.sensorFormat().cocLimitMm();
    }

    public void beginCapture(Minecraft client) {
        beginCapture(client, 0.0f);
    }

    /**
     * @param captureSampleSeconds fixed simulated seconds per rendered frame while
     *                             exposing, or 0 for real-time accumulation.
     */
    public void beginCapture(Minecraft client, float captureSampleSeconds) {
        captureActive = true;
        IrisUniformState.captureActive = 1.0f;
        IrisUniformState.captureSampleSeconds = Math.max(0.0f, captureSampleSeconds);
        captureEffective = effective;
        Vec3 position = client.player == null ? Vec3.ZERO : client.player.position();
        String world = client.level == null ? "" : client.level.dimension().identifier().toString();
        pendingSnapshot = new CameraSnapshot(settings, effective, meter, world, position.x, position.y, position.z,
                Instant.now(), bridge.packName(), realModeActive);
    }

    public CameraSnapshot endCapture() {
        captureActive = false;
        IrisUniformState.captureActive = 0.0f;
        IrisUniformState.captureSampleSeconds = 0.0f;
        IrisUniformState.flashEnergy = 0.0f;
        ExposureClock.end();
        captureEffective = null;
        lastSnapshot = pendingSnapshot;
        pendingSnapshot = null;
        return lastSnapshot;
    }

    public void cancelCapture() {
        captureActive = false;
        IrisUniformState.captureActive = 0.0f;
        IrisUniformState.captureSampleSeconds = 0.0f;
        IrisUniformState.flashEnergy = 0.0f;
        ExposureClock.end();
        captureEffective = null;
        pendingSnapshot = null;
    }

    public void setRealMode(boolean value) {
        update(settings.withRealMode(value));
    }

    public void setMode(CameraMode value) {
        update(settings.withMode(value));
    }

    public void setAperture(float value) {
        update(settings.withAperture(value));
    }

    public void setShutter(float value) {
        update(settings.withShutter(value));
    }

    public void setIso(float value) {
        // A camera body leaves auto ISO when the photographer turns the ISO dial.
        update(settings.withAutoIso(false).withIso(value));
    }

    public void setFocalLength(float value) {
        update(settings.withFocalLength(value));
    }

    public void setEvComp(float value) {
        update(settings.withEvComp(value));
    }

    public void stepAperture(int direction) {
        update(settings.withAperture(CameraLadders.stepAperture(settings.aperture(), direction)));
    }

    public void stepShutter(int direction) {
        update(settings.withShutter(CameraLadders.stepShutter(settings.shutterSeconds(), direction)));
    }

    public void stepIso(int direction) {
        update(settings.withAutoIso(false).withIso(CameraLadders.stepIso(settings.iso(), direction)));
    }

    public void stepFocal(float delta) {
        update(settings.withFocalLength(CameraLadders.stepFocal(settings.focalLengthMm(), (int) Math.signum(delta))));
    }

    public void cycleFocalPreset(int direction) {
        update(settings.withFocalLength(CameraLadders.nextFocalPreset(settings.focalLengthMm(), direction)));
    }

    public void setFocus(float distance) {
        focusLock = null;
        focusTarget = distance >= CameraLadders.INFINITY_FOCUS * 0.5f
                ? CameraLadders.INFINITY_FOCUS : Math.clamp(distance, CameraLadders.MIN_FOCUS, CameraLadders.INFINITY_FOCUS);
        focusCurrent = focusTarget;
        focusInitialized = true;
        focusLocked = true;
        update(settings.withFocus(focusTarget));
    }

    public void setFocusAuto(boolean value) {
        focusLock = null;
        focusInitialized = false;
        focusLocked = false;
        if (!value) {
            // Disabling AF keeps the distance AF last found instead of
            // snapping back to the last manually stored distance.
            float kept = focusTarget >= CameraLadders.MIN_FOCUS
                    && focusTarget < CameraLadders.INFINITY_FOCUS * 0.5f
                    ? focusTarget : settings.focusDistanceM();
            focusTarget = kept;
            focusCurrent = kept;
            update(settings.withFocus(kept));
            return;
        }
        update(settings.withFocusAuto(true));
    }

    public void triggerAutoFocus(Minecraft client) {
        update(settings.withFocusAuto(true));
        float fov = viewfinderFovDegrees(client);
        AutoFocus.FocusTarget target = AutoFocus.acquire(client, 0.0f, fov);
        AutoFocus.Result result = target != null ? target.result()
                : new AutoFocus.Result(CameraLadders.INFINITY_FOCUS,
                        Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, 0);
        LOGGER.info("Autofocus key: distance={} block={} entity={} hits={}",
                result.distance(), result.blockDistance(), result.entityDistance(), result.entityHits());
        focusLock = target;
        focusTarget = target != null
                ? Math.max(CameraLadders.MIN_FOCUS, target.distance())
                : fallbackFocus();
        focusCurrent = focusTarget;
        focusInitialized = true;
        focusLocked = target != null;
    }

    public void toggleAutoIso() {
        update(settings.withAutoIso(!settings.autoIso()));
    }

    public void toggleAeLock() {
        boolean locked = !settings.aeLock();
        if (locked) {
            lockedMeterStops = bridge.meter().usable() ? bridge.meter().meterStops() : Float.NaN;
        } else {
            lockedMeterStops = Float.NaN;
        }
        update(settings.withAeLock(locked));
    }

    public void stepEvComp(int direction) {
        update(settings.withEvComp(CameraLadders.stepEv(settings.evComp(), direction)));
    }

    public void setWhiteBalance(float kelvin) {
        update(settings.withWhiteBalance(kelvin));
    }

    public void setGrain(float value) {
        update(settings.withGrain(value));
    }

    public void setVignette(float value) {
        update(settings.withVignette(value));
    }

    public void setSensorFormat(SensorFormat value) {
        update(settings.withSensorFormat(value));
    }

    public void setSaveLocal(boolean value) {
        update(settings.withSaveLocal(value));
    }


    public Component statusComponent() {
        if (!settings.realModeEnabled()) {
            return Component.translatable("tobyscamera.camera.status.disabled");
        }
        IrisBridge.Status status = bridge.status();
        Component message = Component.translatable(status.translationKey());
        String pack = bridge.packName();
        if (pack.isEmpty()) return message;
        return switch (status) {
            case READY, OTHER_PACK, PACK_NO_METER ->
                    Component.translatable("tobyscamera.camera.status.with_pack", message, Component.literal(pack));
            default -> message;
        };
    }

    public boolean canOpenIrisScreen() {
        return bridge.status() != IrisBridge.Status.IRIS_MISSING;
    }

    public Object openIrisScreen(Object parent) {
        return bridge.openIrisScreen(parent);
    }

    private void update(CameraSettings next) {
        settings = next;
        dirty = true;
        saveAfterMillis = System.currentTimeMillis() + SAVE_DELAY_MILLIS;
    }

    private void saveIfDue() {
        if (!dirty || System.currentTimeMillis() < saveAfterMillis) return;
        try {
            store.save(settings);
            dirty = false;
        } catch (IOException exception) {
            saveAfterMillis = System.currentTimeMillis() + 5_000L;
            LOGGER.warn("Could not save TobysCamera photographic settings", exception);
        }
    }
}
