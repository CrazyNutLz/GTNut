package io.github.crazynutlz.gtnut.test;

import gregtech.api.graphs.Lock;
import gregtech.api.graphs.Node;
import gregtech.api.graphs.PowerNode;
import gregtech.api.graphs.consumers.ConsumerNode;
import gregtech.api.metatileentity.MetaPipeEntity;
import gregtech.api.metatileentity.implementations.MTECable;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import java.util.ArrayList;
import java.util.Objects;

/** Real PowerNodes, NodeList, Lock and ConsumerNode. Observe both loss and injected packet arguments. */
final class Grid {
    final boolean patched;
    final MTECable cable = new MTECable();
    final ArrayList<ConsumerNode> all;
    final ArrayList<Sink> sinks = new ArrayList<>();
    final ArrayList<PathEvents> paths = new ArrayList<>();
    final ArrayList<Lock> locks = new ArrayList<>();
    final java.util.IdentityHashMap<Node, Lock> leafLocks = new java.util.IdentityHashMap<>();
    final PowerNode root;
    long sequence;
    int number;
    boolean observe = true;

    static final class PathEvents extends gregtech.api.graphs.paths.PowerNodePath {
        long loss, volts, amps, events;
        PathEvents() { super(new MetaPipeEntity[0]); }
        @Override public long getLoss() { return loss; }
        @Override public void applyVoltage(long voltage, boolean consumer) {
            volts = voltage;
            events = events * 37 + voltage * 2 + (consumer ? 1 : 0);
        }
        @Override public void addAmps(long amount) {
            amps += amount;
            events = events * 41 + amount;
        }
    }

    final class Sink extends ConsumerNode {
        boolean need = true;
        int allowance = 1, demands, calls;
        long received, lastVoltage, offered;
        Runnable onDemand, onInject;

        Sink(int id) {
            super(id, new TileEntity(), ForgeDirection.WEST, all);
        }
        @Override public boolean needsEnergy() {
            if (observe) {
                sequence = sequence * 131 + mNodeValue;
                demands++;
                if (onDemand != null) onDemand.run();
            }
            return need && !mTileEntity.func_145837_r();
        }
        @Override public int injectEnergy(long voltage, long amps) {
            if (observe) {
                sequence = sequence * 131 - mNodeValue;
                calls++;
                lastVoltage = voltage;
                offered = amps;
                if (onInject != null) onInject.run();
            }
            int accepted = voltage <= 0 ? 0 : (int) Math.max(0L, Math.min(amps, allowance));
            received += accepted * voltage;
            return accepted;
        }
    }

    Grid(boolean patched, int width) {
        this(patched, width, false);
    }

    Grid(boolean patched, int width, boolean subclass) {
        this(patched, width, subclass, 0);
    }

    Grid(boolean patched, int width, boolean subclass, int hops) {
        this.patched = patched;
        all = subclass ? new ArrayList<ConsumerNode>() {} : new ArrayList<>();
        root = chain(width, hops);
        cable.base.node = root;
    }

    private PathEvents path(int loss) {
        PathEvents path = new PathEvents();
        path.loss = loss;
        paths.add(path);
        return path;
    }

    private PowerNode chain(int width, int hops) {
        if (hops == 0) return create(width);
        PowerNode start = new PowerNode(number++, new TileEntity(), all);
        start.mSelfPath = path(1);
        PowerNode next = chain(width, hops - 1);
        int direction = (hops * 5) % 6;
        start.mNeighbourNodes[direction] = next;
        start.mNodePaths[direction] = path(0);
        start.locks[direction] = new Lock();
        locks.add(start.locks[direction]);
        start.mHighestNodeValue = next.mHighestNodeValue;
        return start;
    }

    private PowerNode create(int size) {
        PowerNode n = new PowerNode(number++, new TileEntity(), all);
        n.mSelfPath = path(1);
        int step = size > 5 ? (size + 4) / 5 : 1;
        // GT scans higher-valued neighbours from face 5 down to 0.
        for (int remaining = size, slot = 1; remaining > 0; remaining -= step, ++slot) {
            Node next;
            if (step > 1) {
                next = create(Math.min(step, remaining));
            } else {
                Sink sink = new Sink(number++);
                all.add(sink);
                sinks.add(sink);
                next = sink;
            }
            n.mNeighbourNodes[slot] = next;
            n.mNodePaths[slot] = path(1);
            n.locks[slot] = new Lock();
            locks.add(n.locks[slot]);
            if (next instanceof ConsumerNode) leafLocks.put(next, n.locks[slot]);
        }
        n.mHighestNodeValue = number - 1;
        return n;
    }

    long transfer(ForgeDirection side, long voltage, long amps) {
        return patched ? cable.transferElectricity(side, voltage, amps, null) :
                cable.original(side, voltage, amps, null);
    }

    void equal(Grid other) {
        eq(sequence, other.sequence);
        eq(root.mHadVoltage, other.root.mHadVoltage);
        eq(all.size(), other.all.size());
        for (int i = 0; i < sinks.size(); i++) {
            Sink a = sinks.get(i), b = other.sinks.get(i);
            eq(a.demands, b.demands);
            eq(a.calls, b.calls);
            eq(a.received, b.received);
            eq(a.lastVoltage, b.lastVoltage);
            eq(a.offered, b.offered);
        }
        for (int i = 0; i < paths.size(); ++i) {
            PathEvents a = paths.get(i), b = other.paths.get(i);
            eq(a.volts, b.volts);
            eq(a.amps, b.amps);
            eq(a.events, b.events);
        }
    }

    static void eq(Object a, Object b) {
        if (!Objects.equals(a, b)) throw new AssertionError(a + " != " + b);
    }
}
