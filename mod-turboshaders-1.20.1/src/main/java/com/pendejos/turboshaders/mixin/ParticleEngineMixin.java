package com.pendejos.turboshaders.mixin;

import com.pendejos.turboshaders.config.TurboConfig;
import com.pendejos.turboshaders.util.TurboStats;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;
import java.util.Queue;

@Mixin(ParticleEngine.class)
public class ParticleEngineMixin {

    @Shadow
    @Final
    private Map<ParticleRenderType, Queue<Particle>> particles;

    @Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private void turboshaders$cullParticle(Particle effect, CallbackInfo ci) {
        if (!TurboConfig.ENABLED.get() || effect == null) return;

        Minecraft mc = Minecraft.getInstance();
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 camPos = cam.getPosition();

        double dx = effect.getBoundingBox().getCenter().x - camPos.x;
        double dy = effect.getBoundingBox().getCenter().y - camPos.y;
        double dz = effect.getBoundingBox().getCenter().z - camPos.z;
        double distSq = dx * dx + dy * dy + dz * dz;

        int maxDist = TurboConfig.PARTICLE_DISTANCE.get();
        if (distSq > (double) maxDist * maxDist) {
            TurboStats.CULLED_PARTICLES.incrementAndGet();
            ci.cancel();
            return;
        }

        int total = 0;
        for (Queue<Particle> q : this.particles.values()) {
            total += q.size();
        }
        if (total >= TurboConfig.MAX_PARTICLES.get() && distSq > 100.0) {
            TurboStats.CULLED_PARTICLES.incrementAndGet();
            ci.cancel();
        }
    }
}
