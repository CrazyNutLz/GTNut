package io.github.crazynutlz.gtnut.test;

import gregtech.api.enums.GTValues;
import gregtech.api.graphs.consumers.NodeGTBaseMetaTile;
import gregtech.api.metatileentity.BaseMetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachineWithRecipe;
import gregtech.api.metatileentity.implementations.MTEHatchEnergy;
import gregtech.api.metatileentity.implementations.MTETieredMachineBlock;
import gregtech.common.tileentities.generators.MTESteamTurbine;
import io.github.crazynutlz.gtnut.EnergyTargets;
import io.github.crazynutlz.gtnut.LiveDemand;
import net.minecraftforge.common.util.ForgeDirection;
import java.util.ArrayList;
import java.util.Random;

public final class MachineChecks {
    private static final long[] LIMITS = {Long.MIN_VALUE, -1, 0, 1, 2, 3, 1000, Integer.MAX_VALUE, Long.MAX_VALUE};
    private static final int[] POWER = {Integer.MIN_VALUE, -32, -1, 0, 4, 16, 17, 32, 512, Integer.MAX_VALUE};

    static final class Custom extends MTEBasicMachineWithRecipe {
        long order;
        public long maxAmperesIn() { order = order * 5 + 1; return 3; }
        public long getEUVar() { order = order * 5 + 2; return super.getEUVar(); }
        public long maxEUStore() { order = order * 5 + 3; return 12345; }
        public boolean isInputFacing(ForgeDirection side) {
            order = order * 8 + side.ordinal();
            return side == ForgeDirection.UP;
        }
    }

    static final class OtherBase extends BaseMetaTileEntity {
        int calls;
        @Override public boolean canAcceptEnergyThisTick() { return ++calls > 0; }
        @Override public ForgeDirection getFrontFacing() { ++calls; return ForgeDirection.EAST; }
    }

    private static MTETieredMachineBlock kind(int id) {
        return switch (id) {
            case 0 -> new MTEBasicMachineWithRecipe();
            case 1 -> new MTEHatchEnergy();
            case 2 -> new MTESteamTurbine();
            default -> new Custom();
        };
    }

    static void init(BaseMetaTileEntity b, MTETieredMachineBlock m) {
        b.mMetaTileEntity = m;
        m.mBaseMetaTileEntity = b;
        m.mTier = 1;
        b.mFacing = ForgeDirection.SOUTH;
    }

    private static boolean query(NodeGTBaseMetaTile node, boolean after) {
        try { return after ? EnergyTargets.wants(node) : node.needsEnergy(); }
        catch (ArithmeticException expected) {
            assert GTValues.V[1] == 0;
            throw expected;
        }
    }

    public static void main(String[] args) {
        Random r = new Random(0x450beef);
        int count = 0;
        for (int mode = 0; mode < 2; ++mode) {
            BaseMetaTileEntity a = mode == 0 ? new BaseMetaTileEntity() : new OtherBase();
            BaseMetaTileEntity b = mode == 0 ? new BaseMetaTileEntity() : new OtherBase();
            var x = new NodeGTBaseMetaTile(7, a, ForgeDirection.EAST, new ArrayList<>());
            var y = new NodeGTBaseMetaTile(7, b, ForgeDirection.EAST, new ArrayList<>());
            assert (b instanceof LiveDemand) == Boolean.parseBoolean(args[0]);
            for (int i = 0; i < 240000; ++i) {
                int id = i % 13 == 0 ? 3 : i % 11 == 0 ? 2 : i % 4 == 0 ? 1 : 0;
                var p = kind(id);
                var q = kind(id);
                init(a, p);
                init(b, q);
                if (i % 17 == 0) {
                    p.mBaseMetaTileEntity = new BaseMetaTileEntity();
                    q.mBaseMetaTileEntity = new BaseMetaTileEntity();
                }
                p.mTier = q.mTier = (byte) r.nextInt(GTValues.V.length);
                long size = id < 2 ? p.maxEUStore() : 100L;
                a.mAcceptedAmperes = b.mAcceptedAmperes = LIMITS[r.nextInt(LIMITS.length)];
                if (p instanceof MTEBasicMachineWithRecipe m) {
                    m.mEUt = ((MTEBasicMachineWithRecipe) q).mEUt = POWER[r.nextInt(POWER.length)];
                }
                a.usable = b.usable = i % 19 != 1;
                a.removed = b.removed = i % 31 == 2;
                for (long delta : new long[]{1, -1, 0, r.nextLong()}) {
                    a.mStoredEnergy = b.mStoredEnergy = size + delta;
                    assert query(x, false) == query(y, true) : "demand " + i + "/" + delta;
                    if (p instanceof Custom c) assert c.order == ((Custom) q).order;
                    if (a instanceof OtherBase o) assert o.calls == ((OtherBase) b).calls;
                    count++;
                }
            }
            if (mode == 0) {
                init(a, kind(0));
                init(b, kind(0));
                a.usable = b.usable = true;
                a.removed = b.removed = false;
                GTValues.V[1] = 0;
                for (boolean after : new boolean[]{false, true}) {
                    try { query(after ? y : x, after); throw new AssertionError("missed divide by zero"); }
                    catch (ArithmeticException expected) { /* preserve the original failure */ }
                }
                GTValues.V[1] = 32;
            }
        }
        System.out.println("PASS " + count + " paired live demand checks, same-tick writes, tier, amps and identity changes");
    }
}
