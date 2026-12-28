package io.github.crazynutlz.gtnut.mixin;

import io.github.crazynutlz.gtnut.Meter;

import gnu.trove.list.array.TIntArrayList;
import io.github.crazynutlz.gtnut.SlotBuffer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "gregtech.api.metatileentity.CommonMetaTileEntity", remap = false)
public abstract class MachineSlotsMixin {
    @Shadow(remap = false) @Final public ItemStack[] mInventory;

    // GT still performs every side, inventory, validity and cover callback.
    @Redirect(method = "func_94128_d(I)[I",
            at = @At(value = "NEW", target = "()Lgnu/trove/list/array/TIntArrayList;"),
            require = 1, allow = 1, remap = false)
    private TIntArrayList gtnut$temporarySlots() {
        // The backing length is a sizing hint, never a bound on a virtual inventory.
        if (Meter.current(Meter.SLOTS) == Meter.ORIGINAL) return new TIntArrayList();
        ItemStack[] storage = mInventory;
        return new SlotBuffer(storage == null ? 10 : storage.length);
    }
}
