package io.github.crazynutlz.gtnut;

import gregtech.api.graphs.Node;
import gregtech.api.graphs.NodeList;
import gregtech.api.graphs.PowerNode;
import gregtech.api.graphs.PowerNodes;
import gregtech.api.graphs.consumers.ConsumerNode;

/** A short-lived selection, never a cache of energy demand or network membership. */
public final class EnergyTargets {
    public static final int LIMIT = 64;
    private static final ThreadLocal<EnergyTargets> LOCAL = ThreadLocal.withInitial(EnergyTargets::new);
    private final Node[] targets = new Node[LIMIT];
    private boolean busy;

    private EnergyTargets() {}

    // The caller has already run GT's side, connection, node and first-voltage checks.
    public static long send(PowerNode node, long voltage, long amps) {
        EnergyTargets lease = null;
        Node[] selected = null;
        int count = 0;
        try {
            // Do not interleave needsEnergy and injection. Even when the first consumer can
            // take the entire packet, every remaining consumer must still see the old state.
            for (ConsumerNode sink : node.mConsumers) {
                if (!sink.needsEnergy()) continue;
                if (selected == null) {
                    EnergyTargets local = LOCAL.get();
                    if (!local.busy) {
                        lease = local;
                        lease.busy = true;
                        selected = lease.targets;
                    } else {
                        // Nested transfer. Its cursor must never see an outer selection.
                        selected = new Node[LIMIT];
                    }
                }
                selected[count] = sink;
                ++count;
            }
            // An empty NodeList immediately returns zero. The original method narrows
            // both arguments before dispatch. A null ends every partial list.
            return selected == null ? 0L : PowerNodes.powerNode(node, null, new NodeList(selected),
                    (int) voltage, (int) amps);
        } finally {
            if (lease != null) {
                while (count > 0) lease.targets[--count] = null;
                lease.busy = false;
            }
        }
    }
}
