package io.github.crazynutlz.gtnut.test;

import com.sun.management.ThreadMXBean;
import gregtech.api.metatileentity.CommonMetaTileEntity;
import gregtech.api.metatileentity.implementations.MTECable;
import net.minecraftforge.common.util.ForgeDirection;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Locale;

/** Alternating pairs in the same JVM, after warm-up. No production configuration or files. */
public final class Trial {
    static final ThreadMXBean MX = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    static final long ID = Thread.currentThread().getId();
    static volatile long sink;
    static final int[][] escaped = new int[256][];
    String name;
    final int steps, width, duty;
    final CommonMetaTileEntity[] machines;
    final MTECable[] cables;

    Trial(boolean slots, int size, int active) {
        this(slots, size, active, false);
    }

    Trial(boolean slots, int size, int active, boolean mixed) {
        width = size;
        duty = active;
        name = mixed ? (slots ? "sparseSlots" : "via" + width + "x" + active) : slots ? "slots" + width : "power" + width + "x" + active;
        steps = slots ? (width > 20 ? 40000 : 250000) : Math.max(30000, 1800000 / (width + 3));
        cables = slots ? null : new MTECable[128];
        machines = slots ? new CommonMetaTileEntity[128] : null;
        for (int i = 0; i < 128; ++i) {
            if (slots) {
                int length = mixed ? new int[]{0, 1, 4, 4, 5, 9, 26, 133}[i % 8] : size;
                CommonMetaTileEntity m = machines[i] = new CommonMetaTileEntity(length);
                m.base.cover.mask = mixed ? (i * 71316953) : -1;
                m.valid = mixed ? (0x4befcadfe78ca689L * i) : -1;
                m.inventory = length;
            } else {
                Grid g = new Grid(false, size, false, mixed ? 1 : 0);
                g.observe = false;
                g.root.mHadVoltage = true;
                for (int j = 0; j < size; j++) g.sinks.get(j).need = (i + j * 3) % 8 < active;
                cables[i] = g.cable;
            }
        }
    }

    long loop(boolean patched) {
        long total = 0;
        if (machines != null) {
            for (int i = 0; i < steps; i++) {
                CommonMetaTileEntity m = machines[i & 127];
                int[] result = patched ? m.func_94128_d(i & 3) : m.original(i & 3);
                escaped[i & 255] = result;
                total += result.length;
            }
        } else {
            ForgeDirection side = ForgeDirection.UP;
            for (int i = 0; i < steps; i++) {
                MTECable m = cables[i & 127];
                total += patched ? m.transferElectricity(side, 32 + (i & 3), 1, null) :
                        m.original(side, 32 + (i & 3), 1, null);
            }
        }
        return total;
    }

    void test(int first) {
        int n = 13;
        double[][] elapsed = new double[2][n], alloc = new double[2][n];
        double[] ratios = new double[n];
        long sum = -1;
        for (int r = -9; r < n; r++) {
            for (int t = 0; t < 2; t++) {
                int mode = (r ^ t ^ first) & 1;
                long used = MX.getThreadAllocatedBytes(ID);
                long start = System.nanoTime();
                long value = loop(mode != 0);
                long time = System.nanoTime() - start;
                long bytes = MX.getThreadAllocatedBytes(ID) - used;
                if (sum == -1) sum = value;
                if (value != sum) throw new AssertionError("output differs");
                sink = value;
                if (r >= 0) {
                    elapsed[mode][r] = (double) time / steps;
                    alloc[mode][r] = (double) bytes / steps;
                }
            }
            if (r >= 0) ratios[r] = (1.0 - elapsed[1][r] / elapsed[0][r]) * 100;
        }
        System.out.printf(Locale.ROOT, "BENCH %s ns %.2f %.2f reduction %.2f bytes %.1f %.1f%n",
                name, median(elapsed[0]), median(elapsed[1]), median(ratios), median(alloc[0]), median(alloc[1]));
    }

    static double median(double[] a) {
        Arrays.sort(a);
        return a[a.length / 2];
    }

    public static void main(String[] args) {
        int first = Integer.parseInt(args[0]);
        if (!MX.isThreadAllocatedMemoryEnabled()) throw new AssertionError();
        // Let both branch profiles see indirect and direct calls before timing.
        for (Trial t : new Trial[]{new Trial(false, 1, 1), new Trial(false, 1, 1, true),
                new Trial(false, 4, 3), new Trial(false, 2, 8)}) {
            for (int i = 0; i < 12; i++) sink = t.loop((i & 1) == 0);
        }
        for (int[] spec : new int[][]{{1,1}, {1,0}, {1,8}, {2,1}, {2,8}, {3,1}, {3,8}, {4,0}, {4,3}, {4,8},
                {8,1}, {8,8}, {16,0}, {16,1}, {16,8}, {32,0}, {32,8}, {64,3}, {65,4}, {128,0}, {128,8}}) new Trial(false, spec[0], spec[1]).test(first);
        for (int size : new int[]{1, 2}) for (int active : new int[]{1, 8})
            new Trial(false, size, active, true).test(first);
        for (Trial t : new Trial[]{new Trial(true, 9, 0, true), new Trial(true, 0, 0), new Trial(true, 4, 0)}) {
            for (int i = 0; i < 14; i++) sink = t.loop((i & 1) == 0);
        }
        int[] order = {0, 1, 3, 4, 5, 9, 26, 128};
        for (int i = 0; i < order.length; ++i)
            new Trial(true, order[(i + first * 3) % order.length], 0).test(first);
        new Trial(true, 9, 0, true).test(first);
        for (int n = 0; n < 3; n++) {
            Trial t = new Trial(true, n == 0 ? 8 : 128, 0);
            t.name = new String[]{"basicEight", "closed128", "few128"}[n];
            for (CommonMetaTileEntity machine : t.machines) machine.valid = n == 0 ? 0x6a : n == 1 ? 0 : 3;
            t.test(first);
        }
    }
}
