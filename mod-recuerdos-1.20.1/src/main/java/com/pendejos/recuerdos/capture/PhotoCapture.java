package com.pendejos.recuerdos.capture;

import com.mojang.blaze3d.platform.NativeImage;
import com.pendejos.recuerdos.RecuerdosMod;
import com.pendejos.recuerdos.ui.PostPreviewScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;

public class PhotoCapture {
    private static int pendingDelayTicks = -1;

    public static void requestCapture() {
        pendingDelayTicks = 2;
    }

    public static void onRenderTick(Minecraft mc) {
        if (pendingDelayTicks < 0) return;
        if (pendingDelayTicks > 0) {
            pendingDelayTicks--;
            return;
        }
        pendingDelayTicks = -1;

        try {
            NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget());
            File pendingDir = new File(mc.gameDirectory, "recuerdos/pending");
            if (!pendingDir.exists()) pendingDir.mkdirs();

            String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss").format(new Date());
            File outFile = new File(pendingDir, "foto_" + stamp + ".png");

            Thread ioThread = new Thread(() -> {
                try {
                    image.writeToFile(outFile);
                    image.close();
                    mc.execute(() -> mc.setScreen(new PostPreviewScreen(outFile, PostPreviewScreen.MediaType.PHOTO, outFile)));
                } catch (Exception e) {
                    RecuerdosMod.LOGGER.error("Error guardando foto de Recuerdos", e);
                    image.close();
                    mc.execute(() -> {
                        if (mc.player != null) {
                            mc.player.displayClientMessage(Component.literal("§c[Recuerdos] Error al guardar la foto: " + e.getMessage()), false);
                        }
                    });
                }
            }, "Recuerdos-PhotoSave");
            ioThread.setDaemon(true);
            ioThread.start();
        } catch (Exception e) {
            RecuerdosMod.LOGGER.error("Error capturando foto", e);
        }
    }
}
