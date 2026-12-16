package com.pendejos.progresion;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.pendejos.progresion.net.ProgresionNetwork;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;

public class ProgresionCommand {
    private static final List<String> TARGETS;

    static {
        List<String> list = new ArrayList<>(List.of(
                "diamond", "netherite", "create", "alexscaves", "sweetcalamity", "compoundv", "nether", "end", "all"
        ));
        list.addAll(BlockedRegistry.ALL_CRAFT_BLOCKED_IDS);
        list.addAll(BlockedRegistry.ALL_USE_BLOCKED_IDS);
        TARGETS = List.copyOf(list);
    }

    private static boolean canManage(CommandSourceStack src) {
        if (src.hasPermission(2)) return true;
        if (src.getEntity() instanceof ServerPlayer sp) {
            return ProgresionState.isAdmin(sp);
        }
        return false;
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("progresion")
                        .then(Commands.literal("status").executes(ctx -> showStatus(ctx.getSource())))
                        .then(Commands.literal("unlock")
                                .requires(ProgresionCommand::canManage)
                                .then(Commands.argument("objetivo", StringArgumentType.greedyString())
                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(TARGETS, builder))
                                        .executes(ctx -> setTarget(ctx.getSource(), StringArgumentType.getString(ctx, "objetivo"), true))))
                        .then(Commands.literal("lock")
                                .requires(ProgresionCommand::canManage)
                                .then(Commands.argument("objetivo", StringArgumentType.greedyString())
                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(TARGETS, builder))
                                        .executes(ctx -> setTarget(ctx.getSource(), StringArgumentType.getString(ctx, "objetivo"), false))))
        );
    }

    private static int showStatus(CommandSourceStack src) {
        if (!ProgresionState.isServerEnforcing()) {
            src.sendSuccess(() -> Component.literal("§a[Progresion] En un solo jugador todo está desbloqueado."), false);
            return 1;
        }
        int total = BlockedRegistry.DIMENSION_ENTRIES.size()
                + BlockedRegistry.ALL_CRAFT_BLOCKED_IDS.size()
                + BlockedRegistry.ALL_USE_BLOCKED_IDS.size();
        int unlocked = ProgresionState.getServerUnlockedSnapshot().size();
        src.sendSuccess(() -> Component.literal(
                "§6[Progresion]§r Desbloqueados: §a" + unlocked + "§r / §f" + total +
                        " §7(Nether: " + (!ProgresionState.isEntryBlocked(ProgresionState.DIM_NETHER, false) ? "§aON" : "§cOFF") +
                        "§7 | End: " + (!ProgresionState.isEntryBlocked(ProgresionState.DIM_END, false) ? "§aON" : "§cOFF") + "§7)"
        ), false);
        return 1;
    }

    private static int setTarget(CommandSourceStack src, String target, boolean unlock) {
        if (!ProgresionState.isServerEnforcing()) {
            src.sendSuccess(() -> Component.literal("§7[Progresion] Solo aplica en el servidor multijugador."), false);
            return 0;
        }
        List<String> ids = resolveTargets(target.trim());
        if (ids.isEmpty()) {
            src.sendFailure(Component.literal("§cObjetivo desconocido: " + target));
            return 0;
        }
        ProgresionState.setServerUnlocked(ids, unlock);
        ProgresionNetwork.syncToAll();
        String verb = unlock ? "§adesbloqueado" : "§cbloqueado";
        src.sendSuccess(() -> Component.literal("§6[Progresion]§r " + target + " (" + ids.size() + ") -> " + verb + "§r."), true);
        return 1;
    }

    private static List<String> resolveTargets(String t) {
        String low = t.toLowerCase();
        return switch (low) {
            case "diamond" -> BlockedRegistry.DIAMOND_ITEMS;
            case "netherite" -> BlockedRegistry.NETHERITE_ITEMS;
            case "create" -> BlockedRegistry.CREATE_OP_ITEMS;
            case "alexscaves" -> BlockedRegistry.ALEXSCAVES_CRAFT_ITEMS;
            case "sweetcalamity" -> BlockedRegistry.SWEETCALAMITY_CRAFT_ITEMS;
            case "compoundv" -> BlockedRegistry.COMPOUNDV_USE_ITEMS;
            case "nether" -> List.of(ProgresionState.DIM_NETHER);
            case "end" -> List.of(ProgresionState.DIM_END);
            case "all" -> {
                List<String> all = new ArrayList<>();
                all.addAll(BlockedRegistry.DIMENSION_ENTRIES);
                all.addAll(BlockedRegistry.ALL_CRAFT_BLOCKED_IDS);
                all.addAll(BlockedRegistry.ALL_USE_BLOCKED_IDS);
                yield all;
            }
            default -> {
                if (BlockedRegistry.ALL_CRAFT_BLOCKED_IDS.contains(low)
                        || BlockedRegistry.ALL_USE_BLOCKED_IDS.contains(low)
                        || BlockedRegistry.DIMENSION_ENTRIES.contains(low)) {
                    yield List.of(low);
                }
                yield List.of();
            }
        };
    }
}
