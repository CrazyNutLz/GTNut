package io.github.crazynutlz.gtnut.mixin;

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

    @Override public final boolean gtnut$needsEnergy() {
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
                if (mStoredEnergy >= voltage * 64L) return false;
                if (mAcceptedAmperes == 0 && m.mEUt >= 0) return true;
                return m.maxAmperesIn() > mAcceptedAmperes;
            }
        } else if (meta != null && meta.getClass() == MTEHatchEnergy.class
                && meta.getBaseMetaTileEntity() == tile) {
            return mAcceptedAmperes < 2 && mStoredEnergy < meta.maxEUStore();
        }
        return tile.canAcceptEnergyThisTick();
    }
}
