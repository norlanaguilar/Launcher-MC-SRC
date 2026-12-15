package com.pendejos.recuerdos;

import com.mojang.logging.LogUtils;
import com.pendejos.recuerdos.client.RecuerdosKeybinds;
import com.pendejos.recuerdos.config.RecuerdosConfig;
import com.pendejos.recuerdos.ui.CaptureHudOverlay;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(RecuerdosMod.MOD_ID)
public class RecuerdosMod {
    public static final String MOD_ID = "recuerdos";
    public static final Logger LOGGER = LogUtils.getLogger();

    public RecuerdosMod() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, RecuerdosConfig.SPEC);

        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
            modEventBus.addListener(this::onRegisterKeyMappings);
            modEventBus.addListener(this::onRegisterGuiOverlays);
            MinecraftForge.EVENT_BUS.register(RecuerdosKeybinds.class);
        });
    }

    private void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        RecuerdosKeybinds.register(event);
    }

    private void onRegisterGuiOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("recuerdos_recording_hud", CaptureHudOverlay.OVERLAY);
    }
}
