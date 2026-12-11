package dev.tobyscamera.fabric.viewfinder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ViewfinderInputControllerTest {
    private final ViewfinderSession session = new ViewfinderSession();
    private final List<ViewfinderInputController.ShutterRejection> rejections = new ArrayList<>();
    private final List<Integer> captures = new ArrayList<>();

    @Test
    void anEmptyCameraReportsNoFilmAndConsumesThePress() {
        session.open();
        var controller = new ViewfinderInputController(session, () -> 0, () -> true, captures::add, rejections::add);

        assertTrue(controller.pressShutter());
        assertEquals(List.of(ViewfinderInputController.ShutterRejection.NO_FILM), rejections);
        assertTrue(captures.isEmpty());
        assertEquals(ViewfinderState.VIEWFINDER, session.state());
    }

    @Test
    void aServerWithoutThePluginIsReportedBeforeAnyCapture() {
        session.open();
        var controller = new ViewfinderInputController(session, () -> 4, () -> false, captures::add, rejections::add);

        assertTrue(controller.pressShutter());
        assertEquals(List.of(ViewfinderInputController.ShutterRejection.SERVER_UNSUPPORTED), rejections);
        assertTrue(captures.isEmpty());
    }

    @Test
    void aLoadedCameraCaptures() {
        session.open();
        var controller = new ViewfinderInputController(session, () -> 3, () -> true, captures::add, rejections::add);

        assertTrue(controller.pressShutter());
        assertEquals(List.of(3), captures);
        assertEquals(ViewfinderState.CAPTURING, session.state());
    }

    @Test
    void repeatedClicksWhileCapturingOrUploadingAreConsumedWithoutAnotherCapture() {
        session.open();
        var controller = new ViewfinderInputController(session, () -> 2, () -> true, captures::add, rejections::add);
        controller.pressShutter();

        assertTrue(controller.pressShutter(), "capturing");
        session.captureComplete();
        session.beginUpload();
        assertTrue(controller.pressShutter(), "uploading");
        assertEquals(List.of(2), captures);
        assertTrue(rejections.isEmpty());
    }

    @Test
    void theShutterIsIgnoredWhileTheViewfinderIsClosed() {
        var controller = new ViewfinderInputController(session, () -> 0, () -> false, captures::add, rejections::add);

        assertFalse(controller.pressShutter());
        assertTrue(rejections.isEmpty());
    }

    @Test
    void aFailedCaptureReturnsToFramingAndAReopenedCameraShowsARunningUpload() {
        session.open();
        session.pressShutter(1);

        assertTrue(session.abortCapture());
        assertEquals(ViewfinderState.VIEWFINDER, session.state());
        assertTrue(session.resumeUpload());
        assertEquals(ViewfinderState.UPLOADING, session.state());
        session.finishUpload();
        assertEquals(ViewfinderState.VIEWFINDER, session.state());
    }
}
