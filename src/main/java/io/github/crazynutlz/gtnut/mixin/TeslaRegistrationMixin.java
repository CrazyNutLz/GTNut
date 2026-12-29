package io.github.crazynutlz.gtnut.mixin;

import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tectech.mechanics.tesla.ITeslaConnectable;
import tectech.mechanics.tesla.ITeslaConnectableSimple;
import tectech.thing.metaTileEntity.single.MTETeslaCoil;

import java.util.HashSet;

/** GT 5.09.54.265 registers the coil from both loadNBTData and onFirstTick.
 * Adding it to the global set before the first dimension lookup throws
 * leaves a partial entry that suppresses the normal retry. */
@Mixin(targets = "tectech.mechanics.tesla.ITeslaConnectable$TeslaUtil", remap = false)
public abstract class TeslaRegistrationMixin {
    @Shadow @Final private static HashSet<ITeslaConnectable> teslaNodeSet;

    // After GT's duplicate guard but before any mutation. Preserve successful
    // loads, including empty networks. Never substitute a dimension, catch an
    // exception, enqueue a second registration or touch the energy path.
    @Inject(method = "teslaSimpleNodeSetAdd(Ltectech/mechanics/tesla/ITeslaConnectableSimple;)V",
            at = @At(value = "INVOKE", target = "Ljava/util/HashSet;add(Ljava/lang/Object;)Z"),
            cancellable = true, require = 1, allow = 1, remap = false)
    private static void gtnut$waitForWorld(ITeslaConnectableSimple target, CallbackInfo ci) {
        if (teslaNodeSet.isEmpty() || target == null || target.getClass() != MTETeslaCoil.class) return;
        if (teslaNodeSet.size() == 1 && teslaNodeSet.contains(target)) return;
        IGregTechTileEntity base = ((MTETeslaCoil) target).getBaseMetaTileEntity();
        if (base != null && base.getWorld() == null) ci.cancel();
    }
}
