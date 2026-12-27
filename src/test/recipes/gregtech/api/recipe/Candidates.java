package gregtech.api.recipe;
import gregtech.api.util.GTRecipe;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import java.util.stream.Stream;

public class Candidates {
    public int hashValue;
    public GTRecipe[] results = new GTRecipe[0];
    public int hash(ItemStack[] items, FluidStack[] fluids) {
        if (GTRecipe.trace != null) GTRecipe.note("M" + items.length + "." + fluids.length);
        return hashValue;
    }
    public Stream<GTRecipe> lookupCandidateStream(ItemStack[] items, FluidStack[] fluids) {
        GTRecipe.note("K");
        return Stream.of(results).peek(r -> {
            if (GTRecipe.trace != null) GTRecipe.note("N" + r.key);
        }).onClose(() -> GTRecipe.note("Z"));
    }
}
