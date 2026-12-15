package com.pendejos.recuerdos.ui;

import com.pendejos.recuerdos.capture.AudioCaptureManager;
import com.pendejos.recuerdos.capture.PhotoCapture;
import com.pendejos.recuerdos.capture.VideoRecorder;
import com.pendejos.recuerdos.config.RecuerdosConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class CaptureMenuScreen extends Screen {
    private final List<String> availableMics = new ArrayList<>();
    private int selectedMicIndex = 0;
    private Button micButton;

    public CaptureMenuScreen() {
        super(Component.literal("Recuerdos - Capturar"));
        availableMics.add(""); // empty = system default
        availableMics.addAll(AudioCaptureManager.listAvailableMicrophones());

        String saved = RecuerdosConfig.MICROPHONE_NAME.get();
        for (int i = 0; i < availableMics.size(); i++) {
            if (availableMics.get(i).equalsIgnoreCase(saved)) {
                selectedMicIndex = i;
                break;
            }
        }
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int centerY = this.height / 2;

        int btnW = 220;
        int btnH = 24;

        this.addRenderableWidget(Button.builder(Component.literal("Tomar Foto (Captura)"), btn -> {
            this.onClose();
            PhotoCapture.requestCapture();
        }).bounds(centerX - btnW / 2, centerY - 36, btnW, btnH).build());

        int sec = RecuerdosConfig.VIDEO_DURATION_SECONDS.get();
        this.addRenderableWidget(Button.builder(Component.literal("Grabar Video (" + sec + "s con audio)"), btn -> {
            if (this.minecraft != null) {
                this.onClose();
                VideoRecorder.requestStart(this.minecraft);
            }
        }).bounds(centerX - btnW / 2, centerY - 6, btnW, btnH).build());

        micButton = this.addRenderableWidget(Button.builder(getMicButtonLabel(), btn -> {
            selectedMicIndex = (selectedMicIndex + 1) % availableMics.size();
            RecuerdosConfig.MICROPHONE_NAME.set(availableMics.get(selectedMicIndex));
            RecuerdosConfig.SPEC.save();
            btn.setMessage(getMicButtonLabel());
        }).bounds(centerX - btnW / 2, centerY + 24, btnW, btnH).build());

        this.addRenderableWidget(Button.builder(Component.literal("Cancelar"), btn -> this.onClose())
                .bounds(centerX - 60, centerY + 60, 120, 20).build());
    }

    private Component getMicButtonLabel() {
        String mic = availableMics.get(selectedMicIndex);
        if (mic.isBlank()) {
            return Component.literal("Micrófono: Predeterminado");
        }
        String shortName = mic.length() > 22 ? mic.substring(0, 19) + "..." : mic;
        return Component.literal("Micrófono: " + shortName);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(guiGraphics);

        int boxW = 260;
        int boxH = 166;
        int x = this.width / 2 - boxW / 2;
        int y = this.height / 2 - boxH / 2 + 8;

        guiGraphics.fill(x, y, x + boxW, y + boxH, 0xDD12141C);
        guiGraphics.renderOutline(x, y, boxW, boxH, 0xFF4CC9F0);

        guiGraphics.drawCenteredString(this.font, "§b§lRECUERDOS", this.width / 2, y + 12, 0xFFFFFFFF);
        guiGraphics.drawCenteredString(this.font, "§7Elige qué momento quieres guardar", this.width / 2, y + 25, 0xFFAAAAAA);

        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
