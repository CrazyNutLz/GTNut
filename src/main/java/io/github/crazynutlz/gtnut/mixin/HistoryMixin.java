package io.github.crazynutlz.gtnut.mixin;

import gregtech.api.metatileentity.BaseMetaTileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Never change a history value, the tick at which it expires or the visible GT array. */
@Mixin(targets = "gregtech.api.metatileentity.BaseMetaTileEntity", remap = false)
public abstract class HistoryMixin {
    @Shadow protected int mAverageEUInputIndex;
    @Shadow protected int mAverageEUOutputIndex;
    @Shadow protected long[] mAverageEUInput;
    @Shadow protected long[] mAverageEUOutput;
    @Shadow private void updateAvgEUIO() { throw new AssertionError(); }

    @Unique private transient long[] gtnut$in, gtnut$out;
    @Unique private transient int gtnut$written;
    @Unique private static volatile long gtnut$writer;

    @Redirect(method = "injectEnergyUnits(Lnet/minecraftforge/common/util/ForgeDirection;JJ)J",
            at = @At(value = "FIELD", opcode = 180, args = {"array=set", "fuzz=16"},
                    target = "Lgregtech/api/metatileentity/BaseMetaTileEntity;mAverageEUInput:[J"),
            require = 1, allow = 1, remap = false)
    private void gtnut$addInput(long[] dst, int index, long value) {
        gtnut$note(index, value);
        dst[index] = value;
    }

    @Redirect(method = {"handleEUOutput()V", "drainEnergyUnits(Lnet/minecraftforge/common/util/ForgeDirection;JJ)Z",
            "drawEnergy(D)V"},
            at = @At(value = "FIELD", opcode = 180, args = {"array=set", "fuzz=16"},
                    target = "Lgregtech/api/metatileentity/BaseMetaTileEntity;mAverageEUOutput:[J"),
            require = 3, allow = 3, remap = false)
    private void gtnut$addOutput(long[] dst, int index, long value) {
        gtnut$note(index + 8, value);
        dst[index] = value;
    }

    @Unique private void gtnut$note(int bit, long value) {
        long owner = gtnut$writer;
        if (owner > 0 && owner != Thread.currentThread().getId()) gtnut$writer = -1;
        if (value != 0) gtnut$written |= 1 << bit;
    }

    @Redirect(method = "updateEntityProfiled()V", at = @At(value = "INVOKE",
            target = "Lgregtech/api/metatileentity/BaseMetaTileEntity;updateAvgEUIO()V"),
            require = 1, allow = 1, remap = false)
    private void gtnut$advance(BaseMetaTileEntity tile) {
        long owner = gtnut$writer;
        if (owner != Thread.currentThread().getId()) {
            if (owner != 0) {
                gtnut$writer = -1;
                updateAvgEUIO();
                return;
            }
            gtnut$writer = Thread.currentThread().getId();
        }
        if (gtnut$in == null || gtnut$in != mAverageEUInput || gtnut$out != mAverageEUOutput
                || mAverageEUInputIndex < 0 || mAverageEUInputIndex >= 5
                || mAverageEUOutputIndex < 0 || mAverageEUOutputIndex >= 5) {
            updateAvgEUIO();
            gtnut$in = gtnut$out = null;
            if (tile.getClass() == BaseMetaTileEntity.class && mAverageEUInput.length == 5
                    && mAverageEUOutput.length == 5 && mAverageEUInput != mAverageEUOutput) {
                gtnut$in = mAverageEUInput;
                gtnut$out = mAverageEUOutput;
                gtnut$written = 0x1f1f;
            }
            return;
        }
        int i = mAverageEUInputIndex + 1, o = mAverageEUOutputIndex + 1;
        mAverageEUInputIndex = i = i >= 5 ? 0 : i;
        mAverageEUOutputIndex = o = o >= 5 ? 0 : o;
        int touched = gtnut$written;
        if (touched != 0) {
            int in = 1 << i, out = 256 << o;
            if ((touched & in) != 0) mAverageEUInput[i] = 0;
            if ((touched & out) != 0) mAverageEUOutput[o] = 0;
            gtnut$written = touched & ~(in | out);
        }
    }
}
