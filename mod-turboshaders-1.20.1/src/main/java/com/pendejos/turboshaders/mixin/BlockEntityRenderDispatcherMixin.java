package com.pendejos.turboshaders.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pendejos.turboshaders.compat.OculusBridge;
import com.pendejos.turboshaders.config.TurboConfig;
import com.pendejos.turboshaders.util.TurboStats;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntityRenderDispatcher.class)
public class BlockEntityRenderDispatcherMixin {

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private <E extends BlockEntity> void turboshaders$cullBlockEntity(
            E blockEntity, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, CallbackInfo ci) {
        if (!TurboConfig.ENABLED.get()) return;
        if (blockEntity instanceof BeaconBlockEntity) return;

        Minecraft mc = Minecraft.getInstance();
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 camPos = cam.getPosition();
        BlockPos pos = blockEntity.getBlockPos();

        double dx = (pos.getX() + 0.5) - camPos.x;
        double dy = (pos.getY() + 0.5) - camPos.y;
        double dz = (pos.getZ() + 0.5) - camPos.z;
        double distSq = dx * dx + dy * dy + dz * dz;

        boolean shadowPass = OculusBridge.isShadowPass();
        int maxDist = shadowPass
                ? TurboConfig.SHADOW_BLOCK_ENTITY_DISTANCE.get()
                : TurboConfig.BLOCK_ENTITY_DISTANCE.get();

        if (distSq > (double) maxDist * maxDist) {
            TurboStats.CULLED_BLOCK_ENTITIES.incrementAndGet();
            ci.cancel();
            return;
        }

        if (!shadowPass && TurboConfig.CULL_BEHIND_CAMERA.get() && distSq > 256.0) {
            Vector3f look = cam.getLookVector();
            double dot = dx * look.x() + dy * look.y() + dz * look.z();
            if (dot < -4.0) {
                TurboStats.CULLED_BLOCK_ENTITIES.incrementAndGet();
                ci.cancel();
            }
        }
    }
}
