package gregtech.api.util;
import net.minecraft.item.ItemStack;
public final class GTOreDictUnificator {
    public static ItemStack[] getStackArray(boolean b, Object[] items) {
        GTRecipe.note("U");
        return ((ItemStack[]) items).clone();
    }
}
