package dev.tobyscamera.fabric.camera;

import com.mojang.logging.LogUtils;
import dev.tobyscamera.common.protocol.CameraPacket;
import dev.tobyscamera.common.protocol.PacketCodec;
import dev.tobyscamera.common.protocol.Packets;
import dev.tobyscamera.common.protocol.PhotoPresentation;
import dev.tobyscamera.fabric.net.CameraPayload;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.slf4j.Logger;

/**
 * Client side of the photo upload protocol.
 *
 * <p>All deadlines are measured with a local monotonic clock. The server's
 * {@link Packets.UploadGranted#expiresAtEpochMillis()} is a wall-clock instant on the <em>server</em>;
 * comparing it to the player's own wall clock rejected valid grants (after the film was already
 * charged) whenever the player's clock ran fast. Instead the controller bounds the wait for a grant
 * and the whole upload locally, and always reports how an upload ended so the UI can never stay stuck.
 */
public final class PhotoUploadController {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int CHUNKS_PER_TICK = 8;
    /** How long the server may take to answer an {@code UploadBegin}. */
    static final long GRANT_TIMEOUT_MILLIS = 15_000L;
    /**
     * Upper bound for one upload from {@code UploadBegin} to {@code PhotoCreated}. It matches the default
     * server token TTL and starts before the server's TTL does, so the client gives up before the server
     * would treat late chunks as an invalid token.
     */
    static final long UPLOAD_TIMEOUT_MILLIS = 60_000L;
    private final Consumer<CameraPacket> sender;
    private final LongSupplier clock;
    private Consumer<Outcome> outcomes = ignored -> { };
    private MapTileEncoder.EncodedPhoto pendingPhoto;
    private byte[] previewPixels;
    private UUID token;
    private int previewOffset, tile, offset, completedChunks, totalChunks;
    private boolean finishSent;
    private long beganAtMillis;
    private ChunkTokenBucket allowance;

    public PhotoUploadController() { this(PhotoUploadController::send, PhotoUploadController::monotonicMillis); }

    PhotoUploadController(Consumer<CameraPacket> sender) { this(sender, PhotoUploadController::monotonicMillis); }

    /** @param clock monotonic milliseconds; only differences between readings are used */
    PhotoUploadController(Consumer<CameraPacket> sender, LongSupplier clock) { this.sender = sender; this.clock = clock; }

    /** Receives every terminal upload result (and server notices that the player should see). */
    public void setOutcomeListener(Consumer<Outcome> listener) { outcomes = Objects.requireNonNull(listener, "listener"); }

    /** Announces a shutter press; false if the packet could not be sent (e.g. the connection just closed). */
    public boolean requestCapture() {
        try {
            sender.accept(new Packets.CaptureIntent());
            return true;
        } catch (RuntimeException exception) {
            LOGGER.warn("Could not announce the TobysCamera capture", exception);
            return false;
        }
    }

    /** Decodes and handles a server payload; malformed or incompatible packets never escape as exceptions. */
    public void receive(byte[] payload) {
        CameraPacket packet;
        try {
            packet = PacketCodec.decode(payload);
        } catch (IllegalArgumentException exception) { // ProtocolException and malformed record values
            LOGGER.warn("Ignoring incompatible TobysCamera server packet: {}", exception.getMessage());
            clearPending();
            outcomes.accept(new Outcome.ProtocolMismatch());
            return;
        }
        handleServerPacket(packet);
    }

    public void handleServerPacket(CameraPacket packet) {
        switch (packet) {
            case Packets.UploadGranted grant -> startUpload(grant);
            case Packets.RateLimited limited -> finish(new Outcome.RateLimited(Math.max(0L, limited.retryAfterMillis())));
            case Packets.UploadRejected rejected -> finish(new Outcome.Rejected(rejected.reason()));
            case Packets.PhotoCreated ignored -> finish(new Outcome.Completed());
            default -> { }
        }
    }

    public boolean confirm(MapTileEncoder.EncodedPhoto photo, byte[] preview) {
        return confirm(photo, preview, PhotoPresentation.DEFAULT);
    }

    public boolean confirm(MapTileEncoder.EncodedPhoto photo, byte[] preview, PhotoPresentation presentation) {
        if (pendingPhoto != null || photo == null || photo.gridWidth() < 1 || photo.gridHeight() < 1 || photo.tiles().size() != photo.gridWidth() * photo.gridHeight()) return false;
        if (preview == null || preview.length != 16_384 || presentation == null) return false;
        Packets.UploadBegin begin = new Packets.UploadBegin(photo.gridWidth(), photo.gridHeight(), presentation.fitToProtocolLimits());
        pendingPhoto = photo;
        previewPixels = preview.clone();
        totalChunks = photo.tiles().size() * 2 + 2;
        completedChunks = previewOffset = tile = offset = 0;
        finishSent = false;
        beganAtMillis = clock.getAsLong();
        try {
            sender.accept(begin);
        } catch (RuntimeException exception) { // e.g. the connection closed between canSend and send
            LOGGER.warn("Could not start the TobysCamera photo upload", exception);
            clearPending();
            return false;
        }
        return true;
    }

    private void startUpload(Packets.UploadGranted grant) {
        if (pendingPhoto == null || token != null) return; // stale or duplicate grant
        if (grant.maxChunksPerSecond() < 1) {
            finish(new Outcome.Rejected("invalid upload grant"));
            return;
        }
        token = grant.token();
        allowance = new ChunkTokenBucket(grant.maxChunksPerSecond(), clock.getAsLong());
    }

    public void tick() {
        if (pendingPhoto == null) return;
        long now = clock.getAsLong();
        long elapsed = now - beganAtMillis;
        if ((token == null && elapsed >= GRANT_TIMEOUT_MILLIS) || elapsed >= UPLOAD_TIMEOUT_MILLIS) {
            finish(new Outcome.TimedOut());
            return;
        }
        if (token == null || allowance == null || finishSent) return;
        try {
            sendChunks(now);
        } catch (RuntimeException exception) { // the connection closed mid-upload; never throw out of the client tick
            LOGGER.warn("Could not send the TobysCamera photo upload", exception);
            finish(new Outcome.TimedOut());
        }
    }

    private void sendChunks(long now) {
        for (int count = allowance.takeAvailable(now, CHUNKS_PER_TICK); count > 0 && (previewOffset < 16_384 || tile < pendingPhoto.tiles().size()); count--) {
            if (previewOffset < 16_384) {
                int length = Math.min(8_192, previewPixels.length - previewOffset);
                sender.accept(new Packets.UploadPreviewChunk(token, previewOffset,
                        Arrays.copyOfRange(previewPixels, previewOffset, previewOffset + length)));
                completedChunks++;
                previewOffset += length;
                continue;
            }
            byte[] pixels = pendingPhoto.tiles().get(tile);
            int length = Math.min(8_192, pixels.length - offset);
            sender.accept(new Packets.UploadTileChunk(token, tile % pendingPhoto.gridWidth(), tile / pendingPhoto.gridWidth(), offset,
                    Arrays.copyOfRange(pixels, offset, offset + length)));
            completedChunks++;
            offset += length;
            if (offset == pixels.length) { offset = 0; tile++; }
        }
        if (previewOffset == 16_384 && tile == pendingPhoto.tiles().size()) { sender.accept(new Packets.UploadFinish(token)); finishSent = true; }
    }

    public boolean hasPendingUpload() { return pendingPhoto != null; }
    public UploadProgress progress() { return new UploadProgress(completedChunks, totalChunks); }
    /** Drops the local upload without reporting an outcome (disconnects, closing the camera). */
    public void abortPendingUpload() { clearPending(); }
    public void clearPending() { pendingPhoto = null; previewPixels = null; token = null; allowance = null; previewOffset = tile = offset = completedChunks = totalChunks = 0; finishSent = false; beganAtMillis = 0L; }

    private void finish(Outcome outcome) {
        clearPending();
        outcomes.accept(outcome);
    }

    static long monotonicMillis() { return System.nanoTime() / 1_000_000L; }

    private static void send(CameraPacket packet) {
        LOGGER.debug("Sending camera packet {}.", packet.getClass().getSimpleName());
        ClientPlayNetworking.send(new CameraPayload(PacketCodec.encode(packet)));
    }

    /** How an upload ended, or a server notice the player should see. */
    public sealed interface Outcome {
        record Completed() implements Outcome { }
        record Rejected(String reason) implements Outcome { }
        record RateLimited(long retryAfterMillis) implements Outcome { }
        record TimedOut() implements Outcome { }
        record ProtocolMismatch() implements Outcome { }
    }
}
