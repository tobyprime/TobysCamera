package dev.tobyscamera.fabric.viewfinder;

import dev.tobyscamera.fabric.photography.CameraController;
import dev.tobyscamera.fabric.photography.CameraLadders;
import dev.tobyscamera.fabric.photography.CameraMode;
import dev.tobyscamera.fabric.photography.SensorFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Camera body controls arranged along both screen edges so the viewfinder centre stays clear. */
public final class CameraControlsScreen extends Screen {
    private static final int PANEL_WIDTH = 232;
    private static final int PANEL_HEIGHT = 470;
    private static final int ROW_HEIGHT = 24;
    private static final int SLIDER_WIDTH = PANEL_WIDTH - 16;
    private final CameraController camera;
    private final KeyMapping toggleKey;
    private final KeyMapping autofocusKey;
    private final KeyMapping aeLockKey;
    private final List<CameraSlider> sliders = new ArrayList<>();
    private int leftPanel;
    private int rightPanel;
    private int top;

    public CameraControlsScreen(CameraController camera, KeyMapping toggleKey, KeyMapping autofocusKey, KeyMapping aeLockKey) {
        super(Component.translatable("tobyscamera.camera.title"));
        this.camera = camera;
        this.toggleKey = toggleKey;
        this.autofocusKey = autofocusKey;
        this.aeLockKey = aeLockKey;
    }

    @Override
    protected void init() {
        leftPanel = 6;
        rightPanel = Math.max(leftPanel + PANEL_WIDTH + 6, width - PANEL_WIDTH - 6);
        top = Math.max(4, (height - PANEL_HEIGHT) / 2);
        int leftRow = top + 22;
        int rightRow = top + 22;

        addRenderableWidget(CycleButton.builder((CameraMode value) -> Component.literal(value.label()), camera.settings().mode())
                .withValues(List.of(CameraMode.values()))
                .create(leftPanel + 8, leftRow, SLIDER_WIDTH, 18, Component.translatable("tobyscamera.camera.mode"),
                        (button, value) -> camera.setMode(value)));
        leftRow += ROW_HEIGHT;
        addRenderableWidget(CycleButton.booleanBuilder(toggleLabel(true), toggleLabel(false), camera.settings().realModeEnabled())
                .create(leftPanel + 8, leftRow, SLIDER_WIDTH, 18, Component.translatable("tobyscamera.camera.real_mode"),
                        (button, value) -> camera.setRealMode(value)));
        leftRow += ROW_HEIGHT;
        addRenderableWidget(CycleButton.builder((SensorFormat value) -> Component.literal(value.displayName()),
                        camera.settings().sensorFormat())
                .withValues(List.of(SensorFormat.values()))
                .create(leftPanel + 8, leftRow, SLIDER_WIDTH, 18, Component.translatable("tobyscamera.camera.sensor"),
                        (button, value) -> camera.setSensorFormat(value)));
        leftRow += ROW_HEIGHT;
        addSlider(new ApertureSlider(leftPanel + 8, leftRow));
        leftRow += ROW_HEIGHT;
        addSlider(new ShutterSlider(leftPanel + 8, leftRow));
        leftRow += ROW_HEIGHT;
        addSlider(new IsoSlider(leftPanel + 8, leftRow));
        leftRow += ROW_HEIGHT;
        addRenderableWidget(CycleButton.booleanBuilder(toggleLabel(true), toggleLabel(false), camera.settings().autoIso())
                .create(leftPanel + 8, leftRow, SLIDER_WIDTH, 18, Component.translatable("tobyscamera.camera.auto_iso"),
                        (button, value) -> camera.toggleAutoIso()));
        leftRow += ROW_HEIGHT;
        addRenderableWidget(CycleButton.booleanBuilder(toggleLabel(true), toggleLabel(false), camera.settings().aeLock())
                .create(leftPanel + 8, leftRow, SLIDER_WIDTH, 18,
                        Component.translatable("tobyscamera.camera.ae_lock", aeLockKey.getTranslatedKeyMessage()),
                        (button, value) -> camera.toggleAeLock()));
        leftRow += ROW_HEIGHT;
        addRenderableWidget(CycleButton.booleanBuilder(toggleLabel(true), toggleLabel(false), camera.settings().saveLocal())
                .create(leftPanel + 8, leftRow, SLIDER_WIDTH, 18, Component.translatable("tobyscamera.camera.save_local"),
                        (button, value) -> camera.setSaveLocal(value)));
        leftRow += ROW_HEIGHT;
        addRenderableWidget(CycleButton.booleanBuilder(toggleLabel(true), toggleLabel(false), camera.flashEnabled())
                .create(leftPanel + 8, leftRow, SLIDER_WIDTH, 18, Component.translatable("tobyscamera.camera.flash"),
                        (button, value) -> camera.setFlash(value)));
        leftRow += ROW_HEIGHT;
        addSlider(new FlashStrengthSlider(leftPanel + 8, leftRow));
        leftRow += ROW_HEIGHT;
        if (camera.canOpenIrisScreen()) {
            addRenderableWidget(Button.builder(Component.translatable("tobyscamera.camera.open_iris"), button -> {
                Object screen = camera.openIrisScreen(null);
                if (screen instanceof Screen irisScreen) Minecraft.getInstance().gui.setScreen(irisScreen);
            }).bounds(leftPanel + 8, leftRow, SLIDER_WIDTH, 18).build());
        }

        addSlider(new FocalSlider(rightPanel + 8, rightRow));
        rightRow += ROW_HEIGHT;
        addSlider(new FocusSlider(rightPanel + 8, rightRow));
        rightRow += ROW_HEIGHT;
        addRenderableWidget(Button.builder(Component.translatable("tobyscamera.camera.af", autofocusKey.getTranslatedKeyMessage()),
                        button -> camera.triggerAutoFocus(Minecraft.getInstance()))
                .bounds(rightPanel + 8, rightRow, SLIDER_WIDTH, 18).build());
        rightRow += ROW_HEIGHT;
        addRenderableWidget(CycleButton.booleanBuilder(toggleLabel(true), toggleLabel(false), camera.settings().focusAuto())
                .create(rightPanel + 8, rightRow, SLIDER_WIDTH, 18, Component.translatable("tobyscamera.camera.focus_auto"),
                        (button, value) -> camera.setFocusAuto(value)));
        rightRow += ROW_HEIGHT;
        addSlider(new EvSlider(rightPanel + 8, rightRow));
        rightRow += ROW_HEIGHT;
        addSlider(new WhiteBalanceSlider(rightPanel + 8, rightRow));
        rightRow += ROW_HEIGHT;
        addSlider(new GrainSlider(rightPanel + 8, rightRow));
        rightRow += ROW_HEIGHT;
        addSlider(new VignetteSlider(rightPanel + 8, rightRow));
        rightRow += ROW_HEIGHT;
        addRenderableWidget(Button.builder(Component.translatable("tobyscamera.viewfinder.controls.done"), button -> onClose())
                .bounds(rightPanel + 8, rightRow, SLIDER_WIDTH, 18).build());
    }

    private void addSlider(CameraSlider slider) {
        sliders.add(slider);
        addRenderableWidget(slider);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        for (CameraSlider slider : sliders) slider.refresh();
        graphics.fill(leftPanel, top, leftPanel + PANEL_WIDTH, top + PANEL_HEIGHT, 0x8C101010);
        graphics.fill(rightPanel, top, rightPanel + PANEL_WIDTH, top + PANEL_HEIGHT, 0x8C101010);
        graphics.outline(leftPanel, top, PANEL_WIDTH, PANEL_HEIGHT, 0xB0FFFFFF);
        graphics.outline(rightPanel, top, PANEL_WIDTH, PANEL_HEIGHT, 0xB0FFFFFF);
        graphics.text(font, title, leftPanel + 8, top + 7, 0xFFFFFFFF, true);
        graphics.text(font, camera.statusComponent(), rightPanel + 8,
                top + PANEL_HEIGHT - 38, 0xFFB8D8E4, true);
        graphics.text(font, Component.literal(camera.effective().settingsLabel()), rightPanel + 8,
                top + PANEL_HEIGHT - 26, 0xE8F5FFF4, true);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (toggleKey.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static Component toggleLabel(boolean on) {
        return Component.translatable(on ? "options.on" : "options.off");
    }

    private static float fraction(int index, int count) {
        return count <= 1 ? 0.0f : index / (float) (count - 1);
    }

    private static int indexOf(double fraction, int count) {
        return Math.clamp((int) Math.round(fraction * (count - 1)), 0, count - 1);
    }

    private abstract class CameraSlider extends AbstractSliderButton {
        CameraSlider(int x, int y) {
            super(x, y, SLIDER_WIDTH, 18, Component.empty(), 0.0);
        }

        abstract void refresh();
    }

    private final class ApertureSlider extends CameraSlider {
        ApertureSlider(int x, int y) {
            super(x, y);
            refresh();
        }

        private boolean auto() {
            return camera.settings().mode() == CameraMode.S || camera.settings().mode() == CameraMode.P;
        }

        @Override
        void refresh() {
            active = !auto();
            if (isFocused()) return;
            float aperture = auto() ? camera.effective().aperture() : camera.settings().aperture();
            value = fraction(CameraLadders.nearestLog(CameraLadders.APERTURES, aperture), CameraLadders.APERTURES.length);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            int index = indexOf(value, CameraLadders.APERTURES.length);
            setMessage(Component.literal((auto() ? "AUTO " : "") + CameraLadders.APERTURE_LABELS[index]));
        }

        @Override
        protected void applyValue() {
            if (!auto()) camera.setAperture(CameraLadders.APERTURES[indexOf(value, CameraLadders.APERTURES.length)]);
        }
    }

    private final class ShutterSlider extends CameraSlider {
        ShutterSlider(int x, int y) {
            super(x, y);
            refresh();
        }

        private boolean auto() {
            return camera.settings().mode() == CameraMode.A || camera.settings().mode() == CameraMode.P;
        }

        @Override
        void refresh() {
            active = !auto();
            if (isFocused()) return;
            float shutter = auto() ? camera.effective().shutterSeconds() : camera.settings().shutterSeconds();
            value = fraction(CameraLadders.nearestLog(CameraLadders.SHUTTERS, shutter), CameraLadders.SHUTTERS.length);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            int index = indexOf(value, CameraLadders.SHUTTERS.length);
            setMessage(Component.literal((auto() ? "AUTO " : "") + CameraLadders.SHUTTER_LABELS[index]));
        }

        @Override
        protected void applyValue() {
            if (!auto()) camera.setShutter(CameraLadders.SHUTTERS[indexOf(value, CameraLadders.SHUTTERS.length)]);
        }
    }

    private final class IsoSlider extends CameraSlider {
        IsoSlider(int x, int y) {
            super(x, y);
            refresh();
        }

        private boolean auto() {
            return camera.settings().autoIso();
        }

        @Override
        void refresh() {
            active = !auto();
            if (isFocused()) return;
            float iso = auto() ? camera.effective().iso() : camera.settings().iso();
            value = fraction(CameraLadders.nearestLog(CameraLadders.ISOS, iso), CameraLadders.ISOS.length);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            int index = indexOf(value, CameraLadders.ISOS.length);
            setMessage(Component.literal((auto() ? "AUTO ISO " : "ISO ") + (int) CameraLadders.ISOS[index]));
        }

        @Override
        protected void applyValue() {
            if (!auto()) camera.setIso(CameraLadders.ISOS[indexOf(value, CameraLadders.ISOS.length)]);
        }
    }

    private final class EvSlider extends CameraSlider {
        EvSlider(int x, int y) {
            super(x, y);
            refresh();
        }

        @Override
        void refresh() {
            if (isFocused()) return;
            value = fraction(evIndex(camera.settings().evComp()), 19);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            int index = indexOf(value, 19);
            setMessage(Component.translatable("tobyscamera.camera.ev_comp", CameraLadders.evLabel((index - 9) / 3.0f)));
        }

        @Override
        protected void applyValue() {
            camera.setEvComp((indexOf(value, 19) - 9) / 3.0f);
        }
    }

    private static int evIndex(float ev) {
        return Math.clamp((int) Math.round(ev * 3.0f) + 9, 0, 18);
    }

    private final class FocalSlider extends CameraSlider {
        FocalSlider(int x, int y) {
            super(x, y);
            refresh();
        }

        @Override
        void refresh() {
            if (isFocused()) return;
            value = (camera.settings().focalLengthMm() - CameraLadders.MIN_FOCAL)
                    / (CameraLadders.MAX_FOCAL - CameraLadders.MIN_FOCAL);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable("tobyscamera.camera.focal",
                    CameraLadders.focalLabel(CameraLadders.MIN_FOCAL + (float) value
                            * (CameraLadders.MAX_FOCAL - CameraLadders.MIN_FOCAL))));
        }

        @Override
        protected void applyValue() {
            camera.setFocalLength(CameraLadders.MIN_FOCAL + (float) value
                    * (CameraLadders.MAX_FOCAL - CameraLadders.MIN_FOCAL));
        }
    }

    private final class FocusSlider extends CameraSlider {
        FocusSlider(int x, int y) {
            super(x, y);
            refresh();
        }

        @Override
        void refresh() {
            if (isFocused()) return;
            value = focusFraction(camera.settings().focusDistanceM());
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable("tobyscamera.camera.focus", CameraLadders.focusLabel(focusDistance(value))));
        }

        @Override
        protected void applyValue() {
            camera.setFocus(focusDistance(value));
        }
    }

    private static float focusFraction(float distance) {
        if (distance >= CameraLadders.INFINITY_FOCUS * 0.5f) return 1.0f;
        return (float) (Math.log(distance / CameraLadders.MIN_FOCUS) / Math.log(2000.0));
    }

    private static float focusDistance(double fraction) {
        if (fraction >= 0.98) return CameraLadders.INFINITY_FOCUS;
        return CameraLadders.MIN_FOCUS * (float) Math.pow(2000.0, fraction);
    }

    private final class WhiteBalanceSlider extends CameraSlider {
        WhiteBalanceSlider(int x, int y) {
            super(x, y);
            refresh();
        }

        @Override
        void refresh() {
            if (isFocused()) return;
            value = (camera.settings().whiteBalanceK() - CameraLadders.MIN_WHITE_BALANCE)
                    / (CameraLadders.MAX_WHITE_BALANCE - CameraLadders.MIN_WHITE_BALANCE);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable("tobyscamera.camera.white_balance",
                    CameraLadders.whiteBalanceLabel(CameraLadders.MIN_WHITE_BALANCE + (float) value
                            * (CameraLadders.MAX_WHITE_BALANCE - CameraLadders.MIN_WHITE_BALANCE))));
        }

        @Override
        protected void applyValue() {
            camera.setWhiteBalance(CameraLadders.MIN_WHITE_BALANCE + (float) value
                    * (CameraLadders.MAX_WHITE_BALANCE - CameraLadders.MIN_WHITE_BALANCE));
        }
    }

    private final class GrainSlider extends CameraSlider {
        GrainSlider(int x, int y) {
            super(x, y);
            refresh();
        }

        @Override
        void refresh() {
            if (isFocused()) return;
            value = camera.settings().grain();
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable("tobyscamera.camera.grain",
                    String.format(Locale.ROOT, "%.0f%%", value * 100)));
        }

        @Override
        protected void applyValue() {
            camera.setGrain((float) value);
        }
    }

    private final class VignetteSlider extends CameraSlider {
        VignetteSlider(int x, int y) {
            super(x, y);
            refresh();
        }

        @Override
        void refresh() {
            if (isFocused()) return;
            value = camera.settings().vignette();
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable("tobyscamera.camera.vignette",
                    String.format(Locale.ROOT, "%.0f%%", value * 100)));
        }

        @Override
        protected void applyValue() {
            camera.setVignette((float) value);
        }
    }

    private final class FlashStrengthSlider extends CameraSlider {
        FlashStrengthSlider(int x, int y) {
            super(x, y);
            refresh();
        }

        @Override
        void refresh() {
            if (isFocused()) return;
            value = camera.settings().flashStrength() / 4.0;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable("tobyscamera.camera.flash_strength",
                    String.format(Locale.ROOT, "%.2f", value * 4.0)));
        }

        @Override
        protected void applyValue() {
            camera.setFlashStrength((float) (value * 4.0));
        }
    }
}
