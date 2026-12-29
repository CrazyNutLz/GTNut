package io.github.crazynutlz.gtnut.mixin;

import gregtech.api.recipe.RecipeMapBackend;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTUtility;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collections;
import java.util.Spliterators;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/** Only the pinned base backend, after all original preconditions. */
@Mixin(targets = "gregtech.api.recipe.RecipeMapBackend", remap = false)
public abstract class RecipeStreamMixin {
    @Shadow @Final private GTRecipe[] cacheMap;
    @Shadow protected abstract int hash(ItemStack[] items, FluidStack[] fluids);
    @Shadow protected abstract boolean filterFindRecipe(GTRecipe recipe, ItemStack[] items,
            FluidStack[] fluids, ItemStack special, boolean ignoreSize);
    @Shadow protected abstract Stream<GTRecipe> lookupCandidateStream(ItemStack[] items, FluidStack[] fluids);

    // The only 3 in this method is the length of its three-source Stream[].
    // No local capture. Unification, custom backends and collision checks use GT.
    @Inject(method = "matchRecipeStream", at = @At(value = "CONSTANT", args = "intValue=3"),
            require = 1, allow = 1, cancellable = true, remap = false)
    private void gtnut$ordered(ItemStack[] items, FluidStack[] fluids, ItemStack special, GTRecipe cached,
                               boolean unify, boolean ignoreSize, boolean collision,
                               CallbackInfoReturnable<Stream<GTRecipe>> result) {
        if (unify || collision || ((Object) this).getClass() != RecipeMapBackend.class) return;

        // Hashing, checking mCanBeBuffered and entering the tree are lazy.
        // In particular, consuming one source may change the next one. Keep
        // flatMap + concat: Java 21 buffers a source on iterator traversal.
        Stream<GTRecipe> candidates = Stream.of(0, 1, 2).<GTRecipe>flatMap(index -> {
            // A second flatMap here is observable. For short-circuit consumers
            // GT finishes iterating and closes the tree before testing recipes.
            if (index == 2) return Stream.of(Boolean.TRUE)
                    .flatMap(unused -> lookupCandidateStream(items, fluids));
            GTRecipe hit;
            if (index == 0) hit = cached != null && cached.mCanBeBuffered ? cached : null;
            else hit = cacheMap[GTUtility.mod(hash(items, fluids), 256)];
            return hit == null ? Stream.empty() : Stream.of(hit);
        }).distinct().filter(recipe -> filterFindRecipe(recipe, items, fluids, special, ignoreSize));

        // Base modifier is identity, fallback is always null. Preserve the
        // unordered, unknown-size tail without a generator and limit stage.
        Stream<GTRecipe> tail = StreamSupport.stream(
                Spliterators.spliteratorUnknownSize(Collections.<GTRecipe>emptyIterator(), 0), false);
        result.setReturnValue(Stream.concat(candidates, tail));
    }
}
