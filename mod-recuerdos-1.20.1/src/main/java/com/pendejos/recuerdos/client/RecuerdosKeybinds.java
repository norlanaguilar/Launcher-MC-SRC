package com.pendejos.recuerdos.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.pendejos.recuerdos.capture.PhotoCapture;
import com.pendejos.recuerdos.capture.VideoRecorder;
import com.pendejos.recuerdos.ui.CaptureMenuScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.lwjgl.glfw.GLFW;

public class RecuerdosKeybinds {
    public static final KeyMapping OPEN_CAPTURE_MENU = new KeyMapping(
            "key.recuerdos.open_menu",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_F8,
            "key.categories.recuerdos"
    );

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(OPEN_CAPTURE_MENU);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        while (OPEN_CAPTURE_MENU.consumeClick()) {
            if (VideoRecorder.isRecording()) {
                VideoRecorder.stopRecording(false);
            } else if (mc.screen == null) {
                if (mc.isLocalServer() || mc.getCurrentServer() == null) {
                    mc.player.displayClientMessage(
                            Component.literal("§c[Recuerdos] Solo disponible conectado al servidor multijugador."),
                            true
                    );
                    continue;
                }
                mc.setScreen(new CaptureMenuScreen());
            }
        }
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        PhotoCapture.onRenderTick(mc);
        VideoRecorder.onRenderTick(mc);
    }
}
