package com.pendejos.progresion.ui;

import com.mojang.blaze3d.platform.InputConstants;
import com.pendejos.progresion.ProgresionState;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.lwjgl.glfw.GLFW;

public class ProgresionKeybinds {
    public static final KeyMapping OPEN_PANEL = new KeyMapping(
            "key.progresion.open_panel",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_F10,
            "key.categories.progresion"
    );

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(OPEN_PANEL);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        while (OPEN_PANEL.consumeClick()) {
            if (!ProgresionState.isAdmin(mc.player)) {
                continue;
            }
            if (!ProgresionState.isClientEnforcing()) {
                mc.player.displayClientMessage(
                        Component.literal("§7[Progresion] En un solo jugador todo está desbloqueado."),
                        true
                );
                continue;
            }
            if (mc.screen == null) {
                mc.setScreen(new ProgresionPanelScreen());
            }
        }
    }
}
