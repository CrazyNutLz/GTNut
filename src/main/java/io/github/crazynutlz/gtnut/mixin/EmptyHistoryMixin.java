package io.github.crazynutlz.gtnut.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import gregtech.api.metatileentity.BaseMetaTileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** In the pinned GT, null is a zero history for both getters. Every actual
 * write first calls ensureAverageEUArrays. Advance both original cursors on
 * every tick, including the ticks before the first transfer. Never retire a
 * live ring, even if the machine has become idle again. */
@Mixin(targets = "gregtech.api.metatileentity.BaseMetaTileEntity", remap = false)
public abstract class EmptyHistoryMixin {
    @Shadow protected int mAverageEUInputIndex;
    @Shadow protected int mAverageEUOutputIndex;
    @Shadow protected long[] mAverageEUInput;
    @Shadow protected long[] mAverageEUOutput;

    @WrapMethod(method = "updateAvgEUIO()V", require = 1, allow = 1, remap = false)
    private void gtnut$emptyHistory(Operation<Void> original) {
        if (mAverageEUInput != null) {
            original.call();
            return;
        }
        int next = mAverageEUInputIndex + 1;
        if (mAverageEUOutput == null && ((Object) this).getClass() == BaseMetaTileEntity.class
                && mAverageEUInputIndex == mAverageEUOutputIndex && next >= 1 && next <= 5) {
            mAverageEUOutputIndex = mAverageEUInputIndex = next == 5 ? 0 : next;
        } else {
            original.call();
        }
    }
}
