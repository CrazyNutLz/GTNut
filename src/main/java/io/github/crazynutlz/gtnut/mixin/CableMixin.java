package io.github.crazynutlz.gtnut.mixin;

import io.github.crazynutlz.gtnut.Meter;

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
        // Initial voltage and custom list implementations belong to GT.
        // A synchronous transfer cannot cross a tick boundary. Capture once,
        // including the demand decision for all consumers in this traversal.
        Meter.Window window = Meter.capture();
        Meter sample = window == null ? null : window.get(Meter.POWER);
        if (sample == Meter.ORIGINAL) return;
        if (sample != null) sample.attempt();
        if (!node.mHadVoltage) return;
        ArrayList<ConsumerNode> sinks = node.mConsumers;
        if (sinks != null && sinks.getClass() == ArrayList.class) {
            long start = sample == null ? 0 : sample.hit(Meter.POWER);
            Meter demand = window == null ? null : window.get(Meter.DEMAND);
            long sent = EnergyTargets.send(node, sinks, voltage, amps, sample, demand);
            if (start != 0) sample.finish(start);
            result.setReturnValue(sent);
        }
    }
}
