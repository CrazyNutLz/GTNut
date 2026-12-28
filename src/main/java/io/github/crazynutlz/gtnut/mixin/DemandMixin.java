package io.github.crazynutlz.gtnut.mixin;

import io.github.crazynutlz.gtnut.Meter;

import gregtech.api.enums.GTValues;
import gregtech.api.metatileentity.BaseMetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachineWithRecipe;
import gregtech.api.metatileentity.implementations.MTEHatchEnergy;
import io.github.crazynutlz.gtnut.LiveDemand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(targets = "gregtech.api.metatileentity.BaseMetaTileEntity", remap = false)
public abstract class DemandMixin implements LiveDemand {
    @Shadow protected MetaTileEntity mMetaTileEntity;
    @Shadow protected long mStoredEnergy;
    @Shadow private long mAcceptedAmperes;

    @Override public final boolean gtnut$needsEnergy(Meter sample) {
        BaseMetaTileEntity tile = (BaseMetaTileEntity) (Object) this;
        if (tile.func_145837_r()) return false;
        if (tile.getClass() != BaseMetaTileEntity.class) return tile.canAcceptEnergyThisTick();
        if (!tile.canAccessData()) return false;
        MetaTileEntity meta = mMetaTileEntity;
        if (meta != null && meta.getClass() == MTEBasicMachineWithRecipe.class
                && meta.getBaseMetaTileEntity() == tile) {
            MTEBasicMachineWithRecipe m = (MTEBasicMachineWithRecipe) meta;
            long voltage = GTValues.V[m.mTier];
            if (voltage > 0) {
                // Storage and tier reads are pure for this exact type. A full
                // buffer or an untouched amp budget usually needs no division.
                long start = sample == null ? 0 : sample.hit(Meter.DEMAND);
                boolean accept = mStoredEnergy < voltage * 64L && ((mAcceptedAmperes == 0 && m.mEUt >= 0)
                        || m.maxAmperesIn() > mAcceptedAmperes);
                if (start != 0) sample.finish(start);
                return accept;
            }
        } else if (meta != null && meta.getClass() == MTEHatchEnergy.class
                && meta.getBaseMetaTileEntity() == tile) {
            long start = sample == null ? 0 : sample.hit(Meter.DEMAND);
            boolean accept = mAcceptedAmperes < 2 && mStoredEnergy < meta.maxEUStore();
            if (start != 0) sample.finish(start);
            return accept;
        }
        return tile.canAcceptEnergyThisTick();
    }
}
