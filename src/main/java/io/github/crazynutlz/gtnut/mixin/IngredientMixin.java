package io.github.crazynutlz.gtnut.mixin;

import io.github.crazynutlz.gtnut.Meter;

import gregtech.api.recipe.lookup.GTRecipeLookupIngredient;
import io.github.crazynutlz.gtnut.IngredientOrder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.ArrayList;

@Mixin(targets = "gregtech.api.recipe.RecipeMapBackend", remap = false)
public abstract class IngredientMixin {
    @Redirect(method = "lookupCandidateStream([Lnet/minecraft/item/ItemStack;[Lnet/minecraftforge/fluids/FluidStack;)Ljava/util/stream/Stream;",
            at = @At(value = "NEW", target = "()Ljava/util/ArrayList;"), require = 1, allow = 1, remap = false)
    private ArrayList<GTRecipeLookupIngredient> gtnut$order() {
        if (Meter.current(Meter.ORDER) == Meter.ORIGINAL) return new ArrayList<>();
        return new IngredientOrder();
    }
}
