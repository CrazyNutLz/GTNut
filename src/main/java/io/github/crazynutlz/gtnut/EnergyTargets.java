package io.github.crazynutlz.gtnut;

import gregtech.api.graphs.Node;
import gregtech.api.graphs.NodeList;
import gregtech.api.graphs.PowerNode;
import gregtech.api.graphs.PowerNodes;
import gregtech.api.graphs.consumers.ConsumerNode;
import gregtech.api.graphs.consumers.NodeGTBaseMetaTile;

import java.util.ArrayList;
import java.util.Iterator;

/** Do not retain the network or a consumer across calls. */
public final class EnergyTargets extends PowerNodes {
    private static final int SMALL_MAX = 2;

    private EnergyTargets() {}

    public static boolean wants(ConsumerNode sink) {
        // Generic consumers may be stateful, even during the demand pass.
        if (sink.getClass() == NodeGTBaseMetaTile.class && sink.mTileEntity instanceof LiveDemand) {
            return ((LiveDemand) sink.mTileEntity).gtnut$needsEnergy();
        }
        return sink.needsEnergy();
    }

    // Once demand is known, reserve enough room for every remaining candidate.
    private static long many(PowerNode node, ArrayList<ConsumerNode> sinks, long voltage, long amps) {
        int remaining = sinks.size();
        if (remaining >= DemandGrid.MIN && sinks.get(0) instanceof DemandGrid.Head) {
            Node[] ready = DemandGrid.recheck(sinks);
            if (ready != null) {
                if (ready.length == 0) return 0;
                return PowerNodes.powerNode(node, null, new NodeList(ready), (int) voltage, (int) amps);
            }
        }
        Iterator<ConsumerNode> iterator = sinks.iterator();
        while (iterator.hasNext()) {
            ConsumerNode first = iterator.next();
            if (!wants(first)) {
                remaining--;
                continue;
            }
            Node[] targets = new Node[remaining];
            targets[0] = first;
            int n = 1;
            while (iterator.hasNext()) {
                ConsumerNode sink = iterator.next();
                if (wants(sink)) targets[n++] = sink;
            }
            return PowerNodes.powerNode(node, null, new NodeList(targets), (int) voltage, (int) amps);
        }
        return 0;
    }

    // Finish the iterator before dispatch, including its structural checks.
    public static long send(PowerNode node, ArrayList<ConsumerNode> sinks, long voltage, long amps) {
        if (sinks.size() > SMALL_MAX) return many(node, sinks, voltage, amps);
        ConsumerNode first = null, second = null;
        for (ConsumerNode sink : sinks) {
            if (wants(sink)) {
                if (first == null) first = sink;
                else second = sink;
            }
        }
        if (first == null) return 0;
        if (second == null) return one(node, first, (int) voltage, (int) amps);
        return PowerNodes.powerNode(node, null, new NodeList(new Node[]{first, second}),
                (int) voltage, (int) amps);
    }

    // Only take the terminal edge that the original router would have chosen first.
    // processNodeInject handles the lock, both path losses, voltage, current and the
    // actual GT/mod injection. A one-element list would then be exhausted.
    private static long one(PowerNode node, ConsumerNode target, long voltage, long amps) {
        int id = target.mNodeValue;
        if (id > node.mNodeValue && id <= node.mHighestNodeValue) {
            for (int face = 5; face >= 0; --face) {
                Node next = node.mNeighbourNodes[face];
                if (next == null || next.mNodeValue <= node.mNodeValue || next.mNodeValue > id) continue;
                if (next == target) return processNodeInject(node, target, face, amps, voltage);
                break;
            }
        }
        return PowerNodes.powerNode(node, null, new NodeList(new Node[]{target}), voltage, amps);
    }
}
