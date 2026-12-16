package com.pendejos.progresion;

import com.pendejos.progresion.config.ProgresionConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class BlockedRegistry {
    public static final List<String> DIMENSION_ENTRIES = List.of(
            ProgresionState.DIM_NETHER,
            ProgresionState.DIM_END
    );

    public static final List<String> DIAMOND_ITEMS = List.of(
            "minecraft:diamond_helmet",
            "minecraft:diamond_chestplate",
            "minecraft:diamond_leggings",
            "minecraft:diamond_boots",
            "minecraft:diamond_sword",
            "minecraft:diamond_axe",
            "minecraft:diamond_pickaxe",
            "minecraft:diamond_shovel",
            "minecraft:diamond_hoe"
    );

    public static final List<String> NETHERITE_ITEMS = List.of(
            "minecraft:netherite_helmet",
            "minecraft:netherite_chestplate",
            "minecraft:netherite_leggings",
            "minecraft:netherite_boots",
            "minecraft:netherite_sword",
            "minecraft:netherite_axe",
            "minecraft:netherite_pickaxe",
            "minecraft:netherite_shovel",
            "minecraft:netherite_hoe",
            "create:netherite_diving_helmet",
            "create:netherite_backtank",
            "create:netherite_diving_boots"
    );

    public static final List<String> CREATE_OP_ITEMS = List.of(
            "create:potato_cannon",
            "create:extendo_grip"
    );

    public static final List<String> ALEXSCAVES_CRAFT_ITEMS = List.of(
            "alexscaves:dreadbow",
            "alexscaves:raygun",
            "alexscaves:extinction_spear",
            "alexscaves:frostmint_spear",
            "alexscaves:galena_gauntlet",
            "alexscaves:resistor_shield",
            "alexscaves:primitive_club",
            "alexscaves:nuclear_bomb",
            "alexscaves:cloak_of_darkness",
            "alexscaves:hood_of_darkness",
            "alexscaves:totem_of_possession",
            "alexscaves:hazmat_mask",
            "alexscaves:hazmat_chestplate",
            "alexscaves:hazmat_leggings",
            "alexscaves:hazmat_boots",
            "alexscaves:primordial_helmet",
            "alexscaves:primordial_tunic",
            "alexscaves:rainbounce_boots"
    );

    public static final List<String> SWEETCALAMITY_CRAFT_ITEMS = List.of(
            "sweet_calamity:totem_cake",
            "sweet_calamity:cherry_bomb"
    );

    public static final List<String> COMPOUNDV_USE_ITEMS = List.of(
            "compound_v:compound_v",
            "compound_v:temp_v"
    );

    public static final List<String> OTHER_ITEMS;
    public static final Set<String> ALL_CRAFT_BLOCKED_IDS;
    public static final Set<String> ALL_USE_BLOCKED_IDS;

    static {
        List<String> others = new ArrayList<>();
        others.addAll(COMPOUNDV_USE_ITEMS);
        others.addAll(CREATE_OP_ITEMS);
        others.addAll(SWEETCALAMITY_CRAFT_ITEMS);
        OTHER_ITEMS = List.copyOf(others);

        Set<String> craft = new HashSet<>();
        craft.addAll(DIAMOND_ITEMS);
        craft.addAll(NETHERITE_ITEMS);
        craft.addAll(CREATE_OP_ITEMS);
        craft.addAll(ALEXSCAVES_CRAFT_ITEMS);
        craft.addAll(SWEETCALAMITY_CRAFT_ITEMS);
        ALL_CRAFT_BLOCKED_IDS = Set.copyOf(craft);

        ALL_USE_BLOCKED_IDS = Set.copyOf(COMPOUNDV_USE_ITEMS);
    }

    public static String getItemId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key != null ? key.toString() : null;
    }

    public static boolean isCraftingBlocked(ItemStack stack, boolean isClientSide) {
        String id = getItemId(stack);
        if (id == null) return false;
        if (id.startsWith("artifacts:") || id.startsWith("trials:")) return false;

        if (ALL_CRAFT_BLOCKED_IDS.contains(id)) {
            return ProgresionState.isEntryBlocked(id, isClientSide);
        }

        try {
            List<? extends String> extra = ProgresionConfig.EXTRA_BLOCKED_CRAFT_IDS.get();
            if (extra != null && extra.contains(id)) {
                return ProgresionState.isEntryBlocked(id, isClientSide);
            }
        } catch (IllegalStateException ignored) {}
        return false;
    }

    public static boolean isUseBlocked(ItemStack stack, boolean isClientSide) {
        String id = getItemId(stack);
        if (id == null) return false;
        if (id.startsWith("artifacts:") || id.startsWith("trials:")) return false;

        if (ALL_USE_BLOCKED_IDS.contains(id)) {
            return ProgresionState.isEntryBlocked(id, isClientSide);
        }

        try {
            List<? extends String> extra = ProgresionConfig.EXTRA_BLOCKED_USE_IDS.get();
            if (extra != null && extra.contains(id)) {
                return ProgresionState.isEntryBlocked(id, isClientSide);
            }
        } catch (IllegalStateException ignored) {}
        return false;
    }
}
