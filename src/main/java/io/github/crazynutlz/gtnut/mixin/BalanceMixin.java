package io.github.crazynutlz.gtnut.mixin;

import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import io.github.crazynutlz.gtnut.DemandGrid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "gregtech.api.metatileentity.MetaTileEntity", remap = false)
public abstract class BalanceMixin {
    @Shadow private IGregTechTileEntity mBaseMetaTileEntity;

    @Inject(method = "setEUVar(J)V", at = @At(value = "FIELD", opcode = 181,
            target = "Lgregtech/api/metatileentity/BaseMetaTileEntity;mStoredEnergy:J"),
            require = 1, allow = 1, remap = false)
    private void gtnut$write(CallbackInfo callback) {
        DemandGrid.revoke(mBaseMetaTileEntity);
    }

    @Inject(method = "setBaseMetaTileEntity(Lgregtech/api/interfaces/tileentity/IGregTechTileEntity;)V",
            at = @At(value = "FIELD", opcode = 181,
                    target = "Lgregtech/api/metatileentity/MetaTileEntity;mBaseMetaTileEntity:Lgregtech/api/interfaces/tileentity/IGregTechTileEntity;"),
            require = 1, allow = 1, remap = false)
    private void gtnut$rebind(CallbackInfo callback) {
        DemandGrid.revoke(mBaseMetaTileEntity);
    }
}
