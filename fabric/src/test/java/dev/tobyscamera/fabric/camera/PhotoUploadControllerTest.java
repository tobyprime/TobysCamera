package dev.tobyscamera.fabric.camera;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tobyscamera.common.protocol.CameraPacket;
import dev.tobyscamera.common.protocol.PacketCodec;
import dev.tobyscamera.common.protocol.Packets;
import dev.tobyscamera.common.protocol.PhotoPresentation;
import dev.tobyscamera.common.protocol.Utf8Strings;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PhotoUploadControllerTest {
    @Test
    void sendsPresentationWithUploadBegin() {
        List<CameraPacket> sent = new ArrayList<>();
        PhotoUploadController controller = new PhotoUploadController(sent::add);
        PhotoPresentation presentation = new PhotoPresentation("晨雾", "山谷日出", false, true);

        controller.confirm(new MapTileEncoder.EncodedPhoto(1, 1, List.of(new byte[16_384])), new byte[16_384], presentation);

        assertEquals(new Packets.UploadBegin(1, 1, presentation), sent.getFirst());
    }

    @Test
    void pacesChunksSoNoStrictOneSecondWindowExceedsTheGrantedRate() {
        List<CameraPacket> sent = new ArrayList<>();
        java.util.concurrent.atomic.AtomicLong now = new java.util.concurrent.atomic.AtomicLong();
        PhotoUploadController controller = new PhotoUploadController(sent::add, now::get);
        controller.confirm(photo(12), new byte[16_384]);
        controller.handleServerPacket(new Packets.UploadGranted(UUID.randomUUID(), Long.MAX_VALUE, 16_384, 32));

        List<Long> chunkTimes = new ArrayList<>();
        int observedPackets = sent.size();
        for (long millis = 0; millis <= 12_000; millis += 50) {
            now.set(millis);
            controller.tick();
            for (int index = observedPackets; index < sent.size(); index++) {
                if (sent.get(index) instanceof Packets.UploadPreviewChunk || sent.get(index) instanceof Packets.UploadTileChunk) {
                    chunkTimes.add(millis);
                }
            }
            observedPackets = sent.size();
        }

        assertEquals(290, chunkTimes.size());
        for (long timestamp : chunkTimes) {
            long inStrictWindow = chunkTimes.stream().filter(time -> time > timestamp - 1_000 && time <= timestamp).count();
            assertTrue(inStrictWindow <= 32, () -> "sent " + inStrictWindow + " chunks in the one-second window ending at " + timestamp);
        }
    }

    @Test
    void waitsForPacedAllowanceBeforeSendingTheFirstPhotoChunk() {
        java.util.List<CameraPacket> sent = new java.util.ArrayList<>();
        java.util.concurrent.atomic.AtomicLong now = new java.util.concurrent.atomic.AtomicLong(1_000L);
        PhotoUploadController controller = new PhotoUploadController(sent::add, now::get);
        controller.confirm(new MapTileEncoder.EncodedPhoto(1, 1, java.util.List.of(new byte[16_384])), new byte[16_384]);
        controller.handleServerPacket(new Packets.UploadGranted(UUID.randomUUID(), Long.MAX_VALUE, 16_384, 1));

        controller.tick();

        assertEquals(1, sent.size());
        now.set(2_000L);
        controller.tick();

        assertEquals(2, sent.size());
        assertEquals(Packets.UploadPreviewChunk.class, sent.getLast().getClass());
    }

    @Test
    void sendsClientGeneratedPreviewBeforeAnyPhotoTile() {
        List<CameraPacket> sent = new ArrayList<>();
        java.util.concurrent.atomic.AtomicLong now = new java.util.concurrent.atomic.AtomicLong(1_000L);
        PhotoUploadController controller = new PhotoUploadController(sent::add, now::get);
        MapTileEncoder.EncodedPhoto photo = new MapTileEncoder.EncodedPhoto(1, 1, List.of(filled((byte) 43)));
        byte[] preview = filled((byte) 19);

        controller.confirm(photo, preview);
        controller.handleServerPacket(new Packets.UploadGranted(UUID.randomUUID(), Long.MAX_VALUE, 16_384, 120));
        now.set(1_050L);
        controller.tick();

        assertEquals(Packets.UploadBegin.class, sent.get(0).getClass());
        assertEquals(Packets.UploadPreviewChunk.class, sent.get(1).getClass());
        assertEquals(Packets.UploadPreviewChunk.class, sent.get(2).getClass());
        assertEquals(Packets.UploadTileChunk.class, sent.get(3).getClass());
        assertEquals(19, Byte.toUnsignedInt(((Packets.UploadPreviewChunk) sent.get(1)).data()[0]));
    }

    @Test
    void abortingPendingUploadAfterAllChunksAreSentClearsProgressAndAllowsAnotherUpload() {
        List<CameraPacket> sent = new ArrayList<>();
        java.util.concurrent.atomic.AtomicLong now = new java.util.concurrent.atomic.AtomicLong(1_000L);
        PhotoUploadController controller = new PhotoUploadController(sent::add, now::get);

        controller.confirm(new MapTileEncoder.EncodedPhoto(1, 1, List.of(new byte[16_384])), new byte[16_384]);
        controller.handleServerPacket(new Packets.UploadGranted(UUID.randomUUID(), Long.MAX_VALUE, 16_384, 120));
        now.set(1_050L);
        controller.tick();

        assertEquals(100, controller.progress().percentage());
        controller.abortPendingUpload();

        assertEquals(UploadProgress.NONE, controller.progress());
        assertTrue(controller.confirm(new MapTileEncoder.EncodedPhoto(1, 1, List.of(new byte[16_384])), new byte[16_384]));
    }

    @Test
    void aGrantIsHonouredEvenWhenThePlayersWallClockRunsAheadOfTheServer() {
        List<CameraPacket> sent = new ArrayList<>();
        java.util.concurrent.atomic.AtomicLong now = new java.util.concurrent.atomic.AtomicLong(5_000L);
        PhotoUploadController controller = new PhotoUploadController(sent::add, now::get);
        controller.confirm(photo(1), new byte[16_384]);

        // The server's expiry instant is already in the past for a client whose clock is a minute fast.
        controller.handleServerPacket(new Packets.UploadGranted(UUID.randomUUID(), System.currentTimeMillis() - 60_000L, 16_384, 120));
        for (long millis = 5_050; millis <= 6_000; millis += 50) { now.set(millis); controller.tick(); }

        assertTrue(sent.stream().anyMatch(Packets.UploadFinish.class::isInstance));
        assertTrue(controller.hasPendingUpload(), "waiting for PhotoCreated");
    }

    @Test
    void aMissingGrantTimesOutAndReleasesTheUpload() {
        List<PhotoUploadController.Outcome> outcomes = new ArrayList<>();
        java.util.concurrent.atomic.AtomicLong now = new java.util.concurrent.atomic.AtomicLong(1_000L);
        PhotoUploadController controller = new PhotoUploadController(ignored -> { }, now::get);
        controller.setOutcomeListener(outcomes::add);
        controller.confirm(photo(1), new byte[16_384]);

        now.set(1_000L + PhotoUploadController.GRANT_TIMEOUT_MILLIS - 1);
        controller.tick();
        assertTrue(outcomes.isEmpty());

        now.set(1_000L + PhotoUploadController.GRANT_TIMEOUT_MILLIS);
        controller.tick();
        assertEquals(List.of(new PhotoUploadController.Outcome.TimedOut()), outcomes);
        assertFalse(controller.hasPendingUpload());
        assertEquals(UploadProgress.NONE, controller.progress());
        assertTrue(controller.confirm(photo(1), new byte[16_384]), "a new upload can start after the timeout");
    }

    @Test
    void anUploadThatNeverCompletesTimesOutAfterTheTotalBudget() {
        List<PhotoUploadController.Outcome> outcomes = new ArrayList<>();
        java.util.concurrent.atomic.AtomicLong now = new java.util.concurrent.atomic.AtomicLong(0L);
        PhotoUploadController controller = new PhotoUploadController(ignored -> { }, now::get);
        controller.setOutcomeListener(outcomes::add);
        controller.confirm(photo(1), new byte[16_384]);
        controller.handleServerPacket(new Packets.UploadGranted(UUID.randomUUID(), 0L, 16_384, 120));

        for (long millis = 0; millis < PhotoUploadController.UPLOAD_TIMEOUT_MILLIS; millis += 1_000) { now.set(millis); controller.tick(); }
        assertTrue(outcomes.isEmpty(), "finished sending, still waiting for PhotoCreated");

        now.set(PhotoUploadController.UPLOAD_TIMEOUT_MILLIS);
        controller.tick();
        assertEquals(List.of(new PhotoUploadController.Outcome.TimedOut()), outcomes);
        assertFalse(controller.hasPendingUpload());
    }

    @Test
    void reportsRejectionsRateLimitsAndCompletion() {
        List<PhotoUploadController.Outcome> outcomes = new ArrayList<>();
        PhotoUploadController controller = new PhotoUploadController(ignored -> { }, () -> 0L);
        controller.setOutcomeListener(outcomes::add);

        controller.confirm(photo(1), new byte[16_384]);
        controller.handleServerPacket(new Packets.UploadRejected("Camera does not have enough film"));
        assertFalse(controller.hasPendingUpload());
        controller.confirm(photo(1), new byte[16_384]);
        controller.handleServerPacket(new Packets.RateLimited(2_500L));
        controller.confirm(photo(1), new byte[16_384]);
        controller.handleServerPacket(new Packets.PhotoCreated(UUID.randomUUID(), List.of(7), 1, 1));

        assertEquals(List.of(
                new PhotoUploadController.Outcome.Rejected("Camera does not have enough film"),
                new PhotoUploadController.Outcome.RateLimited(2_500L),
                new PhotoUploadController.Outcome.Completed()), outcomes);
        assertFalse(controller.hasPendingUpload());
    }

    @Test
    void anIncompatibleServerPacketIsReportedInsteadOfThrown() {
        List<PhotoUploadController.Outcome> outcomes = new ArrayList<>();
        PhotoUploadController controller = new PhotoUploadController(ignored -> { }, () -> 0L);
        controller.setOutcomeListener(outcomes::add);
        controller.confirm(photo(1), new byte[16_384]);
        byte[] futureVersion = PacketCodec.encode(new Packets.RateLimited(1_000L));
        futureVersion[0] = (byte) (PacketCodec.VERSION + 1);

        assertDoesNotThrow(() -> controller.receive(futureVersion));
        assertDoesNotThrow(() -> controller.receive(new byte[] {PacketCodec.VERSION}));
        assertDoesNotThrow(() -> controller.receive(new byte[0]));

        assertEquals(3, outcomes.size());
        assertTrue(outcomes.stream().allMatch(PhotoUploadController.Outcome.ProtocolMismatch.class::isInstance));
        assertFalse(controller.hasPendingUpload());
    }

    @Test
    void validServerPayloadsAreDecodedAndHandled() {
        List<PhotoUploadController.Outcome> outcomes = new ArrayList<>();
        PhotoUploadController controller = new PhotoUploadController(ignored -> { }, () -> 0L);
        controller.setOutcomeListener(outcomes::add);

        controller.receive(PacketCodec.encode(new Packets.UploadRejected("blocked")));

        assertEquals(List.of(new PhotoUploadController.Outcome.Rejected("blocked")), outcomes);
    }

    @Test
    void aDuplicateGrantDoesNotRestartTheUpload() {
        List<CameraPacket> sent = new ArrayList<>();
        java.util.concurrent.atomic.AtomicLong now = new java.util.concurrent.atomic.AtomicLong(0L);
        PhotoUploadController controller = new PhotoUploadController(sent::add, now::get);
        controller.confirm(photo(1), new byte[16_384]);
        UUID token = UUID.randomUUID();
        controller.handleServerPacket(new Packets.UploadGranted(token, 0L, 16_384, 120));
        now.set(50L);
        controller.tick();
        controller.handleServerPacket(new Packets.UploadGranted(UUID.randomUUID(), 0L, 16_384, 120));
        now.set(100L);
        controller.tick();

        assertTrue(sent.stream().filter(Packets.UploadTileChunk.class::isInstance)
                .allMatch(packet -> ((Packets.UploadTileChunk) packet).token().equals(token)));
    }

    @Test
    void oversizedPresentationTextIsTruncatedSafelyBeforeEncoding() {
        List<CameraPacket> sent = new ArrayList<>();
        PhotoUploadController controller = new PhotoUploadController(sent::add, () -> 0L);
        PhotoPresentation presentation = new PhotoPresentation("相".repeat(300), "📷".repeat(200), true, true);

        assertTrue(controller.confirm(photo(1), new byte[16_384], presentation));

        Packets.UploadBegin begin = (Packets.UploadBegin) sent.getFirst();
        assertTrue(Utf8Strings.encodedLength(begin.presentation().name()) <= PacketCodec.MAX_STRING_BYTES);
        assertTrue(Utf8Strings.encodedLength(begin.presentation().description()) <= PacketCodec.MAX_STRING_BYTES);
        assertDoesNotThrow(() -> PacketCodec.encode(begin));
    }

    @Test
    void aFailedUploadBeginLeavesNothingPending() {
        PhotoUploadController controller = new PhotoUploadController(packet -> {
            if (packet instanceof Packets.UploadBegin) throw new IllegalStateException("not connected");
        }, () -> 0L);

        assertFalse(controller.confirm(photo(1), new byte[16_384]));
        assertFalse(controller.hasPendingUpload());
        assertEquals(UploadProgress.NONE, controller.progress());
    }

    @Test
    void aFailedCaptureIntentIsReportedInsteadOfThrown() {
        PhotoUploadController controller = new PhotoUploadController(packet -> { throw new IllegalStateException("closed"); }, () -> 0L);

        assertFalse(controller.requestCapture());
    }

    @Test
    void aConnectionLostMidUploadEndsTheUploadInsteadOfThrowingFromTheTick() {
        List<PhotoUploadController.Outcome> outcomes = new ArrayList<>();
        java.util.concurrent.atomic.AtomicBoolean connected = new java.util.concurrent.atomic.AtomicBoolean(true);
        java.util.concurrent.atomic.AtomicLong now = new java.util.concurrent.atomic.AtomicLong(0L);
        PhotoUploadController controller = new PhotoUploadController(packet -> {
            if (!connected.get()) throw new IllegalStateException("closed");
        }, now::get);
        controller.setOutcomeListener(outcomes::add);
        controller.confirm(photo(1), new byte[16_384]);
        controller.handleServerPacket(new Packets.UploadGranted(UUID.randomUUID(), 0L, 16_384, 120));
        connected.set(false);
        now.set(50L);

        assertDoesNotThrow(controller::tick);
        assertEquals(List.of(new PhotoUploadController.Outcome.TimedOut()), outcomes);
        assertFalse(controller.hasPendingUpload());
    }

    private static byte[] filled(byte value) {
        byte[] pixels = new byte[16_384];
        java.util.Arrays.fill(pixels, value);
        return pixels;
    }

    private static MapTileEncoder.EncodedPhoto photo(int gridSize) {
        List<byte[]> tiles = new ArrayList<>();
        for (int index = 0; index < gridSize * gridSize; index++) tiles.add(new byte[16_384]);
        return new MapTileEncoder.EncodedPhoto(gridSize, gridSize, tiles);
    }
}
