package dev.tobyscamera.fabric.viewfinder;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.tobyscamera.fabric.camera.AspectRatio;
import org.junit.jupiter.api.Test;

class PreflightReadoutTest {
    @Test
    void formatsLayoutRemainingFilmAndMaximumForTheSelectedPrint() {
        PreflightReadout readout = PreflightReadout.of(4, 6, AspectRatio.of(3, 2), 64);

        assertEquals(new LocalizedText("tobyscamera.hud.maps", 4, 3), readout.layout());
        assertEquals(new LocalizedText("tobyscamera.hud.film_shots", 64), readout.cost());
        assertEquals(new LocalizedText("tobyscamera.hud.max_grid", 6, 6), readout.capacity());
    }

    @Test
    void identifiesCamerasWithUnlimitedFilm() {
        PreflightReadout readout = PreflightReadout.of(6, 6, AspectRatio.of(1, 1), -1);

        assertEquals(new LocalizedText("tobyscamera.hud.maps", 6, 6), readout.layout());
        assertEquals(new LocalizedText("tobyscamera.hud.no_film_required"), readout.cost());
        assertEquals(new LocalizedText("tobyscamera.hud.max_grid", 6, 6), readout.capacity());
    }

    @Test
    void clampsTheSelectedPrintSideToTheCameraMaximum() {
        PreflightReadout readout = PreflightReadout.of(9, 6, AspectRatio.of(3, 2), 64);

        assertEquals(new LocalizedText("tobyscamera.hud.maps", 6, 4), readout.layout());
    }

    @Test
    void rendersTheFinalisedHudTemplatesWithNumericArguments() {
        assertEquals("4×3 地图", readoutLayout().format("%d×%d 地图"));
        assertEquals("4×3 maps", readoutLayout().format("%d×%d maps"));
        assertEquals("胶卷 64 张", new LocalizedText("tobyscamera.hud.film_shots", 64).format("胶卷 %d 张"));
        assertEquals("最大 6×6", new LocalizedText("tobyscamera.hud.max_grid", 6, 6).format("最大 %d×%d"));
    }

    @Test
    void formatsDecimalSecondsIndependentlyOfTheSystemLocale() {
        java.util.Locale previous = java.util.Locale.getDefault();
        try {
            java.util.Locale.setDefault(java.util.Locale.GERMANY);
            assertEquals("拍照太频繁了，请 2.5 秒后再试",
                    new LocalizedText("tobyscamera.message.rate_limited", 2.5).format("拍照太频繁了，请 %.1f 秒后再试"));
        } finally {
            java.util.Locale.setDefault(previous);
        }
    }

    @Test
    void brokenTranslationPatternsFallBackToTheRawText() {
        assertEquals("%d broken %q", new LocalizedText("key", "not a number").format("%d broken %q"));
    }

    @Test
    void argumentsAreDefensivelyCopied() {
        Object[] args = {1, 2};
        LocalizedText text = new LocalizedText("tobyscamera.hud.maps", args);
        args[0] = 9;
        assertArrayEquals(new Object[] {1, 2}, text.args());
    }

    private static LocalizedText readoutLayout() {
        return PreflightReadout.of(4, 6, AspectRatio.of(3, 2), 64).layout();
    }
}
