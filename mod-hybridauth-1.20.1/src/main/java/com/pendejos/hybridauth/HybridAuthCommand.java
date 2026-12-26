package com.pendejos.hybridauth;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.List;

public class HybridAuthCommand {
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("hybrid")
                .requires(src -> src.hasPermission(3))
                .then(Commands.literal("list")
                        .executes(ctx -> {
                            List<String> players = HybridAuthConfig.getPremiumPlayers();
                            String listStr = players.isEmpty() ? "(ninguno)" : String.join(", ", players);
                            ctx.getSource().sendSuccess(
                                    () -> Component.literal("[HybridAuth] Premium (" + players.size() + "): " + listStr),
                                    false
                            );
                            return players.size();
                        }))
                .then(Commands.literal("add")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .executes(ctx -> {
                                    String player = StringArgumentType.getString(ctx, "player");
                                    if (HybridAuthConfig.addPremium(player)) {
                                        ctx.getSource().sendSuccess(
                                                () -> Component.literal("[HybridAuth] Agregado como premium: " + player),
                                                true
                                        );
                                        return 1;
                                    } else {
                                        ctx.getSource().sendFailure(
                                                Component.literal("[HybridAuth] Ese jugador ya esta en la lista premium: " + player)
                                        );
                                        return 0;
                                    }
                                })))
                .then(Commands.literal("remove")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .executes(ctx -> {
                                    String player = StringArgumentType.getString(ctx, "player");
                                    if (HybridAuthConfig.removePremium(player)) {
                                        ctx.getSource().sendSuccess(
                                                () -> Component.literal("[HybridAuth] Eliminado de premium: " + player),
                                                true
                                        );
                                        return 1;
                                    } else {
                                        ctx.getSource().sendFailure(
                                                Component.literal("[HybridAuth] No se encontro en la lista premium: " + player)
                                        );
                                        return 0;
                                    }
                                })))
                .then(Commands.literal("reload")
                        .executes(ctx -> {
                            HybridAuthConfig.load();
                            List<String> players = HybridAuthConfig.getPremiumPlayers();
                            ctx.getSource().sendSuccess(
                                    () -> Component.literal("[HybridAuth] Config recargada. Premium (" + players.size() + "): " + String.join(", ", players)),
                                    true
                            );
                            return players.size();
                        }))
        );
    }
}
