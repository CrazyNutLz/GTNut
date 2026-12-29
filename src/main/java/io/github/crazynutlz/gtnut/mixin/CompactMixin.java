package io.github.crazynutlz.gtnut.mixin;

import gregtech.api.interfaces.item.ItemStackSizeCalculator;
import gregtech.api.util.GTUtility;
import io.github.crazynutlz.gtnut.CompactRange;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;

import java.util.List;

@Mixin(targets = "gregtech.api.util.GTUtility", remap = false)
public abstract class CompactMixin {
    @Redirect(method = "compactInventory(Ljava/util/List;II)Z",
            at = @At(value = "INVOKE", target = "Lgregtech/api/util/GTUtility;compactInventory(Ljava/util/List;Lgregtech/api/interfaces/item/ItemStackSizeCalculator;)Z"),
            require = 1, allow = 1, remap = false)
    private static boolean gtnut$scope(List<ItemStack> slice, ItemStackSizeCalculator sizes,
                                        List<?> input, int start, int end) {
        return GTUtility.compactInventory(slice, CompactRange.wrap(input, slice, start, end, sizes));
    }

    @ModifyVariable(method = "compactInventory(Ljava/util/List;Lgregtech/api/interfaces/item/ItemStackSizeCalculator;)Z",
            slice = @Slice(from = @At(value = "INVOKE", target = "Ljava/util/Map;forEach(Ljava/util/function/BiConsumer;)V")),
            at = @At(value = "STORE"), ordinal = 2, require = 1, allow = 1, remap = false)
    private static int gtnut$seek(int index, List<?> inv, ItemStackSizeCalculator sizes) {
        return index > 0 && sizes instanceof CompactRange ? ((CompactRange) sizes).seek(inv, index) : index;
    }
}
