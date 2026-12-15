package com.pendejos.recuerdos.ui;

import com.pendejos.recuerdos.capture.VideoRecorder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

import java.util.Locale;

public class CaptureHudOverlay {
    public static final IGuiOverlay OVERLAY = (gui, guiGraphics, partialTick, screenWidth, screenHeight) -> {
        if (!VideoRecorder.isRecording()) return;

        Minecraft mc = Minecraft.getInstance();
        float elapsed = VideoRecorder.getElapsedSeconds();
        int maxSec = Math.max(1, VideoRecorder.getMaxDurationSeconds());
        float progress = Math.min(1.0f, elapsed / maxSec);

        String timeText = String.format(Locale.US, "REC  %.1fs / %ds", elapsed, maxSec);
        int textWidth = mc.font.width(timeText);
        int boxW = textWidth + 32;
        int boxH = 26;
        int x = screenWidth - boxW - 14;
        int y = 14;

        // Background pill
        guiGraphics.fill(x, y, x + boxW, y + boxH, 0xCC11131A);
        guiGraphics.renderOutline(x, y, boxW, boxH, 0xFFE53935);

        // Pulsing red dot
        boolean pulse = ((System.currentTimeMillis() / 350) % 2) == 0;
        int dotColor = pulse ? 0xFFFF3B30 : 0xFF991B1B;
        guiGraphics.fill(x + 9, y + 7, x + 17, y + 15, dotColor);

        // Text
        guiGraphics.drawString(mc.font, timeText, x + 23, y + 7, 0xFFFFFFFF, false);

        // Progress bar at bottom of pill
        int barW = (int) ((boxW - 4) * progress);
        guiGraphics.fill(x + 2, y + boxH - 4, x + boxW - 2, y + boxH - 2, 0x44FFFFFF);
        guiGraphics.fill(x + 2, y + boxH - 4, x + 2 + barW, y + boxH - 2, 0xFFFF3B30);
    };
}
