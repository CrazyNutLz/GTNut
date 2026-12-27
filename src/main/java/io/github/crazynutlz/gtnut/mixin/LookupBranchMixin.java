package io.github.crazynutlz.gtnut.mixin;

import gregtech.api.recipe.lookup.GTRecipeLookupIngredient;
import io.github.crazynutlz.gtnut.IngredientOrder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.Map;

@Mixin(targets = "gregtech.api.recipe.lookup.GTRecipeLookupBranch", remap = false)
public abstract class LookupBranchMixin implements IngredientOrder.Branch {
    @Shadow private GTRecipeLookupIngredient ingredient1;
    @Shadow private GTRecipeLookupIngredient ingredient2;
    @Shadow private Map<?, ?> nodes;

    @Override public final int gtnut$locate(IngredientOrder.View view, int from) {
        // A map-backed branch must use normal traversal. GT compares at most
        // the following two exact keys when the map is absent.
        return nodes == null ? view.next(ingredient1, ingredient2, from) : from;
    }
}
