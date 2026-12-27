package gregtech.api.util;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
public class GTRecipe {
    public static StringBuilder trace;
    public static void note(String event) { if (trace != null) trace.append(event); }
    public final int key;
    public boolean mEnabled = true, mFakeRecipe, mCanBeBuffered = true;
    public int mEUt = 8;
    public Object mSpecialItems;
    public int accepted = 3;
    public Runnable effect;
    public GTRecipe(int key) { this.key = key; }
    @Override public int hashCode() {
        if (trace != null) note("H" + key);
        return key % 3;
    }
    @Override public boolean equals(Object o) {
        if (trace != null) note("E" + key);
        return o instanceof GTRecipe other && other.key == key;
    }
    public boolean isRecipeInputEqual(boolean consume, boolean ignoreSize,
                                      FluidStack[] fluids, ItemStack[] items) {
        if (consume) throw new AssertionError("writes during lookup");
        if (trace != null) note((ignoreSize ? "L" : "I") + key + "." + fluids.length + "." + items.length);
        if (effect != null) effect.run();
        return (accepted & (ignoreSize ? 2 : 1)) != 0;
    }
}
