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
    final String name;
    final int steps, width, duty;
    final CommonMetaTileEntity[] machines;
    final MTECable[] cables;

    Trial(boolean slots, int size, int active) {
        width = size;
        duty = active;
        name = slots ? "slots" + width : "power" + width + "x" + active;
        steps = slots ? (width > 20 ? 40000 : 250000) : Math.max(30000, 1800000 / (width + 3));
        cables = slots ? null : new MTECable[128];
        machines = slots ? new CommonMetaTileEntity[128] : null;
        for (int i = 0; i < 128; ++i) {
            if (slots) {
                CommonMetaTileEntity m = machines[i] = new CommonMetaTileEntity();
                m.base.cover.mask = -1;
                m.valid = -1;
                m.inventory = size;
            } else {
                Grid g = new Grid(false, size);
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
        for (int[] spec : new int[][]{{1,1}, {1,0}, {1,8}, {2,1}, {2,8}, {4,3}, {16,1}, {16,8},
                {32,0}, {64,3}, {65,4}}) new Trial(false, spec[0], spec[1]).test(first);
        for (int n : new int[]{0,1,3,4,5,9,26,128}) new Trial(true, n, 0).test(first);
    }
}
