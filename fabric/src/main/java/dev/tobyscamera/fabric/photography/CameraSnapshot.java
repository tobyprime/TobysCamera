package dev.tobyscamera.fabric.photography;

import java.time.Instant;

/** Immutable parameter snapshot taken when the shutter is pressed. */
public record CameraSnapshot(CameraSettings settings, CameraEffective effective, CameraMeterReading meter,
                             String world, double x, double y, double z, Instant capturedAt, String packName,
                             boolean realMode) {
}
