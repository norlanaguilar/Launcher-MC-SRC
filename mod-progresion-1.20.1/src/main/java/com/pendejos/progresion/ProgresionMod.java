package com.pendejos.progresion;

import com.mojang.logging.LogUtils;
import com.pendejos.progresion.config.ProgresionConfig;
import com.pendejos.progresion.net.ProgresionNetwork;
import com.pendejos.progresion.ui.ProgresionKeybinds;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(ProgresionMod.MOD_ID)
public class ProgresionMod {
    public static final String MOD_ID = "progresion";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ProgresionMod() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, ProgresionConfig.SPEC);
        ProgresionNetwork.register();
        MinecraftForge.EVENT_BUS.register(ProgresionEvents.class);
        MinecraftForge.EVENT_BUS.register(ProgresionCommand.class);

        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
            modBus.addListener(ProgresionKeybinds::register);
            MinecraftForge.EVENT_BUS.register(ProgresionClientEvents.class);
            MinecraftForge.EVENT_BUS.register(ProgresionKeybinds.class);
        });
    }
}
