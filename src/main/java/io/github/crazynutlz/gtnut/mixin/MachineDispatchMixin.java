package io.github.crazynutlz.gtnut.mixin;

import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.api.metatileentity.implementations.MTEBasicTank;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Split the two megamorphic call sites. Keep actual virtual dispatch,
 * including subclass overrides, exceptions and nonstandard machines. */
@Mixin(targets = "gregtech.api.metatileentity.BaseMetaTileEntity", remap = false)
public abstract class MachineDispatchMixin {
    @Redirect(method = "doPreTick()V", at = @At(value = "INVOKE",
            target = "Lgregtech/api/metatileentity/MetaTileEntity;onPreTick(Lgregtech/api/interfaces/tileentity/IGregTechTileEntity;J)V"),
            require = 1, allow = 1, remap = false)
    private void gtnut$pre(MetaTileEntity machine, IGregTechTileEntity base, long timer) {
        if (machine instanceof MTEBasicTank) ((MTEBasicTank) machine).onPreTick(base, timer);
        else machine.onPreTick(base, timer);
    }

    @Redirect(method = "doPostTick()V", at = @At(value = "INVOKE",
            target = "Lgregtech/api/metatileentity/MetaTileEntity;onPostTick(Lgregtech/api/interfaces/tileentity/IGregTechTileEntity;J)V"),
            require = 1, allow = 1, remap = false)
    private void gtnut$post(MetaTileEntity machine, IGregTechTileEntity base, long timer) {
        if (machine instanceof MTEBasicMachine) ((MTEBasicMachine) machine).onPostTick(base, timer);
        else if (machine instanceof MTEMultiBlockBase) ((MTEMultiBlockBase) machine).onPostTick(base, timer);
        else machine.onPostTick(base, timer);
    }
}
