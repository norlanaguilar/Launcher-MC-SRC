package com.pendejos.imprytfix;

import com.mojang.logging.LogUtils;
import com.pendejos.imprytfix.loader.YtDlpMusicLoader;
import dev.felnull.imp.client.music.loader.IMPMusicLoaders;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(ImprYtFixMod.MOD_ID)
public class ImprYtFixMod {
    public static final String MOD_ID = "impr_ytfix";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ImprYtFixMod() {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
            modEventBus.addListener(this::onClientSetup);
        });
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            if (ModList.get().isLoaded("iammusicplayer")) {
                IMPMusicLoaders.register(YtDlpMusicLoader::new);
                LOGGER.info("[IMPR-YtFix] Registered YtDlpMusicLoader (priority 10) for IamMusicPlayer Renewed");
            } else {
                LOGGER.warn("[IMPR-YtFix] iammusicplayer not loaded; skipping registration");
            }
        });
    }
}
