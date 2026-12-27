package gregtech.api.util;
import net.minecraft.item.ItemStack;
public final class GTUtility {
    public static int mod(int v, int n) { return Math.floorMod(v, n); }
    public static boolean areStacksEqualOrNull(ItemStack a, ItemStack b) {
        GTRecipe.note("S");
        return a == b;
    }
}
