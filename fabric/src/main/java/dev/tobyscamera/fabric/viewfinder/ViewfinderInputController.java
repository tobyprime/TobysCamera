package dev.tobyscamera.fabric.viewfinder;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

public final class ViewfinderInputController {
    private final ViewfinderSession session;
    private final IntSupplier maximumGridSize;
    private final BooleanSupplier serverSupported;
    private final IntConsumer captureRequester;
    private final Consumer<ShutterRejection> rejections;

    public ViewfinderInputController(ViewfinderSession session, IntSupplier maximumGridSize, IntConsumer captureRequester) {
        this(session, maximumGridSize, () -> true, captureRequester, ignored -> { });
    }

    public ViewfinderInputController(ViewfinderSession session, IntSupplier maximumGridSize, BooleanSupplier serverSupported,
            IntConsumer captureRequester, Consumer<ShutterRejection> rejections) {
        this.session = Objects.requireNonNull(session, "session");
        this.maximumGridSize = Objects.requireNonNull(maximumGridSize, "maximumGridSize");
        this.serverSupported = Objects.requireNonNull(serverSupported, "serverSupported");
        this.captureRequester = Objects.requireNonNull(captureRequester, "captureRequester");
        this.rejections = Objects.requireNonNull(rejections, "rejections");
    }

    /**
     * Presses the shutter while framing. A press that cannot take a photo (no film, or a server without
     * the camera plugin) is still consumed so it does not fall through to an attack, and is reported.
     */
    public boolean pressShutter() {
        ViewfinderState state = session.state();
        // Repeated clicks while a photo is being taken or uploaded must not turn into attacks.
        if (state == ViewfinderState.CAPTURING || state == ViewfinderState.AWAITING_GRANT || state == ViewfinderState.UPLOADING) return true;
        if (state != ViewfinderState.VIEWFINDER) return false;
        if (!serverSupported.getAsBoolean()) {
            rejections.accept(ShutterRejection.SERVER_UNSUPPORTED);
            return true;
        }
        int gridSize = maximumGridSize.getAsInt();
        if (gridSize < 1) {
            rejections.accept(ShutterRejection.NO_FILM);
            return true;
        }
        if (!session.pressShutter(gridSize)) return false;
        captureRequester.accept(gridSize);
        return true;
    }

    public boolean close() {
        if (session.state() == ViewfinderState.CLOSED || session.state() == ViewfinderState.PREVIEW) return false;
        session.close();
        return true;
    }

    public enum ShutterRejection { NO_FILM, SERVER_UNSUPPORTED }
}
