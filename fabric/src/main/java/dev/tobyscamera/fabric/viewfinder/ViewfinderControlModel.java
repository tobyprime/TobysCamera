package dev.tobyscamera.fabric.viewfinder;

import dev.tobyscamera.fabric.camera.AspectRatio;
import java.util.List;

/** State changes shared by the bottom viewfinder controls. */
public final class ViewfinderControlModel {
    public static final List<AspectRatio> RATIOS = List.of(
            AspectRatio.of(1, 1), AspectRatio.of(4, 3), AspectRatio.of(3, 4),
            AspectRatio.of(3, 2), AspectRatio.of(2, 3), AspectRatio.of(16, 9), AspectRatio.of(9, 16));

    static final int MIN_SLIDER_WIDTH = 40;
    static final int MAX_SLIDER_WIDTH = 190;
    private final ViewfinderSession session;

    public ViewfinderControlModel(ViewfinderSession session) { this.session = session; }

    public void setRollDegrees(float value) { session.setRollDegrees(value); }
    public void setZoom(float value) { session.setZoom(value); }
    public AspectRatio nextRatio() {
        int current = RATIOS.indexOf(session.composition().aspectRatio());
        AspectRatio ratio = RATIOS.get((current + 1 + RATIOS.size()) % RATIOS.size());
        session.setAspectRatio(ratio);
        return ratio;
    }
    public boolean setCustomRatio(String value) {
        try {
            session.setAspectRatio(AspectRatio.parse(value));
            return true;
        } catch (IllegalArgumentException ignored) { return false; }
    }
    public CompositionGrid cycleGrid() { return session.cycleGrid(); }

    /**
     * Values for the ratio cycle button. A custom ratio (e.g. 5:4) is not one of the presets; it is listed
     * first so the button shows it and cycling away and back again stays possible.
     */
    public static List<AspectRatio> ratioChoices(AspectRatio current) {
        if (current == null || RATIOS.contains(current)) return RATIOS;
        List<AspectRatio> choices = new java.util.ArrayList<>(RATIOS.size() + 1);
        choices.add(current);
        choices.addAll(RATIOS);
        return List.copyOf(choices);
    }

    /** Zoom slider width for the remaining strip space; never negative on narrow or high-scale screens. */
    public static int zoomSliderWidth(int panelWidth, int rollWidth) {
        return Math.clamp(panelWidth - rollWidth - 280, MIN_SLIDER_WIDTH, MAX_SLIDER_WIDTH);
    }

    /** Left edge of the zoom slider, kept inside the panel. */
    public static int zoomSliderLeft(int panelLeft, int panelWidth, int rollWidth) {
        int width = zoomSliderWidth(panelWidth, rollWidth);
        return panelLeft + Math.max(6, Math.min(panelWidth - width - 6, rollWidth + 270));
    }
}
