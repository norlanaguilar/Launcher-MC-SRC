package com.pendejos.progresion;

import com.pendejos.progresion.ui.ProgresionPanelScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public class ProgresionClientEvents {

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ProgresionState.resetClientState();
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        if (!ProgresionState.isClientEnforcing()) return;

        if (BlockedRegistry.isCraftingBlocked(event.getItemStack(), true)) {
            event.getToolTip().add(Component.literal("§c✖ Crafteo deshabilitado por ahora"));
        }
        if (BlockedRegistry.isUseBlocked(event.getItemStack(), true)) {
            event.getToolTip().add(Component.literal("§c✖ Este item no está habilitado"));
        }
    }

    public static void onLocksSynced() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ProgresionPanelScreen panel) {
            panel.refreshButtons();
        }
    }
}
