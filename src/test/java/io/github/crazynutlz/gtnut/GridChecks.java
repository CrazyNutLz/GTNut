package io.github.crazynutlz.gtnut;

import gregtech.api.enums.GTValues;
import gregtech.api.graphs.Node;
import gregtech.api.graphs.consumers.ConsumerNode;
import gregtech.api.graphs.consumers.NodeGTBaseMetaTile;
import gregtech.api.metatileentity.BaseMetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachineWithRecipe;
import gregtech.api.metatileentity.implementations.MTEHatchEnergy;
import gregtech.api.metatileentity.implementations.MTETieredMachineBlock;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.util.ForgeDirection;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Random;

public final class GridChecks {
    static final Random RANDOM = new Random(0x94ab203L);
    static int pairs;

    private static MTETieredMachineBlock machine(int i) {
        MTETieredMachineBlock m = i % 4 == 3 ? new MTEHatchEnergy() : new MTEBasicMachineWithRecipe();
        m.mTier = (byte) (i % 12);
        if (m instanceof MTEBasicMachineWithRecipe b) b.mEUt = 4;
        return m;
    }

    static ArrayList<ConsumerNode> network(int n) {
        var list = new ArrayList<ConsumerNode>(n);
        for (int i = 0; i < n; ++i) {
            var tile = new BaseMetaTileEntity();
            var m = machine(i);
            tile.setMetaTileEntity(m);
            m.setBaseMetaTileEntity(tile);
            m.setEUVar(m.maxEUStore());
            list.add(new NodeGTBaseMetaTile(i + 1, tile, ForgeDirection.UP, list));
        }
        return list;
    }

    private static BaseMetaTileEntity tile(ArrayList<ConsumerNode> list, int at) {
        return (BaseMetaTileEntity) list.get(at).mTileEntity;
    }

    private static void same(ArrayList<ConsumerNode> list) {
        Node[] r = DemandGrid.recheck(list);
        if (r == null) throw new AssertionError("unexpected fallback");
        int n = 0;
        for (var x : list) if (x.needsEnergy()) {
            if (n == r.length || x != r[n]) throw new AssertionError("lost receiver at " + n + ", width " + list.size());
            n++;
        }
        while (n < r.length) assert r[n++] == null;
        pairs++;
    }

    private static void stress(int length) {
        var list = network(length);
        var other = new ArrayList<>(list);
        Collections.reverse(other);
        var tag = new NBTTagCompound();
        same(list);
        for (int cycle = 0; cycle < 4800; ++cycle) {
            int at = RANDOM.nextInt(length);
            var b = tile(list, at);
            var m = b.mMetaTileEntity;
            long cap = m.maxEUStore();
            switch (cycle % 17) {
                case 0 -> b.mAcceptedAmperes = RANDOM.nextInt(4);
                case 1 -> m.setEUVar(cap);
                case 2 -> { tag.stored = cap - 1; b.setInitialValuesAsNBT(tag, (short) 261); }
                case 3 -> { if (m instanceof MTEBasicMachineWithRecipe mt) mt.mEUt = RANDOM.nextInt(); }
                case 4 -> Collections.swap(list, 0, at);
                case 5 -> {
                    var next = machine((cycle + 1) % 24);
                    next.setBaseMetaTileEntity(b);
                    b.setMetaTileEntity(next);
                }
                case 6 -> {
                    list.add(list.get(at));
                    same(list);
                    list.remove(length);
                }
                case 7 -> MinecraftServer.tick++;
                case 8 -> {
                    m.setEUVar(cap);
                    m.atChange = () -> same(list);
                    m.setEUVar(cap - 1);
                    m.atChange = null;
                }
                case 9 -> {
                    same(other);
                    m.setEUVar(0);
                    same(other);
                }
                case 10 -> {
                    GTValues.V[0] = 16;
                    same(list);
                    GTValues.V[0] = 8;
                }
                case 11 -> {
                    var anchor = (DemandGrid.Head) list.get(0);
                    anchor.gtnut$remember(null);
                }
                case 12 -> {
                    var t = tile(other, RANDOM.nextInt(length));
                    var old = list.set(at, new NodeGTBaseMetaTile(1, t, ForgeDirection.WEST, list));
                    same(list);
                    list.set(at, old);
                }
                case 13 -> { b.removed = true; m.setEUVar(cap - 1); b.removed = false; }
                case 14 -> m.setEUVar(Long.MAX_VALUE);
                case 15 -> { b.mAcceptedAmperes = 0; m.setEUVar(cap - 4); }
                default -> m.setEUVar(RANDOM.nextBoolean() ? 0 : cap + 32);
            }
            same(list);
        }
    }

    public static void main(String[] args) throws Exception {
        for (int n : new int[]{24, 63, 64, 65, 80, 129, 257, 1024}) stress(n);
        var a = network(80);
        same(a);
        tile(a, 79).mMetaTileEntity.setBaseMetaTileEntity(new BaseMetaTileEntity());
        assert DemandGrid.recheck(a) == null;
        var b = network(80);
        same(b);
        b.set(17, new NodeGTBaseMetaTile(10, tile(b, 7), ForgeDirection.UP, b) {
            @Override public boolean needsEnergy() { throw new AssertionError("speculative effect"); }
        });
        assert DemandGrid.recheck(b) == null;
        var c = network(80);
        same(c);
        var t = new Thread(() -> tile(c, 70).mMetaTileEntity.setEUVar(123));
        t.start();
        t.join();
        assert DemandGrid.recheck(c) == null && DemandGrid.recheck(network(80)) == null;
        System.out.println("PASS " + pairs + " grid snapshots, same-tick invalidation, reentry, reorder, NBT and foreign writer");
    }
}
