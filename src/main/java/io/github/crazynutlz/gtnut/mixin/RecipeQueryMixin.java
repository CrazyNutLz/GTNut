package io.github.crazynutlz.gtnut.mixin;

import io.github.crazynutlz.gtnut.Meter;

import gregtech.api.enums.GTValues;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMapBackend;
import gregtech.api.recipe.maps.FurnaceBackend;
import gregtech.api.util.GTRecipe;
import io.github.crazynutlz.gtnut.RecipeStep;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Predicate;

@Mixin(targets = "gregtech.api.recipe.FindRecipeQuery", remap = false)
public abstract class RecipeQueryMixin implements RecipeStep.Request {
    @Shadow @Final private RecipeMap<?> recipeMap;
    @Shadow private ItemStack[] items;
    @Shadow private FluidStack[] fluids;
    @Shadow private ItemStack specialSlot;
    @Shadow private GTRecipe cachedRecipe;
    @Shadow private long voltage;
    @Shadow private Predicate<GTRecipe> filter;
    @Shadow private boolean notUnificated, forCollisionCheck, dontCheckStackSizes, caching;

    @Inject(method = "find()Lgregtech/api/util/GTRecipe;", at = @At("HEAD"),
            require = 1, allow = 1, cancellable = true, remap = false)
    private void gtnut$find(CallbackInfoReturnable<GTRecipe> result) {
        Meter sample = Meter.current(Meter.RECIPES);
        if (sample == Meter.ORIGINAL) return;
        if (sample != null) sample.attempt();
        if (notUnificated || forCollisionCheck || cachedRecipe == null) return;
        RecipeMapBackend backend = recipeMap.getBackend();
        if (!(backend instanceof RecipeStep)
                || backend.getClass() != RecipeMapBackend.class && backend.getClass() != FurnaceBackend.class) return;
        long start = sample == null ? 0 : sample.hit(Meter.RECIPES);
        if (items == null) items = GTValues.emptyItemStackArray;
        if (fluids == null) fluids = GTValues.emptyFluidStackArray;
        RecipeStep step = (RecipeStep) backend;
        GTRecipe hit = step.gtnut$first(items, fluids, specialSlot, cachedRecipe, dontCheckStackSizes, this);
        // GT's peek reads the query fields at the point of acceptance, even
        // when the predicate changed those fields or ran a nested query.
        if (hit != null && caching) step.gtnut$cache(items, fluids, hit);
        if (start != 0) sample.finish(start);
        if (sample != null && hit != null) sample.saved(1);
        result.setReturnValue(hit);
    }

    @Override public final boolean gtnut$accept(GTRecipe recipe) {
        return voltage * recipeMap.getAmperage() >= recipe.mEUt && filter.test(recipe);
    }
}
