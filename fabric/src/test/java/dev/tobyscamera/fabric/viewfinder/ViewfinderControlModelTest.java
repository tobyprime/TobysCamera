package dev.tobyscamera.fabric.viewfinder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tobyscamera.fabric.camera.AspectRatio;
import org.junit.jupiter.api.Test;

class ViewfinderControlModelTest {
    @Test
    void presetRatiosUseThePresetList() {
        assertSame(ViewfinderControlModel.RATIOS, ViewfinderControlModel.ratioChoices(AspectRatio.of(16, 9)));
    }

    @Test
    void aCustomRatioIsOfferedFirstSoTheCycleButtonCanShowIt() {
        var choices = ViewfinderControlModel.ratioChoices(AspectRatio.of(5, 4));

        assertEquals(AspectRatio.of(5, 4), choices.getFirst());
        assertEquals(ViewfinderControlModel.RATIOS.size() + 1, choices.size());
        assertTrue(choices.containsAll(ViewfinderControlModel.RATIOS));
    }

    @Test
    void zoomSliderNeverGetsANegativeWidthOnNarrowScreens() {
        for (int panelWidth = 1; panelWidth <= 720; panelWidth++) {
            int rollWidth = Math.min(190, Math.max(100, panelWidth / 4));
            int width = ViewfinderControlModel.zoomSliderWidth(panelWidth, rollWidth);
            assertTrue(width >= ViewfinderControlModel.MIN_SLIDER_WIDTH && width <= ViewfinderControlModel.MAX_SLIDER_WIDTH);
        }
    }

    @Test
    void wideScreensKeepTheOriginalZoomSliderLayout() {
        assertEquals(190, ViewfinderControlModel.zoomSliderWidth(720, 180));
        assertEquals(450, ViewfinderControlModel.zoomSliderLeft(0, 720, 180));
    }
}
