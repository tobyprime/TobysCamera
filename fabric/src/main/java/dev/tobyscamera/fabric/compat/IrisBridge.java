package dev.tobyscamera.fabric.compat;

import dev.tobyscamera.fabric.photography.CameraMeterReading;
import java.lang.reflect.Method;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads Iris state through reflection and the tiny mixin bridge. Keeping Iris classes out of this
 * class means the mod still loads when Iris is not installed.
 */
public final class IrisBridge {
    public enum Status {
        IRIS_MISSING("tobyscamera.camera.status.iris_missing"),
        NO_PACK("tobyscamera.camera.status.no_pack"),
        BRIDGE_FAILED("tobyscamera.camera.status.bridge_failed"),
        OTHER_PACK("tobyscamera.camera.status.other_pack"),
        PACK_NO_METER("tobyscamera.camera.status.pack_no_meter"),
        READY("tobyscamera.camera.status.ready");

        private final String translationKey;

        Status(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }

        public boolean packActive() {
            return this == READY;
        }

        public boolean meterReady() {
            return this == READY;
        }
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("TobysCamera/IrisBridge");
    private static final String IRIS_API_CLASS = "net.irisshaders.iris.api.v0.IrisApi";
    private static final String IRIS_CLASS = "net.irisshaders.iris.Iris";
    private static final int METERING_TARGET = 19;

    private static final float[] READBACK = new float[4];
    private static final java.nio.FloatBuffer FLOAT_BUFFER = BufferUtils.createFloatBuffer(4);
    private static final java.nio.ShortBuffer SHORT_BUFFER = BufferUtils.createShortBuffer(4);
    private static final java.nio.ByteBuffer BYTE_BUFFER = BufferUtils.createByteBuffer(4);

    private static boolean reflectionResolved;
    private static String reflectionError = "";
    private static volatile boolean packInUseErrorLogged;
    private static Object irisApi;
    private static Object irisConfig;
    private static Method isShaderPackInUse;
    private static Method openMainIrisScreen;
    private static Method getShaderPackName;
    private static Method getIrisPackName;
    private static Method getCurrentPack;
    private static Method isPackInUseQuick;
    private static Method isFallback;
    private static Method getPipelineManager;
    private static Method getPipelineNullable;

    private Status status = Status.IRIS_MISSING;
    private CameraMeterReading meter = CameraMeterReading.INVALID;
    private ShaderPackCompat knownPack;
    private String packName = "";
    private int statusCounter;
    private long meterErrorLoggedAtMillis;

    public void update(boolean refreshStatus) {
        update(refreshStatus, true);
    }

    /**
     * @param readMeter true while the viewfinder is open; when false the 1x1
     *                  readback is only polled at a reduced cadence so normal
     *                  play does not stall the render thread every tick.
     */
    public void update(boolean refreshStatus, boolean readMeter) {
        if (!isIrisLoaded()) {
            status = Status.IRIS_MISSING;
            meter = CameraMeterReading.INVALID;
            return;
        }

        statusCounter++;
        // Resolve once, on the first update. This used to run only on the tick the
        // viewfinder opened, which meant a closed viewfinder (for example during the
        // automated test run's wait phase) left the Iris API unresolved and reported
        // NO_PACK forever.
        resolveReflection();
        boolean poll = refreshStatus || statusCounter % 20 == 0;
        if (poll) {
            if (!shaderPackInUse()) {
                status = Status.NO_PACK;
                meter = CameraMeterReading.INVALID;
                return;
            }
            if (!IrisBridgeState.uniformMixinApplied || !IrisBridgeState.pipelineMixinApplied
                    || !IrisBridgeState.guiCaptureApplied || !IrisBridgeState.handMixinApplied) {
                status = Status.BRIDGE_FAILED;
                meter = CameraMeterReading.INVALID;
                return;
            }
            packName = readPackName();
            knownPack = ShaderPackCatalog.find(packName).orElse(null);
        }

        if (!shaderPackInUse()) {
            status = Status.NO_PACK;
            meter = CameraMeterReading.INVALID;
            return;
        }
        if (!IrisBridgeState.uniformMixinApplied || !IrisBridgeState.pipelineMixinApplied
                || !IrisBridgeState.guiCaptureApplied || !IrisBridgeState.handMixinApplied) {
            status = Status.BRIDGE_FAILED;
            meter = CameraMeterReading.INVALID;
            return;
        }

        CameraMeterReading reading = meter;
        if (poll || (readMeter && statusCounter % 4 == 0)) {
            reading = readMeter();
            meter = reading;
        }

        Status previous = status;
        if (reading.packSentinel()) {
            // Any pack that speaks the contract is accepted; the catalog is not a
            // whitelist. The sentinel proves the pack actually ran the camera pass.
            status = Status.READY;
        } else if (knownPack != null) {
            // A pack expected to implement the contract is active but wrote no
            // sentinel: usually a pack version from before the camera contract,
            // or a shader compile failure.
            status = Status.PACK_NO_METER;
        } else {
            status = Status.OTHER_PACK;
        }
        if (previous != status) {
            LOGGER.info("TobysCamera Iris bridge status: {} (pack={})", status, packName);
        }
    }

    public Status status() {
        return status;
    }

    public CameraMeterReading meter() {
        return meter;
    }

    public String packName() {
        return packName;
    }

    public boolean packActive() {
        return status.packActive();
    }

    public boolean meterReady() {
        return meter.usable();
    }

    /** Iris stores the last shader-pack load/compile failure here. */
    public static String storedError() {
        if (!isIrisLoaded()) return "";
        try {
            Class<?> irisClass = Class.forName(IRIS_CLASS);
            Object value = irisClass.getMethod("getStoredError").invoke(null);
            if (value instanceof Optional<?> optional) {
                return optional.map(Object::toString).orElse("");
            }
        } catch (ReflectiveOperationException | LinkageError exception) {
            return "unavailable: " + exception;
        }
        return "";
    }

    public static boolean isIrisLoaded() {
        return FabricLoader.getInstance().isModLoaded("iris");
    }

    public static void setSuppressHand(boolean suppress) {
        IrisBridgeState.suppressHand = suppress;
    }

    /** Opens Iris's shader-pack screen through the public API, if available. */
    public Object openIrisScreen(Object parent) {
        resolveReflection();
        if (openMainIrisScreen == null || irisApi == null) return null;
        try {
            return openMainIrisScreen.invoke(irisApi, parent);
        } catch (ReflectiveOperationException exception) {
            LOGGER.warn("Could not open the Iris shader-pack screen", exception);
            return null;
        }
    }

    private static synchronized void resolveReflection() {
        if (reflectionResolved) return;
        reflectionResolved = true;
        if (!isIrisLoaded()) return;

        Class<?> apiClass;
        try {
            apiClass = Class.forName(IRIS_API_CLASS);
            Method getInstance = apiClass.getMethod("getInstance");
            irisApi = getInstance.invoke(null);
            isShaderPackInUse = apiClass.getMethod("isShaderPackInUse");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            LOGGER.warn("TobysCamera cannot resolve the required Iris API; real camera mode is unavailable", exception);
            reflectionError = exception.toString();
            irisApi = null;
            isShaderPackInUse = null;
            return;
        }

        openMainIrisScreen = optionalMethod(apiClass, "openMainIrisScreenObj", "the Iris pack screen", Object.class);

        Class<?> irisClass;
        try {
            irisClass = Class.forName(IRIS_CLASS);
        } catch (ReflectiveOperationException | LinkageError exception) {
            LOGGER.warn("TobysCamera cannot resolve optional Iris diagnostics; the class is missing", exception);
            reflectionError = exception.toString();
            return;
        }

        getIrisPackName = optionalMethod(irisClass, "getCurrentPackName", "pack-name diagnostics");
        getCurrentPack = optionalMethod(irisClass, "getCurrentPack", "diagnostics");
        isPackInUseQuick = optionalMethod(irisClass, "isPackInUseQuick", "diagnostics");
        isFallback = optionalMethod(irisClass, "isFallback", "diagnostics");

        try {
            Method getIrisConfig = irisClass.getMethod("getIrisConfig");
            irisConfig = getIrisConfig.invoke(null);
            getShaderPackName = irisConfig.getClass().getMethod("getShaderPackName");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            LOGGER.warn("TobysCamera cannot resolve the Iris config pack-name API; status falls back to diagnostics",
                    exception);
        }

        try {
            getPipelineManager = irisClass.getMethod("getPipelineManager");
            getPipelineNullable = getPipelineManager.getReturnType().getMethod("getPipelineNullable");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            LOGGER.warn("TobysCamera cannot resolve the Iris pipeline diagnostics", exception);
        }
    }

    private static Method optionalMethod(Class<?> owner, String name, String purpose, Class<?>... parameterTypes) {
        try {
            return owner.getMethod(name, parameterTypes);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            LOGGER.warn("TobysCamera optional Iris API {} is unavailable; {} will be skipped", name, purpose, exception);
            return null;
        }
    }

    private static boolean shaderPackInUse() {
        resolveReflection();
        if (isShaderPackInUse == null || irisApi == null) return false;
        try {
            Object value = isShaderPackInUse.invoke(irisApi);
            packInUseErrorLogged = false;
            return value instanceof Boolean bool && bool;
        } catch (ReflectiveOperationException exception) {
            if (!packInUseErrorLogged) {
                packInUseErrorLogged = true;
                LOGGER.warn("TobysCamera could not invoke Iris#isShaderPackInUse; treating the pack as inactive",
                        exception);
            }
            return false;
        }
    }

    /**
     * Evidence view for the automated test pipeline. Reports which Iris API
     * facts the bridge can actually observe so a failed run says why.
     */
    public static String diagnostic() {
        resolveReflection();
        StringBuilder text = new StringBuilder();
        text.append("api=").append(invokeForDiagnostic(isShaderPackInUse, irisApi))
                .append(" quick=").append(invokeStatic(isPackInUseQuick))
                .append(" irisPack=").append(invokeStatic(getIrisPackName))
                .append(" packPresent=").append(presentOf(invokeStatic(getCurrentPack)))
                .append(" fallback=").append(invokeStatic(isFallback))
                .append(" pipeline=").append(pipelineName());
        if (!reflectionError.isEmpty()) {
            text.append(" reflectError=").append(reflectionError);
        }
        return text.toString();
    }

    private static String pipelineName() {
        if (getPipelineManager == null || getPipelineNullable == null) return "?";
        try {
            Object manager = getPipelineManager.invoke(null);
            Object pipeline = manager == null ? null : getPipelineNullable.invoke(manager);
            return pipeline == null ? "null" : pipeline.getClass().getSimpleName();
        } catch (ReflectiveOperationException exception) {
            return "err";
        }
    }

    private static String invokeForDiagnostic(Method method, Object target) {
        if (method == null || target == null) return "missing";
        try {
            return String.valueOf(method.invoke(target));
        } catch (ReflectiveOperationException exception) {
            Throwable cause = exception.getCause() == null ? exception : exception.getCause();
            return "err:" + cause;
        }
    }

    private static String invokeStatic(Method method) {
        if (method == null) return "missing";
        try {
            return String.valueOf(method.invoke(null));
        } catch (ReflectiveOperationException exception) {
            Throwable cause = exception.getCause() == null ? exception : exception.getCause();
            return "err:" + cause;
        }
    }

    private static String presentOf(String currentPackText) {
        // getCurrentPack() serializes as Optional[...]/Optional.empty
        if (currentPackText.startsWith("Optional.empty")) return "false";
        if (currentPackText.startsWith("Optional[")) return "true";
        return currentPackText;
    }

    private String readPackName() {
        resolveReflection();
        if (getIrisPackName != null) {
            try {
                Object current = getIrisPackName.invoke(null);
                if (current instanceof String name && !name.isEmpty()) return name;
            } catch (ReflectiveOperationException exception) {
                // Fall through to the config value.
            }
        }
        if (getShaderPackName == null || irisConfig == null) return "";
        try {
            Object value = getShaderPackName.invoke(irisConfig);
            if (value instanceof Optional<?> optional) {
                return optional.map(Object::toString).orElse("");
            }
            return value == null ? "" : value.toString();
        } catch (ReflectiveOperationException exception) {
            return "";
        }
    }

    private CameraMeterReading readMeter() {
        Object targets = IrisBridgeState.renderTargets;
        if (targets == null) return CameraMeterReading.INVALID;
        try {
            Method getTarget = targets.getClass().getMethod("get", int.class);
            Object target = getTarget.invoke(targets, METERING_TARGET);
            if (target == null) return CameraMeterReading.INVALID;
            int width = (int) target.getClass().getMethod("getWidth").invoke(target);
            int height = (int) target.getClass().getMethod("getHeight").invoke(target);
            if (width != 1 || height != 1) return CameraMeterReading.INVALID;

            int mainTexture = (int) target.getClass().getMethod("getMainTexture").invoke(target);
            int altTexture = (int) target.getClass().getMethod("getAltTexture").invoke(target);
            // Iris may have written the meter pass into either the main or alt
            // texture depending on buffer flipping. Read both and prefer the one
            // that carries the sentinel instead of accepting the first stale 1x1.
            CameraMeterReading mainReading = CameraMeterReading.INVALID;
            if (readTexture(mainTexture)) {
                mainReading = meterFromReadback();
                if (mainReading.packSentinel()) return mainReading;
            }
            if (readTexture(altTexture)) {
                CameraMeterReading altReading = meterFromReadback();
                if (altReading.packSentinel()) return altReading;
            }
            return mainReading;
        } catch (ReflectiveOperationException | RuntimeException exception) {
            long now = System.currentTimeMillis();
            // Missing/renamed RenderTargets members are a real bridge failure; keep
            // them visible without logging every poll while the pack loads.
            if (now - meterErrorLoggedAtMillis >= 30_000L) {
                meterErrorLoggedAtMillis = now;
                LOGGER.warn("TobysCamera could not read colortex{} from Iris; meter/status will stay invalid",
                        METERING_TARGET, exception);
            }
            return CameraMeterReading.INVALID;
        }
    }

    private static CameraMeterReading meterFromReadback() {
        float meterStops = READBACK[0];
        float averageLog = READBACK[1];
        float centerDepth = READBACK[2];
        float sentinel = READBACK[3];
        boolean present = sentinel >= 0.99f && Float.isFinite(sentinel);
        return new CameraMeterReading(meterStops, averageLog, centerDepth, present, System.currentTimeMillis());
    }

    private static boolean readTexture(int texture) {
        if (texture <= 0) return false;
        int previous = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
        try {
            GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, texture);
            FLOAT_BUFFER.clear();
            while (GL11C.glGetError() != GL11C.GL_NO_ERROR) {
                // Clear any stale error before the readback.
            }
            GL11C.glGetTexImage(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, FLOAT_BUFFER);
            int error = GL11C.glGetError();
            if (error == GL11C.GL_NO_ERROR) {
                FLOAT_BUFFER.get(READBACK);
                return true;
            }

            SHORT_BUFFER.clear();
            GL11C.glGetTexImage(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_RGBA, GL30C.GL_HALF_FLOAT, SHORT_BUFFER);
            if (GL11C.glGetError() == GL11C.GL_NO_ERROR) {
                for (int index = 0; index < 4; index++) {
                    READBACK[index] = halfToFloat(SHORT_BUFFER.get(index));
                }
                return true;
            }

            BYTE_BUFFER.clear();
            GL11C.glGetTexImage(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, BYTE_BUFFER);
            if (GL11C.glGetError() != GL11C.GL_NO_ERROR) return false;
            for (int index = 0; index < 4; index++) {
                READBACK[index] = BYTE_BUFFER.get(index) / 255.0f;
            }
            return true;
        } catch (RuntimeException exception) {
            return false;
        } finally {
            GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, previous);
        }
    }

    private static float halfToFloat(short value) {
        int half = value & 0xffff;
        int sign = (half >>> 15) & 0x1;
        int exponent = (half >>> 10) & 0x1f;
        int mantissa = half & 0x3ff;
        if (exponent == 0) {
            if (mantissa == 0) return sign == 0 ? 0.0f : -0.0f;
            float result = (float) (mantissa / 1024.0 * Math.pow(2.0, -14.0));
            return sign == 0 ? result : -result;
        }
        if (exponent == 0x1f) {
            if (mantissa == 0) return sign == 0 ? Float.POSITIVE_INFINITY : Float.NEGATIVE_INFINITY;
            return Float.NaN;
        }
        float result = (float) ((1.0 + mantissa / 1024.0) * Math.pow(2.0, exponent - 15.0));
        return sign == 0 ? result : -result;
    }
}
