package com.pendejos.turboshaders.mixin;

import com.pendejos.turboshaders.compat.OculusBridge;
import com.pendejos.turboshaders.config.TurboConfig;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public class LevelRendererMixin {

    @Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true)
    private void turboshaders$skipWeatherInShadowPass(
            LightTexture lightTexture, float partialTick, double camX, double camY, double camZ, CallbackInfo ci) {
        if (TurboConfig.ENABLED.get() && OculusBridge.isShadowPass()) {
            ci.cancel();
        }
    }
}
