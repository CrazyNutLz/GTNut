package io.github.crazynutlz.gtnut.mixin;

import gregtech.api.covers.CoverRegistry;
import gregtech.api.metatileentity.BaseMetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachineWithRecipe;
import gregtech.api.metatileentity.implementations.MTEHatchEnergy;
import gregtech.common.tileentities.generators.MTESteamTurbine;
import net.minecraftforge.common.util.ForgeDirection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "gregtech.api.metatileentity.BaseMetaTileEntity", remap = false)
public abstract class FacesMixin {
    @Shadow protected MetaTileEntity mMetaTileEntity;
    @Shadow protected boolean mReleaseEnergy;
    @Shadow @Final private boolean[] mActiveEUInputs;
    @Shadow @Final private boolean[] mActiveEUOutputs;

    @Inject(method = "updateActiveEUIOFaces()V", at = @At("HEAD"), cancellable = true,
            require = 1, allow = 1, remap = false)
    private void gtnut$bareFaces(CallbackInfo result) {
        BaseMetaTileEntity tile = (BaseMetaTileEntity) (Object) this;
        MetaTileEntity meta = mMetaTileEntity;
        if (tile.getClass() != BaseMetaTileEntity.class || meta == null || mReleaseEnergy) return;
        Class<?> type = meta.getClass();
        boolean machine = type == MTEBasicMachineWithRecipe.class;
        boolean source = type == MTESteamTurbine.class;
        if ((!machine && !source && type != MTEHatchEnergy.class) || tile.func_145837_r()
                || !tile.canAccessData() || meta.getBaseMetaTileEntity() != tile) return;
        ForgeDirection[] directions = ForgeDirection.VALID_DIRECTIONS;
        // Cover callbacks can mutate other sides. Do not partially populate
        // the arrays before deciding that all six sides are the vanilla null cover.
        for (ForgeDirection side : directions) {
            if (side == null || side == ForgeDirection.UNKNOWN
                    || tile.getCoverAtSide(side) != CoverRegistry.NO_COVER) return;
        }
        ForgeDirection facing = machine ? ((MTEBasicMachineWithRecipe) meta).mMainFacing : tile.getFrontFacing();
        for (ForgeDirection side : directions) {
            int index = side.ordinal();
            mActiveEUInputs[index] = machine ? side != facing : !source && side == facing;
            mActiveEUOutputs[index] = source && side == facing;
        }
        result.cancel();
    }
}
