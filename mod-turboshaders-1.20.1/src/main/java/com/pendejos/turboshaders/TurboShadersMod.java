package com.pendejos.turboshaders;

import com.pendejos.turboshaders.client.TurboKeybinds;
import com.pendejos.turboshaders.config.TurboConfig;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(TurboShadersMod.MOD_ID)
public class TurboShadersMod {
    public static final String MOD_ID = "turboshaders";

    public TurboShadersMod() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, TurboConfig.SPEC);

        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
            modEventBus.addListener(this::onRegisterKeys);
            MinecraftForge.EVENT_BUS.register(TurboKeybinds.class);
        });
    }

    private void onRegisterKeys(RegisterKeyMappingsEvent event) {
        TurboKeybinds.register(event);
    }
}
