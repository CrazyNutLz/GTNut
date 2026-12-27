package io.github.crazynutlz.gtnut;

import gregtech.api.util.GTRecipe;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/** Only a single find() call. No memoization, queue or cross-thread state. */
public interface RecipeStep {
    interface Request {
        boolean gtnut$accept(GTRecipe recipe);
    }

    GTRecipe gtnut$first(ItemStack[] items, FluidStack[] fluids, ItemStack special,
                         GTRecipe cached, boolean ignoreSize, Request request);
    void gtnut$cache(ItemStack[] items, FluidStack[] fluids, GTRecipe hit);

    static boolean enough(Object[] stacks, int min) {
        if (min <= 0) return true;
        for (Object stack : stacks) if (stack != null && --min == 0) return true;
        return false;
    }
}
