package com.pendejos.progresion.mixin;

import com.mojang.datafixers.util.Pair;
import com.pendejos.progresion.BlockedRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Mixin(RecipeManager.class)
public class RecipeManagerMixin {

    @Inject(
            method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;)Ljava/util/Optional;",
            at = @At("RETURN"),
            cancellable = true
    )
    private <C extends Container, T extends Recipe<C>> void progresion$blockGetRecipeFor(
            RecipeType<T> recipeType, C container, Level level, CallbackInfoReturnable<Optional<T>> cir) {
        if (level == null) return;
        Optional<T> opt = cir.getReturnValue();
        if (opt.isPresent() && BlockedRegistry.isCraftingBlocked(opt.get().getResultItem(level.registryAccess()), level.isClientSide())) {
            cir.setReturnValue(Optional.empty());
        }
    }

    @Inject(
            method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;",
            at = @At("RETURN"),
            cancellable = true
    )
    private <C extends Container, T extends Recipe<C>> void progresion$blockGetRecipeForCached(
            RecipeType<T> recipeType, C container, Level level, ResourceLocation lastRecipe,
            CallbackInfoReturnable<Optional<Pair<ResourceLocation, T>>> cir) {
        if (level == null) return;
        Optional<Pair<ResourceLocation, T>> opt = cir.getReturnValue();
        if (opt.isPresent() && BlockedRegistry.isCraftingBlocked(opt.get().getSecond().getResultItem(level.registryAccess()), level.isClientSide())) {
            cir.setReturnValue(Optional.empty());
        }
    }

    @Inject(
            method = "getRecipesFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;)Ljava/util/List;",
            at = @At("RETURN"),
            cancellable = true
    )
    private <C extends Container, T extends Recipe<C>> void progresion$blockGetRecipesFor(
            RecipeType<T> recipeType, C container, Level level, CallbackInfoReturnable<List<T>> cir) {
        if (level == null) return;
        List<T> original = cir.getReturnValue();
        if (original == null || original.isEmpty()) return;

        boolean client = level.isClientSide();
        List<T> filtered = null;
        for (int i = 0; i < original.size(); i++) {
            T recipe = original.get(i);
            if (BlockedRegistry.isCraftingBlocked(recipe.getResultItem(level.registryAccess()), client)) {
                if (filtered == null) {
                    filtered = new ArrayList<>(original.subList(0, i));
                }
            } else if (filtered != null) {
                filtered.add(recipe);
            }
        }
        if (filtered != null) {
            cir.setReturnValue(filtered);
        }
    }
}
