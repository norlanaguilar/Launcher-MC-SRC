package com.pendejos.hybridauth;

import com.mojang.logging.LogUtils;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkConstants;
import org.slf4j.Logger;

import java.util.List;

@Mod(HybridAuthMod.MOD_ID)
public class HybridAuthMod {
    public static final String MOD_ID = "hybridauth";
    public static final Logger LOGGER = LogUtils.getLogger();

    public HybridAuthMod() {
        ModLoadingContext.get().registerExtensionPoint(
                IExtensionPoint.DisplayTest.class,
                () -> new IExtensionPoint.DisplayTest(
                        () -> NetworkConstants.IGNORESERVERONLY,
                        (remote, isServer) -> true
                )
        );
        HybridAuthConfig.load();
        MinecraftForge.EVENT_BUS.register(HybridAuthCommand.class);
        List<String> players = HybridAuthConfig.getPremiumPlayers();
        LOGGER.info("[HybridAuth] Loaded with {} premium players: {}", players.size(), String.join(", ", players));
    }
}
