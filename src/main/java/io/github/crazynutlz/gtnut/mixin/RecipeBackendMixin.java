package io.github.crazynutlz.gtnut.mixin;

import gregtech.api.recipe.RecipeMapBackend;
import gregtech.api.recipe.RecipeMapBackendProperties;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTUtility;
import io.github.crazynutlz.gtnut.RecipeStep;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.HashSet;
import java.util.Map;
import java.util.stream.Stream;

@Mixin(targets = "gregtech.api.recipe.RecipeMapBackend", remap = false)
public abstract class RecipeBackendMixin implements RecipeStep {
    @Shadow @Final private Map<?, ?> recipesByCategory;
    @Shadow @Final private GTRecipe[] cacheMap;
    @Shadow @Final protected RecipeMapBackendProperties properties;
    @Shadow protected abstract int hash(ItemStack[] items, FluidStack[] fluids);
    @Shadow protected abstract void cache(ItemStack[] items, FluidStack[] fluids, GTRecipe recipe);
    @Shadow protected abstract boolean filterFindRecipe(GTRecipe recipe, ItemStack[] items,
            FluidStack[] fluids, ItemStack special, boolean ignoreSize);
    @Shadow protected abstract GTRecipe overwriteFindRecipe(ItemStack[] items, FluidStack[] fluids,
            ItemStack special, GTRecipe cached);
    @Shadow protected abstract Stream<GTRecipe> lookupCandidateStream(ItemStack[] items, FluidStack[] fluids);

    @Override public final void gtnut$cache(ItemStack[] items, FluidStack[] fluids, GTRecipe hit) {
        cache(items, fluids, hit);
    }

    @Override public final GTRecipe gtnut$first(ItemStack[] items, FluidStack[] fluids,
              ItemStack special, GTRecipe cached, boolean ignoreSize, RecipeStep.Request request) {
        if (((Object) this).getClass() != RecipeMapBackend.class) {
            // Dispatch has already restricted this path to the unmodified furnace backend.
            GTRecipe single = overwriteFindRecipe(items, fluids, special, cached);
            return single != null && request.gtnut$accept(single) ? single : null;
        }
        if (recipesByCategory.isEmpty() || !RecipeStep.enough(fluids, properties.minFluidInputs)
                || !RecipeStep.enough(items, properties.minItemInputs)) return null;

        // One ordered distinct stage in GT spans all three sources. Do not
        // call into GT's original query again after a rejected predicate.
        HashSet<GTRecipe> seen = new HashSet<>();
        if (cached.mCanBeBuffered && seen.add(cached)
                && filterFindRecipe(cached, items, fluids, special, ignoreSize)
                && request.gtnut$accept(cached)) return cached;

        GTRecipe mapped = cacheMap[GTUtility.mod(hash(items, fluids), 256)];
        if (mapped != null && seen.add(mapped) && filterFindRecipe(mapped, items, fluids, special, ignoreSize)
                && request.gtnut$accept(mapped)) return mapped;

        // Keep the flatMap/concat boundary. The JDK can buffer more than
        // one filtered candidate before the outer query tests voltage.
        // The exact base backend has an identity modifier and null fallback.
        Stream<GTRecipe> candidates = Stream.of(Boolean.TRUE)
                .flatMap(ignored -> lookupCandidateStream(items, fluids));
        Stream<GTRecipe> tail = Stream.of(candidates)
                .flatMap(java.util.function.Function.identity())
                .filter(seen::add)
                .filter(recipe -> filterFindRecipe(recipe, items, fluids, special, ignoreSize));
        return Stream.concat(tail, Stream.<GTRecipe>empty()).filter(request::gtnut$accept).findFirst().orElse(null);
    }
}
