package com.pendejos.hybridauth.mixin;

import com.mojang.authlib.GameProfile;
import com.pendejos.hybridauth.HybridAuthConfig;
import com.pendejos.hybridauth.HybridAuthMod;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import javax.annotation.Nullable;

@Mixin(ServerLoginPacketListenerImpl.class)
public class ServerLoginPacketListenerImplMixin {
    @Shadow
    @Nullable
    public GameProfile gameProfile;

    @Redirect(
            method = "handleHello",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/MinecraftServer;usesAuthentication()Z"
            )
    )
    private boolean hybridauth$shouldAuthenticate(MinecraftServer server) {
        if (!server.usesAuthentication()) {
            return false;
        }
        String name = this.gameProfile != null ? this.gameProfile.getName() : null;
        boolean premium = HybridAuthConfig.isPremium(name);
        HybridAuthMod.LOGGER.info("[HybridAuth] Login '{}': {}", name, premium ? "PREMIUM (Mojang auth)" : "OFFLINE (skipping Mojang auth)");
        return premium;
    }
}
