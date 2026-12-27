package io.github.crazynutlz.gtnut.mixin;

import gregtech.api.graphs.PowerNode;
import gregtech.api.graphs.consumers.ConsumerNode;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.crazynutlz.gtnut.EnergyTargets;
import net.minecraftforge.common.util.ForgeDirection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.HashSet;

@Mixin(targets = "gregtech.api.metatileentity.implementations.MTECable", remap = false)
public abstract class CableMixin {
    // The zero initializing tPlace is after every GT guard, before the first consumer read.
    // Select the unique PowerNode by type. Runtime remapping may reorder Node and PowerNode.
    @Inject(method = "transferElectricity(Lnet/minecraftforge/common/util/ForgeDirection;JJLjava/util/HashSet;)J",
            at = @At(value = "CONSTANT", args = "intValue=0"),
            cancellable = true, require = 1, allow = 1, remap = false)
    private void gtnut$select(ForgeDirection side, long voltage, long amps, HashSet<?> visited,
                             CallbackInfoReturnable<Long> result, @Local PowerNode node) {
        // Preserve GT's initial voltage pulse, custom containers and unbounded networks verbatim.
        if (!node.mHadVoltage) return;
        ArrayList<ConsumerNode> sinks = node.mConsumers;
        if (sinks != null && sinks.getClass() == ArrayList.class && sinks.size() <= EnergyTargets.LIMIT) {
            result.setReturnValue(EnergyTargets.send(node, sinks, voltage, amps));
        }
    }
}
