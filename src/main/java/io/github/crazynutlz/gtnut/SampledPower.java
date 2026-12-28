package io.github.crazynutlz.gtnut;

import gregtech.api.graphs.PowerNode;
import gregtech.api.graphs.consumers.ConsumerNode;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;

/** Entered only from the opt-in cable mixin, never installed for ordinary play. */
public final class SampledPower {
    private SampledPower() {}

    public interface Demand {
        boolean gtnut$measured(Meter row);
    }

    // Even on an observed tick, unselected sends use the *same call site*
    // as every ordinary send. Decide before demand or eligibility is known.
    public static boolean take(Meter.Window window) {
        Meter power = window.get(Meter.POWER);
        if (power == null) return window.get(Meter.DEMAND) == Meter.ORIGINAL;
        return power == Meter.ORIGINAL || power.admit(Meter.POWER);
    }

    public static void select(PowerNode node, long voltage, long amps, CallbackInfoReturnable<Long> result,
                              Meter.Window window) {
        Meter power = window.get(Meter.POWER);
        if (power == Meter.ORIGINAL) return;
        if (power != null) power.attempt();
        if (!node.mHadVoltage) return;
        ArrayList<ConsumerNode> sinks = node.mConsumers;
        if (sinks == null || sinks.getClass() != ArrayList.class) return;
        Meter demand = window.get(Meter.DEMAND);
        long timer = power == null ? 0 : power.hit(Meter.POWER);
        long sent = TraceEnergyTargets.send(node, sinks, voltage, amps, power, demand);
        if (timer != 0) power.finish(timer);
        result.setReturnValue(sent);
    }
}
