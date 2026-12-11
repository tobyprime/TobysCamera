package dev.tobyscamera.fabric.viewfinder;

import dev.tobyscamera.fabric.camera.AspectRatio;
import dev.tobyscamera.fabric.camera.PrintLayout;

/**
 * The print information the viewfinder HUD shows before the shutter is pressed: the map layout of the
 * selected print, the film left in the camera (or that none is needed) and the largest printable grid.
 */
public record PreflightReadout(LocalizedText layout, LocalizedText cost, LocalizedText capacity) {
    public static PreflightReadout of(int side, int maximum, AspectRatio ratio, int remainingFilm) {
        int selectedSide = Math.clamp(side, 1, Math.max(1, maximum));
        PrintLayout layout = PrintLayout.forMaximumSide(selectedSide, ratio);
        return new PreflightReadout(
                new LocalizedText("tobyscamera.hud.maps", layout.gridWidth(), layout.gridHeight()),
                remainingFilm < 0
                        ? new LocalizedText("tobyscamera.hud.no_film_required")
                        : new LocalizedText("tobyscamera.hud.film_shots", Math.max(0, remainingFilm)),
                new LocalizedText("tobyscamera.hud.max_grid", maximum, maximum));
    }
}
