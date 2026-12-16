package com.pendejos.progresion;

import com.pendejos.progresion.net.ProgresionNetwork;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ProgresionEvents {
    private static final Map<UUID, Long> LAST_MESSAGE_TIME = new ConcurrentHashMap<>();

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        if (event.getServer().isDedicatedServer()) {
            ProgresionState.loadFromDisk();
            ProgresionMod.LOGGER.info("[Progresion] Servidor dedicado detectado: bloqueos activos ({} desbloqueados).",
                    ProgresionState.getServerUnlockedSnapshot().size());
        } else {
            ProgresionMod.LOGGER.info("[Progresion] Un solo jugador detectado: bloqueos desactivados.");
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            ProgresionNetwork.syncToPlayer(sp);
        }
    }

    public static void showScreenMessage(Player player, String title, String subtitle) {
        if (player == null) return;
        long now = System.currentTimeMillis();
        Long last = LAST_MESSAGE_TIME.get(player.getUUID());
        if (last != null && (now - last) < 1500L) {
            return;
        }
        LAST_MESSAGE_TIME.put(player.getUUID(), now);

        if (player instanceof ServerPlayer sp) {
            sp.connection.send(new ClientboundSetTitlesAnimationPacket(5, 45, 10));
            sp.connection.send(new ClientboundSetTitleTextPacket(Component.literal(title)));
            sp.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(subtitle)));
            sp.displayClientMessage(Component.literal(subtitle), true);
        } else {
            player.displayClientMessage(Component.literal(subtitle), true);
        }
    }

    private static boolean checkUseBlocked(Player player, ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty()) return false;
        if (BlockedRegistry.isUseBlocked(stack, player.level().isClientSide())) {
            showScreenMessage(player, "§c§lITEM BLOQUEADO", "§eEste item no está habilitado");
            return true;
        }
        return false;
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (checkUseBlocked(event.getEntity(), event.getItemStack())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (checkUseBlocked(event.getEntity(), event.getItemStack())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (checkUseBlocked(event.getEntity(), event.getItemStack())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    @SubscribeEvent
    public static void onUseItemStart(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof Player player) {
            if (checkUseBlocked(player, event.getItem())) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onDimensionTravel(EntityTravelToDimensionEvent event) {
        if (!ProgresionState.isServerEnforcing()) return;

        boolean blockedNether = event.getDimension().equals(Level.NETHER)
                && ProgresionState.isEntryBlocked(ProgresionState.DIM_NETHER, false);
        boolean blockedEnd = event.getDimension().equals(Level.END)
                && ProgresionState.isEntryBlocked(ProgresionState.DIM_END, false);
        if (!blockedNether && !blockedEnd) return;

        event.setCanceled(true);
        if (event.getEntity() instanceof ServerPlayer sp) {
            showScreenMessage(sp, "§c§lACCESO BLOQUEADO", "§eTodavia no es hora de explorar esas tierras");
        }
    }
}
