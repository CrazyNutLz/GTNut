package io.github.crazynutlz.gtnut.test;

import gregtech.api.graphs.Lock;
import gregtech.api.metatileentity.CommonMetaTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;

import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.FutureTask;
import java.util.function.Consumer;

import static io.github.crazynutlz.gtnut.test.Grid.eq;

public final class Differential {
    static final ForgeDirection SIDE = ForgeDirection.NORTH;

    private static Object outcome(Grid grid, ForgeDirection side, long voltage, long amps) {
        try {
            return grid.transfer(side, voltage, amps);
        } catch (RuntimeException failure) {
            return failure.getClass();
        }
    }

    private static void selection(long seed) {
        Random random = new Random(seed);
        TileEntity key = new TileEntity();
        for (int size : new int[]{0, 1, 2, 4, 5, 6, 18, 32, 63, 64, 65, 89, 129}) {
            Grid a = new Grid(false, size), b = new Grid(true, size);
            for (int step = 0; step < 1280; step++) {
                for (int i = 0; i < size; i++) {
                    Grid.Sink x = a.sinks.get(i), y = b.sinks.get(i);
                    x.need = y.need = random.nextBoolean();
                    x.allowance = y.allowance = random.nextInt(5);
                    x.mTileEntity.removed = y.mTileEntity.removed = random.nextInt(19) == 0;
                }
                if (size > 0) {
                    int idx = random.nextInt(a.locks.size());
                    // A locked parent consumes one iteration per skipped sink. More than 20
                    // in a single call is an intentional GT exception, tested separately.
                    if (size > 20) {
                        int leaf = random.nextInt(size);
                        Grid.Sink end = a.sinks.get(leaf);
                        idx = a.locks.indexOf(a.leafLocks.get(end));
                    }
                    boolean locked = random.nextInt(4) == 0;
                    for (Grid g : new Grid[]{a, b}) {
                        Lock lock = g.locks.get(idx);
                        if (locked) lock.addTileEntity(key); else lock.removeTileEntity(key);
                    }
                }
                if (step % 91 == 0) a.root.mHadVoltage = b.root.mHadVoltage = false;
                a.cable.connected = b.cable.connected = (step % 23 != 0);
                a.cable.base.server = b.cable.base.server = (step % 43 != 0);
                a.cable.base.node = step % 37 == 0 ? null : a.root;
                b.cable.base.node = step % 37 == 0 ? null : b.root;
                ForgeDirection side = ForgeDirection.values()[random.nextInt(7)];
                long voltage = new long[]{-1L, 0L, 1L, 8L, 32L, 128L, 2048L, 1L << 31, 0x100000040L,
                        Long.MIN_VALUE, Long.MAX_VALUE}[step % 11];
                long amps = new long[]{-1, 0, 1, 2, 4, 16, 127, 0x100000003L, Long.MAX_VALUE}[step % 9];
                Object expected;
                try { expected = a.transfer(side, voltage, amps); }
                catch (RuntimeException e) { throw new AssertionError("size=" + size + " step=" + step, e); }
                eq(expected, outcome(b, side, voltage, amps));
                a.equal(b);
            }
        }
    }

    private static void scenario(Consumer<Grid> setup, Class<?> expected) {
        scenario(2, setup, expected);
    }

    private static void scenario(int width, Consumer<Grid> setup, Class<?> expected) {
        Grid a = new Grid(false, width), b = new Grid(true, width);
        for (Grid grid : new Grid[]{a, b}) {
            grid.root.mHadVoltage = true;
            setup.accept(grid);
        }
        Object old = outcome(a, SIDE, 128, 4);
        eq(old, outcome(b, SIDE, 128, 4));
        eq(expected == null ? Long.class : expected, old instanceof Class<?> ? old : Long.class);
        a.equal(b);
    }

    private static void unusual() throws Exception {
        Grid one = new Grid(true, 1);
        one.sinks.get(0).need = false;
        eq(1L, one.transfer(SIDE, 32, 1));
        eq(30L, one.sinks.get(0).received);
        eq(0, one.sinks.get(0).demands);
        eq(0L, one.transfer(SIDE, 32, 1));
        eq(1, one.sinks.get(0).demands);
        for (boolean patched : new boolean[]{true, false}) {
            Grid single = new Grid(patched, 1);
            single.root.mHadVoltage = true;
            single.sinks.get(0).onDemand = () -> {
                single.sinks.get(0).onDemand = null;
                eq(1L, single.transfer(SIDE, 32, 1));
            };
            eq(1L, single.transfer(SIDE, 128, 1));
            eq(156L, single.sinks.get(0).received);
            single.sinks.get(0).onDemand = single.all::clear;
            eq(java.util.ConcurrentModificationException.class, outcome(single, SIDE, 32, 1));
        }
        Grid special = new Grid(true, 2, true);
        special.root.mHadVoltage = true;
        eq(2L, special.transfer(SIDE, 32, 2));
        scenario(g -> g.sinks.get(0).onInject = () -> g.sinks.get(1).need = false, null);
        scenario(g -> g.sinks.get(0).onDemand = () -> g.sinks.get(1).need = false, null);
        scenario(g -> g.sinks.get(1).onDemand = () -> { throw new IllegalStateException(); },
                IllegalStateException.class);
        scenario(g -> g.sinks.get(0).onInject = () -> { throw new IllegalArgumentException(); },
                IllegalArgumentException.class);
        scenario(g -> g.sinks.get(1).onDemand = g.all::clear, java.util.ConcurrentModificationException.class);
        scenario(g -> g.sinks.get(0).onInject = g.all::clear, null);
        scenario(g -> g.sinks.get(1).onDemand = () -> {
            g.sinks.get(1).onDemand = null;
            g.transfer(SIDE, 64, 2);
        }, null);
        scenario(g -> g.sinks.get(1).onInject = () -> {
            g.sinks.get(1).onInject = null;
            g.transfer(SIDE, 64, 3);
        }, null);
        for (boolean flag : new boolean[]{false, true}) {
            Grid g = new Grid(flag, 64);
            g.root.mHadVoltage = true;
            for (Lock lock : g.locks) lock.addTileEntity(new TileEntity());
            try {
                g.transfer(SIDE, 32, 128);
                throw new AssertionError("original 20-step guard missing");
            } catch (NullPointerException expected) {
                eq("infinite loop in powering nodes", expected.getMessage().trim());
            }
        }
        // Neither references nor mutable cursors may outlive a call.
        for (var f : io.github.crazynutlz.gtnut.EnergyTargets.class.getDeclaredFields()) {
            if (!f.getType().isPrimitive()) throw new AssertionError("retained state");
        }
    }

    // Relocate the terminal and its path together. Older node IDs take the
    // ascending direction scan; a different instance with the same ID must
    // also be left to the GT router.
    private static void terminalChecks() {
        int count = 0;
        for (int side = 0; side < 6; ++side) {
            for (int variant = 0; variant < 4; ++variant) {
                Grid a = new Grid(false, 1), b = new Grid(true, 1);
                for (Grid g : new Grid[]{a, b}) {
                    g.root.mHadVoltage = true;
                    if (side != 1) {
                        g.root.mNeighbourNodes[side] = g.root.mNeighbourNodes[1];
                        g.root.mNodePaths[side] = g.root.mNodePaths[1];
                        g.root.locks[side] = g.root.locks[1];
                        g.root.mNeighbourNodes[1] = null;
                        g.root.mNodePaths[1] = null;
                        g.root.locks[1] = null;
                    }
                    int id = (variant & 1) == 0 ? 1 : -1;
                    Grid.Sink sink = g.new Sink(id);
                    g.sinks.set(0, sink);
                    g.all.set(0, sink);
                    g.root.mNeighbourNodes[side] = (variant < 2 ? sink : g.new Sink(id));
                }
                for (int step = 0; step < 12; ++step) {
                    a.sinks.get(0).need = b.sinks.get(0).need = step % 3 != 0;
                    eq(a.transfer(SIDE, 32, 4), b.transfer(SIDE, 32, 4));
                    a.equal(b);
                    count++;
                }
                eq(8, a.sinks.get(0).calls);
                eq(240L, a.sinks.get(0).received);
            }
        }
        scenario(g -> g.sinks.get(0).onDemand = () -> g.all.set(1, g.sinks.get(0)), null);
        scenario(g -> g.sinks.get(1).onDemand = () -> g.all.set(0, null), null);
        scenario(g -> g.all.set(0, null), NullPointerException.class);
        System.out.println("PASS " + count + " paired face, identity and reverse-number cases");
    }

    private static void largerLists() {
        for (int width : new int[]{3, 4, 8, 16}) {
            for (int i = 0; i < width; i++) {
                int last = i;
                scenario(width, g -> {
                    for (int j = 0; j < last; j++) g.sinks.get(j).need = false;
                    g.sinks.get(last).onDemand = g.all::clear;
                }, java.util.ConcurrentModificationException.class);
                scenario(width, g -> {
                    for (int j = 0; j < last; j++) g.sinks.get(j).need = false;
                    g.sinks.get(last).onDemand = () -> {
                        g.sinks.get(last).onDemand = null;
                        g.transfer(SIDE, 32, 1);
                    };
                }, null);
                scenario(width, g -> {
                    g.sinks.get(last).onDemand = () -> { throw new IllegalStateException(); };
                }, IllegalStateException.class);
                scenario(width, g -> {
                    g.sinks.get(last).onDemand = () -> g.all.set(width - 1, g.sinks.get(width - 1));
                    g.sinks.get(0).onInject = g.all::clear;
                }, null);
            }
        }
        System.out.println("PASS 124 larger-list mutation, throw and reentry pairs");
    }

    private static void chainChecks() {
        TileEntity key = new TileEntity();
        for (int hops = 1; hops <= 8; ++hops) {
            for (int width : new int[]{1, 2, 3, 4}) {
                Grid a = new Grid(false, width, false, hops), b = new Grid(true, width, false, hops);
                for (int n = 0; n < 512; ++n) {
                    for (Grid g : new Grid[]{a, b}) {
                        for (int i = 0; i < width; i++) g.sinks.get(i).need = (n & (1 << i)) != 0;
                        for (int i = 0; i < g.locks.size(); i++) {
                            if (n % (g.locks.size() + 3) == i) g.locks.get(i).addTileEntity(key);
                            else g.locks.get(i).removeTileEntity(key);
                        }
                        if (n % 113 == 0) g.root.mHadVoltage = false;
                    }
                    long volts = n % 8 == 0 ? 8192 : (n % 37);
                    eq(a.transfer(SIDE, volts, 1 + n % 6), b.transfer(SIDE, volts, 1 + n % 6));
                    a.equal(b);
                }
                if (a.sinks.get(0).received <= 0) throw new AssertionError("unexercised path");
            }
        }
    }

    private static void inventory() {
        CommonMetaTileEntity a = new CommonMetaTileEntity(), b = new CommonMetaTileEntity();
        int[] capacities = {0, 1, 3, 6, 63, 64, 65, 132};
        Random random = new Random(1252);
        for (int n = 0; n < 20000; ++n) {
            if (n % 9 == 0) {
                a = new CommonMetaTileEntity();
                b = new CommonMetaTileEntity();
            } else {
                int capacity = capacities[n % 9 - 1];
                a = new CommonMetaTileEntity(capacity);
                b = new CommonMetaTileEntity(capacity);
            }
            a.inventory = b.inventory = n % 134;
            a.valid = b.valid = random.nextLong();
            a.base.cover.mask = b.base.cover.mask = random.nextInt();
            a.base.dead = b.base.dead = (n % 187 == 0);
            int side = random.nextInt(12) - 3;
            int[] plain = a.original(side), patched = b.func_94128_d(side);
            if (!Arrays.equals(plain, patched)) throw new AssertionError("inventory " + n);
            eq(a.base.cover.events, b.base.cover.events);
            eq(a.queries, b.queries);
            if (patched.length > 0) {
                patched[0] = -1;
                if (!Arrays.equals(a.original(side), b.func_94128_d(side))) throw new AssertionError("shared");
            }
        }
        a.base = b.base = null;
        eq(a.original(2), b.func_94128_d(2));
    }

    public static void main(String[] args) throws Exception {
        unusual();
        inventory();
        chainChecks();
        terminalChecks();
        largerLists();
        LiveWires.test();
        FutureTask<Void> other = new FutureTask<>(() -> { selection(1337); unusual(); return null; });
        new Thread(other, "separate-fixtures").start();
        selection(0x751aL);
        other.get();
        System.out.println("PASS 49664 paired transfers including 1-8 intermediate nodes, reentrancy, exceptions, selection cleanup, 20000 slot queries");
    }
}
