package io.github.crazynutlz.gtnut.mixin;

import gregtech.api.graphs.PowerNode;
import gregtech.api.metatileentity.BaseMetaPipeEntity;
import io.github.crazynutlz.gtnut.EnergyTargets;
import net.minecraftforge.common.util.ForgeDirection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.LocalCapture;

import java.util.ArrayList;
import java.util.HashSet;

@Mixin(targets = "gregtech.api.metatileentity.implementations.MTECable", remap = false)
public abstract class CableMixin {
    // The zero initializing tPlace is after every GT guard, before the first consumer read.
    @Inject(method = "transferElectricity(Lnet/minecraftforge/common/util/ForgeDirection;JJLjava/util/HashSet;)J",
            at = @At(value = "CONSTANT", args = "intValue=0"), locals = LocalCapture.CAPTURE_FAILHARD,
            cancellable = true, require = 1, allow = 1, remap = false)
    private void gtnut$select(ForgeDirection side, long voltage, long amps, HashSet<?> visited,
                             CallbackInfoReturnable<Long> result, BaseMetaPipeEntity pipe, PowerNode node) {
        // Preserve GT's initial voltage pulse, custom containers and unbounded networks verbatim.
        if (node.mHadVoltage && node.mConsumers != null && node.mConsumers.getClass() == ArrayList.class
                && node.mConsumers.size() <= EnergyTargets.LIMIT) {
            result.setReturnValue(EnergyTargets.send(node, voltage, amps));
        }
    }
}
