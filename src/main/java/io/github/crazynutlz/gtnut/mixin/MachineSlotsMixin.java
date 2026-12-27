package io.github.crazynutlz.gtnut.mixin;

import gnu.trove.list.array.TIntArrayList;
import io.github.crazynutlz.gtnut.SlotBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "gregtech.api.metatileentity.CommonMetaTileEntity", remap = false)
public abstract class MachineSlotsMixin {
    // GT still performs every side, inventory, validity and cover callback.
    @Redirect(method = "func_94128_d(I)[I",
            at = @At(value = "NEW", target = "()Lgnu/trove/list/array/TIntArrayList;"),
            require = 1, allow = 1, remap = false)
    private TIntArrayList gtnut$temporarySlots() {
        return new SlotBuffer();
    }
}
