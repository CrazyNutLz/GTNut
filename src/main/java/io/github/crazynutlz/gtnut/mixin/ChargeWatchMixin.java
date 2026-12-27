package io.github.crazynutlz.gtnut.mixin;

import gregtech.api.enums.GTValues;
import gregtech.api.metatileentity.BaseMetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachineWithRecipe;
import gregtech.api.metatileentity.implementations.MTEHatchEnergy;
import gregtech.api.metatileentity.implementations.MTETieredMachineBlock;
import io.github.crazynutlz.gtnut.DemandGrid;
import io.github.crazynutlz.gtnut.LiveDemand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "gregtech.api.metatileentity.BaseMetaTileEntity", remap = false)
public abstract class ChargeWatchMixin implements DemandGrid.Buffer {
    @Shadow protected MetaTileEntity mMetaTileEntity;
    @Shadow protected long mStoredEnergy;
    @Unique private transient DemandGrid.Page gtnut$page;
    @Unique private transient int gtnut$position;

    @Override public final void gtnut$forget() {
        if (gtnut$page != null) {
            gtnut$page.invalidate(gtnut$position);
            gtnut$page = null;
        }
    }

    @Override public final int gtnut$inspect(DemandGrid.Page page, int slot) {
        BaseMetaTileEntity tile = (BaseMetaTileEntity) (Object) this;
        MetaTileEntity meta = mMetaTileEntity;
        if (meta == null || (meta.getClass() != MTEBasicMachineWithRecipe.class
                && meta.getClass() != MTEHatchEnergy.class) || meta.getBaseMetaTileEntity() != tile
                || tile.func_145837_r() || !tile.canAccessData()) return DemandGrid.UNKNOWN;
        int tier = ((MTETieredMachineBlock) meta).mTier;
        if (tier < 0 || tier >= GTValues.V.length || GTValues.V[tier] <= 0) return DemandGrid.UNKNOWN;
        if (mStoredEnergy < meta.maxEUStore()) {
            return ((LiveDemand) tile).gtnut$needsEnergy() ? DemandGrid.READY : DemandGrid.BLOCKED;
        }
        // A tile can occur on several sides or several buses. Revoke the
        // previous subscription before taking the new one, including duplicates.
        if (page != gtnut$page || slot != gtnut$position) {
            gtnut$forget();
            gtnut$page = page;
            gtnut$position = slot;
        }
        return DemandGrid.FULL;
    }

    @Inject(method = "setInitialValuesAsNBT(Lnet/minecraft/nbt/NBTTagCompound;S)V",
            at = @At(value = "FIELD", opcode = 181,
                    target = "Lgregtech/api/metatileentity/BaseMetaTileEntity;mStoredEnergy:J"),
            require = 1, allow = 1, remap = false)
    private void gtnut$load(CallbackInfo callback) {
        DemandGrid.revoke(this);
    }

    @Inject(method = "setMetaTileEntity(Lgregtech/api/interfaces/metatileentity/IMetaTileEntity;)V",
            at = @At(value = "FIELD", opcode = 181,
                    target = "Lgregtech/api/metatileentity/BaseMetaTileEntity;mMetaTileEntity:Lgregtech/api/metatileentity/MetaTileEntity;"),
            require = 1, allow = 1, remap = false)
    private void gtnut$unbind(CallbackInfo callback) {
        DemandGrid.revoke(this);
    }
}
