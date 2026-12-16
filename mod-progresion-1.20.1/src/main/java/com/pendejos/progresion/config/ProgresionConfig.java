package com.pendejos.progresion.config;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;

public class ProgresionConfig {
    public static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.BooleanValue BLOCK_DIAMOND_CRAFTING;
    public static final ForgeConfigSpec.BooleanValue BLOCK_NETHERITE_CRAFTING;
    public static final ForgeConfigSpec.BooleanValue BLOCK_CREATE_OP_CRAFTING;
    public static final ForgeConfigSpec.BooleanValue BLOCK_ALEXSCAVES_CRAFTING;
    public static final ForgeConfigSpec.BooleanValue BLOCK_SWEETCALAMITY_CRAFTING;
    public static final ForgeConfigSpec.BooleanValue BLOCK_COMPOUNDV_USE;
    public static final ForgeConfigSpec.BooleanValue BLOCK_NETHER;
    public static final ForgeConfigSpec.BooleanValue BLOCK_END;

    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> EXTRA_BLOCKED_CRAFT_IDS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> EXTRA_BLOCKED_USE_IDS;

    static {
        BUILDER.push("Progresion");

        BLOCK_DIAMOND_CRAFTING = BUILDER
                .comment("Bloquear crafteo de armaduras y herramientas de diamante")
                .define("blockDiamondCrafting", true);

        BLOCK_NETHERITE_CRAFTING = BUILDER
                .comment("Bloquear crafteo/mejora de armaduras, herramientas y equipo de netherite")
                .define("blockNetheriteCrafting", true);

        BLOCK_CREATE_OP_CRAFTING = BUILDER
                .comment("Bloquear crafteo de items chetos de Create (Potato Cannon, Extendo Grip)")
                .define("blockCreateOpCrafting", true);

        BLOCK_ALEXSCAVES_CRAFTING = BUILDER
                .comment("Bloquear crafteo de armas, armaduras y bombas de Alex's Caves")
                .define("blockAlexsCavesCrafting", true);

        BLOCK_SWEETCALAMITY_CRAFTING = BUILDER
                .comment("Bloquear crafteo de items chetos de Sweet Calamity (Totem Cake, Cherry Bomb)")
                .define("blockSweetCalamityCrafting", true);

        BLOCK_COMPOUNDV_USE = BUILDER
                .comment("Bloquear el uso de Compound V y Temp V")
                .define("blockCompoundVUse", true);

        BLOCK_NETHER = BUILDER
                .comment("Bloquear acceso al Nether")
                .define("blockNether", true);

        BLOCK_END = BUILDER
                .comment("Bloquear acceso al End")
                .define("blockEnd", true);

        EXTRA_BLOCKED_CRAFT_IDS = BUILDER
                .comment("IDs extra cuyo crafteo se bloquea (ej: modid:item_id)")
                .defineListAllowEmpty("extraBlockedCraftIds", List.of(), o -> o instanceof String);

        EXTRA_BLOCKED_USE_IDS = BUILDER
                .comment("IDs extra cuyo uso se bloquea (ej: modid:item_id)")
                .defineListAllowEmpty("extraBlockedUseIds", List.of(), o -> o instanceof String);

        BUILDER.pop();
        SPEC = BUILDER.build();
    }
}
