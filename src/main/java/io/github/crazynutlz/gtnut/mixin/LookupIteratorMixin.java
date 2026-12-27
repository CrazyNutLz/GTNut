package io.github.crazynutlz.gtnut.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import gregtech.api.recipe.lookup.GTRecipeLookupIngredient;
import io.github.crazynutlz.gtnut.IngredientOrder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(targets = "gregtech.api.recipe.lookup.GTRecipeLookup$RecipeIterator", remap = false)
public abstract class LookupIteratorMixin {
    @Shadow @Final private List<GTRecipeLookupIngredient> ingredients;
    @Unique private IngredientOrder.View gtnut$view;

    @Inject(method = "<init>(Lgregtech/api/recipe/lookup/GTRecipeLookupBranch;Ljava/util/List;)V",
            at = @At("RETURN"), require = 1, allow = 1, remap = false)
    private void gtnut$begin(@Coerce Object root, List<GTRecipeLookupIngredient> raw, CallbackInfo info) {
        if (raw instanceof IngredientOrder) gtnut$view = ((IngredientOrder) raw).handOff(ingredients);
    }

    @ModifyExpressionValue(method = "findNext()Lgregtech/api/util/GTRecipe;",
            at = @At(value = "INVOKE", target = "Ljava/util/Deque;peek()Ljava/lang/Object;"),
            require = 1, allow = 1, remap = false)
    private Object gtnut$next(Object frame) {
        if (gtnut$view != null && frame instanceof IngredientOrder.Frame) {
            ((IngredientOrder.Frame) frame).gtnut$seek(gtnut$view);
        }
        return frame;
    }
}
