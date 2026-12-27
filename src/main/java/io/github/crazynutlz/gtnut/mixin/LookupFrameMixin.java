package io.github.crazynutlz.gtnut.mixin;

import io.github.crazynutlz.gtnut.IngredientOrder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "gregtech.api.recipe.lookup.GTRecipeLookup$SearchFrame", remap = false)
public abstract class LookupFrameMixin implements IngredientOrder.Frame {
    @Shadow private int ingredientIndex;
    @Unique private IngredientOrder.Branch gtnut$branch;

    @Inject(method = "<init>(Lgregtech/api/recipe/lookup/GTRecipeLookupBranch;)V",
            at = @At("RETURN"), require = 1, allow = 1, remap = false)
    private void gtnut$branch(@Coerce Object branch, CallbackInfo info) {
        if (branch instanceof IngredientOrder.Branch) gtnut$branch = (IngredientOrder.Branch) branch;
    }

    @Override public final void gtnut$seek(IngredientOrder.View view) {
        if (gtnut$branch != null) ingredientIndex = gtnut$branch.gtnut$locate(view, ingredientIndex);
    }
}
