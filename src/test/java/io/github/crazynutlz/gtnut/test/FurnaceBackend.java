package gregtech.api.recipe.maps;

import gregtech.api.recipe.RecipeMapBackend;
import gregtech.api.util.GTRecipe;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/** Counts the overwrite dispatch. Actual smelting belongs to the full lab. */
public class FurnaceBackend extends RecipeMapBackend {
    @Override public boolean doesOverwriteFindRecipe() { return true; }
    @Override protected GTRecipe overwriteFindRecipe(ItemStack[] items, FluidStack[] fluids, ItemStack special,
                                                      GTRecipe cached) {
        GTRecipe.note("F");
        if (items.length == 0 || items[0] == null) return null;
        if (cached != null && cached.isRecipeInputEqual(false, true, fluids, items)) return cached;
        return results.length == 0 ? null : results[0];
    }
}
