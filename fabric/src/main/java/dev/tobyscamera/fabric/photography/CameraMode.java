package dev.tobyscamera.fabric.photography;

public enum CameraMode {
    M,
    A,
    S,
    P;

    public String label() {
        return name();
    }

    public String descriptionKey() {
        return "tobyscamera.camera.mode." + name().toLowerCase(java.util.Locale.ROOT);
    }
}
