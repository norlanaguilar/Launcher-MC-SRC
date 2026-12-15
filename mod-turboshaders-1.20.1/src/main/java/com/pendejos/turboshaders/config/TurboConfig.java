package com.pendejos.turboshaders.config;

import net.minecraftforge.common.ForgeConfigSpec;

public class TurboConfig {
    public enum Preset {
        MAX_FPS, BALANCED, QUALITY
    }

    public static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.BooleanValue ENABLED;
    public static final ForgeConfigSpec.EnumValue<Preset> PRESET;
    public static final ForgeConfigSpec.IntValue BLOCK_ENTITY_DISTANCE;
    public static final ForgeConfigSpec.IntValue SHADOW_BLOCK_ENTITY_DISTANCE;
    public static final ForgeConfigSpec.IntValue ENTITY_DISTANCE;
    public static final ForgeConfigSpec.IntValue SHADOW_ENTITY_DISTANCE;
    public static final ForgeConfigSpec.IntValue ITEM_DISTANCE;
    public static final ForgeConfigSpec.IntValue PARTICLE_DISTANCE;
    public static final ForgeConfigSpec.IntValue MAX_PARTICLES;
    public static final ForgeConfigSpec.BooleanValue CULL_BEHIND_CAMERA;

    static {
        BUILDER.push("TurboShaders");

        ENABLED = BUILDER.comment("Activar optimizaciones de TurboShaders").define("enabled", true);
        PRESET = BUILDER.comment("Perfil de rendimiento").defineEnum("preset", Preset.BALANCED);

        BLOCK_ENTITY_DISTANCE = BUILDER.defineInRange("blockEntityMaxDistance", 56, 16, 160);
        SHADOW_BLOCK_ENTITY_DISTANCE = BUILDER.defineInRange("shadowBlockEntityMaxDistance", 28, 8, 96);
        ENTITY_DISTANCE = BUILDER.defineInRange("entityMaxDistance", 64, 24, 160);
        SHADOW_ENTITY_DISTANCE = BUILDER.defineInRange("shadowEntityMaxDistance", 32, 8, 96);
        ITEM_DISTANCE = BUILDER.defineInRange("itemMaxDistance", 28, 12, 96);
        PARTICLE_DISTANCE = BUILDER.defineInRange("particleMaxDistance", 36, 12, 96);
        MAX_PARTICLES = BUILDER.defineInRange("maxActiveParticles", 1200, 200, 8000);
        CULL_BEHIND_CAMERA = BUILDER.define("cullBehindCamera", true);

        BUILDER.pop();
        SPEC = BUILDER.build();
    }

    public static void applyPreset(Preset preset) {
        PRESET.set(preset);
        switch (preset) {
            case MAX_FPS -> {
                BLOCK_ENTITY_DISTANCE.set(36);
                SHADOW_BLOCK_ENTITY_DISTANCE.set(16);
                ENTITY_DISTANCE.set(48);
                SHADOW_ENTITY_DISTANCE.set(20);
                ITEM_DISTANCE.set(20);
                PARTICLE_DISTANCE.set(24);
                MAX_PARTICLES.set(600);
                CULL_BEHIND_CAMERA.set(true);
            }
            case BALANCED -> {
                BLOCK_ENTITY_DISTANCE.set(56);
                SHADOW_BLOCK_ENTITY_DISTANCE.set(28);
                ENTITY_DISTANCE.set(64);
                SHADOW_ENTITY_DISTANCE.set(32);
                ITEM_DISTANCE.set(28);
                PARTICLE_DISTANCE.set(36);
                MAX_PARTICLES.set(1200);
                CULL_BEHIND_CAMERA.set(true);
            }
            case QUALITY -> {
                BLOCK_ENTITY_DISTANCE.set(96);
                SHADOW_BLOCK_ENTITY_DISTANCE.set(48);
                ENTITY_DISTANCE.set(96);
                SHADOW_ENTITY_DISTANCE.set(48);
                ITEM_DISTANCE.set(48);
                PARTICLE_DISTANCE.set(56);
                MAX_PARTICLES.set(2500);
                CULL_BEHIND_CAMERA.set(false);
            }
        }
        SPEC.save();
    }
}
