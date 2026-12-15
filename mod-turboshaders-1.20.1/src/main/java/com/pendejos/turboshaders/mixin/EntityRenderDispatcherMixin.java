package com.pendejos.turboshaders.mixin;

import com.pendejos.turboshaders.compat.OculusBridge;
import com.pendejos.turboshaders.config.TurboConfig;
import com.pendejos.turboshaders.util.TurboStats;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherMixin {

    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void turboshaders$cullEntity(
            E entity, Frustum frustum, double camX, double camY, double camZ, CallbackInfoReturnable<Boolean> cir) {
        if (!TurboConfig.ENABLED.get()) return;
        if (entity instanceof Player || entity instanceof EnderDragon || entity instanceof WitherBoss) return;

        double dx = entity.getX() - camX;
        double dy = entity.getY() - camY;
        double dz = entity.getZ() - camZ;
        double distSq = dx * dx + dy * dy + dz * dz;

        if (distSq <= 256.0) return;

        boolean shadowPass = OculusBridge.isShadowPass();
        if (entity instanceof ItemEntity || entity instanceof ExperienceOrb) {
            int maxItem = shadowPass ? Math.min(16, TurboConfig.ITEM_DISTANCE.get()) : TurboConfig.ITEM_DISTANCE.get();
            if (distSq > (double) maxItem * maxItem) {
                TurboStats.CULLED_ENTITIES.incrementAndGet();
                cir.setReturnValue(false);
            }
            return;
        }

        int maxDist = shadowPass ? TurboConfig.SHADOW_ENTITY_DISTANCE.get() : TurboConfig.ENTITY_DISTANCE.get();
        if (distSq > (double) maxDist * maxDist) {
            TurboStats.CULLED_ENTITIES.incrementAndGet();
            cir.setReturnValue(false);
        }
    }
}
